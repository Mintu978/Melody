package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MelodyRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun createSpotifyImporter(): SpotifyDatasetImporter = SpotifyDatasetImporter(db)

    fun createYouTubeImporter(): YouTubeImporterService = YouTubeImporterService(db)

    fun createAutoYouTubeSeeder(prefs: ImporterPrefs? = null): AutoYouTubeSeeder =
        AutoYouTubeSeeder(db, prefs)

    /**
     * Paginated Firestore `songs` read strictly capped at [pageSize] (default 20)
     * to stay inside the free Firebase Spark Plan daily read limits.
     * Avoids requiring composite indexes by omitting `orderBy` when filtering by category.
     */
    suspend fun fetchSongsPage(
        category: String? = null,
        pageSize: Long = FIRESTORE_SONG_PAGE_SIZE,
        lastDocument: DocumentSnapshot? = null,
    ): Result<Pair<List<YouTubeSong>, DocumentSnapshot?>> {
        val path = "songs"
        return try {
            requireUserId()
            val cleanCategory = category?.trim()?.takeIf { it.isNotEmpty() && !it.equals("All", ignoreCase = true) }
            var query = if (cleanCategory != null) {
                db.collection("songs")
                    .whereEqualTo("category", cleanCategory)
                    .limit(pageSize.coerceIn(1L, 50L))
            } else {
                db.collection("songs")
                    .orderBy("addedAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(pageSize.coerceIn(1L, 50L))
            }
            if (lastDocument != null) {
                query = query.startAfter(lastDocument)
            }
            val snap = query.get().await()
            val items = snap.documents.mapNotNull { doc ->
                doc.toObject(YouTubeSong::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.let { song ->
                        if (song.youtubeId.isBlank()) song.copy(youtubeId = doc.id) else song
                    }
            }
            val nextCursor = if (snap.documents.size >= pageSize.toInt()) snap.documents.lastOrNull() else null
            Result.success(items to nextCursor)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing Melody cloud data.")

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, operation: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, operation, path)
            }
            throw error
        }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun ensureUserProfile(displayName: String, email: String?, photoUrl: String?): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Melody Listener" }.take(80)
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email?.take(200),
                    "photoUrl" to photoUrl?.take(500),
                    "dataSaverMode" to true,
                    "networkPolicy" to "metered_patch_ok",
                    "installedCommitSha" to CURRENT_COMMIT_SHA,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(displayName: String, bio: String): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifBlank { "Melody Listener" }.take(80)
            val safeBio = bio.trim().take(400)
            val ref = db.collection("users").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "displayName" to safeName,
                    "bio" to safeBio,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateNetworkPreferences(
        dataSaverMode: Boolean,
        networkPolicy: String,
        installedCommitSha: String? = null,
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "dataSaverMode" to dataSaverMode,
                "networkPolicy" to networkPolicy,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!installedCommitSha.isNullOrBlank()) {
                updates["installedCommitSha"] = installedCommitSha.take(64)
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /** Public tracks visible to ALL listeners in real time. */
    fun observePublicTracks(): Flow<List<Track>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("tracks")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap -> snap.toObjects(Track::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, "tracks")
        )
    }

    /** User's own uploaded tracks strictly aligned with `resource.data.userId == request.auth.uid`. */
    fun observeMyUploads(): Flow<List<Track>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("tracks")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap -> snap.toObjects(Track::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, "tracks")
        )
    }

    /** Uploads track as PUBLIC by default so every added song is visible to all users. */
    suspend fun uploadTrack(track: Track): Result<String> {
        var path = "tracks"
        return try {
            val uid = requireUserId()
            val ref = db.collection("tracks").document()
            path = ref.path
            val title = track.title.trim().take(120)
            val artist = track.artist.trim().take(120)
            require(title.isNotBlank() && artist.isNotBlank()) { "Title and Artist are required." }

            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "title" to title,
                "artist" to artist,
                "featuredArtists" to track.featuredArtists?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                "releaseType" to if (track.releaseType == "Album") "Album" else "Single",
                "genre" to track.genre.trim().ifBlank { "Tizita" }.take(40),
                "language" to when (track.language) {
                    "Amharic", "English", "Bilingual" -> track.language
                    else -> "Bilingual"
                },
                "visibility" to "public",
                "status" to "live",
                "explicit" to track.explicit,
                "durationMs" to track.durationMs.coerceIn(0L, 14_400_000L),
                "bpm" to track.bpm?.coerceIn(40L, 240L),
                "lufsTarget" to (track.lufsTarget ?: -14.0).coerceIn(-40.0, 0.0),
                "coverKey" to track.coverKey?.take(500),
                "localAudioPath" to track.localAudioPath?.take(500),
                "sha256Hash" to track.sha256Hash?.take(128),
                "lyricsGeez" to track.lyricsGeez?.takeIf { it.isNotBlank() }?.take(20_000),
                "lyricsRomanized" to track.lyricsRomanized?.takeIf { it.isNotBlank() }?.take(20_000),
                "lyricsEnglish" to track.lyricsEnglish?.takeIf { it.isNotBlank() }?.take(20_000),
                "lyricsLrc" to track.lyricsLrc?.takeIf { it.isNotBlank() }?.take(30_000),
                "lyricsOffsetMs" to (track.lyricsOffsetMs ?: 0L).coerceIn(-60_000L, 60_000L),
                "playCount" to 0L,
                "likesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTrackLyricsOffset(trackId: String, offsetMs: Long): Result<Unit> {
        val path = "tracks/$trackId"
        return try {
            requireUserId()
            db.collection("tracks").document(trackId).update(
                mapOf(
                    "lyricsOffsetMs" to offsetMs.coerceIn(-60_000L, 60_000L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementPlayCount(track: Track): Result<Unit> {
        if (track.bundled || track.id.startsWith("melody_")) return Result.success(Unit)
        if (track.visibility != "public") return Result.success(Unit)
        val path = "tracks/${track.id}"
        return try {
            requireUserId()
            db.collection("tracks").document(track.id).update(
                mapOf(
                    "playCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTrack(trackId: String): Result<Unit> {
        val path = "tracks/$trackId"
        return try {
            requireUserId()
            db.collection("tracks").document(trackId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeTrackComments(trackId: String): Flow<List<TrackComment>> = flow {
        val uid = requireUserId()
        val path = "tracks/$trackId/comments"
        emitAll(
            db.collection("tracks").document(trackId).collection("comments")
                .whereEqualTo("trackVisibility", "public")
                .snapshots()
                .map { snap -> snap.toObjects(TrackComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun addComment(track: Track, authorName: String, body: String, timestampMs: Long?): Result<Unit> {
        val path = "tracks/${track.id}/comments"
        return try {
            val uid = requireUserId()
            val cleaned = body.trim().take(1000)
            require(cleaned.isNotBlank()) { "Comment cannot be empty." }
            val ref = db.collection("tracks").document(track.id).collection("comments").document()
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "authorName" to authorName.trim().ifBlank { "Melody Listener" }.take(80),
                "trackId" to track.id,
                "trackVisibility" to track.visibility,
                "body" to cleaned,
                "timestampMs" to timestampMs?.coerceIn(0L, 14_400_000L),
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeLikedTracks(): Flow<List<LikedTrack>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/likedTracks"
        emitAll(
            db.collection("users").document(uid).collection("likedTracks")
                .snapshots()
                .map { snap -> snap.toObjects(LikedTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun toggleLike(track: Track, currentlyLiked: Boolean): Result<Unit> {
        var path = "users/unknown/likedTracks/${track.id}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("likedTracks").document(track.id)
            path = ref.path
            if (currentlyLiked) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "trackId" to track.id,
                        "title" to track.title.take(120),
                        "artist" to track.artist.take(120),
                        "coverKey" to (track.coverKey ?: "tizita").take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observePlaylists(): Flow<List<Playlist>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/playlists"
        emitAll(
            db.collection("users").document(uid).collection("playlists")
                .snapshots()
                .map { snap -> snap.toObjects(Playlist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createPlaylist(name: String, description: String? = null): Result<Unit> {
        var path = "users/unknown/playlists"
        return try {
            val uid = requireUserId()
            val cleaned = name.trim().take(100)
            require(cleaned.isNotBlank()) { "Playlist name is required." }
            val ref = db.collection("users").document(uid).collection("playlists").document()
            path = ref.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to cleaned,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "trackIds" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeLyricsDrafts(): Flow<List<LyricsDraft>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/lyricsDrafts"
        emitAll(
            db.collection("users").document(uid).collection("lyricsDrafts")
                .snapshots()
                .map { snap -> snap.toObjects(LyricsDraft::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun deleteLyricsDraft(draftId: String): Result<Unit> {
        var path = "users/unknown/lyricsDrafts/$draftId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("lyricsDrafts").document(draftId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeListeningHistory(): Flow<List<ListeningHistoryEntry>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/listeningHistory"
        emitAll(
            db.collection("users").document(uid).collection("listeningHistory")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ListeningHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.playedAt?.seconds ?: 0L }
                        .take(20)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun recordListeningHistory(track: Track): Result<Unit> {
        var path = "users/unknown/listeningHistory"
        return try {
            val uid = requireUserId()
            val safeDocId = track.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
            val ref = db.collection("users").document(uid).collection("listeningHistory").document(safeDocId)
            path = ref.path
            if (ref.get().await().exists()) return Result.success(Unit)
            ref.set(
                mapOf(
                    "userId" to uid,
                    "trackId" to track.id,
                    "title" to track.title.take(120),
                    "artist" to track.artist.take(120),
                    "coverKey" to (track.coverKey ?: "tizita").take(500),
                    "durationMs" to track.durationMs.coerceIn(0L, 14_400_000L),
                    "playedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeAppReleases(): Flow<List<AppRelease>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("appReleases")
                .whereEqualTo("buildStatus", "success")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppRelease::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.versionCode }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "appReleases")
        )
    }
}
