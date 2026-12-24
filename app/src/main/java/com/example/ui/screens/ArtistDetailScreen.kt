package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Track
import com.example.ui.components.CoverArt
import com.example.ui.theme.MelodyBlueGlow
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyMagenta
import com.example.ui.theme.MelodyPurple
import com.example.ui.theme.MelodyPurpleBright
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import java.text.NumberFormat
import java.util.Locale

private enum class ArtistTab(val label: String) {
    MUSIC("Music"),
    POPULAR("Popular"),
}

/**
 * Artist Detail Screen strictly matching middle & right screens of the reference UI:
 * - Full-bleed hero header fading into dark canvas with circular translucent back button
 * - Bold ALL-CAPS artist name + listener count row
 * - Glowing outlined pill Follow / Following toggle button
 * - Music | Popular tabs with purple active underline
 * - Track rows with rounded thumbnails, play counts, and overflow icon
 * - Glowing pill "See more >" button + Albums section
 */
@Composable
fun ArtistDetailScreen(
    artistName: String,
    allTracks: List<Track>,
    isFollowing: Boolean,
    currentTrackId: String?,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    bottomPadding: PaddingValues,
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableStateOf(ArtistTab.MUSIC) }
    var showAllTracks by remember { mutableStateOf(false) }

    val artistTracks = remember(allTracks, artistName) {
        allTracks.filter {
            it.artist.equals(artistName, ignoreCase = true) ||
                it.featuredArtists.orEmpty().contains(artistName, ignoreCase = true)
        }.ifEmpty { allTracks.take(4) }
    }
    val displayedTracks = remember(artistTracks, selectedTab, showAllTracks) {
        val sorted = when (selectedTab) {
            ArtistTab.MUSIC -> artistTracks
            ArtistTab.POPULAR -> artistTracks.sortedByDescending { it.playCount }
        }
        if (showAllTracks) sorted else sorted.take(4)
    }
    val heroCover = artistTracks.firstOrNull()?.coverKey
    val totalPlays = remember(artistTracks) { artistTracks.sumOf { it.playCount } }
    val listenersLabel = remember(totalPlays) {
        when {
            totalPlays >= 1_000_000L -> "%.1fM listeners".format(totalPlays / 1_000_000.0)
            totalPlays >= 1_000L -> "%.1fK listeners".format(totalPlays / 1_000.0)
            else -> "$totalPlays plays"
        }
    }
    val numberFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas),
        contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 32.dp),
    ) {
        // Full-bleed hero artwork header
        item {
            Box(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                CoverArt(
                    coverKey = heroCover,
                    contentDescription = artistName,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 0.dp,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Transparent,
                                    MelodyCanvas.copy(alpha = 0.72f),
                                    MelodyCanvas,
                                )
                            )
                        ),
                )

                // Circular translucent Back button
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(start = 12.dp, top = 8.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                        .testTag("artist_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                    )
                }

                // Bold ALL-CAPS Artist Name + Listeners
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = artistName.uppercase(),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    Text(
                        text = listenersLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }

        // Follow pill button + Music / Popular tabs
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (isFollowing) MelodyPurple.copy(alpha = 0.26f) else Color.Transparent)
                        .border(
                            width = 1.2.dp,
                            brush = Brush.horizontalGradient(listOf(MelodyBlueGlow, MelodyPurpleBright)),
                            shape = RoundedCornerShape(50),
                        )
                        .clickable(onClick = onToggleFollow)
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                        .testTag("artist_follow_button"),
                ) {
                    Text(
                        text = if (isFollowing) "Following" else "Follow",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Spacer(Modifier.height(22.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    ArtistTab.entries.forEach { tab ->
                        val active = selectedTab == tab
                        Column(
                            modifier = Modifier
                                .clickable { selectedTab = tab }
                                .testTag("artist_tab_${tab.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else MelodyTextSecondary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(58.dp)
                                    .height(2.5.dp)
                                    .background(
                                        if (active) Brush.horizontalGradient(listOf(MelodyPurple, MelodyMagenta))
                                        else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)),
                                        shape = RoundedCornerShape(2.dp),
                                    ),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }

        // Artist tracks list
        items(displayedTracks, key = { "art_${it.id}" }) { track ->
            val isActive = track.id == currentTrackId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlayTrack(track) }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverArt(
                    coverKey = track.coverKey,
                    contentDescription = track.title,
                    modifier = Modifier.size(54.dp),
                    cornerRadius = 10.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isActive) MelodyPurpleBright else MelodyTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = numberFmt.format(track.playCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                    )
                }
                IconButton(onClick = { onPlayTrack(track) }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Play ${track.title}", tint = Color.White)
                }
            }
        }

        // Outlined "See more >" button
        if (artistTracks.size > 4 && !showAllTracks) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(
                                width = 1.dp,
                                brush = Brush.horizontalGradient(listOf(MelodyBlueGlow, MelodyPurpleBright)),
                                shape = RoundedCornerShape(50),
                            )
                            .clickable { showAllTracks = true }
                            .padding(horizontal = 24.dp, vertical = 10.dp)
                            .testTag("artist_see_more"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "See more",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MelodyBlueGlow,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Albums section
        item {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Text(
                    text = "Albums",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MelodyTextPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(artistTracks, key = { "alb_${it.id}" }) { track ->
                        Column(
                            modifier = Modifier
                                .width(136.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MelodySurface)
                                .clickable { onPlayTrack(track) }
                                .padding(10.dp),
                        ) {
                            CoverArt(
                                coverKey = track.coverKey,
                                contentDescription = track.title,
                                modifier = Modifier.fillMaxWidth().height(116.dp),
                                cornerRadius = 10.dp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${track.releaseType} • ${track.genre}",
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
}
