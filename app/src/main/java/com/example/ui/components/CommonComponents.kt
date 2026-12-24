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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Dataset
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.ui.theme.MelodyBlack
import com.example.ui.theme.MelodyBlueGlow
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyGlassBorder
import com.example.ui.theme.MelodyGlassDark
import com.example.ui.theme.MelodyGlassSurface
import com.example.ui.theme.MelodyMagenta
import com.example.ui.theme.MelodyPurple
import com.example.ui.theme.MelodyPurpleBright
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import com.example.ui.theme.fontFamilyForLyrics
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

/**
 * Purple-violet glowing rounded brand mark matching the reference header aesthetic.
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

        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFC084FC), MelodyPurple, Color(0xFF6D28D9)),
                start = Offset.Zero,
                end = Offset(w, h),
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.28f, w * 0.28f),
        )

        val barWidth = 26f * scale
        val barHeight = 96f * scale
        val barTop = (h - barHeight) / 2f
        val barRadius = CornerRadius(barWidth / 2f, barWidth / 2f)

        drawRoundRect(
            color = Color.White,
            topLeft = Offset(118f * scale, barTop),
            size = Size(barWidth, barHeight),
            cornerRadius = barRadius,
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(368f * scale, barTop),
            size = Size(barWidth, barHeight),
            cornerRadius = barRadius,
        )

        val path = Path().apply {
            moveTo(190f * scale, 338f * scale)
            lineTo(190f * scale, 186f * scale)
            cubicTo(190f * scale, 168f * scale, 212f * scale, 160f * scale, 224f * scale, 175f * scale)
            lineTo(256f * scale, 222f * scale)
            lineTo(288f * scale, 175f * scale)
            cubicTo(300f * scale, 160f * scale, 322f * scale, 168f * scale, 322f * scale, 186f * scale)
            lineTo(322f * scale, 338f * scale)
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = 32f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round),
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
 * Floating Pill Bottom Navigation strictly matching the reference UI:
 * Profile (left) | raised glowing purple Home (center) | Library (right) | compact overflow menu (Studio/Search/Import).
 */
@Composable
fun FloatingGlassBottomBar(
    selectedTab: MelodyTab,
    onSelectTab: (MelodyTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showQuickMenu by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(62.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MelodyGlassDark)
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                MelodyPurple.copy(alpha = 0.55f),
                                MelodyMagenta.copy(alpha = 0.45f),
                                MelodyPurple.copy(alpha = 0.55f),
                            )
                        ),
                        shape = RoundedCornerShape(50),
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Left: Profile
                    val profileActive = selectedTab == MelodyTab.PROFILE
                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectTab(MelodyTab.PROFILE) }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("nav_profile"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = if (profileActive) Icons.Rounded.Person else Icons.Outlined.Person,
                            contentDescription = "Profile",
                            tint = if (profileActive) Color.White else MelodyTextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "Profile",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (profileActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (profileActive) Color.White else MelodyTextSecondary,
                        )
                    }

                    // Spacer reserved for raised center Home button
                    Spacer(Modifier.width(56.dp))

                    // Right: Library
                    val libraryActive = selectedTab == MelodyTab.LIBRARY
                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectTab(MelodyTab.LIBRARY) }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("nav_library"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = if (libraryActive) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                            contentDescription = "Library",
                            tint = if (libraryActive) Color.White else MelodyTextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "Library",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (libraryActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (libraryActive) Color.White else MelodyTextSecondary,
                        )
                    }
                }
            }

            // Right compact overflow button matching reference edge dots (quick access to Search / Studio / CSV Import)
            Box {
                IconButton(
                    onClick = { showQuickMenu = true },
                    modifier = Modifier.testTag("nav_more_menu"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More destinations",
                        tint = if (selectedTab == MelodyTab.STUDIO || selectedTab == MelodyTab.SEARCH) {
                            MelodyPurpleBright
                        } else {
                            MelodyTextSecondary
                        },
                    )
                }
                DropdownMenu(
                    expanded = showQuickMenu,
                    onDismissRequest = { showQuickMenu = false },
                    modifier = Modifier.background(MelodySurfaceElevated),
                ) {
                    DropdownMenuItem(
                        text = { Text("Search", color = MelodyTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MelodyPurpleBright) },
                        onClick = {
                            showQuickMenu = false
                            onSelectTab(MelodyTab.SEARCH)
                        },
                        modifier = Modifier.testTag("nav_search"),
                    )
                    DropdownMenuItem(
                        text = { Text("Creator Studio", color = MelodyTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.CloudUpload, null, tint = MelodyPurpleBright) },
                        onClick = {
                            showQuickMenu = false
                            onSelectTab(MelodyTab.STUDIO)
                        },
                        modifier = Modifier.testTag("nav_studio"),
                    )
                    DropdownMenuItem(
                        text = { Text("Import Spotify CSV", color = MelodyTextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Dataset, null, tint = MelodyMagenta) },
                        onClick = {
                            showQuickMenu = false
                            onSelectTab(MelodyTab.STUDIO)
                        },
                    )
                }
            }
        }

        // Raised Glowing Purple Home Button centered right inside the pill
        val homeActive = selectedTab == MelodyTab.HOME
        Box(
            modifier = Modifier
                .offset(x = (-27).dp)
                .size(54.dp)
                .shadow(elevation = if (homeActive) 14.dp else 6.dp, shape = CircleShape, ambientColor = MelodyPurple, spotColor = MelodyMagenta)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        if (homeActive) listOf(MelodyPurpleBright, MelodyPurple, MelodyMagenta)
                        else listOf(Color(0xFF4C2882), Color(0xFF2E1A52))
                    )
                )
                .border(1.5.dp, Color.White.copy(alpha = if (homeActive) 0.35f else 0.14f), CircleShape)
                .clickable { onSelectTab(MelodyTab.HOME) }
                .testTag("nav_home"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Home,
                contentDescription = "Home",
                tint = Color.White,
                modifier = Modifier.size(27.dp),
            )
        }
    }
}

