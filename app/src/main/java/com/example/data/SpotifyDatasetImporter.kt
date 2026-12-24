package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

private const val TAG = "SpotifyDatasetImporter"
const val KAGGLE_SPOTIFY_DATASET_SLUG = "maharshipandya/-spotify-tracks-dataset"
const val KAGGLE_SPOTIFY_API_URL = "https://www.kaggle.com/api/v1/datasets/download/$KAGGLE_SPOTIFY_DATASET_SLUG"

/**
 * Clean, typed representation of one row from the Kaggle Spotify Tracks Dataset CSV:
 * track_id, artists, album_name, track_name, popularity, duration_ms, explicit,
 * danceability, energy, key, loudness, mode, speechiness, acousticness,
 * instrumentalness, liveness, valence, tempo, time_signature, track_genre
 */
data class SpotifyCsvTrack(
    val trackId: String,
    val primaryArtist: String,
    val featuredArtists: String?,
    val allArtists: List<String>,
    val albumName: String,
    val trackName: String,
    val popularity: Int,
    val durationMs: Long,
    val explicit: Boolean,
    val danceability: Double?,
    val energy: Double?,
    val key: Int?,
    val loudness: Double?,
    val mode: Int?,
    val speechiness: Double?,
    val acousticness: Double?,
    val instrumentalness: Double?,
    val liveness: Double?,
    val valence: Double?,
    val tempo: Double?,
    val timeSignature: Int?,
    val trackGenre: String,
) {
    /** Deterministic Firestore document ID matching firestore.rules isValidId(). */
    val firestoreDocId: String
        get() = "sp_" + trackId.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(110)
}

data class SpotifyImportProgress(
    val processedRows: Int = 0,
    val addedCount: Int = 0,
    val updatedCount: Int = 0,
    val skippedDuplicates: Int = 0,
    val invalidRows: Int = 0,
    val batchesCommitted: Int = 0,
    val statusText: String = "Idle",
)

data class SpotifyImportReport(
    val sourceLabel: String,
    val totalRowsRead: Int,
    val addedCount: Int,
    val updatedCount: Int,
    val skippedDuplicates: Int,
    val invalidRows: Int,
    val batchesCommitted: Int,
    val elapsedMs: Long,
    val sampleTracks: List<Track>,
    val logSummary: String,
)

/**
 * Streaming RFC 4180 CSV importer for the Kaggle Spotify Tracks Dataset
 * (`maharshipandya/-spotify-tracks-dataset`).
 *
 * - Works over ANY active network connection (Wi-Fi or cellular) or local CSV file via OpenDocument.
 * - Handles plain CSV streams and Kaggle ZIP archives transparently.
 * - Deduplicates by `track_id` (`sp_<track_id>`) and commits in chunked Firestore WriteBatches.
 */
