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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AMHARIC_SONG_CATEGORIES
import com.example.data.DataUiState
import com.example.data.Track
import com.example.data.formatDuration
import com.example.ui.components.CoverArt
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyCrimson
import com.example.ui.theme.MelodyCrimsonSoft
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

private enum class ListeningSectionTab(val label: String) {
    OVERVIEW("Overview"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTIST("Artist"),
}

private val HomeGenreChips = AMHARIC_SONG_CATEGORIES

/**
 * Spotify-style Dark "Listening" Home Screen with paginated Firestore Amharic categories,
 * fast loading (20 songs per page for free Spark Plan), and crisp dark cards.
 */
@Composable
fun HomeScreen(
    publicTracksState: DataUiState<List<Track>>,
    userDisplayName: String,
    userPhotoUrl: String?,
    hasPendingUpdate: Boolean,
    currentTrackId: String?,
    selectedCategory: String = "All",
    hasMoreSongs: Boolean = false,
    isLoadingSongsPage: Boolean = false,
    onSelectCategory: (String) -> Unit = {},
    onLoadMoreSongs: () -> Unit = {},
    onPlayTrack: (Track) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenProfile: () -> Unit,
    bottomPadding: PaddingValues,
) {
    val tracks = (publicTracksState as? DataUiState.Success)?.data.orEmpty()
    var activeTab by remember { mutableStateOf(ListeningSectionTab.OVERVIEW) }
    val selectedGenre = selectedCategory

    val filteredTracks = remember(tracks, selectedGenre) {
        if (selectedGenre == "All") tracks
        else {
            tracks.filter {
                it.genre.equals(selectedGenre, ignoreCase = true) ||
                    it.language.equals(selectedGenre, ignoreCase = true) ||
                    it.genre.contains(selectedGenre, ignoreCase = true)
            }.ifEmpty { tracks }
        }
    }

    val artistEntries = remember(tracks) {
        tracks.groupBy { it.artist }
            .entries
            .map { (name, list) -> Triple(name, list.first().coverKey, list.size) }
            .take(16)
    }

    val albumEntries = remember(filteredTracks) {
        filteredTracks.groupBy { it.albumName?.takeIf { album -> album.isNotBlank() } ?: it.title }
            .entries
            .map { (album, list) -> album to list }
            .take(12)
    }

    val initialChar = remember(userDisplayName) {
        userDisplayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "M"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header: "Listening" + Bell + Avatar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Listening",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MelodyTextPrimary,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box {
                        IconButton(
                            onClick = onOpenUpdates,
                            modifier = Modifier.testTag("home_notifications_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Updates",
                                tint = MelodyTextPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        if (hasPendingUpdate) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 11.dp, end = 11.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MelodyCrimson),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenProfile)
                            .testTag("home_profile_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!userPhotoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = userPhotoUrl,
                                contentDescription = "$userDisplayName profile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .border(1.5.dp, MelodyCrimson.copy(alpha = 0.35f), CircleShape),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(MelodyCrimsonSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = initialChar,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MelodyCrimson,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pill White Search Bar ("Search Music") + Creator Studio Filter button
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = Color(0x14000000),
                            spotColor = Color(0x14000000),
                        )
                        .clip(RoundedCornerShape(24.dp))
                        .background(MelodySurface)
                        .clickable(onClick = onOpenSearch)
                        .padding(horizontal = 18.dp)
                        .testTag("home_search_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = MelodyTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Search Music",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MelodyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(16.dp),
                            ambientColor = Color(0x14000000),
                            spotColor = Color(0x14000000),
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(MelodySurface)
                        .clickable(onClick = onOpenStudio)
                        .testTag("home_filter_studio_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Open Creator Studio",
                        tint = MelodyCrimson,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Clean Text Underline Tabs: Overview | Songs | Albums | Artist
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ListeningSectionTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { activeTab = tab }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("home_tab_${tab.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MelodyTextPrimary else MelodyTextSecondary,
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (selected) MelodyCrimson else Color.Transparent),
                        )
                    }
                }
            }
        }

        // Genre Filter Chips (All, Amharic, Tizita, Eskista...)
        if (activeTab == ListeningSectionTab.OVERVIEW || activeTab == ListeningSectionTab.SONGS) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(HomeGenreChips, key = { "cat_$it" }) { genre ->
                        val isSelected = selectedGenre == genre
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(if (isSelected) MelodyCrimson else MelodySurface)
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) MelodyCrimson else MelodyDivider,
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable { onSelectCategory(genre) }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag("home_chip_${genre.lowercase().replace(" ", "_")}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = genre,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MelodyOnPrimary else MelodyTextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        when (activeTab) {
            ListeningSectionTab.OVERVIEW -> {
                // Featured Horizontal White Cards (matching image_f295501e.png Listening Overview)
                if (filteredTracks.isNotEmpty()) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(filteredTracks.take(10), key = { "card_${it.id}" }) { track ->
                                LightFeaturedTrackCard(
                                    track = track,
                                    onPlay = { onPlayTrack(track) },
                                    onOpenArtist = { onOpenArtist(track.artist) },
                                )
                            }
                        }
                    }
                }

                // "Playlist" + "View all" + crisp track rows
                if (filteredTracks.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Playlist",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MelodyTextPrimary,
                                )
                                Text(
                                    text = "View all",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MelodyCrimson,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { activeTab = ListeningSectionTab.SONGS }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                filteredTracks.take(24).forEach { track ->
                                    LightPlaylistSongRow(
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

            ListeningSectionTab.SONGS -> {
                item {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (selectedGenre == "All") "All Songs" else "$selectedGenre Songs",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MelodyTextPrimary,
                            )
                            Text(
                                text = "${filteredTracks.size} tracks",
                                style = MaterialTheme.typography.labelMedium,
                                color = MelodyTextSecondary,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filteredTracks.forEach { track ->
                                LightPlaylistSongRow(
                                    track = track,
                                    isActive = track.id == currentTrackId,
                                    onClick = { onPlayTrack(track) },
                                )
                            }
                        }
                        if (hasMoreSongs || isLoadingSongsPage) {
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(
                                onClick = onLoadMoreSongs,
                                enabled = !isLoadingSongsPage,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MelodyCrimson),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("home_load_more_songs_button"),
                            ) {
                                if (isLoadingSongsPage) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MelodyCrimson,
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Loading 20 more...")
                                } else {
                                    Text("Load More (20 songs)", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            ListeningSectionTab.ALBUMS -> {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        albumEntries.forEach { (albumName, albumTracks) ->
                            val first = albumTracks.first()
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(
                                        elevation = 8.dp,
                                        shape = RoundedCornerShape(18.dp),
                                        ambientColor = Color(0x14000000),
                                        spotColor = Color(0x14000000),
                                    )
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onPlayTrack(first) },
                                color = MelodySurface,
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                Column {
                                    CoverArt(
                                        coverKey = first.coverKey,
                                        contentDescription = albumName,
                                        modifier = Modifier.fillMaxWidth().height(172.dp),
                                        cornerRadius = 0.dp,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = albumName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MelodyTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${first.artist} • ${albumTracks.size} ${if (albumTracks.size == 1) "Song" else "Songs"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MelodyTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.Favorite,
                                            contentDescription = "Featured album",
                                            tint = MelodyCrimson,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ListeningSectionTab.ARTIST -> {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Ethiopian & Global Artists",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MelodyTextPrimary,
                        )
                        artistEntries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { (artistName, coverKey, songCount) ->
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .shadow(
                                                elevation = 6.dp,
                                                shape = RoundedCornerShape(18.dp),
                                                ambientColor = Color(0x14000000),
                                                spotColor = Color(0x14000000),
                                            )
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { onOpenArtist(artistName) }
                                            .testTag("artist_avatar_${artistName.lowercase().replace(" ", "_")}"),
                                        color = MelodySurface,
                                        shape = RoundedCornerShape(18.dp),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            CoverArt(
                                                coverKey = coverKey,
                                                contentDescription = artistName,
                                                modifier = Modifier.size(84.dp).clip(CircleShape),
                                                cornerRadius = 42.dp,
                                            )
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                text = artistName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MelodyTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                            Text(
                                                text = "$songCount ${if (songCount == 1) "Song" else "Songs"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MelodyTextSecondary,
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightFeaturedTrackCard(
    track: Track,
    onPlay: () -> Unit,
    onOpenArtist: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .width(164.dp)
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(18.dp),
                ambientColor = Color(0x15000000),
                spotColor = Color(0x15000000),
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPlay)
            .testTag("recent_card_${track.id}"),
        color = MelodySurface,
        shape = RoundedCornerShape(18.dp),
    ) {
        Column {
            CoverArt(
                coverKey = track.coverKey,
                contentDescription = track.title,
                modifier = Modifier.fillMaxWidth().height(150.dp),
                cornerRadius = 0.dp,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenArtist),
                ) {
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MelodyTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = MelodyCrimson,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun LightPlaylistSongRow(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isActive) 8.dp else 3.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = Color(0x10000000),
                spotColor = Color(0x10000000),
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = if (isActive) MelodyCrimsonSoft else MelodySurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(
                coverKey = track.coverKey,
                contentDescription = track.title,
                modifier = Modifier.size(50.dp),
                cornerRadius = 12.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.artist.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) MelodyCrimson else MelodyTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isActive) MelodyCrimson else MelodyTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            if (isActive) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "Playing",
                    tint = MelodyCrimson,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = formatDuration(track.durationMs),
                fontFamily = JetBrainsMonoFont,
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive) MelodyCrimson else MelodyTextSecondary,
            )
        }
    }
}

/** Shared TrackListRow styled for the Light Alabaster & Scarlet design system. */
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
                    .background(if (isActive) MelodyCrimson else MelodySurfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = if (isActive) MelodyOnPrimary else MelodyTextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
