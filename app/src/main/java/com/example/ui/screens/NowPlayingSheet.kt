package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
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
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyCrimson
import com.example.ui.theme.MelodyCrimsonSoft
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodyRose
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

/**
 * Light Alabaster & Scarlet Now Playing + Lyrics Screen strictly matching image_f295501e.png:
 * - Now Playing: Red circle back button, centered "Now Playing", Share & Options,
 *   centered Title + Artist, 3-card Cover Carousel, and White rounded bottom control deck
 *   with Repeat/Prev/Scarlet Play/Next/Shuffle + Scarlet/Gray Waveform Seekbar.
 * - Lyrics: Crisp light backdrop, Red circle back button, centered "Lyrics",
 *   centered lyrics with active Scarlet Red line + compact bottom transport bar.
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
    isAnalyzingLyrics: Boolean = false,
    lyricsError: String? = null,
    onRetryAnalyzeLyrics: (() -> Unit)? = null,
    isYouTubeTrack: Boolean = false,
    showYouTubeVideo: Boolean = false,
    onToggleYouTubeVideo: (() -> Unit)? = null,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val track = playback.currentTrack ?: return
    val isOwner = !track.bundled && track.userId == currentUserId
    val canDelete = track.canOwnerDelete(currentUserId)
    val waveformPeaks = remember(track.id) { generateWaveformPeaksForSeed(track.id, 46) }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas),
    ) {
        Crossfade(
            targetState = showLyricsMode,
            label = "nowPlayingLyricsCrossfade",
            modifier = Modifier.fillMaxSize(),
        ) { lyricsOpen ->
            if (!lyricsOpen) {
                // === LIGHT NOW PLAYING SCREEN (top-left of image_f295501e.png) ===
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Top bar: Red circle back < | Now Playing | Share & Options
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("now_playing_close"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MelodyCrimson),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Back",
                                    tint = MelodyOnPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Text(
                            text = "Now Playing",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MelodyTextPrimary,
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { shareTrack() },
                                modifier = Modifier.testTag("now_playing_share_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share track",
                                    tint = MelodyTextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { showOverflowSheet = true },
                                modifier = Modifier.testTag("now_playing_more_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More options and DSP",
                                    tint = MelodyTextPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }

                    // Title & Artist above artwork carousel (matching image_f295501e.png)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MelodyTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MelodyTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!playback.error.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = playback.error,
                                style = MaterialTheme.typography.labelSmall,
                                color = MelodyRose,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("now_playing_error_text"),
                            )
                        } else if (isYouTubeTrack && !playback.isPlaying && playback.positionMs == 0L) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Connecting audio stream…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MelodyCrimson,
                                maxLines = 1,
                                modifier = Modifier.testTag("now_playing_loading_text"),
                            )
                        }
                    }

                    // 3-Card Artwork Carousel (center hero + peeking side cards)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(256.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Left peeking card (tap for previous track)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = (-32).dp)
                                .width(100.dp)
                                .height(186.dp)
                                .alpha(0.55f)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onSkipPrevious),
                        ) {
                            CoverArt(
                                coverKey = when (track.genre.lowercase()) {
                                    "tizita" -> "eskista"
                                    "eskista" -> "mezmur"
                                    else -> "tizita"
                                },
                                contentDescription = "Previous track artwork",
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = 18.dp,
                            )
                        }

                        // Right peeking card (tap for next track)
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .offset(x = 32.dp)
                                .width(100.dp)
                                .height(186.dp)
                                .alpha(0.55f)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onSkipNext),
                        ) {
                            CoverArt(
                                coverKey = when (track.genre.lowercase()) {
                                    "tizita" -> "pop"
                                    "eskista" -> "hiphop"
                                    else -> "eskista"
                                },
                                contentDescription = "Next track artwork",
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = 18.dp,
                            )
                        }

                        // Main Center Artwork Card (tap to open Synced Lyrics)
                        Box(
                            modifier = Modifier
                                .width(214.dp)
                                .height(244.dp)
                                .shadow(
                                    elevation = 18.dp,
                                    shape = RoundedCornerShape(22.dp),
                                    ambientColor = Color(0x33000000),
                                    spotColor = Color(0x33000000),
                                )
                                .clip(RoundedCornerShape(22.dp))
                                .background(MelodySurface)
                                .clickable { showLyricsMode = true }
                                .testTag("now_playing_artwork_stage"),
                        ) {
                            CoverArt(
                                coverKey = track.coverKey,
                                contentDescription = track.title,
                                modifier = Modifier.fillMaxSize(),
                                cornerRadius = 22.dp,
                            )
                        }
                    }

                    // Pure White Rounded Bottom Control Deck (matching image_f295501e.png)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 20.dp,
                                shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
                                ambientColor = Color(0x18000000),
                                spotColor = Color(0x18000000),
                            )
                            .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                            .background(MelodySurface)
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Top Status Pill Row: Lyrics chip | Speaker Audio Label | Like Heart
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .background(MelodyCrimsonSoft)
                                    .clickable { showLyricsMode = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("toggle_hero_lyrics_art"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lyrics,
                                    contentDescription = "Open synced lyrics",
                                    tint = MelodyCrimson,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Lyrics",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MelodyCrimson,
                                )
                            }

                            Row(
                                modifier = if (isYouTubeTrack && onToggleYouTubeVideo != null) {
                                    Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .background(if (showYouTubeVideo) MelodyCrimson else MelodyCrimsonSoft)
                                        .clickable { onToggleYouTubeVideo() }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("toggle_youtube_video_button")
                                } else {
                                    Modifier
                                },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (isYouTubeTrack) Icons.Rounded.Videocam else Icons.Rounded.Speaker,
                                    contentDescription = if (isYouTubeTrack) "Toggle YouTube video" else null,
                                    tint = if (isYouTubeTrack && showYouTubeVideo) MelodyOnPrimary else MelodyCrimson,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = when {
                                        isYouTubeTrack && showYouTubeVideo -> "Hide Video"
                                        isYouTubeTrack -> "Video"
                                        playback.qualityMode == AudioQualityMode.ENHANCED -> "Enhanced DSP"
                                        else -> "Speaker"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isYouTubeTrack) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isYouTubeTrack && showYouTubeVideo) MelodyOnPrimary else MelodyTextSecondary,
                                )
                            }

                            IconButton(
                                onClick = { onToggleLike(track) },
                                modifier = Modifier.testTag("now_playing_like_button"),
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isLiked) "Unlike" else "Like",
                                    tint = if (isLiked) MelodyCrimson else MelodyTextSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Transport Row: Repeat | Prev | 64.dp Scarlet Red Play/Pause | Next | Shuffle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onToggleRepeat) {
                                Icon(
                                    imageVector = Icons.Rounded.Repeat,
                                    contentDescription = "Repeat",
                                    tint = if (playback.repeatEnabled) MelodyCrimson else MelodyTextSecondary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }

                            IconButton(onClick = onSkipPrevious) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = MelodyTextPrimary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .shadow(
                                        elevation = 14.dp,
                                        shape = CircleShape,
                                        ambientColor = MelodyCrimson,
                                        spotColor = MelodyCrimson,
                                    )
                                    .clip(CircleShape)
                                    .background(MelodyCrimson)
                                    .clickable(onClick = onTogglePlay)
                                    .testTag("now_playing_play_pause"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                    tint = MelodyOnPrimary,
                                    modifier = Modifier.size(32.dp),
                                )
                            }

                            IconButton(onClick = onSkipNext) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next",
                                    tint = MelodyTextPrimary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }

                            IconButton(onClick = onToggleShuffle) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = if (playback.shuffleEnabled) MelodyCrimson else MelodyTextSecondary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Waveform Seekbar + Mono Timestamps matching image_f295501e.png
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("now_playing_seek_slider"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = formatDuration(playback.positionMs),
                                fontFamily = JetBrainsMonoFont,
                                style = MaterialTheme.typography.labelSmall,
                                color = MelodyTextSecondary,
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
                                color = MelodyTextSecondary,
                            )
                        }
                    }
                }
            } else {
                // === LIGHT LYRICS VIEW (bottom-middle-left of image_f295501e.png) ===
                BackHandler { showLyricsMode = false }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MelodyCanvas)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Top bar: Red circle back | Lyrics | Share
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { showLyricsMode = false },
                            modifier = Modifier.testTag("lyrics_top_arch_close"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MelodyCrimson),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Back to Now Playing",
                                    tint = MelodyOnPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Text(
                            text = "Lyrics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MelodyTextPrimary,
                        )

                        IconButton(onClick = { shareTrack() }) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share lyrics",
                                tint = MelodyTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Centered Lyric Lines (active line in vibrant Scarlet Red)
                    SyncedLyricsPanel(
                        track = track,
                        positionMs = playback.positionMs,
                        offsetMs = offsetMs,
                        onSeekTo = onSeekTo,
                        onAdjustOffset = onAdjustOffset,
                        isAnalyzing = isAnalyzingLyrics,
                        errorMessage = lyricsError,
                        onRetryAnalyze = onRetryAnalyzeLyrics,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )

                    // Compact White Lyrics Footer Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                            .shadow(
                                elevation = 10.dp,
                                shape = RoundedCornerShape(22.dp),
                                ambientColor = Color(0x14000000),
                                spotColor = Color(0x14000000),
                            )
                            .clip(RoundedCornerShape(22.dp))
                            .background(MelodySurface)
                            .border(0.8.dp, MelodyDivider, RoundedCornerShape(22.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArt(
                            coverKey = track.coverKey,
                            contentDescription = track.title,
                            modifier = Modifier.size(42.dp),
                            cornerRadius = 10.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MelodyTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = MelodyTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onToggleLike(track) }) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (isLiked) "Unlike" else "Like",
                                tint = if (isLiked) MelodyCrimson else MelodyTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(42.dp)
                                .shadow(6.dp, CircleShape, ambientColor = MelodyCrimson, spotColor = MelodyCrimson)
                                .clip(CircleShape)
                                .background(MelodyCrimson)
                                .clickable(onClick = onTogglePlay),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                tint = MelodyOnPrimary,
                                modifier = Modifier.size(22.dp),
                            )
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
                HorizontalDivider(color = MelodyDivider, thickness = 0.8.dp)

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
                                .background(if (active) MelodyCrimson else MelodySurfaceElevated)
                                .clickable { onQualityModeChange(mode) }
                                .testTag("ab_toggle_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (mode == AudioQualityMode.ENHANCED) {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        null,
                                        tint = if (active) MelodyOnPrimary else MelodyCrimson,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) MelodyOnPrimary else MelodyTextPrimary,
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
                        color = if (playback.sleepTimerMinutes != null) MelodyCrimson else MelodyTextSecondary,
                    )
                }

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

                if (isOwner) {
                    HorizontalDivider(color = MelodyDivider, thickness = 0.8.dp)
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
                            tint = if (canDelete) MelodyCrimson else MelodyTextSecondary.copy(alpha = 0.6f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (canDelete) "Delete uploaded track" else "Locked after 24h",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (canDelete) MelodyCrimson else MelodyTextSecondary,
                            )
                            Text(
                                text = if (canDelete) track.deleteWindowLabel() else "Uploads cannot be deleted after 24 hours.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MelodyTextSecondary,
                            )
                        }
                    }
                }

                HorizontalDivider(color = MelodyDivider, thickness = 0.8.dp)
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
                        Icon(Icons.AutoMirrored.Rounded.Send, "Post comment", tint = MelodyCrimson)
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
                                color = MelodyCrimson,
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
            containerColor = MelodySurface,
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
                    Text("Delete", color = MelodyCrimson)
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
