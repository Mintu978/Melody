package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackState
import com.example.data.AudioQualityMode
import com.example.data.Track
import com.example.data.TrackComment
import com.example.data.canOwnerDelete
import com.example.data.deleteWindowLabel
import com.example.data.formatDuration
import com.example.ui.components.CoverArt
import com.example.ui.components.SyncedLyricsPanel
import com.example.ui.theme.GenreEskistaStart
import com.example.ui.theme.GenreHipHopStart
import com.example.ui.theme.GenreMezmurStart
import com.example.ui.theme.GenrePopStart
import com.example.ui.theme.GenreReggaeStart
import com.example.ui.theme.GenreTizitaStart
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

/**
 * Clean, uncrowded Spotify-grade Now Playing sheet:
 * - Full-bleed artwork with smooth dominant-color gradient
 * - Tap artwork stage (or pill) to smoothly toggle into synced scrolling lyrics
 * - Prominent primary transport controls
 * - Secondary actions (Original/Enhanced DSP, sleep timer, share, comments, 24h delete rule) tucked inside a clean compact row + overflow bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    playback: PlaybackState,
    currentUserId: String,
    isLiked: Boolean,
    offsetMs: Long,
    comments: List<TrackComment>,
    onDismiss: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onQualityModeChange: (AudioQualityMode) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onSubmitComment: (Track, String, Boolean) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val track = playback.currentTrack ?: return
    val isOwner = !track.bundled && track.userId == currentUserId
    val canDelete = track.canOwnerDelete(currentUserId)

    val topColor = remember(track.genre) {
        when (track.genre.lowercase()) {
            "eskista" -> GenreEskistaStart
            "pop" -> GenrePopStart
            "hip-hop" -> GenreHipHopStart
            "mezmur" -> GenreMezmurStart
            "reggae" -> GenreReggaeStart
            else -> GenreTizitaStart
        }
    }
    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    // Clean artwork stage toggles into synced lyrics on tap
    var showLyricsStage by remember(track.id) { mutableStateOf(false) }
    var showOverflowSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var commentDraft by remember { mutableStateOf("") }

    fun shareTrack() {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Listen to \"${track.title}\" by ${track.artist} on Melody.")
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share track"))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(topColor, Color(0xFF141414), MelodyCanvas)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Minimal Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("now_playing_close"),
            ) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse player",
                    tint = MelodyTextPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = track.genre.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MelodyTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = { showOverflowSheet = true },
                modifier = Modifier.testTag("now_playing_more_button"),
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = MelodyTextPrimary,
                )
            }
        }

        // Artwork Stage (taps smoothly into Synced Lyrics)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = !showLyricsStage) { showLyricsStage = true }
                .testTag("now_playing_artwork_stage"),
        ) {
            Crossfade(
                targetState = showLyricsStage,
                label = "artworkLyricsStage",
                modifier = Modifier.fillMaxSize(),
            ) { lyricsMode ->
                if (lyricsMode) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        CoverArt(
                            coverKey = track.coverKey,
                            contentDescription = "${track.title} ambient backdrop",
                            modifier = Modifier.fillMaxSize().blur(22.dp),
                            cornerRadius = 16.dp,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.65f),
                                            Color.Black.copy(alpha = 0.80f),
                                        )
                                    )
                                ),
                        )
                        SyncedLyricsPanel(
                            track = track,
                            positionMs = playback.positionMs,
                            offsetMs = offsetMs,
                            onSeekTo = onSeekTo,
                            onAdjustOffset = onAdjustOffset,
                            modifier = Modifier.fillMaxSize().padding(top = 40.dp),
                        )
                    }
                } else {
                    CoverArt(
                        coverKey = track.coverKey,
                        contentDescription = track.title,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 16.dp,
                    )
                }
            }

            // Single subtle Art / Lyrics toggle pill
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable { showLyricsStage = !showLyricsStage }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("toggle_hero_lyrics_art"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = if (showLyricsStage) Icons.Rounded.Image else Icons.Rounded.Lyrics,
                        contentDescription = if (showLyricsStage) "Show artwork" else "Show synced lyrics",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (showLyricsStage) "Art" else "Lyrics",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                }
            }
        }

        // Bottom Player Controls Block
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Title, Artist & Like
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MelodyTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(track.artist)
                            if (!track.featuredArtists.isNullOrBlank()) append(" ft. ${track.featuredArtists}")
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MelodyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { onToggleLike(track) },
                    modifier = Modifier.testTag("now_playing_like_button"),
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        tint = if (isLiked) MelodyGreen else MelodyTextPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            // Clean Seek Slider + Time
            Column {
                Slider(
                    value = progress,
                    onValueChange = { frac ->
                        onSeekTo((frac * playback.durationMs).toLong())
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("now_playing_seek_slider"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        formatDuration(playback.positionMs),
                        fontFamily = JetBrainsMonoFont,
                        style = MaterialTheme.typography.labelSmall,
                        color = MelodyTextSecondary,
                    )
                    Text(
                        formatDuration(playback.durationMs),
                        fontFamily = JetBrainsMonoFont,
                        style = MaterialTheme.typography.labelSmall,
                        color = MelodyTextSecondary,
                    )
                }
            }

            // Prominent Primary Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playback.shuffleEnabled) MelodyGreen else MelodyTextSecondary,
                    )
                }
                IconButton(onClick = onSkipPrevious) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = MelodyTextPrimary,
                        modifier = Modifier.size(36.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onTogglePlay)
                        .testTag("now_playing_play_pause"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        tint = MelodyBlack,
                        modifier = Modifier.size(36.dp),
                    )
                }
                IconButton(onClick = onSkipNext) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = MelodyTextPrimary,
                        modifier = Modifier.size(36.dp),
                    )
                }
                IconButton(onClick = onToggleRepeat) {
                    Icon(
                        Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (playback.repeatEnabled) MelodyGreen else MelodyTextSecondary,
                    )
                }
            }

            // Compact Secondary Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        val next = if (playback.qualityMode == AudioQualityMode.ENHANCED) {
                            AudioQualityMode.ORIGINAL
                        } else {
                            AudioQualityMode.ENHANCED
                        }
                        onQualityModeChange(next)
                    },
                    modifier = Modifier.testTag("ab_toggle_compact"),
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = if (playback.qualityMode == AudioQualityMode.ENHANCED) "Enhanced DSP active" else "Switch to Enhanced DSP",
                        tint = if (playback.qualityMode == AudioQualityMode.ENHANCED) MelodyGreen else MelodyTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onCycleSleepTimer,
                    modifier = Modifier.testTag("sleep_timer_button"),
                ) {
                    Icon(
                        Icons.Rounded.Timer,
                        contentDescription = "Sleep timer",
                        tint = if (playback.sleepTimerMinutes != null) MelodyGreen else MelodyTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = { shareTrack() }) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = "Share track",
                        tint = MelodyTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = { showLyricsStage = !showLyricsStage }) {
                    Icon(
                        Icons.Rounded.Lyrics,
                        contentDescription = "Toggle synced lyrics",
                        tint = if (showLyricsStage) MelodyGreen else MelodyTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    // Overflow Options Sheet (secondary audio DSP toggle, sleep timer, share, comments, 24h delete rule)
    if (showOverflowSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showOverflowSheet = false },
            sheetState = sheetState,
            containerColor = MelodySurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "${track.title} • ${track.artist}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MelodyTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HorizontalDivider(color = MelodyDivider, thickness = 0.5.dp)

                // Original / Enhanced DSP Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        AudioQualityMode.ORIGINAL to "Original",
                        AudioQualityMode.ENHANCED to "Enhanced DSP",
                    ).forEach { (mode, label) ->
                        val active = playback.qualityMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) MelodyGreen else MelodySurfaceElevated)
                                .clickable { onQualityModeChange(mode) }
                                .testTag("ab_toggle_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) MelodyBlack else MelodyTextPrimary,
                            )
                        }
                    }
                }
                Text(
                    text = playback.dspSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MelodyTextSecondary,
                )

                // Sleep Timer Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onCycleSleepTimer() }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Timer, null, tint = MelodyTextSecondary)
                    Spacer(Modifier.width(12.dp))
                    Text("Sleep timer", style = MaterialTheme.typography.bodyLarge, color = MelodyTextPrimary, modifier = Modifier.weight(1f))
                    Text(
                        text = playback.sleepTimerMinutes?.let { "${it}m" } ?: "Off",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (playback.sleepTimerMinutes != null) MelodyGreen else MelodyTextSecondary,
                    )
                }

                // Share Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showOverflowSheet = false
                            shareTrack()
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Share, null, tint = MelodyTextSecondary)
                    Spacer(Modifier.width(12.dp))
                    Text("Share track", style = MaterialTheme.typography.bodyLarge, color = MelodyTextPrimary)
                }

                // Owner 24-Hour Delete Row
                if (isOwner) {
                    HorizontalDivider(color = MelodyDivider, thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = canDelete) {
                                showOverflowSheet = false
                                showDeleteConfirm = true
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (canDelete) Icons.Rounded.DeleteOutline else Icons.Rounded.Lock,
                            contentDescription = if (canDelete) "Delete track" else "Locked after 24h",
                            tint = if (canDelete) MelodyRose else MelodyTextSecondary.copy(alpha = 0.6f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (canDelete) "Delete uploaded track" else "Locked after 24h",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (canDelete) MelodyRose else MelodyTextSecondary,
                            )
                            Text(
                                text = if (canDelete) track.deleteWindowLabel() else "Uploads cannot be deleted after 24 hours.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MelodyTextSecondary,
                            )
                        }
                    }
                }

                // Comments Section tucked neatly inside overflow sheet
                HorizontalDivider(color = MelodyDivider, thickness = 0.5.dp)
                Text("Comments", style = MaterialTheme.typography.titleSmall, color = MelodyTextPrimary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = { commentDraft = it },
                        placeholder = { Text("Add a comment...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            if (commentDraft.isNotBlank()) {
                                onSubmitComment(track, commentDraft, true)
                                commentDraft = ""
                            }
                        },
                        modifier = Modifier.testTag("send_comment_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, "Post comment", tint = MelodyGreen)
                    }
                }
                comments.take(5).forEach { comment ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(comment.authorName, style = MaterialTheme.typography.labelLarge, color = MelodyTextPrimary)
                            Text(comment.body, style = MaterialTheme.typography.bodySmall, color = MelodyTextSecondary)
                        }
                        if (comment.timestampMs != null) {
                            Text(
                                text = formatDuration(comment.timestampMs),
                                fontFamily = JetBrainsMonoFont,
                                style = MaterialTheme.typography.labelSmall,
                                color = MelodyGreen,
                                modifier = Modifier.clickable {
                                    onSeekTo(comment.timestampMs)
                                    showOverflowSheet = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MelodySurfaceElevated,
            title = { Text("Delete track?", color = MelodyTextPrimary) },
            text = {
                Text(
                    "Remove \"${track.title}\" permanently? (${track.deleteWindowLabel()})",
                    color = MelodyTextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteTrack(track)
                    },
                    modifier = Modifier.testTag("confirm_delete_track_button"),
                ) {
                    Text("Delete", color = MelodyRose)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = MelodyTextSecondary)
                }
            },
        )
    }
}