class SpotifyDatasetImporter(
    private val db: FirebaseFirestore,
) {
    /** Stream directly from a public CSV URL or the Kaggle Dataset Download API URL (supports ZIP). */
    suspend fun importFromUrl(
        sourceUrl: String,
        ownerUserId: String,
        existingTrackIds: Set<String>,
        maxRows: Int = 500,
        batchSize: Int = 250,
        updateExisting: Boolean = false,
        kaggleUsername: String? = null,
        kaggleKey: String? = null,
        onProgress: (SpotifyImportProgress) -> Unit = {},
    ): Result<SpotifyImportReport> = withContext(Dispatchers.IO) {
        val cleanedUrl = sourceUrl.trim()
        if (!cleanedUrl.startsWith("https://") && !cleanedUrl.startsWith("http://")) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid http(s) CSV or Kaggle API URL."))
        }
        var connection: HttpURLConnection? = null
        try {
            onProgress(SpotifyImportProgress(statusText = "Connecting to source..."))
            connection = (URL(cleanedUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                requestMethod = "GET"
                setRequestProperty("Accept", "text/csv,application/zip,application/octet-stream,*/*")
                if (!kaggleUsername.isNullOrBlank() && !kaggleKey.isNullOrBlank()) {
                    val rawAuth = "${kaggleUsername.trim()}:${kaggleKey.trim()}"
                    val encoded = Base64.encodeToString(rawAuth.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                    setRequestProperty("Authorization", "Basic $encoded")
                }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                val hint = if (code == 401 || code == 403) {
                    " (provide Kaggle username + API key or use a public raw CSV URL)"
                } else ""
                return@withContext Result.failure(IllegalStateException("HTTP $code from dataset source$hint."))
            }
            val contentType = connection.contentType.orEmpty().lowercase()
            val isZip = contentType.contains("zip") || cleanedUrl.lowercase().contains(".zip") || cleanedUrl.contains("kaggle.com/api")
            connection.inputStream.use { rawStream ->
                val buffered = BufferedInputStream(rawStream)
                val csvStream = if (isZip) extractFirstCsvFromZip(buffered) else buffered
                if (csvStream == null) {
                    return@withContext Result.failure(IllegalStateException("No CSV file found inside downloaded ZIP archive."))
                }
                csvStream.use { stream ->
                    importStream(
                        inputStream = stream,
                        sourceLabel = cleanedUrl,
                        ownerUserId = ownerUserId,
                        existingTrackIds = existingTrackIds,
                        maxRows = maxRows,
                        batchSize = batchSize,
                        updateExisting = updateExisting,
                        onProgress = onProgress,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Dataset URL import failed", e)
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    /** Stream from a locally downloaded CSV/ZIP picked via zero-permission OpenDocument. */
    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        ownerUserId: String,
        existingTrackIds: Set<String>,
        maxRows: Int = 500,
        batchSize: Int = 250,
        updateExisting: Boolean = false,
        onProgress: (SpotifyImportProgress) -> Unit = {},
    ): Result<SpotifyImportReport> = withContext(Dispatchers.IO) {
        try {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val uriStr = uri.toString().lowercase()
            val isZip = mime.contains("zip") || uriStr.endsWith(".zip")
            context.contentResolver.openInputStream(uri)?.use { raw ->
                val buffered = BufferedInputStream(raw)
                val csvStream = if (isZip) extractFirstCsvFromZip(buffered) else buffered
                if (csvStream == null) {
                    return@withContext Result.failure(IllegalStateException("Selected ZIP does not contain a .csv dataset file."))
                }
                csvStream.use { stream ->
                    importStream(
                        inputStream = stream,
                        sourceLabel = uri.lastPathSegment ?: "local_dataset.csv",
                        ownerUserId = ownerUserId,
                        existingTrackIds = existingTrackIds,
                        maxRows = maxRows,
                        batchSize = batchSize,
                        updateExisting = updateExisting,
                        onProgress = onProgress,
                    )
                }
            } ?: Result.failure(IllegalStateException("Unable to open selected file."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Dataset file import failed", e)
            Result.failure(e)
        }
    }

    /** Core streaming CSV parser + batched Firestore upsert using `track_id` as unique document key. */
    suspend fun importStream(
        inputStream: InputStream,
        sourceLabel: String,
        ownerUserId: String,
        existingTrackIds: Set<String>,
        maxRows: Int = 500,
        batchSize: Int = 250,
        updateExisting: Boolean = false,
        onProgress: (SpotifyImportProgress) -> Unit = {},
    ): Result<SpotifyImportReport> = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val safeBatchSize = batchSize.coerceIn(1, 450)
        val seenInFile = HashSet<String>(existingTrackIds)
        val tracksCollection = db.collection("tracks")

        var totalRows = 0
        var added = 0
        var updated = 0
        var skipped = 0
        var invalid = 0
        var batches = 0

        try {
            val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8), 64 * 1024)
            val headerLine = readCsvLogicalRecord(reader)?.removePrefix("\uFEFF")
                ?: return@withContext Result.failure(IllegalArgumentException("CSV file is empty."))
            val headers = parseCsvLine(headerLine).map { it.trim().lowercase() }
            val indexByName = headers.withIndex().associate { (i, name) -> name to i }

            if (!indexByName.containsKey("track_id") || !indexByName.containsKey("track_name")) {
                return@withContext Result.failure(
                    IllegalArgumentException("Missing required Kaggle columns (track_id, track_name). Found: ${headers.take(8).joinToString()}")
                )
            }

            var currentBatch = db.batch()
            var opsInBatch = 0

            suspend fun flushBatch() {
                if (opsInBatch == 0) return
                currentBatch.commit().await()
                batches += 1
                opsInBatch = 0
                currentBatch = db.batch()
                onProgress(
                    SpotifyImportProgress(
                        processedRows = totalRows,
                        addedCount = added,
                        updatedCount = updated,
                        skippedDuplicates = skipped,
                        invalidRows = invalid,
                        batchesCommitted = batches,
                        statusText = "Committed batch $batches ($added added, $skipped skipped)",
                    )
                )
            }

            while (totalRows < maxRows) {
                val record = readCsvLogicalRecord(reader) ?: break
                if (record.isBlank()) continue
                totalRows += 1

                val cols = parseCsvLine(record)
                val parsed = mapRowToSpotifyTrack(cols, indexByName)
                if (parsed == null) {
                    invalid += 1
                    continue
                }

                val docId = parsed.firestoreDocId
                val alreadyKnown = seenInFile.contains(docId)
                if (alreadyKnown) {
                    if (updateExisting) {
                        val ref = tracksCollection.document(docId)
                        currentBatch.update(ref, parsed.toFirestoreUpdateMap())
                        opsInBatch += 1
                        updated += 1
                    } else {
                        skipped += 1
                    }
                } else {
                    seenInFile.add(docId)
                    val ref = tracksCollection.document(docId)
                    currentBatch.set(ref, parsed.toFirestoreCreateMap(ownerUserId))
                    opsInBatch += 1
                    added += 1
                }

                if (opsInBatch >= safeBatchSize) {
                    flushBatch()
                }
            }

            flushBatch()

            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            val sampleQueryResults = runSampleImportedTracksQuery(limit = 5)
            val summary = buildString {
                appendLine("Spotify CSV Import Complete ($KAGGLE_SPOTIFY_DATASET_SLUG)")
                appendLine("Source: $sourceLabel")
                appendLine("Rows read: $totalRows | Added: $added | Updated: $updated | Skipped duplicates: $skipped | Invalid: $invalid")
                appendLine("Batches committed: $batches (size=$safeBatchSize) in ${elapsed}ms")
                appendLine("Sample query retrieved ${sampleQueryResults.size} public track(s).")
            }.trim()
            Log.i(TAG, summary)

            Result.success(
                SpotifyImportReport(
                    sourceLabel = sourceLabel,
                    totalRowsRead = totalRows,
                    addedCount = added,
                    updatedCount = updated,
                    skippedDuplicates = skipped,
                    invalidRows = invalid,
                    batchesCommitted = batches,
                    elapsedMs = elapsed,
                    sampleTracks = sampleQueryResults,
                    logSummary = summary,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "CSV batch import failed", e)
            Result.failure(e)
        }
    }

    /** Sample Firestore query verifying imported public tracks are readable and ordered cleanly. */
    suspend fun runSampleImportedTracksQuery(limit: Long = 10): List<Track> = try {
        db.collection("tracks")
            .whereEqualTo("visibility", "public")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .get()
            .await()
            .documents
            .mapNotNull { doc ->
                runCatching {
                    doc.toObject(Track::class.java)
                }.getOrNull()
            }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Fallback without composite index requirement if index isn't deployed yet
        Log.w(TAG, "Ordered sample query fell back to simple public query: ${e.message}")
        runCatching {
            db.collection("tracks")
                .whereEqualTo("visibility", "public")
                .limit(limit)
                .get()
                .await()
                .documents
                .mapNotNull { it.toObject(Track::class.java) }
        }.getOrDefault(emptyList())
    }

    private fun extractFirstCsvFromZip(stream: InputStream): InputStream? {
        val zis = ZipInputStream(stream)
        while (true) {
            val entry = zis.nextEntry ?: return null
            if (!entry.isDirectory && entry.name.lowercase().endsWith(".csv")) {
                return zis
            }
        }
    }

    /** Reads one logical CSV record, safely preserving embedded newlines inside quoted fields. */
    private fun readCsvLogicalRecord(reader: BufferedReader): String? {
        val first = reader.readLine() ?: return null
        var inQuotes = countUnescapedQuotes(first) % 2 == 1
        if (!inQuotes) return first

        val sb = StringBuilder(first)
        while (inQuotes) {
            val next = reader.readLine() ?: break
            sb.append('\n').append(next)
            if (countUnescapedQuotes(next) % 2 == 1) inQuotes = !inQuotes
        }
        return sb.toString()
    }

    private fun countUnescapedQuotes(line: String): Int {
        var count = 0
        var i = 0
        while (i < line.length) {
            if (line[i] == '"') {
                if (i + 1 < line.length && line[i + 1] == '"') {
                    i += 2
                    continue
                }
                count += 1
            }
            i += 1
        }
        return count
    }

    /** RFC 4180 compliant field splitter supporting quoted commas & escaped quotes. */
    private fun parseCsvLine(line: String): List<String> {
        val result = ArrayList<String>(22)
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    field.append('"')
                    i += 1
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    result.add(field.toString())
                    field.setLength(0)
                }
                else -> field.append(c)
            }
            i += 1
        }
        result.add(field.toString())
        return result
    }

    /** Cleans and maps exact Kaggle Spotify Tracks columns safely. */
    private fun mapRowToSpotifyTrack(cols: List<String>, index: Map<String, Int>): SpotifyCsvTrack? {
        fun col(name: String): String {
            val idx = index[name] ?: return ""
            return if (idx in cols.indices) cols[idx].trim() else ""
        }

        val rawTrackId = col("track_id")
        val rawTitle = col("track_name")
        if (rawTrackId.isBlank() || rawTitle.isBlank()) return null

        val cleanArtists = col("artists")
            .split(';')
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotBlank() }
        val primaryArtist = cleanArtists.firstOrNull() ?: "Unknown Artist"
        val featured = cleanArtists.drop(1).takeIf { it.isNotEmpty() }?.joinToString(", ")

        val albumName = col("album_name").ifBlank { rawTitle }
        val popularity = col("popularity").toDoubleOrNull()?.roundToInt()?.coerceIn(0, 100) ?: 0
        val durationMs = col("duration_ms").toDoubleOrNull()?.toLong()?.coerceIn(0L, 14_400_000L) ?: 0L
        val explicitStr = col("explicit").lowercase()
        val explicit = explicitStr == "true" || explicitStr == "1" || explicitStr == "yes"
        val genreRaw = col("track_genre").ifBlank { "Pop" }
        val normalizedGenre = genreRaw
            .replace('-', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }
            .take(40)

        return SpotifyCsvTrack(
            trackId = rawTrackId,
            primaryArtist = primaryArtist.take(120),
            featuredArtists = featured?.take(200),
            allArtists = cleanArtists,
            albumName = albumName.take(120),
            trackName = rawTitle.take(120),
            popularity = popularity,
            durationMs = durationMs,
            explicit = explicit,
            danceability = col("danceability").toDoubleOrNull(),
            energy = col("energy").toDoubleOrNull(),
            key = col("key").toIntOrNull(),
            loudness = col("loudness").toDoubleOrNull(),
            mode = col("mode").toIntOrNull(),
            speechiness = col("speechiness").toDoubleOrNull(),
            acousticness = col("acousticness").toDoubleOrNull(),
            instrumentalness = col("instrumentalness").toDoubleOrNull(),
            liveness = col("liveness").toDoubleOrNull(),
            valence = col("valence").toDoubleOrNull(),
            tempo = col("tempo").toDoubleOrNull(),
            timeSignature = col("time_signature").toIntOrNull(),
            trackGenre = normalizedGenre.ifBlank { "Pop" },
        )
    }

    private fun SpotifyCsvTrack.coverKeyForGenre(): String = when {
        trackGenre.contains("hip", true) || trackGenre.contains("rap", true) -> "studio"
        trackGenre.contains("gospel", true) || trackGenre.contains("soul", true) || trackGenre.contains("r&b", true) -> "mezmur"
        trackGenre.contains("afro", true) || trackGenre.contains("dance", true) || trackGenre.contains("pop", true) -> "eskista"
        else -> "tizita"
    }

    private fun SpotifyCsvTrack.toFirestoreCreateMap(ownerUserId: String): Map<String, Any> {
        val detectedLang = detectLanguageFromText("$trackName $primaryArtist")
        val releaseType = if (albumName.equals(trackName, ignoreCase = true)) "Single" else "Album"
        val map = mutableMapOf<String, Any?>(
            "userId" to ownerUserId,
            "title" to trackName.take(120),
            "artist" to primaryArtist.take(120),
            "featuredArtists" to featuredArtists?.take(200),
            "releaseType" to releaseType,
            "genre" to trackGenre.take(40),
            "language" to detectedLang,
            "visibility" to "public",
            "status" to "live",
            "explicit" to explicit,
            "durationMs" to durationMs.coerceIn(0L, 14_400_000L),
            "bpm" to tempo?.roundToInt()?.coerceIn(0, 300)?.toLong(),
            "lufsTarget" to loudness?.coerceIn(-40.0, 0.0),
            "coverKey" to coverKeyForGenre(),
            "sha256Hash" to "spotify:$trackId|pop:$popularity".take(128),
            "playCount" to 0L,
            "likesCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        @Suppress("UNCHECKED_CAST")
        return map.filterValues { it != null } as Map<String, Any>
    }

    private fun SpotifyCsvTrack.toFirestoreUpdateMap(): Map<String, Any?> {
        val detectedLang = detectLanguageFromText("$trackName $primaryArtist")
        val releaseType = if (albumName.equals(trackName, ignoreCase = true)) "Single" else "Album"
        return mapOf(
            "title" to trackName.take(120),
            "artist" to primaryArtist.take(120),
            "featuredArtists" to featuredArtists?.take(200),
            "releaseType" to releaseType,
            "genre" to trackGenre.take(40),
            "language" to detectedLang,
            "explicit" to explicit,
            "bpm" to tempo?.roundToInt()?.coerceIn(0, 300)?.toLong(),
            "lufsTarget" to loudness?.coerceIn(-40.0, 0.0),
            "coverKey" to coverKeyForGenre(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}
