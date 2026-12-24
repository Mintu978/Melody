package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DataUiState
import com.example.data.Track
import com.example.data.formatDuration
import com.example.ui.components.CoverArt
import com.example.ui.components.MelodyBrandMark
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import java.util.Calendar

/**
 * Discovery-only Spotify-grade Home screen:
 * Greeting header, Jump Back In, Curated Mixes, and Recent Public Tracks.
 */
@Composable
fun HomeScreen(
    publicTracksState: DataUiState<List<Track>>,
    hasPendingUpdate: Boolean,
    currentTrackId: String?,
    onPlayTrack: (Track) -> Unit,
    onOpenUpdates: () -> Unit,
    bottomPadding: PaddingValues,
) {
    val tracks = (publicTracksState as? DataUiState.Success)?.data.orEmpty()
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF193022), MelodyCanvas, MelodyCanvas)
                )
            ),
        contentPadding = PaddingValues(
            top = 16.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        // Minimal Greeting Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MelodyBrandMark(size = 32.dp)
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MelodyTextPrimary,
                    )
                }
                Box {
                    IconButton(
                        onClick = onOpenUpdates,
                        modifier = Modifier.testTag("home_updates_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Updates and data settings",
                            tint = MelodyTextPrimary,
                        )
                    }
                    if (hasPendingUpdate) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 10.dp)
                                .size(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MelodyGreen),
                        )
                    }
                }
            }
        }

        // Jump Back In (2-column compact cards)
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "Jump Back In",
                    style = MaterialTheme.typography.titleLarge,
                    color = MelodyTextPrimary,
                )
                Spacer(Modifier.height(12.dp))
                val gridTracks = tracks.take(6)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    gridTracks.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { track ->
                                JumpBackInCard(
                                    track = track,
                                    isActive = track.id == currentTrackId,
                                    onClick = { onPlayTrack(track) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Curated Mixes / Charts Carousel
        item {
            Column {
                Text(
                    text = "Curated Mixes",
                    style = MaterialTheme.typography.titleLarge,
                    color = MelodyTextPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(tracks, key = { "mix_${it.id}" }) { track ->
                        CuratedMixCard(
                            track = track,
                            onClick = { onPlayTrack(track) },
                        )
                    }
                }
            }
        }

        // Recent Public Tracks (clean flat list with hairline dividers)
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "Recent Public Tracks",
                    style = MaterialTheme.typography.titleLarge,
                    color = MelodyTextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                tracks.forEachIndexed { index, track ->
                    TrackListRow(
                        track = track,
                        isActive = track.id == currentTrackId,
                        onClick = { onPlayTrack(track) },
                    )
                    if (index < tracks.lastIndex) {
                        HorizontalDivider(
                            color = MelodyDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 64.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JumpBackInCard(
    track: Track,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("jump_card_${track.id}"),
        color = if (isActive) MelodyGreen.copy(alpha = 0.18f) else MelodySurfaceElevated,
        shape = RoundedCornerShape(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverArt(
                coverKey = track.coverKey,
                contentDescription = track.title,
                modifier = Modifier.size(58.dp),
                cornerRadius = 0.dp,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isActive) MelodyGreen else MelodyTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 10.dp),
            )
        }
    }
}

@Composable
private fun CuratedMixCard(
    track: Track,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("trending_card_${track.id}"),
    ) {
        CoverArt(
            coverKey = track.coverKey,
            contentDescription = track.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            cornerRadius = 12.dp,
        )
        Spacer(Modifier.height(10.dp))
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
}

/** Clean flat track row shared across discovery lists with minimal visual weight. */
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
            cornerRadius = 8.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isActive) MelodyGreen else MelodyTextPrimary,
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
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Play ${track.title}",
                tint = if (isActive) MelodyGreen else MelodyTextSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
