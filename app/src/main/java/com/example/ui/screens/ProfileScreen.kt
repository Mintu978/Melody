package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.DataUiState
import com.example.data.NetworkStatus
import com.example.data.Track
import com.example.data.UserProfile
import com.example.data.canOwnerDelete
import com.example.data.deleteWindowLabel
import com.example.ui.components.CoverArt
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
fun ProfileScreen(
    currentUserId: String,
    profile: UserProfile?,
    fallbackName: String,
    fallbackEmail: String?,
    fallbackPhotoUrl: String?,
    myUploadsState: DataUiState<List<Track>>,
    likesCount: Int,
    playlistsCount: Int,
    syncedCommitSha: String,
    hasPendingUpdate: Boolean,
    networkStatus: NetworkStatus,
    onUpdateProfile: (String, String) -> Unit,
    onOpenUpdates: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onSignOut: () -> Unit,
    bottomPadding: PaddingValues,
) {
    val uploads = (myUploadsState as? DataUiState.Success)?.data.orEmpty()
    val totalPlays = remember(uploads) { uploads.sumOf { it.playCount } }

    val displayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "Melody Listener" }
    val email = profile?.email?.takeIf { it.isNotBlank() } ?: fallbackEmail.orEmpty()
    val bio = profile?.bio?.takeIf { it.isNotBlank() }.orEmpty()
    val photoUrl = profile?.photoUrl?.takeIf { it.isNotBlank() } ?: fallbackPhotoUrl
    val initials = remember(displayName) {
        displayName.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "M" }
    }

    var showEditDialog by remember { mutableStateOf(false) }
    var trackPendingDelete by remember { mutableStateOf<Track?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF193022), MelodyCanvas, MelodyCanvas)
                )
            )
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = 20.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Minimal Profile Header
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = "$displayName profile photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(88.dp).clip(CircleShape),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(CircleShape)
                            .background(MelodyGreen),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MelodyBlack,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MelodyTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (email.isNotBlank()) {
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (bio.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MelodyTextSecondary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = { showEditDialog = true },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(48.dp).testTag("edit_profile_button"),
                ) {
                    Icon(Icons.Rounded.Edit, null, tint = MelodyTextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Edit Profile", color = MelodyTextPrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Clean Stats Bar separated by vertical hairlines
        item {
            Surface(
                color = MelodySurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatColumn(uploads.size.toString(), "Uploads", Modifier.weight(1f))
                    VerticalDivider(color = MelodyDivider, modifier = Modifier.height(28.dp))
                    StatColumn(totalPlays.toString(), "Plays", Modifier.weight(1f))
                    VerticalDivider(color = MelodyDivider, modifier = Modifier.height(28.dp))
                    StatColumn(likesCount.toString(), "Likes", Modifier.weight(1f))
                    VerticalDivider(color = MelodyDivider, modifier = Modifier.height(28.dp))
                    StatColumn(playlistsCount.toString(), "Playlists", Modifier.weight(1f))
                }
            }
        }

        // Updates & Data Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MelodySurface)
                    .clickable(onClick = onOpenUpdates)
                    .padding(16.dp)
                    .testTag("profile_updates_card"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Settings, null, tint = if (hasPendingUpdate) MelodyGreen else MelodyTextSecondary)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasPendingUpdate) "Update Available" else "Updates & Data-Saver",
                        style = MaterialTheme.typography.titleSmall,
                        color = MelodyTextPrimary,
                    )
                    Text(
                        text = "${syncedCommitSha.take(7)} • ${networkStatus.transportLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                    )
                }
                Text("Manage", style = MaterialTheme.typography.labelLarge, color = MelodyGreen)
            }
        }

        // My Uploaded Music with 24-hour delete rule
        item {
            Text(
                text = "My Uploads",
                style = MaterialTheme.typography.titleLarge,
                color = MelodyTextPrimary,
            )
        }

        if (uploads.isEmpty()) {
            item {
                Text(
                    text = "Tracks you publish in Studio appear here. You can delete them within 24 hours.",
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
                            modifier = Modifier.size(50.dp),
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
                                color = MelodyTextSecondary,
                            )
                        }
                        IconButton(onClick = { onPlayTrack(track) }) {
                            Icon(Icons.Rounded.PlayArrow, "Play ${track.title}", tint = MelodyGreen)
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
                            thickness = 0.5.dp,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("profile_sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = MelodyRose)
                Spacer(Modifier.width(8.dp))
                Text("Sign out", color = MelodyRose, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showEditDialog) {
        var nameInput by remember { mutableStateOf(displayName) }
        var bioInput by remember { mutableStateOf(profile?.bio.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = MelodySurfaceElevated,
            title = { Text("Edit Profile", color = MelodyTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
                    )
                    OutlinedTextField(
                        value = bioInput,
                        onValueChange = { bioInput = it },
                        label = { Text("Bio") },
                        minLines = 2,
                        maxLines = 4,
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
                    Text("Save", color = MelodyGreen)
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
            containerColor = MelodySurfaceElevated,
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
private fun StatColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MelodyTextPrimary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MelodyTextSecondary)
    }
}
