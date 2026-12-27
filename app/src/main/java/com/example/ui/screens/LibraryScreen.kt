package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DataUiState
import com.example.data.LikedTrack
import com.example.data.ListeningHistoryEntry
import com.example.data.LyricsDraft
import com.example.data.Playlist
import com.example.data.Track
import com.example.data.canOwnerDelete
import com.example.data.deleteWindowLabel
import com.example.ui.components.CoverArt
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyCrimson
import com.example.ui.theme.MelodyCrimsonSoft
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

private enum class LibraryFilter(val label: String, val icon: ImageVector) {
    ALL("All Song", Icons.Rounded.MusicNote),
    LIKED("Liked", Icons.Rounded.Favorite),
    PLAYLISTS("Collections", Icons.AutoMirrored.Rounded.QueueMusic),
    UPLOADS("My Uploads", Icons.Rounded.CloudUpload),
    HISTORY("History", Icons.Rounded.History),
    LYRICS("Lyrics", Icons.Rounded.Lyrics),
}

/**
 * Light "My Music" Library screen matching the top-right screen of image_f295501e.png:
 * - "My Music" title + Create Playlist (+) icon
 * - 2x3 Soft-Rose circular quick-action icon grid (All Song, Liked, Collections, My Uploads, History, Lyrics)
 * - "Recommended for you" horizontal white cards with scarlet heart indicator
 * - Selected collection list below
 */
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
    val lyricTracks = remember(allTracks, myUploads) {
        (myUploads + allTracks).distinctBy { it.id }.filter {
            !it.lyricsLrc.isNullOrBlank() || !it.lyricsGeez.isNullOrBlank() || !it.lyricsEnglish.isNullOrBlank()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas)
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(
            top = 14.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "My Music",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MelodyTextPrimary,
                )
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("create_playlist_button"),
                ) {
                    Icon(Icons.Rounded.Add, "Create playlist", tint = MelodyCrimson)
                }
            }
        }

        // 2x3 Soft-Rose circular icon grid matching My Music in image_f295501e.png
        item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LibraryFilter.entries.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        rowItems.forEach { tab ->
                            val selected = filter == tab
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { filter = tab }
                                    .padding(vertical = 6.dp)
                                    .testTag("library_chip_${tab.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) MelodyCrimson else MelodyCrimsonSoft)
                                        .border(
                                            width = if (selected) 0.dp else 0.75.dp,
                                            color = if (selected) Color.Transparent else MelodyCrimson.copy(alpha = 0.14f),
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) MelodyOnPrimary else MelodyCrimson,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MelodyCrimson else MelodyTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recommended for you horizontal white cards
        if (allTracks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Recommended for you",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(allTracks.take(8), key = { "rec_${it.id}" }) { track ->
                            Surface(
                                modifier = Modifier
                                    .width(154.dp)
                                    .shadow(
                                        elevation = 7.dp,
                                        shape = RoundedCornerShape(16.dp),
                                        ambientColor = Color(0x14000000),
                                        spotColor = Color(0x14000000),
                                    )
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onPlayTrack(track) },
                                color = MelodySurface,
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Column {
                                    CoverArt(
                                        coverKey = track.coverKey,
                                        contentDescription = track.title,
                                        modifier = Modifier.fillMaxWidth().height(132.dp),
                                        cornerRadius = 0.dp,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.artist,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MelodyTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MelodyTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = MelodyCrimson,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = filter.label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MelodyTextPrimary,
            )
        }

        when (filter) {
            LibraryFilter.ALL -> {
                itemsIndexed(allTracks.take(40), key = { _, t -> "all_${t.id}" }) { index, track ->
                    Column {
                        TrackListRow(
                            track = track,
                            isActive = track.id == currentTrackId,
                            onClick = { onPlayTrack(track) },
                        )
                        if (index < allTracks.take(40).lastIndex) {
                            HorizontalDivider(
                                color = MelodyDivider,
                                thickness = 0.6.dp,
                                modifier = Modifier.padding(start = 64.dp),
                            )
                        }
                    }
                }
            }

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
                                    thickness = 0.6.dp,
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
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MelodyCrimsonSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = MelodyCrimson)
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
                                    thickness = 0.6.dp,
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
                                            Icon(Icons.Rounded.DeleteOutline, "Delete ${track.title}", tint = MelodyCrimson)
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
                                    thickness = 0.6.dp,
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
                                    Icon(Icons.Rounded.DeleteOutline, "Delete draft", tint = MelodyCrimson)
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
                                    thickness = 0.6.dp,
                                    modifier = Modifier.padding(start = 64.dp),
                                )
                            }
                        }
                    }
                }
            }

            LibraryFilter.LYRICS -> {
                if (lyricTracks.isEmpty()) {
                    item {
                        EmptyLibraryNotice(
                            icon = Icons.Rounded.Lyrics,
                            title = "Synced lyrics ready automatically",
                            subtitle = "Play any song to sync Amharic, Romanized, or English lyrics.",
                        )
                    }
                } else {
                    itemsIndexed(lyricTracks, key = { _, t -> "lyr_${t.id}" }) { index, track ->
                        Column {
                            TrackListRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                subtitleOverride = "${track.artist} • ${track.language} lyrics",
                                onClick = { onPlayTrack(track) },
                            )
                            if (index < lyricTracks.lastIndex) {
                                HorizontalDivider(
                                    color = MelodyDivider,
                                    thickness = 0.6.dp,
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
            containerColor = MelodySurface,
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
                    Text("Create", color = MelodyCrimson)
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
            containerColor = MelodySurface,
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
                    Text("Delete", color = MelodyCrimson)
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x10000000), spotColor = Color(0x10000000)),
        color = MelodySurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MelodyCrimsonSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = MelodyCrimson, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = MelodyTextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MelodyTextSecondary)
        }
    }
}