/**
 * Frosted glass pill Mini-Player matching reference mockup (circular art + title/artist + heart + circular play/pause).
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
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(36.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xC23D364D), Color(0xC24A3E5D), Color(0xC2383148))
                )
            )
            .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(36.dp))
            .clickable(onClick = onOpenNowPlaying)
            .padding(start = 8.dp, end = 8.dp, top = 7.dp, bottom = 7.dp)
            .testTag("mini_player_bar"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(
                coverKey = track.coverKey,
                contentDescription = track.title,
                modifier = Modifier.size(48.dp).clip(CircleShape),
                cornerRadius = 24.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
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
                    tint = if (isLiked) MelodyMagenta else Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f))
                    .clickable(onClick = onTogglePlay)
                    .testTag("mini_play_pause_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                    tint = Color.White,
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
 * Interactive audio waveform seekbar matching reference Now Playing & Lyrics screens:
 * unplayed bars white, played bars vibrant electric-violet/magenta gradient.
 */
@Composable
fun InteractiveWaveformSeekbar(
    peaks: List<Float>,
    progress: Float,
    gradientPlayed: Boolean = true,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playedBrush = if (gradientPlayed) {
        Brush.horizontalGradient(listOf(MelodyBlueGlow, MelodyPurpleBright, MelodyMagenta))
    } else {
        Brush.horizontalGradient(listOf(Color.White, Color.White))
    }
    val inactiveColor = Color.White.copy(alpha = 0.65f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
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
 * Centered atmospheric synced lyrics panel matching the reference Lyrics screen.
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
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (displayItems.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No synced lyrics available yet for this track.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 36.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(displayItems) { idx, (ts, text) ->
                    val isActive = idx == activeIdx
                    val color by animateColorAsState(
                        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.56f),
                        label = "lyricColor",
                    )
                    val fontSize by animateFloatAsState(
                        targetValue = if (isActive) 23f else 18f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "lyricSize",
                    )
                    Text(
                        text = text,
                        fontFamily = fontFamilyForLyrics(text),
                        fontSize = fontSize.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        lineHeight = (fontSize + 9f).sp,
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

        // Compact, unobtrusive language switcher + offset row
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
                        .background(if (selected) MelodyPurple.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f))
                        .clickable { displayMode = mode }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("lyrics_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            IconButton(
                onClick = { onAdjustOffset(-250L) },
                modifier = Modifier.testTag("lyrics_offset_minus"),
            ) {
                Icon(Icons.Rounded.Remove, "Shift earlier", tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(16.dp))
            }
            Text(
                text = "${if (offsetMs >= 0) "+" else ""}${offsetMs}ms",
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.65f),
            )
            IconButton(
                onClick = { onAdjustOffset(250L) },
                modifier = Modifier.testTag("lyrics_offset_plus"),
            ) {
                Icon(Icons.Rounded.Add, "Shift later", tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(16.dp))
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
                    listOf(Color(0xFF2B134D), MelodyCanvas, MelodyBlack)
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, MelodyGlassBorder.copy(alpha = 0.6f), RoundedCornerShape(22.dp)),
                ) {
                    AsyncImage(
                        model = R.drawable.img_hero_studio_1798112302841,
                        contentDescription = "Melody studio hero banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(28.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MelodyBrandMark(size = 46.dp)
                    Text(
                        text = "Melody",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Stream music, explore artists, and sing along with synced Amharic & English lyrics.",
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
                        containerColor = MelodyPurple,
                        contentColor = Color.White,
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
                            color = Color.White,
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
