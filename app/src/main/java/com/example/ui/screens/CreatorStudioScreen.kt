package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.audio.IngestedAudioResult
import com.example.data.DataUiState
import com.example.data.MelodyCatalog
import com.example.data.PendingUploadPrefill
import com.example.data.Track
import com.example.data.canOwnerDelete
import com.example.data.deleteWindowLabel
import com.example.data.formatBytes
import androidx.compose.material.icons.rounded.Dataset
import androidx.compose.material3.LinearProgressIndicator
import com.example.data.KAGGLE_SPOTIFY_API_URL
import com.example.data.KAGGLE_SPOTIFY_DATASET_SLUG
import com.example.data.SpotifyImportProgress
import com.example.data.SpotifyImportReport
import com.example.data.formatDuration
import com.example.ui.AiTaskState
import com.example.ui.components.CoverArt
import com.example.ui.components.WaveformVisualizer
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyBlack
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodyRose
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

@Composable
fun CreatorStudioScreen(
    currentUserId: String,
    prefill: PendingUploadPrefill,
    ingestedAudio: IngestedAudioResult?,
    ingestedCoverPath: String?,
    autoSyncState: AiTaskState,
    isRecording: Boolean,
    recordingSeconds: Int,
    isUploading: Boolean,
    myUploadsState: DataUiState<List<Track>>,
    onPickAudio: (Uri) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onPickCover: (Uri) -> Unit,
    onPublish: (
        title: String,
        artist: String,
        featuredArtists: String,
        releaseType: String,
        genre: String,
        explicit: Boolean,
        lufsTarget: Double,
        lyricsLrc: String,
        lyricsGeez: String,
        lyricsRomanized: String,
        lyricsEnglish: String,
        detectedLanguage: String,
    ) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    isImportingCsv: Boolean = false,
    importProgress: SpotifyImportProgress = SpotifyImportProgress(),
    importReport: SpotifyImportReport? = null,
    onImportCsvUrl: (url: String, maxRows: Int, updateExisting: Boolean, kaggleUser: String?, kaggleKey: String?) -> Unit = { _, _, _, _, _ -> },
    onImportCsvUri: (Uri, maxRows: Int, updateExisting: Boolean) -> Unit = { _, _, _ -> },
    bottomPadding: PaddingValues,
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(prefill.title) }
    var artist by remember { mutableStateOf("") }
    var featured by remember { mutableStateOf("") }
    var releaseType by remember { mutableStateOf("Single") }
    var genre by remember { mutableStateOf(prefill.genre) }
    var detectedLanguage by remember { mutableStateOf(prefill.language) }
    var explicit by remember { mutableStateOf(false) }
    var lufsTarget by remember { mutableFloatStateOf(-14.0f) }
    var lyricsGeez by remember { mutableStateOf(prefill.lyricsGeez) }
    var lyricsRomanized by remember { mutableStateOf(prefill.lyricsRomanized) }
    var lyricsEnglish by remember { mutableStateOf(prefill.lyricsEnglish) }
    var lyricsLrc by remember { mutableStateOf(prefill.lyricsLrc) }
    var trackPendingDelete by remember { mutableStateOf<Track?>(null) }

    LaunchedEffect(prefill) {
        if (prefill.title.isNotBlank()) title = prefill.title
        if (prefill.lyricsGeez.isNotBlank()) lyricsGeez = prefill.lyricsGeez
        if (prefill.lyricsRomanized.isNotBlank()) lyricsRomanized = prefill.lyricsRomanized
        if (prefill.lyricsEnglish.isNotBlank()) lyricsEnglish = prefill.lyricsEnglish
        if (prefill.lyricsLrc.isNotBlank()) lyricsLrc = prefill.lyricsLrc
        genre = prefill.genre
        if (prefill.language.isNotBlank()) detectedLanguage = prefill.language
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onPickAudio(uri)
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickCover(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartRecording()
    }

    var csvUrlInput by remember { mutableStateOf(KAGGLE_SPOTIFY_API_URL) }
    var kaggleUser by remember { mutableStateOf("") }
    var kaggleKey by remember { mutableStateOf("") }
    var maxRowsInput by remember { mutableStateOf("250") }
    var updateExistingCsv by remember { mutableStateOf(false) }
    var showKaggleCreds by remember { mutableStateOf(false) }

    val csvPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val limit = maxRowsInput.toIntOrNull()?.coerceIn(1, 5000) ?: 250
            onImportCsvUri(uri, limit, updateExistingCsv)
        }
    }

    val uploads = (myUploadsState as? DataUiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = 16.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MelodyTextPrimary,
                )
                Text(
                    text = "Releases go live publicly with auto-synced lyrics. Deletable within 24 hours.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MelodyTextSecondary,
                )
            }
        }

        // Media & Recording Card
        item {
            Surface(
                color = MelodySurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MelodySurfaceElevated)
                                .clickable {
                                    coverPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("pick_cover_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (ingestedCoverPath != null) {
                                CoverArt(
                                    coverKey = ingestedCoverPath,
                                    contentDescription = "Selected cover art",
                                    modifier = Modifier.fillMaxSize(),
                                    cornerRadius = 12.dp,
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Rounded.Image, "Pick cover art", tint = MelodyTextSecondary)
                                    Text("Cover", style = MaterialTheme.typography.labelSmall, color = MelodyTextSecondary)
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_upload_audio_button"),
                            ) {
                                Icon(Icons.Rounded.AudioFile, null, tint = MelodyGreen, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (ingestedAudio != null) "Replace Audio" else "Choose Audio",
                                    color = MelodyTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isRecording) {
                                        onStopRecording()
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) onStartRecording()
                                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("studio_record_button"),
                            ) {
                                Icon(
                                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = if (isRecording) MelodyRose else MelodyTextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isRecording) "Stop (${recordingSeconds}s)" else "Record Vocals",
                                    color = if (isRecording) MelodyRose else MelodyTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (ingestedAudio != null) {
                        Text(
                            text = "${formatDuration(ingestedAudio.durationMs)} • ${formatBytes(ingestedAudio.sizeBytes)}",
                            fontFamily = JetBrainsMonoFont,
                            style = MaterialTheme.typography.labelSmall,
                            color = MelodyTextSecondary,
                        )
                        WaveformVisualizer(
                            peaks = ingestedAudio.waveformPeaks,
                            progress = 1f,
                            enhanced = true,
                        )
                    }

                    when (autoSyncState) {
                        is AiTaskState.Idle -> Unit
                        is AiTaskState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MelodyGreen,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = autoSyncState.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MelodyTextSecondary,
                                )
                            }
                        }
                        is AiTaskState.Success -> {
                            Text(
                                text = "Synced ${autoSyncState.result.detectedLanguage} lyrics ready (${autoSyncState.result.lyricsLrc.lines().count { it.isNotBlank() }} lines)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MelodyGreen,
                            )
                        }
                        is AiTaskState.Error -> {
                            Text(
                                text = autoSyncState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MelodyRose,
                            )
                        }
                    }
                }
            }
        }

        // Release Metadata Form
        item {
            Surface(
                color = MelodySurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Track Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("upload_title_input"),
                    )
                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        label = { Text("Artist") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("upload_artist_input"),
                    )
                    OutlinedTextField(
                        value = featured,
                        onValueChange = { featured = it },
                        label = { Text("Featured Artists (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Single", "Album").forEach { rt ->
                            FilterChip(
                                selected = releaseType == rt,
                                onClick = { releaseType = rt },
                                label = { Text(rt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MelodyGreen,
                                    selectedLabelColor = MelodyBlack,
                                    containerColor = MelodySurfaceElevated,
                                    labelColor = MelodyTextPrimary,
                                ),
                                border = null,
                            )
                        }
                    }

                    Text("Genre", style = MaterialTheme.typography.labelLarge, color = MelodyTextPrimary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(MelodyCatalog.genres) { g ->
                            FilterChip(
                                selected = genre == g,
                                onClick = { genre = g },
                                label = { Text(g) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MelodyGreen,
                                    selectedLabelColor = MelodyBlack,
                                    containerColor = MelodySurfaceElevated,
                                    labelColor = MelodyTextSecondary,
                                ),
                                border = null,
                            )
                        }
                    }

                    HorizontalDivider(color = MelodyDivider, thickness = 0.5.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Loudness Target", style = MaterialTheme.typography.bodyMedium, color = MelodyTextPrimary)
                        Text(
                            "%.1f LUFS".format(lufsTarget),
                            fontFamily = JetBrainsMonoFont,
                            style = MaterialTheme.typography.labelSmall,
                            color = MelodyTextSecondary,
                        )
                    }
                    Slider(
                        value = lufsTarget,
                        onValueChange = { lufsTarget = it },
                        valueRange = -18f..-10f,
                        colors = SliderDefaults.colors(thumbColor = MelodyGreen, activeTrackColor = MelodyGreen),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Explicit Content", color = MelodyTextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = explicit,
                            onCheckedChange = { explicit = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = MelodyBlack, checkedTrackColor = MelodyGreen),
                        )
                    }

                    OutlinedTextField(
                        value = lyricsLrc,
                        onValueChange = { lyricsLrc = it },
                        label = { Text("Lyrics (auto-synced if left blank)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            onPublish(
                                title, artist, featured, releaseType, genre,
                                explicit, lufsTarget.toDouble(),
                                lyricsLrc, lyricsGeez, lyricsRomanized, lyricsEnglish,
                                detectedLanguage,
                            )
                        },
                        enabled = !isUploading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MelodyGreen,
                            contentColor = MelodyBlack,
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("publish_track_button"),
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MelodyBlack, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Publishing...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Publish Release", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Kaggle Spotify Tracks Dataset Batch Importer
        item {
            Surface(
                color = MelodySurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("spotify_csv_import_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Dataset, contentDescription = null, tint = MelodyGreen)
                        Column {
                            Text(
                                text = "Import Spotify Dataset (CSV)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MelodyTextPrimary,
                            )
                            Text(
                                text = "$KAGGLE_SPOTIFY_DATASET_SLUG • deduplicated by track_id",
                                style = MaterialTheme.typography.labelSmall,
                                color = MelodyTextSecondary,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = csvUrlInput,
                        onValueChange = { csvUrlInput = it },
                        label = { Text("CSV or Kaggle API URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("spotify_csv_url_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = maxRowsInput,
                            onValueChange = { maxRowsInput = it.filter(Char::isDigit).take(4) },
                            label = { Text("Max rows") },
                            singleLine = true,
                            modifier = Modifier.width(120.dp),
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Text("Update existing", style = MaterialTheme.typography.labelSmall, color = MelodyTextSecondary)
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = updateExistingCsv,
                                onCheckedChange = { updateExistingCsv = it },
                                colors = SwitchDefaults.colors(checkedTrackColor = MelodyGreen),
                            )
                        }
                    }

                    TextButton(onClick = { showKaggleCreds = !showKaggleCreds }) {
                        Text(
                            text = if (showKaggleCreds) "Hide Kaggle credentials" else "Add optional Kaggle API credentials",
                            color = MelodyGreen,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                    if (showKaggleCreds) {
                        OutlinedTextField(
                            value = kaggleUser,
                            onValueChange = { kaggleUser = it },
                            label = { Text("Kaggle Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = kaggleKey,
                            onValueChange = { kaggleKey = it },
                            label = { Text("Kaggle API Key") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                csvPicker.launch(arrayOf("text/csv", "text/comma-separated-values", "application/zip", "text/*"))
                            },
                            enabled = !isImportingCsv,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("pick_spotify_csv_button"),
                        ) {
                            Text("Pick CSV/ZIP", color = MelodyTextPrimary, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val limit = maxRowsInput.toIntOrNull()?.coerceIn(1, 5000) ?: 250
                                onImportCsvUrl(
                                    csvUrlInput,
                                    limit,
                                    updateExistingCsv,
                                    kaggleUser.ifBlank { null },
                                    kaggleKey.ifBlank { null },
                                )
                            },
                            enabled = !isImportingCsv && csvUrlInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = MelodyGreen),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("import_spotify_url_button"),
                        ) {
                            Text(if (isImportingCsv) "Importing…" else "Fetch & Import", maxLines = 1)
                        }
                    }

                    if (isImportingCsv) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MelodyGreen,
                        )
                        Text(
                            text = importProgress.statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MelodyGreen,
                        )
                    }

                    if (importReport != null) {
                        Surface(
                            color = MelodySurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "Verification Log",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MelodyGreen,
                                )
                                Text(
                                    text = importReport.logSummary,
                                    fontFamily = JetBrainsMonoFont,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MelodyTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Creator Studio Releases (with 24-hour delete rule)
        item {
            Text(
                text = "Your Releases",
                style = MaterialTheme.typography.titleLarge,
                color = MelodyTextPrimary,
            )
        }

        if (uploads.isEmpty()) {
            item {
                Text(
                    text = "Published tracks appear here. Owners can delete a track within 24 hours of upload.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MelodyTextSecondary,
                )
            }
        } else {
            itemsIndexed(uploads, key = { _, t -> t.id }) { index, track ->
                val canDelete = track.canOwnerDelete(currentUserId)
                val windowLabel = track.deleteWindowLabel()
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayTrack(track) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArt(
                            coverKey = track.coverKey,
                            contentDescription = track.title,
                            modifier = Modifier.size(52.dp),
                            cornerRadius = 8.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MelodyTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${track.playCount} plays • $windowLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (canDelete) MelodyTextSecondary else MelodyTextSecondary.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onPlayTrack(track) }) {
                            Icon(Icons.Rounded.PlayArrow, "Play ${track.title}", tint = MelodyGreen)
                        }
                        if (canDelete) {
                            IconButton(
                                onClick = { trackPendingDelete = track },
                                modifier = Modifier.testTag("studio_delete_${track.id}"),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, "Delete ${track.title}", tint = MelodyRose)
                            }
                        } else {
                            IconButton(
                                onClick = { },
                                enabled = false,
                                modifier = Modifier.testTag("studio_locked_${track.id}"),
                            ) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = "Locked after 24h",
                                    tint = MelodyTextSecondary.copy(alpha = 0.5f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    if (index < uploads.lastIndex) {
                        HorizontalDivider(
                            color = MelodyDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 64.dp),
                        )
                    }
                }
            }
        }
    }

    val pending = trackPendingDelete
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { trackPendingDelete = null },
            containerColor = MelodySurfaceElevated,
            title = { Text("Delete release?", color = MelodyTextPrimary) },
            text = {
                Text(
                    "Remove \"${pending.title}\" permanently? (${pending.deleteWindowLabel()})",
                    color = MelodyTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTrack(pending)
                        trackPendingDelete = null
                    },
                    modifier = Modifier.testTag("studio_confirm_delete"),
                ) {
                    Text("Delete", color = MelodyRose)
                }
            },
            dismissButton = {
                TextButton(onClick = { trackPendingDelete = null }) {
                    Text("Cancel", color = MelodyTextSecondary)
                }
            },
        )
    }
}
