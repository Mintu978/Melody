package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.PlaybackState
import com.example.auth.onGoogleSignInClicked
import com.example.data.LyricsDisplayMode
import com.example.data.Track
import com.example.data.coverResForKey
import com.example.data.defaultLyricsModeForTrack
import com.example.data.formatDuration
import com.example.data.parseLrcCues
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyBlack
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import com.example.ui.theme.fontFamilyForLyrics
import java.io.File

/**
 * Clean Spotify-inspired flat geometric Melody brand mark:
 * solid #1DB954 emerald circle with a minimal obsidian soundwave "M".
 */
@Composable
fun MelodyBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val scale = w / 512f

        drawCircle(
            color = MelodyGreen,
            radius = w * 0.48f,
            center = Offset(w / 2f, h / 2f),
        )

        val barWidth = 28f * scale
        val barHeight = 88f * scale
        val barTop = (h - barHeight) / 2f
        val barRadius = CornerRadius(barWidth / 2f, barWidth / 2f)

        drawRoundRect(
            color = MelodyCanvas,
            topLeft = Offset(138f * scale, barTop),
            size = Size(barWidth, barHeight),
            cornerRadius = barRadius,
        )
        drawRoundRect(
            color = MelodyCanvas,
            topLeft = Offset(346f * scale, barTop),
            size = Size(barWidth, barHeight),
            cornerRadius = barRadius,
        )

        val path = Path().apply {
            moveTo(200f * scale, 326f * scale)
            lineTo(200f * scale, 194f * scale)
            cubicTo(
                200f * scale, 178f * scale,
                220f * scale, 170f * scale,
                229f * scale, 183f * scale,
            )
            lineTo(256f * scale, 226f * scale)
            lineTo(283f * scale, 183f * scale)
            cubicTo(
                292f * scale, 170f * scale,
                312f * scale, 178f * scale,
                312f * scale, 194f * scale,
            )
            lineTo(312f * scale, 326f * scale)
        }
        drawPath(
            path = path,
            color = MelodyCanvas,
            style = Stroke(
                width = 30f * scale,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun CoverArt(
    coverKey: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
) {
    val localFile = remember(coverKey) {
        if (!coverKey.isNullOrBlank() && coverKey.startsWith("/")) File(coverKey) else null
    }
    val model: Any = remember(coverKey, localFile) {
        if (localFile != null && localFile.exists()) localFile else coverResForKey(coverKey)
    }
    val fallbackRes = remember(coverKey) { coverResForKey(coverKey) }
    val previewPainter = if (LocalInspectionMode.current) painterResource(fallbackRes) else null

    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = painterResource(fallbackRes),
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(cornerRadius)),
    )
}

/** Persistent floating Mini-Player with clean cover art, title, artist, play/pause, and progress hairline. */
@Composable
fun MiniPlayer(
    playback: PlaybackState,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = playback.currentTrack ?: return
    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenNowPlaying)
            .testTag("mini_player_bar"),
        color = MelodySurfaceElevated,
        shadowElevation = 6.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArt(
                    coverKey = track.coverKey,
                    contentDescription = track.title,
                    modifier = Modifier.size(44.dp),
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
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("mini_play_pause_button"),
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        tint = MelodyTextPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = MelodyGreen,
                trackColor = Color.White.copy(alpha = 0.14f),
            )
        }
    }
}

