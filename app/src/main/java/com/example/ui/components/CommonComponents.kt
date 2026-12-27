package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.data.parseLrcCues
import com.example.ui.MelodyTab
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyCrimson
import com.example.ui.theme.MelodyCrimsonDeep
import com.example.ui.theme.MelodyCrimsonSoft
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodyOutline
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import com.example.ui.theme.MelodyTextTertiary
import com.example.ui.theme.fontFamilyForLyrics
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

/**
 * Circular vibrant scarlet badge matching the clean light aesthetic.
 */
@Composable
fun MelodyBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MelodyCrimson),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = "Melody",
            tint = MelodyOnPrimary,
            modifier = Modifier.size(size * 0.56f),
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
    val isRemoteUrl = remember(coverKey) {
        !coverKey.isNullOrBlank() && (coverKey.startsWith("https://") || coverKey.startsWith("http://"))
    }
    val localFile = remember(coverKey, isRemoteUrl) {
        if (!isRemoteUrl && !coverKey.isNullOrBlank() && coverKey.startsWith("/")) File(coverKey) else null
    }
    val fallbackRes = remember(coverKey, isRemoteUrl) {
        if (isRemoteUrl) R.drawable.img_cover_tizita_1798112361102 else coverResForKey(coverKey)
    }
    val model: Any = remember(coverKey, isRemoteUrl, localFile, fallbackRes) {
        when {
            isRemoteUrl -> coverKey.orEmpty()
            localFile != null && localFile.exists() -> localFile
            else -> fallbackRes
        }
    }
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

/**
 * Crisp pure-white rounded bottom navigation bar matching the reference UI:
 * Home | Explore | Library | Studio with vibrant scarlet active tint and soft silver inactive icons.
 */
