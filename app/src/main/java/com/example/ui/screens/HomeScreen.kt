package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DataUiState
import com.example.data.Track
import com.example.data.formatDuration
import com.example.ui.components.CoverArt
import com.example.ui.components.MelodyBrandMark
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyGlassBorder
import com.example.ui.theme.MelodyMagenta
import com.example.ui.theme.MelodyPurple
import com.example.ui.theme.MelodyPurpleBright
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

/**
 * Home Screen strictly matching both reference UI/UX mockups:
 * - Header: purple brand mark + MELODY, bell (updates), settings gear (update card)
 * - Favorite Artist row with + Add ring & circular purple-halo artist avatars (tap opens Artist Detail)
 * - Rounded purple-bordered Search bar
 * - Trending Picks 2-column cards with overlaid bottom label bar
 * - Recently Played horizontal rounded square row
 * - Popular album and singles featured banner with purple under-glow
 * - You Might Like track list with circular cover art + glowing purple play button
 */
@Composable
fun HomeScreen(
    publicTracksState: DataUiState<List<Track>>,
    hasPendingUpdate: Boolean,
    currentTrackId: String?,
    onPlayTrack: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenUpdates: () -> Unit,
    bottomPadding: PaddingValues,
) {
    val tracks = (publicTracksState as? DataUiState.Success)?.data.orEmpty()
    val artistEntries = remember(tracks) {
        tracks.groupBy { it.artist }
            .entries
            .map { (name, list) -> name to list.first().coverKey }
            .take(10)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1F1336), MelodyCanvas, Color(0xFF0A0710))
                )
            ),
        contentPadding = PaddingValues(
            top = 14.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Header: Brand + Bell + Settings Gear
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MelodyBrandMark(size = 34.dp)
                    Text(
                        text = "MELODY",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        color = Color.White,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(
                            onClick = onOpenUpdates,
                            modifier = Modifier.testTag("home_notifications_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Updates",
                                tint = Color.White,
                            )
                        }
                        if (hasPendingUpdate) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 11.dp, end = 11.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF4D6D)),
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenUpdates,
                        modifier = Modifier.testTag("home_updates_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "New Update",
                            tint = Color.White,
                        )
                    }
                }
            }
        }

        // Favorite Artist horizontal row
        item {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Favorite Artist",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                    )
                    Text(
                        text = "See all",
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenSearch)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(64.dp)
                                .clickable(onClick = onOpenStudio)
                                .testTag("favorite_artist_add"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(MelodySurface)
                                    .border(1.5.dp, MelodyPurpleBright.copy(alpha = 0.85f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add track or artist", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                    items(artistEntries, key = { "artist_${it.first}" }) { (artistName, coverKey) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(68.dp)
                                .clickable { onOpenArtist(artistName) }
                                .testTag("artist_avatar_${artistName.lowercase().replace(" ", "_")}"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 2.dp,
                                        brush = Brush.linearGradient(listOf(MelodyPurpleBright, MelodyMagenta, MelodyPurple)),
                                        shape = CircleShape,
                                    )
                                    .padding(3.dp),
                            ) {
                                CoverArt(
                                    coverKey = coverKey,
                                    contentDescription = artistName,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    cornerRadius = 30.dp,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = artistName,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 2,
                                lineHeight = 13.sp,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Purple-bordered rounded Search Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MelodySurface.copy(alpha = 0.85f))
                    .border(1.dp, MelodyGlassBorder.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 18.dp)
                    .testTag("home_search_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Search",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MelodyTextSecondary,
                )
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Trending Picks (2-column cards with overlaid bottom frosted bar)
        if (tracks.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Text(
                        text = "Trending Picks",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        tracks.take(2).forEach { track ->
                            TrendingPickCard(
                                track = track,
                                onClick = { onPlayTrack(track) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Recently Played (frosted rounded square carousel matching Image 2)
        if (tracks.size > 1) {
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Recently Played",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MelodyTextPrimary,
                        )
                        Text(
                            text = "›",
                            style = MaterialTheme.typography.titleLarge,
                            color = MelodyTextSecondary,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(tracks.take(8), key = { "recent_${it.id}" }) { track ->
                            Column(
                                modifier = Modifier
                                    .width(114.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onPlayTrack(track) }
                                    .testTag("recent_card_${track.id}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CoverArt(
                                    coverKey = track.coverKey,
                                    contentDescription = track.title,
                                    modifier = Modifier.size(114.dp),
                                    cornerRadius = 16.dp,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Popular albums and singles banner card with subtle purple glow
        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Text(
                    text = "Popular albums and singles",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MelodyTextPrimary,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = MelodyPurple, spotColor = MelodyPurple)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF150C24), Color(0xFF2D1454), Color(0xFF120A1E))
                            )
                        )
                        .border(0.75.dp, MelodyGlassBorder.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                        .clickable { onOpenSearch() },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Singles vs. Albums",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                fontStyle = FontStyle.Italic,
                                color = Color.White,
                            )
                            Text(
                                text = "Explore global hits & creator masters",
                                style = MaterialTheme.typography.bodySmall,
                                color = MelodyTextSecondary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(MelodyPurple, MelodyMagenta))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                }
            }
        }

        // You Might Like (circular art + bold title/artist + purple circular play button matching Image 2)
        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "You Might Like",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                    )
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.titleLarge,
                        color = MelodyTextSecondary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    tracks.forEach { track ->
                        YouMightLikeRow(
                            track = track,
                            isActive = track.id == currentTrackId,
                            onClick = { onPlayTrack(track) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendingPickCard(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("trending_card_${track.id}"),
    ) {
        CoverArt(
            coverKey = track.coverKey,
            contentDescription = track.title,
            modifier = Modifier.fillMaxSize(),
            cornerRadius = 16.dp,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xB80E0A18), Color(0xE60E0A18))
                    )
                )
                .padding(10.dp),
        ) {
            Column {
                Text(
                    text = "${track.genre} Mix",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun YouMightLikeRow(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        color = if (isActive) MelodySurfaceElevated else Color.Transparent,
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(
                coverKey = track.coverKey,
                contentDescription = track.title,
                modifier = Modifier.size(54.dp).clip(CircleShape),
                cornerRadius = 27.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isActive) MelodyPurpleBright else Color.White,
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
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .shadow(8.dp, CircleShape, ambientColor = MelodyPurple, spotColor = MelodyMagenta)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(MelodyPurpleBright, MelodyPurple, MelodyMagenta))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** Shared TrackListRow styled for the dark obsidian-violet design system. */
@Composable
fun TrackListRow(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
    subtitleOverride: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(
            coverKey = track.coverKey,
            contentDescription = track.title,
            modifier = Modifier.size(52.dp),
            cornerRadius = 10.dp,
        )
        Spacer(Modifier.width(12.dp))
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
                text = subtitleOverride ?: "${track.artist} • ${formatDuration(track.durationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MelodyTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isActive) MelodyPurple else MelodySurfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
