package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import com.example.ui.components.InteractiveWaveformSeekbar
import com.example.ui.components.SyncedLyricsPanel
import com.example.ui.components.generateWaveformPeaksForSeed
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyGlassSurface
import com.example.ui.theme.MelodyMagenta
import com.example.ui.theme.MelodyPurple
import com.example.ui.theme.MelodyPurpleBright
import com.example.ui.theme.MelodyRose
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

/**
 * Now Playing & Synced Lyrics sheet strictly matching Image 2 (middle & right screens):
 * - Frosted atmospheric blurred backdrop
 * - Circular album art with translucent glass halo ring
 * - Interactive waveform seekbar (white unplayed, purple/magenta gradient played)
 * - Circular frosted prev/next + large glowing purple play/pause
 * - Curved bottom "Lyrics" arch handle smoothly switching to full-bleed synced lyrics view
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
    val waveformPeaks = remember(track.id) { generateWaveformPeaksForSeed(track.id, 54) }

    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    var showLyricsMode by remember(track.id) { mutableStateOf(false) }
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

    Box(modifier = Modifier.fillMaxSize()) {
        // Blurred atmospheric artwork backdrop
        CoverArt(
            coverKey = track.coverKey,
            contentDescription = "${track.title} ambient backdrop",
            modifier = Modifier.fillMaxSize().blur(46.dp),
            cornerRadius = 0.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xB82D2638),
                            Color(0xC9362C47),
                            Color(0xD620192D),
                            Color(0xE8130E1D),
                        )
                    )
                ),
        )

        Crossfade(
            targetState = showLyricsMode,
            label = "nowPlayingLyricsCrossfade",
            modifier = Modifier.fillMaxSize(),
        ) { lyricsOpen ->
            if (!lyricsOpen) {
                // === NOW PLAYING VIEW ===
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Header: circular frosted v | "Now Playing" | circular frosted ...
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f))
                                .clickable(onClick = onDismiss)
                                .testTag("now_playing_close"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Collapse player",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = "Now Playing",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f))
                                .clickable { showOverflowSheet = true }
                                .testTag("now_playing_more_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.MoreHoriz,
                                contentDescription = "More options",
                                tint = Color.White,
                            )
                        }
                    }

                    // Circular Album Artwork inside translucent halo ring
                    Box(
                        modifier = Modifier
                            .size(258.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.34f), CircleShape)
                            .padding(14.dp)
                            .clickable { showLyricsMode = true }
                            .testTag("now_playing_artwork_stage"),
                        contentAlignment = Alignment.Center,
                    ) {
                        CoverArt(
                            coverKey = track.coverKey,
                            contentDescription = track.title,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            cornerRadius = 120.dp,
                        )
                    }

                    // Title, Artist & flanking icons + Waveform + Controls + Curved Lyrics Arch
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(
                                onClick = { showOverflowSheet = true },
                                modifier = Modifier.testTag("ab_toggle_compact"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = "Track options and DSP",
                                    tint = if (playback.qualityMode == AudioQualityMode.ENHANCED) Color.White else MelodyTextSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.80f),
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
                                    tint = if (isLiked) MelodyMagenta else Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Waveform Seekbar with flanking timestamps
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = formatDuration(playback.positionMs),
                                fontFamily = JetBrainsMonoFont,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                            InteractiveWaveformSeekbar(
                                peaks = waveformPeaks,
                                progress = progress,
                                gradientPlayed = true,
                                onSeekFraction = { frac ->
                                    onSeekTo((frac * playback.durationMs).toLong())
                                },
                                modifier = Modifier.weight(1f).testTag("now_playing_seek_slider"),
                            )
                            Text(
                                text = formatDuration(playback.durationMs),
                                fontFamily = JetBrainsMonoFont,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }

                        Spacer(Modifier.height(18.dp))

                        // Circular frosted Prev | glowing purple Play/Pause | frosted Next
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(26.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.28f))
                                    .clickable(onClick = onSkipPrevious),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .shadow(16.dp, CircleShape, ambientColor = MelodyPurple, spotColor = MelodyMagenta)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.24f))
                                    .padding(5.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(MelodyPurpleBright, MelodyPurple, MelodyMagenta)))
                                    .clickable(onClick = onTogglePlay)
                                    .testTag("now_playing_play_pause"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.28f))
                                    .clickable(onClick = onSkipNext),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Bottom bar: Shuffle | Curved Frosted "Lyrics" Arch | Repeat
                        Box(modifier = Modifier.fillMaxWidth().height(54.dp)) {
                            CurvedLyricsArch(
                                isTop = false,
                                label = "Lyrics",
                                onClick = { showLyricsMode = true },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .width(230.dp)
                                    .height(50.dp)
                                    .testTag("toggle_hero_lyrics_art"),
                            )
                            IconButton(
                                onClick = onToggleShuffle,
                                modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = if (playback.shuffleEnabled) MelodyPurpleBright else Color.White,
                                )
                            }
                            IconButton(
                                onClick = onToggleRepeat,
                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Repeat,
                                    contentDescription = "Repeat",
                                    tint = if (playback.repeatEnabled) MelodyPurpleBright else Color.White,
                                )
                            }
                        }
                    }
                }
            } else {
                // === FULL-BLEED SYNCED LYRICS VIEW (Image 2 right screen) ===
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Top curved frosted "Lyrics" handle (tap to return to Now Playing)
                    CurvedLyricsArch(
                        isTop = true,
                        label = "Lyrics",
                        onClick = { showLyricsMode = false },
                        modifier = Modifier
                            .width(230.dp)
                            .height(50.dp)
                            .testTag("lyrics_top_arch_close"),
                    )

                    // Full-bleed centered synced lyrics stage
                    SyncedLyricsPanel(
                        track = track,
                        positionMs = playback.positionMs,
                        offsetMs = offsetMs,
                        onSeekTo = onSeekTo,
                        onAdjustOffset = onAdjustOffset,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )

                    // Compact bottom controls matching Image 2 right screen
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            IconButton(onClick = { showOverflowSheet = true }) {
                                Icon(Icons.Rounded.LibraryMusic, "Options", tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                            Column(
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onToggleLike(track) }) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isLiked) "Unlike" else "Like",
                                    tint = if (isLiked) MelodyMagenta else Color.White,
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = formatDuration(playback.positionMs),
                                fontFamily = JetBrainsMonoFont,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                            InteractiveWaveformSeekbar(
                                peaks = waveformPeaks,
                                progress = progress,
                                gradientPlayed = true,
                                onSeekFraction = { frac ->
                                    onSeekTo((frac * playback.durationMs).toLong())
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatDuration(playback.durationMs),
                                fontFamily = JetBrainsMonoFont,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onToggleShuffle) {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    "Shuffle",
                                    tint = if (playback.shuffleEnabled) MelodyPurpleBright else Color.White,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.28f))
                                    .clickable(onClick = onSkipPrevious),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(24.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .shadow(14.dp, CircleShape, ambientColor = MelodyPurple, spotColor = MelodyMagenta)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.24f))
                                    .padding(4.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(MelodyPurpleBright, MelodyPurple, MelodyMagenta)))
                                    .clickable(onClick = onTogglePlay),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.28f))
                                    .clickable(onClick = onSkipNext),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(24.dp))
                            }
                            IconButton(onClick = onToggleRepeat) {
                                Icon(
                                    Icons.Rounded.Repeat,
                                    "Repeat",
                                    tint = if (playback.repeatEnabled) MelodyPurpleBright else Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Overflow Options Sheet (DSP, Sleep timer, Share, Comments, 24h Delete Rule)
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
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) MelodyPurple else MelodySurfaceElevated)
                                .clickable { onQualityModeChange(mode) }
                                .testTag("ab_toggle_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (mode == AudioQualityMode.ENHANCED) {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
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
                        color = if (playback.sleepTimerMinutes != null) MelodyPurpleBright else MelodyTextSecondary,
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

                // Comments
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
                        Icon(Icons.AutoMirrored.Rounded.Send, "Post comment", tint = MelodyPurpleBright)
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
                                color = MelodyPurpleBright,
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

/** Curved frosted glass "Lyrics" arch handle matching the exact top/bottom silhouette in Image 2. */
@Composable
private fun CurvedLyricsArch(
    isTop: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                if (isTop) {
                    moveTo(0f, 0f)
                    cubicTo(w * 0.22f, h, w * 0.78f, h, w, 0f)
                    close()
                } else {
                    moveTo(0f, h)
                    cubicTo(w * 0.22f, 0f, w * 0.78f, 0f, w, h)
                    close()
                }
            }
            drawPath(path = path, color = MelodyGlassSurface)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(top = if (isTop) 0.dp else 10.dp, bottom = if (isTop) 10.dp else 0.dp),
        )
    }
}
