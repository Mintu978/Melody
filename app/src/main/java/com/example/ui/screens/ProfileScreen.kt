package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.DataUiState
import com.example.data.Playlist
import com.example.data.Track
import com.example.data.UserProfile
import com.example.data.canOwnerDelete
import com.example.data.deleteWindowLabel
import com.example.ui.components.CoverArt
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyCoralGlow
import com.example.ui.theme.MelodyCrimson
import com.example.ui.theme.MelodyCrimsonDeep
import com.example.ui.theme.MelodyCrimsonSoft
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodyRose
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

private data class RepeatArtistSummary(
    val name: String,
    val coverKey: String,
    val subtitle: String,
)

@Composable
fun ProfileScreen(
    currentUserId: String,
    profile: UserProfile?,
    fallbackName: String,
    fallbackEmail: String?,
    fallbackPhotoUrl: String?,
    myUploadsState: DataUiState<List<Track>>,
    allTracks: List<Track>,
    playlists: List<Playlist>,
    followedArtistsCount: Int,
    syncedCommitSha: String,
    hasPendingUpdate: Boolean,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onOpenUpdates: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onSignOut: () -> Unit,
    bottomPadding: PaddingValues,
) {
    val context = LocalContext.current
    val uploads = (myUploadsState as? DataUiState.Success)?.data.orEmpty()

    val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
        ?: fallbackName.ifBlank { "Melody Listener" }
    val handleText = profile?.email?.takeIf { it.isNotBlank() }
        ?: fallbackEmail?.takeIf { it.isNotBlank() }
        ?: currentUserId.take(18)
    val bio = profile?.bio?.takeIf { it.isNotBlank() }.orEmpty()
    val photoUrl = profile?.photoUrl?.takeIf { it.isNotBlank() } ?: fallbackPhotoUrl
    val initialChar = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "M"
    }

    val repeatArtists = remember(allTracks, uploads) {
        (uploads + allTracks)
            .distinctBy { it.id }
            .groupBy { it.artist }
            .entries
            .sortedByDescending { (_, list) -> list.sumOf { it.playCount } }
            .take(10)
            .map { (artistName, list) ->
                val plays = list.sumOf { it.playCount }
                val subtitle = if (plays > 0L) {
                    "${formatCompactCount(plays)} plays"
                } else {
                    "${list.size} ${if (list.size == 1) "track" else "tracks"}"
                }
                RepeatArtistSummary(
                    name = artistName,
                    coverKey = list.first().coverKey ?: "tizita",
                    subtitle = subtitle,
                )
            }
    }

    var showEditDialog by remember { mutableStateOf(false) }
    var trackPendingDelete by remember { mutableStateOf<Track?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to MelodyCrimsonSoft,
                        0.28f to MelodyCanvas,
                        1.0f to MelodyCanvas,
                    )
                )
            ),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Light Alabaster & Rose Profile Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .testTag("profile_back_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MelodyCrimson),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Home",
                                tint = MelodyOnPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                if (!photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = "$displayName profile photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(96.dp)
                            .shadow(10.dp, CircleShape)
                            .clip(CircleShape)
                            .border(3.dp, MelodySurface, CircleShape),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .shadow(10.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(MelodyCrimson, MelodyCoralGlow)))
                            .border(3.dp, MelodySurface, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initialChar,
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Black,
                            color = MelodyOnPrimary,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MelodyTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = handleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MelodyTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (bio.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "0 followers  ·  $followedArtistsCount following",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MelodyTextPrimary,
                )

                Spacer(Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = { showEditDialog = true },
                        shape = RoundedCornerShape(50),
                        color = MelodySurface,
                        border = BorderStroke(1.dp, MelodyDivider),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("edit_profile_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = MelodyCrimson,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Edit",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MelodyTextPrimary,
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Listen with $displayName on Melody ($handleText)",
                                )
                            }
                            context.startActivity(
                                Intent.createChooser(shareIntent, "Share profile")
                            )
                        },
                        shape = RoundedCornerShape(50),
                        color = MelodySurface,
                        border = BorderStroke(1.dp, MelodyDivider),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("share_profile_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = MelodyCrimson,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Share",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MelodyTextPrimary,
                            )
                        }
                    }
                }
            }
        }

        // My playlists horizontal card row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLibrary)
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("profile_playlists_header"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "My playlists",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "View all playlists",
                        tint = MelodyTextSecondary,
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (playlists.isEmpty()) {
                        item {
                            ProfilePlaylistCard(
                                title = "Create Playlist",
                                subtitle = "Tap to open Library",
                                isCreateCard = true,
                                onClick = onOpenLibrary,
                            )
                        }
                    } else {
                        items(playlists, key = { "pl_${it.id}" }) { playlist ->
                            ProfilePlaylistCard(
                                title = playlist.name,
                                subtitle = "${playlist.trackIds.size} ${if (playlist.trackIds.size == 1) "track" else "tracks"} · Melody",
                                isCreateCard = false,
                                onClick = onOpenLibrary,
                            )
                        }
                    }
                }
            }
        }

        // Artists on repeat horizontal circular portraits
        if (repeatArtists.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Artists on repeat",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MelodyTextPrimary,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "View artists",
                            tint = MelodyTextSecondary,
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(repeatArtists, key = { "repeat_${it.name}" }) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(106.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenArtist(artist.name) }
                                    .padding(vertical = 4.dp)
                                    .testTag("profile_artist_${artist.name.lowercase().replace(" ", "_")}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CoverArt(
                                    coverKey = artist.coverKey,
                                    contentDescription = artist.name,
                                    modifier = Modifier
                                        .size(94.dp)
                                        .shadow(6.dp, CircleShape)
                                        .clip(CircleShape),
                                    cornerRadius = 47.dp,
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MelodyTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = artist.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MelodyTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Updates Row (minimal copy, download on any connection)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .shadow(
                        elevation = 6.dp,
                        shape = RoundedCornerShape(18.dp),
                        ambientColor = Color(0x12000000),
                        spotColor = Color(0x12000000),
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(MelodySurface)
                    .border(0.75.dp, MelodyDivider, RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenUpdates)
                    .padding(16.dp)
                    .testTag("profile_updates_card"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (hasPendingUpdate) MelodyCrimsonSoft else MelodyCanvas),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = if (hasPendingUpdate) MelodyCrimson else MelodyTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasPendingUpdate) "New Update Available" else "Updates",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MelodyTextPrimary,
                    )
                    Text(
                        text = "v${syncedCommitSha.take(7)} • Download on any connection",
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                    )
                }
                Text(
                    text = "Open",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MelodyCrimson,
                )
            }
        }

        // My Uploaded Music with 24-hour delete rule
        item {
            Text(
                text = "My Uploads",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MelodyTextPrimary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        if (uploads.isEmpty()) {
            item {
                Surface(
                    color = MelodySurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = "Tracks you publish in Studio appear here. You can delete them within 24 hours.",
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
                        .padding(horizontal = 16.dp)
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
                            modifier = Modifier.size(50.dp),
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
                                color = MelodyTextSecondary,
                            )
                        }
                        IconButton(onClick = { onPlayTrack(track) }) {
                            Icon(Icons.Rounded.PlayArrow, "Play ${track.title}", tint = MelodyCrimson)
                        }
                        if (canDelete) {
                            IconButton(
                                onClick = { trackPendingDelete = track },
                                modifier = Modifier.testTag("profile_delete_${track.id}"),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, "Delete ${track.title}", tint = MelodyRose)
                            }
                        } else {
                            IconButton(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.testTag("profile_locked_${track.id}"),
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
                            modifier = Modifier.padding(start = 62.dp),
                        )
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MelodyCrimson.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(50.dp)
                    .testTag("profile_sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = MelodyCrimson)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Sign out",
                    color = MelodyCrimson,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    if (showEditDialog) {
        var nameInput by remember { mutableStateOf(displayName) }
        var bioInput by remember { mutableStateOf(profile?.bio.orEmpty()) }
        val lightFieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MelodyCrimson,
            unfocusedBorderColor = MelodyDivider,
            focusedLabelColor = MelodyCrimson,
            focusedTextColor = MelodyTextPrimary,
            unfocusedTextColor = MelodyTextPrimary,
        )
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = MelodySurface,
            title = { Text("Edit Profile", color = MelodyTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        colors = lightFieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
                    )
                    OutlinedTextField(
                        value = bioInput,
                        onValueChange = { bioInput = it },
                        label = { Text("Bio") },
                        minLines = 2,
                        maxLines = 4,
                        colors = lightFieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("profile_bio_input"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (nameInput.isNotBlank()) {
                            onUpdateProfile(nameInput.trim(), bioInput.trim())
                            showEditDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_edit_profile"),
                ) {
                    Text("Save", color = MelodyCrimson, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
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
            title = { Text("Delete track?", color = MelodyTextPrimary) },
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
                    modifier = Modifier.testTag("profile_confirm_delete"),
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

@Composable
private fun ProfilePlaylistCard(
    title: String,
    subtitle: String,
    isCreateCard: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(152.dp)
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = Color(0x14000000),
                spotColor = Color(0x14000000),
            )
            .clip(RoundedCornerShape(16.dp))
            .background(MelodySurface)
            .clickable(onClick = onClick)
            .padding(bottom = 12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(138.dp)
                .background(
                    if (isCreateCard) {
                        Brush.linearGradient(listOf(MelodySurfaceElevated, MelodyCrimsonSoft))
                    } else {
                        Brush.linearGradient(listOf(MelodyCrimsonDeep, MelodyCrimson, MelodyCoralGlow))
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(if (isCreateCard) MelodySurface else MelodyOnPrimary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isCreateCard) Icons.Rounded.Add else Icons.Rounded.GraphicEq,
                    contentDescription = title,
                    tint = if (isCreateCard) MelodyCrimson else MelodyOnPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MelodyTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MelodyTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
        )
    }
}

private fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format(java.util.Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}
