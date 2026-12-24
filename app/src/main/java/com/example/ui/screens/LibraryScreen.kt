package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DataUiState
import com.example.data.LikedTrack
import com.example.data.ListeningHistoryEntry
import com.example.data.LyricsDraft
import com.example.data.Playlist
import com.example.data.Track
import com.example.data.canOwnerDelete
import com.example.data.deleteWindowLabel
import com.example.ui.theme.MelodyBlack
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodyRose
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

private enum class LibraryFilter(val label: String) {
    LIKED("Liked"),
    PLAYLISTS("Playlists"),
    UPLOADS("My Uploads"),
    HISTORY("History"),
}

@Composable
fun LibraryScreen(
    currentUserId: String,
    allTracks: List<Track>,
    likedTracks: List<LikedTrack>,
    playlists: List<Playlist>,
    myUploadsState: DataUiState<List<Track>>,
    drafts: List<LyricsDraft>,
    history: List<ListeningHistoryEntry>,
    currentTrackId: String?,
    onPlayTrack: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onDeleteDraft: (String) -> Unit,
    bottomPadding: PaddingValues,
) {
    var filter by remember { mutableStateOf(LibraryFilter.LIKED) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var trackPendingDelete by remember { mutableStateOf<Track?>(null) }

    val myUploads = (myUploadsState as? DataUiState.Success)?.data.orEmpty()
    val trackById = remember(allTracks, myUploads) {
        (allTracks + myUploads).associateBy { it.id }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = 16.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MelodyTextPrimary,
                )
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("create_playlist_button"),
                ) {
                    Icon(Icons.Rounded.Add, "Create playlist", tint = MelodyTextPrimary)
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryFilter.entries) { tab ->
                    FilterChip(
                        selected = filter == tab,
                        onClick = { filter = tab },
                        label = { Text(tab.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MelodyGreen,
                            selectedLabelColor = MelodyBlack,
                            containerColor = MelodySurfaceElevated,
                            labelColor = MelodyTextPrimary,
                        ),
                        border = null,
                        modifier = Modifier.testTag("library_chip_${tab.name.lowercase()}"),
                    )
                }
            }
        }

        when (filter) {
            LibraryFilter.LIKED -> {
                if (likedTracks.isEmpty()) {
                    item {
                        EmptyLibraryNotice(
                            icon = Icons.Rounded.Favorite,
                            title = "No liked tracks yet",
                            subtitle = "Tap the heart in Now Playing to save tracks here.",
                        )
                    }
                } else {
                    itemsIndexed(likedTracks, key = { _, l -> l.trackId }) { index, liked ->
                        val track = trackById[liked.trackId] ?: Track(
                            id = liked.trackId,
                            title = liked.title,
                            artist = liked.artist,
                            coverKey = liked.coverKey,
                            bundled = liked.trackId.startsWith("melody_"),
                        )
                        Column {
                            TrackListRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                onClick = { onPlayTrack(track) },
                            )
                            if (index < likedTracks.lastIndex) {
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

            LibraryFilter.PLAYLISTS -> {
                if (playlists.isEmpty()) {
                    item {
                        EmptyLibraryNotice(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            title = "Create your first playlist",
                            subtitle = "Tap + to organize your favorite tracks.",
                        )
                    }
                } else {
                    itemsIndexed(playlists, key = { _, p -> p.id }) { index, pl ->
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MelodySurfaceElevated),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = MelodyGreen)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleSmall, color = MelodyTextPrimary)
                                    Text(
                                        text = "${pl.trackIds.size} tracks",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MelodyTextSecondary,
                                    )
                                }
                            }
                            if (index < playlists.lastIndex) {
                                HorizontalDivider(
                                    color = MelodyDivider,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 62.dp),
                                )
                            }
                        }
                    }
                }
            }

            LibraryFilter.UPLOADS -> {
                if (myUploads.isEmpty() && drafts.isEmpty()) {
                    item {
                        EmptyLibraryNotice(
                            icon = Icons.Rounded.LibraryMusic,
                            title = "No uploads yet",
                            subtitle = "Publish music in Studio. Tracks can be deleted within 24 hours.",
                        )
                    }
                } else {
                    itemsIndexed(myUploads, key = { _, t -> t.id }) { index, track ->
                        val canDelete = track.canOwnerDelete(currentUserId)
                        val windowLabel = track.deleteWindowLabel()
                        Column {
                            TrackListRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                subtitleOverride = "${track.playCount} plays • $windowLabel",
                                onClick = { onPlayTrack(track) },
                                trailing = {
                                    if (canDelete) {
                                        IconButton(
                                            onClick = { trackPendingDelete = track },
                                            modifier = Modifier.testTag("library_delete_${track.id}"),
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, "Delete ${track.title}", tint = MelodyRose)
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {},
                                            enabled = false,
                                            modifier = Modifier.testTag("library_locked_${track.id}"),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Lock,
                                                contentDescription = "Locked after 24h",
                                                tint = MelodyTextSecondary.copy(alpha = 0.5f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                },
                            )
                            if (index < myUploads.lastIndex || drafts.isNotEmpty()) {
                                HorizontalDivider(
                                    color = MelodyDivider,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 64.dp),
                                )
                            }
                        }
                    }
                    if (drafts.isNotEmpty()) {
                        items(drafts, key = { "draft_${it.id}" }) { draft ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(draft.title, style = MaterialTheme.typography.titleSmall, color = MelodyTextPrimary)
                                    Text(
                                        text = "Draft • ${draft.genre}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MelodyTextSecondary,
                                    )
                                }
                                IconButton(onClick = { onDeleteDraft(draft.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete draft", tint = MelodyRose)
                                }
                            }
                        }
                    }
                }
            }

            LibraryFilter.HISTORY -> {
                if (history.isEmpty()) {
                    item {
                        EmptyLibraryNotice(
                            icon = Icons.Rounded.History,
                            title = "No listening history yet",
                            subtitle = "Songs you play will appear here.",
                        )
                    }
                } else {
                    itemsIndexed(history, key = { _, e -> e.id }) { index, entry ->
                        val track = trackById[entry.trackId] ?: Track(
                            id = entry.trackId,
                            title = entry.title,
                            artist = entry.artist,
                            coverKey = entry.coverKey,
                            durationMs = entry.durationMs,
                            bundled = entry.trackId.startsWith("melody_"),
                        )
                        Column {
                            TrackListRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                onClick = { onPlayTrack(track) },
                            )
                            if (index < history.lastIndex) {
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
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = MelodySurfaceElevated,
            title = { Text("New Playlist", color = MelodyTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("playlist_name_input"),
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreatePlaylist(name, desc)
                            showCreateDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_create_playlist"),
                ) {
                    Text("Create", color = MelodyGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = MelodyTextSecondary)
                }
            },
        )
    }

    val pending = trackPendingDelete
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { trackPendingDelete = null },
            containerColor = MelodySurfaceElevated,
            title = { Text("Delete upload?", color = MelodyTextPrimary) },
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

@Composable
private fun EmptyLibraryNotice(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        color = MelodySurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, null, tint = MelodyTextSecondary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = MelodyTextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MelodyTextSecondary)
        }
    }
}