@Composable
fun FloatingGlassBottomBar(
    selectedTab: MelodyTab,
    onSelectTab: (MelodyTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navItems = remember {
        listOf(
            Triple(MelodyTab.HOME, "Home", Pair(Icons.Rounded.Home, Icons.Outlined.Home)),
            Triple(MelodyTab.SEARCH, "Explore", Pair(Icons.Rounded.Explore, Icons.Outlined.Explore)),
            Triple(MelodyTab.LIBRARY, "Library", Pair(Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic)),
            Triple(MelodyTab.STUDIO, "Studio", Pair(Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq)),
            Triple(MelodyTab.ADMIN, "Admin", Pair(Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings)),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 14.dp,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                ambientColor = Color(0x18000000),
                spotColor = Color(0x18000000),
            )
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(MelodySurface)
            .border(
                width = 0.75.dp,
                color = MelodyDivider,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            )
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            navItems.forEach { (tab, label, icons) ->
                val isActive = selectedTab == tab
                val tint = if (isActive) MelodyCrimson else MelodyTextTertiary
                val testTagName = when (tab) {
                    MelodyTab.HOME -> "nav_home"
                    MelodyTab.SEARCH -> "nav_search"
                    MelodyTab.LIBRARY -> "nav_library"
                    MelodyTab.STUDIO -> "nav_studio"
                    MelodyTab.ADMIN -> "nav_admin"
                    MelodyTab.PROFILE -> "nav_profile"
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 4.dp)
                        .testTag(testTagName),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (isActive) icons.first else icons.second,
                        contentDescription = label,
                        tint = tint,
                        modifier = Modifier.size(23.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}

/**
 * Clean floating white card Mini-Player with rounded art, deep charcoal title, heart, and scarlet play/pause button.
 */
@Composable
fun MiniPlayer(
    playback: PlaybackState,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    onTogglePlay: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = playback.currentTrack ?: return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = Color(0x16000000),
                spotColor = Color(0x16000000),
            )
            .clip(RoundedCornerShape(22.dp))
            .background(MelodySurface)
            .border(0.8.dp, MelodyDivider, RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenNowPlaying)
            .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 7.dp)
            .testTag("mini_player_bar"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(
                coverKey = track.coverKey,
                contentDescription = track.title,
                modifier = Modifier.size(44.dp),
                cornerRadius = 12.dp,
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
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MelodyTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.testTag("mini_like_button"),
            ) {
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
                    .size(40.dp)
                    .shadow(6.dp, CircleShape, ambientColor = MelodyCrimson, spotColor = MelodyCrimson)
                    .clip(CircleShape)
                    .background(MelodyCrimson)
                    .clickable(onClick = onTogglePlay)
                    .testTag("mini_play_pause_button"),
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

/** Deterministic pseudo-waveform peaks per track ID so bars look crisp and authentic. */
fun generateWaveformPeaksForSeed(seed: String, barCount: Int = 52): List<Float> {
    val hash = seed.hashCode().toLong()
    return List(barCount) { idx ->
        val wave1 = abs(sin((idx * 0.43 + (hash % 17) * 0.2)))
        val wave2 = abs(sin((idx * 1.17 + (hash % 29) * 0.13)))
        val env = 0.45f + 0.55f * sin(idx.toDouble() / barCount * Math.PI).toFloat()
        ((wave1 * 0.6 + wave2 * 0.4).toFloat() * env).coerceIn(0.18f, 1.0f)
    }
}

/**
 * Interactive audio waveform seekbar matching the clean white Now Playing deck:
 * played bars in vibrant Scarlet Red, unplayed bars in soft cool gray.
 */
@Composable
fun InteractiveWaveformSeekbar(
    peaks: List<Float>,
    progress: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    gradientPlayed: Boolean = true,
) {
    val playedBrush = if (gradientPlayed) {
        Brush.horizontalGradient(listOf(MelodyCrimson, MelodyCrimsonDeep))
    } else {
        Brush.horizontalGradient(listOf(MelodyCrimson, MelodyCrimson))
    }
    val inactiveColor = Color(0xFF3E3E4A)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                    change.consume()
                }
            },
    ) {
        val count = peaks.size.coerceAtLeast(1)
        val totalW = size.width
        val barWidth = (totalW / (count * 1.95f)).coerceAtLeast(2.2f)
        val gap = (totalW - barWidth * count) / (count - 1).coerceAtLeast(1)

        peaks.forEachIndexed { idx, raw ->
            val amp = raw.coerceIn(0.16f, 1.0f)
            val bh = size.height * 0.88f * amp
            val x = idx * (barWidth + gap)
            val y = (size.height - bh) / 2f
            val frac = idx.toFloat() / (count - 1).coerceAtLeast(1).toFloat()
            if (frac <= progress) {
                drawRoundRect(
                    brush = playedBrush,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, bh),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            } else {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, bh),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            }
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
    InteractiveWaveformSeekbar(
        peaks = peaks,
        progress = progress,
        gradientPlayed = enhanced,
        onSeekFraction = {},
        modifier = modifier,
    )
}

/**
 * Clean centered synced lyrics panel matching the light reference Lyrics screen:
 * inactive lines in soft slate gray, active line bold in vibrant Scarlet Red (#E51D2E).
 */
@Composable
fun SyncedLyricsPanel(
    track: Track,
    positionMs: Long,
    offsetMs: Long,
    onSeekTo: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isAnalyzing: Boolean = false,
    errorMessage: String? = null,
    onRetryAnalyze: (() -> Unit)? = null,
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
            val target = (activeIdx - 2).coerceIn(0, displayItems.lastIndex)
            listState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (displayItems.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(
                            color = MelodyCrimson,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "Analyzing & syncing lyrics...",
                            style = MaterialTheme.typography.titleMedium,
                            color = MelodyTextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Detecting language and aligning lines with AI",
                            style = MaterialTheme.typography.bodySmall,
                            color = MelodyTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    } else if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MelodyTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        if (onRetryAnalyze != null) {
                            OutlinedButton(
                                onClick = onRetryAnalyze,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.height(48.dp).testTag("retry_lyrics_button"),
                            ) {
                                Text("Retry AI Lyrics", color = MelodyCrimson)
                            }
                        }
                    } else {
                        Text(
                            text = "No synced lyrics loaded yet for this track.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MelodyTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        if (onRetryAnalyze != null) {
                            OutlinedButton(
                                onClick = onRetryAnalyze,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.height(48.dp).testTag("analyze_lyrics_button"),
                            ) {
                                Text("Analyze with AI", color = MelodyCrimson)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(displayItems) { idx, (ts, text) ->
                    val isActive = idx == activeIdx
                    val color by animateColorAsState(
                        targetValue = if (isActive) MelodyCrimson else MelodyTextSecondary,
                        label = "lyricColor",
                    )
                    val fontSize by animateFloatAsState(
                        targetValue = if (isActive) 17.5f else 15f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "lyricSize",
                    )
                    Text(
                        text = text,
                        fontFamily = fontFamilyForLyrics(text),
                        fontSize = fontSize.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        lineHeight = (fontSize + 8f).sp,
                        color = color,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = ts != null) {
                                if (ts != null) onSeekTo((ts - offsetMs).coerceAtLeast(0L))
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Compact light language switcher + offset row
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LyricsDisplayMode.entries.forEach { mode ->
                val selected = displayMode == mode
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) MelodyCrimson else MelodySurfaceElevated)
                        .clickable { displayMode = mode }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("lyrics_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MelodyOnPrimary else MelodyTextPrimary,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            IconButton(
                onClick = { onAdjustOffset(-250L) },
                modifier = Modifier.testTag("lyrics_offset_minus"),
            ) {
                Icon(Icons.Rounded.Remove, "Shift earlier", tint = MelodyTextSecondary, modifier = Modifier.size(16.dp))
            }
            Text(
                text = "${if (offsetMs >= 0) "+" else ""}${offsetMs}ms",
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp,
                color = MelodyTextSecondary,
            )
            IconButton(
                onClick = { onAdjustOffset(250L) },
                modifier = Modifier.testTag("lyrics_offset_plus"),
            ) {
                Icon(Icons.Rounded.Add, "Shift later", tint = MelodyTextSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * Clean light onboarding / Google Sign-In screen matching the top-middle screen of image_f295501e.png.
 */
@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun launchGoogleAuth() {
        if (isLoading) return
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
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas)
            .statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Upper artwork showcase matching the crisp light portrait card
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 36.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(24.dp),
                        ambientColor = Color(0x22000000),
                        spotColor = Color(0x22000000),
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(MelodySurface),
            ) {
                AsyncImage(
                    model = R.drawable.img_crimson_concert_hero_1798135886094,
                    contentDescription = "Melody showcase artwork",
                    placeholder = painterResource(R.drawable.img_crimson_concert_hero_1798135886094),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Pure White rounded bottom sheet card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 18.dp,
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    ambientColor = Color(0x16000000),
                    spotColor = Color(0x16000000),
                )
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(MelodySurface)
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MelodyBrandMark(size = 44.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Listen Music Everytime",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MelodyTextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Stream Ethiopian & global full-length tracks with real-time synced Amharic, Romanized, and English lyrics.",
                style = MaterialTheme.typography.bodyMedium,
                color = MelodyTextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            if (!errorMsg.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = errorMsg.orEmpty(),
                    color = MelodyCrimson,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(28.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = { launchGoogleAuth() },
                    enabled = !isLoading,
                    modifier = Modifier.height(48.dp).testTag("auth_sign_in_secondary_button"),
                ) {
                    Text(
                        text = "Sign In",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MelodyTextSecondary,
                    )
                }

                // Active scarlet indicator bar + dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MelodyCrimson),
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MelodyOutline),
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MelodyOutline),
                    )
                }

                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .shadow(10.dp, RoundedCornerShape(50), ambientColor = MelodyCrimson, spotColor = MelodyCrimson)
                        .clip(RoundedCornerShape(50))
                        .background(MelodyCrimson)
                        .clickable(enabled = !isLoading) { launchGoogleAuth() }
                        .padding(horizontal = 26.dp)
                        .testTag("google_sign_in_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MelodyOnPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = "Get Started",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MelodyOnPrimary,
                        )
                    }
                }
            }
        }
    }
}