@Composable
fun WaveformVisualizer(
    peaks: List<Float>,
    progress: Float,
    enhanced: Boolean,
    modifier: Modifier = Modifier,
) {
    val activeColor = if (enhanced) MelodyGreen else Color.White
    val inactiveColor = Color.White.copy(alpha = 0.22f)
    Canvas(modifier = modifier.fillMaxWidth().height(34.dp)) {
        val count = peaks.size.coerceAtLeast(1)
        val barWidth = size.width / (count * 1.55f)
        val gap = (size.width - barWidth * count) / (count - 1).coerceAtLeast(1)
        peaks.forEachIndexed { idx, raw ->
            val amp = raw.coerceIn(0.16f, 1.0f)
            val bh = size.height * amp
            val x = idx * (barWidth + gap)
            val y = (size.height - bh) / 2f
            val frac = idx.toFloat() / count.toFloat()
            drawRoundRect(
                color = if (frac <= progress) activeColor else inactiveColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

/**
 * Calm auto-scrolling synced lyrics stage defaulting automatically to the track's detected language.
 */
@Composable
fun SyncedLyricsPanel(
    track: Track,
    positionMs: Long,
    offsetMs: Long,
    onSeekTo: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultMode = remember(track.id, track.language, track.lyricsLrc) {
        defaultLyricsModeForTrack(track)
    }
    var displayMode by remember(track.id, defaultMode) { mutableStateOf(defaultMode) }
    val lrcCues = remember(track.lyricsLrc) { parseLrcCues(track.lyricsLrc) }

    val linesForMode = remember(track.id, displayMode, track.lyricsGeez, track.lyricsRomanized, track.lyricsEnglish) {
        val raw = when (displayMode) {
            LyricsDisplayMode.GEEZ -> track.lyricsGeez ?: track.lyricsRomanized ?: track.lyricsEnglish
            LyricsDisplayMode.ROMANIZED -> track.lyricsRomanized ?: track.lyricsGeez ?: track.lyricsEnglish
            LyricsDisplayMode.ENGLISH -> track.lyricsEnglish ?: track.lyricsRomanized ?: track.lyricsGeez
        }.orEmpty()
        raw.lines()
            .map { it.trim().replace(Regex("""^\[\d{1,2}:\d{2}(?:\.\d{1,3})?]\s*"""), "") }
            .filter { it.isNotBlank() }
    }

    val effectivePos = (positionMs + offsetMs).coerceAtLeast(0L)
    val activeIdx = remember(lrcCues, effectivePos) {
        if (lrcCues.isEmpty()) -1
        else lrcCues.indexOfLast { it.timestampMs <= effectivePos }.coerceAtLeast(0)
    }

    val displayItems: List<Pair<Long?, String>> = remember(lrcCues, linesForMode, displayMode, track.language) {
        if (lrcCues.isNotEmpty()) {
            val lrcIsGeez = lrcCues.any { cue -> cue.text.any { it.code in 0x1200..0x137F } }
            val preferNativeCue = (displayMode == LyricsDisplayMode.GEEZ && lrcIsGeez) ||
                (displayMode == LyricsDisplayMode.ENGLISH && !lrcIsGeez && track.language.equals("English", ignoreCase = true))
            lrcCues.mapIndexed { idx, cue ->
                val text = if (preferNativeCue) cue.text else (linesForMode.getOrNull(idx) ?: cue.text)
                cue.timestampMs to text
            }
        } else {
            linesForMode.map { null to it }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeIdx, displayItems.size) {
        if (activeIdx >= 0 && displayItems.isNotEmpty()) {
            val target = (activeIdx - 1).coerceIn(0, displayItems.lastIndex)
            listState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (displayItems.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Synced lyrics are being prepared for this track.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MelodyTextPrimary.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(displayItems) { idx, (ts, text) ->
                    val isActive = idx == activeIdx
                    val color by animateColorAsState(
                        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.45f),
                        label = "lyricColor",
                    )
                    val fontSize by animateFloatAsState(
                        targetValue = if (isActive) 22f else 17f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "lyricSize",
                    )
                    Text(
                        text = text,
                        fontFamily = fontFamilyForLyrics(text),
                        fontSize = fontSize.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        lineHeight = (fontSize + 7f).sp,
                        color = color,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) MelodyGreen.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable(enabled = ts != null) {
                                if (ts != null) onSeekTo((ts - offsetMs).coerceAtLeast(0L))
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Clean language switcher + offset row
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LyricsDisplayMode.entries.forEach { mode ->
                    val selected = displayMode == mode
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) MelodyGreen else Color.Black.copy(alpha = 0.45f))
                            .clickable { displayMode = mode }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("lyrics_mode_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MelodyBlack else Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                IconButton(
                    onClick = { onAdjustOffset(-250L) },
                    modifier = Modifier.testTag("lyrics_offset_minus"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Shift lyrics earlier by 250ms",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = "Sync ${if (offsetMs >= 0) "+$offsetMs" else "$offsetMs"} ms",
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 11.sp,
                    color = MelodyTextSecondary,
                )
                IconButton(
                    onClick = { onAdjustOffset(250L) },
                    modifier = Modifier.testTag("lyrics_offset_plus"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Shift lyrics later by 250ms",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF132E1E), MelodyCanvas, MelodyBlack)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(
                    model = R.drawable.img_hero_studio_1798112302841,
                    contentDescription = "Melody studio hero banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.height(28.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MelodyBrandMark(size = 44.dp)
                    Text(
                        text = "Melody",
                        style = MaterialTheme.typography.displaySmall,
                        color = MelodyTextPrimary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Stream music, share releases, and follow synced Amharic & English lyrics.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MelodyTextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                Button(
                    onClick = {
                        errorMsg = null
                        isLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMsg = msg
                            },
                            scope = scope,
                            onAuthCancelled = { isLoading = false },
                        )
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MelodyGreen,
                        contentColor = MelodyBlack,
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button"),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MelodyBlack,
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        Text(
                            text = "Continue with Google",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
