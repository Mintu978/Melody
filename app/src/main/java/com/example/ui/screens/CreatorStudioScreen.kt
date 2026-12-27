package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.data.formatDuration
import com.example.ui.AiTaskState
import com.example.ui.components.CoverArt
import com.example.ui.components.WaveformVisualizer
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyCrimson
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodyDivider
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

    val uploads = (myUploadsState as? DataUiState.Success)?.data.orEmpty()

    val lightFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MelodyCrimson,
        unfocusedBorderColor = MelodyDivider,
        focusedLabelColor = MelodyCrimson,
        unfocusedLabelColor = MelodyTextSecondary,
        focusedTextColor = MelodyTextPrimary,
        unfocusedTextColor = MelodyTextPrimary,
        cursorColor = MelodyCrimson,
        focusedContainerColor = MelodyCanvas,
        unfocusedContainerColor = MelodyCanvas,
    )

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
                    fontWeight = FontWeight.Bold,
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
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(20.dp),
                        ambientColor = Color(0x12000000),
                        spotColor = Color(0x12000000),
                    )
                    .border(0.75.dp, MelodyDivider, RoundedCornerShape(20.dp)),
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
                                .size(82.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MelodySurfaceElevated)
                                .border(1.dp, MelodyDivider, RoundedCornerShape(14.dp))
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
                                    cornerRadius = 14.dp,
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Rounded.Image, "Pick cover art", tint = MelodyCrimson)
                                    Spacer(Modifier.height(2.dp))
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
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MelodyDivider),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_upload_audio_button"),
                            ) {
                                Icon(Icons.Rounded.AudioFile, null, tint = MelodyCrimson, modifier = Modifier.size(18.dp))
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
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (isRecording) MelodyCrimson else MelodyDivider),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("studio_record_button"),
                            ) {
                                Icon(
                                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = if (isRecording) MelodyCrimson else MelodyTextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isRecording) "Stop (${recordingSeconds}s)" else "Record Vocals",
                                    color = if (isRecording) MelodyCrimson else MelodyTextPrimary,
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
                                    color = MelodyCrimson,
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
                                fontWeight = FontWeight.Medium,
                                color = MelodyCrimson,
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
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(20.dp),
                        ambientColor = Color(0x12000000),
                        spotColor = Color(0x12000000),
                    )
                    .border(0.75.dp, MelodyDivider, RoundedCornerShape(20.dp)),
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
                        shape = RoundedCornerShape(14.dp),
                        colors = lightFieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("upload_title_input"),
                    )
                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        label = { Text("Artist") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = lightFieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("upload_artist_input"),
                    )
                    OutlinedTextField(
                        value = featured,
                        onValueChange = { featured = it },
                        label = { Text("Featured Artists (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = lightFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Single", "Album").forEach { rt ->
                            FilterChip(
                                selected = releaseType == rt,
                                onClick = { releaseType = rt },
                                label = { Text(rt) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MelodyCrimson,
                                    selectedLabelColor = MelodyOnPrimary,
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
                                    selectedContainerColor = MelodyCrimson,
                                    selectedLabelColor = MelodyOnPrimary,
                                    containerColor = MelodySurfaceElevated,
                                    labelColor = MelodyTextSecondary,
                                ),
                                border = null,
                            )
                        }
                    }

                    HorizontalDivider(color = MelodyDivider, thickness = 0.75.dp)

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
                        colors = SliderDefaults.colors(
                            thumbColor = MelodyCrimson,
                            activeTrackColor = MelodyCrimson,
                            inactiveTrackColor = MelodySurfaceElevated,
                        ),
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
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MelodyOnPrimary,
                                checkedTrackColor = MelodyCrimson,
                                uncheckedThumbColor = MelodyTextSecondary,
                                uncheckedTrackColor = MelodySurfaceElevated,
                            ),
                        )
                    }

                    OutlinedTextField(
                        value = lyricsLrc,
                        onValueChange = { lyricsLrc = it },
                        label = { Text("Lyrics (auto-synced if left blank)") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        colors = lightFieldColors,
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
                            containerColor = MelodyCrimson,
                            contentColor = MelodyOnPrimary,
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("publish_track_button"),
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MelodyOnPrimary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Publishing...", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        } else {
                            Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Publish Release", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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
                fontWeight = FontWeight.Bold,
                color = MelodyTextPrimary,
            )
        }

        if (uploads.isEmpty()) {
            item {
                Surface(
                    color = MelodySurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Published tracks appear here. Owners can delete a track within 24 hours of upload.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            itemsIndexed(uploads, key = { _, t -> t.id }) { index, track ->
                val canDelete = track.canOwnerDelete(currentUserId)
                val windowLabel = track.deleteWindowLabel()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(
                            when {
                                uploads.size == 1 -> RoundedCornerShape(18.dp)
                                index == 0 -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                                index == uploads.lastIndex -> RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)
                                else -> RoundedCornerShape(0.dp)
                            }
                        )
                        .background(MelodySurface)
                        .padding(horizontal = 14.dp),
                ) {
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
                            cornerRadius = 10.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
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
                            Icon(Icons.Rounded.PlayArrow, "Play ${track.title}", tint = MelodyCrimson)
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
                            thickness = 0.75.dp,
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
            containerColor = MelodySurface,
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
                    Text("Delete", color = MelodyCrimson, fontWeight = FontWeight.SemiBold)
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
