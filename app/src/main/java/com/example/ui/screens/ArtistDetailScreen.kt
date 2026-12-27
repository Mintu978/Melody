package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Track
import com.example.data.formatDuration
import com.example.ui.components.CoverArt
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyCrimson
import com.example.ui.theme.MelodyCrimsonSoft
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import java.text.NumberFormat
import java.util.Locale

private enum class ArtistTab(val label: String) {
    MUSIC("Music"),
    POPULAR("Popular"),
}

/**
 * Crisp Light "Detail Artist / Detail Album" screen matching the middle-bottom & bottom-right
 * panels in image_f295501e.png:
 * - Top bar with Scarlet circle `<` Back button, centered "Detail Artist", and Share icon
 * - Elevated rounded artwork hero card with floating Heart/Follow badge
 * - Centered bold Artist Name + listener stats + Follow / Following pill button
 * - Music | Popular underline tabs with Scarlet active indicator
 * - Pure white elevated song list rows with Scarlet active state and duration
 * - "See more >" pill + Albums horizontal shelf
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

    val context = LocalContext.current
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
    val listenersLabel = remember(totalPlays, artistTracks.size) {
        when {
            totalPlays >= 1_000_000L -> "%.1fM listeners • %d songs".format(totalPlays / 1_000_000.0, artistTracks.size)
            totalPlays >= 1_000L -> "%.1fK listeners • %d songs".format(totalPlays / 1_000.0, artistTracks.size)
            else -> "$totalPlays plays • ${artistTracks.size} songs"
        }
    }
    val numberFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas),
        contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 32.dp),
    ) {
        // Light Top App Bar with Scarlet circular back button
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("artist_back_button"),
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
                            contentDescription = "Back",
                            tint = MelodyOnPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Text(
                    text = "Detail Artist",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MelodyTextPrimary,
                )

                IconButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Listen to $artistName on Melody")
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Artist"))
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share $artistName",
                        tint = MelodyTextSecondary,
                    )
                }
            }
        }

        // Rounded Hero Artwork Card with floating Favorite badge (matching Detail Album card)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(22.dp),
                            ambientColor = Color(0x22000000),
                            spotColor = Color(0x22000000),
                        )
                        .clip(RoundedCornerShape(22.dp))
                        .background(MelodySurfaceElevated),
                ) {
                    CoverArt(
                        coverKey = heroCover,
                        contentDescription = artistName,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 22.dp,
                    )

                    IconButton(
                        onClick = onToggleFollow,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .shadow(6.dp, CircleShape)
                                .clip(CircleShape)
                                .background(MelodySurface.copy(alpha = 0.94f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isFollowing) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (isFollowing) "Unfollow $artistName" else "Follow $artistName",
                                tint = if (isFollowing) MelodyCrimson else MelodyTextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = artistName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MelodyTextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = listenersLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MelodyTextSecondary,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (isFollowing) MelodyCrimson else MelodySurface)
                        .border(
                            width = 1.2.dp,
                            color = if (isFollowing) MelodyCrimson else MelodyDivider,
                            shape = RoundedCornerShape(50),
                        )
                        .clickable(onClick = onToggleFollow)
                        .padding(horizontal = 28.dp, vertical = 10.dp)
                        .testTag("artist_follow_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isFollowing) "Following" else "Follow",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isFollowing) MelodyOnPrimary else MelodyCrimson,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(Modifier.height(22.dp))
            }
        }

        // Music | Popular tabs with Scarlet underline + Song count
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    ArtistTab.entries.forEach { tab ->
                        val active = selectedTab == tab
                        Column(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { selectedTab = tab }
                                .padding(vertical = 4.dp)
                                .testTag("artist_tab_${tab.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) MelodyTextPrimary else MelodyTextSecondary,
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(2.5.dp)
                                    .background(
                                        color = if (active) MelodyCrimson else Color.Transparent,
                                        shape = RoundedCornerShape(2.dp),
                                    ),
                            )
                        }
                    }
                }

                Surface(
                    color = MelodyCrimsonSoft,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = "${artistTracks.size} tracks",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MelodyCrimson,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Pure White List Song Container Rows
        itemsIndexed(displayedTracks, key = { _, t -> "art_${t.id}" }) { index, track ->
            val isActive = track.id == currentTrackId
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(
                        when {
                            displayedTracks.size == 1 -> RoundedCornerShape(18.dp)
                            index == 0 -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                            index == displayedTracks.lastIndex -> RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                    )
                    .background(MelodySurface),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTrack(track) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverArt(
                        coverKey = track.coverKey,
                        contentDescription = track.title,
                        modifier = Modifier.size(52.dp),
                        cornerRadius = 12.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isActive) MelodyCrimson else MelodyTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${formatDuration(track.durationMs)} • ${numberFmt.format(track.playCount)} plays",
                            fontFamily = JetBrainsMonoFont,
                            style = MaterialTheme.typography.labelSmall,
                            color = MelodyTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onPlayTrack(track) }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Play ${track.title}",
                            tint = if (isActive) MelodyCrimson else MelodyTextSecondary,
                        )
                    }
                }
                if (index < displayedTracks.lastIndex) {
                    HorizontalDivider(
                        color = MelodyDivider,
                        thickness = 0.75.dp,
                        modifier = Modifier.padding(start = 78.dp, end = 14.dp),
                    )
                }
            }
        }

        // Crisp "See more >" Scarlet Pill
        if (artistTracks.size > 4 && !showAllTracks) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .background(MelodySurface)
                            .border(
                                width = 1.dp,
                                color = MelodyCrimson.copy(alpha = 0.35f),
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
                            fontWeight = FontWeight.SemiBold,
                            color = MelodyCrimson,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MelodyCrimson,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Albums & Releases horizontal shelf
        item {
            Column(modifier = Modifier.padding(top = 16.dp)) {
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
                                .width(142.dp)
                                .shadow(
                                    elevation = 6.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    ambientColor = Color(0x14000000),
                                    spotColor = Color(0x14000000),
                                )
                                .clip(RoundedCornerShape(16.dp))
                                .background(MelodySurface)
                                .clickable { onPlayTrack(track) }
                                .padding(10.dp),
                        ) {
                            CoverArt(
                                coverKey = track.coverKey,
                                contentDescription = track.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp),
                                cornerRadius = 12.dp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MelodyTextPrimary,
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
