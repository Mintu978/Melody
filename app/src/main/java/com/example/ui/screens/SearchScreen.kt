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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MelodyCatalog
import com.example.data.Track
import com.example.ui.theme.GenreEskistaEnd
import com.example.ui.theme.GenreEskistaStart
import com.example.ui.theme.GenreHipHopEnd
import com.example.ui.theme.GenreHipHopStart
import com.example.ui.theme.GenreMezmurEnd
import com.example.ui.theme.GenreMezmurStart
import com.example.ui.theme.GenrePopEnd
import com.example.ui.theme.GenrePopStart
import com.example.ui.theme.GenreReggaeEnd
import com.example.ui.theme.GenreReggaeStart
import com.example.ui.theme.GenreTizitaEnd
import com.example.ui.theme.GenreTizitaStart
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

@Composable
fun SearchScreen(
    query: String,
    selectedGenre: String?,
    results: List<Track>,
    currentTrackId: String?,
    onQueryChange: (String) -> Unit,
    onSelectGenre: (String?) -> Unit,
    onPlayTrack: (Track) -> Unit,
    bottomPadding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(
            top = 16.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineMedium,
                color = MelodyTextPrimary,
            )
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Songs, artists, or lyrics...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MelodyTextSecondary) },
                trailingIcon = {
                    if (query.isNotEmpty() || selectedGenre != null) {
                        IconButton(onClick = { onQueryChange(""); onSelectGenre(null) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = MelodyTextSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MelodySurfaceElevated,
                    unfocusedContainerColor = MelodySurfaceElevated,
                    focusedBorderColor = MelodyGreen,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = MelodyTextPrimary,
                    unfocusedTextColor = MelodyTextPrimary,
                ),
                modifier = Modifier.fillMaxWidth().testTag("search_input"),
            )
        }

        item {
            Column {
                Text(
                    text = "Browse All",
                    style = MaterialTheme.typography.titleMedium,
                    color = MelodyTextPrimary,
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MelodyCatalog.genres.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { genre ->
                                val (start, end) = genreGradient(genre)
                                val selected = selectedGenre == genre
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Brush.linearGradient(listOf(start, end)))
                                        .then(
                                            if (selected) Modifier.border(2.dp, MelodyGreen, RoundedCornerShape(12.dp))
                                            else Modifier
                                        )
                                        .clickable { onSelectGenre(genre) }
                                        .padding(14.dp)
                                        .testTag("genre_tile_${genre.lowercase()}"),
                                    contentAlignment = Alignment.BottomStart,
                                ) {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MelodyTextPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = when {
                    selectedGenre != null -> selectedGenre
                    query.isNotBlank() -> "Results"
                    else -> "All Tracks"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MelodyTextPrimary,
            )
        }

        if (results.isEmpty()) {
            item {
                Text(
                    text = "No songs matched \"$query\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MelodyTextSecondary,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            }
        } else {
            itemsIndexed(results, key = { _, t -> t.id }) { index, track ->
                Column {
                    TrackListRow(
                        track = track,
                        isActive = track.id == currentTrackId,
                        onClick = { onPlayTrack(track) },
                    )
                    if (index < results.lastIndex) {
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

private fun genreGradient(genre: String): Pair<Color, Color> = when (genre) {
    "Tizita" -> GenreTizitaStart to GenreTizitaEnd
    "Eskista" -> GenreEskistaStart to GenreEskistaEnd
    "Pop" -> GenrePopStart to GenrePopEnd
    "Hip-Hop" -> GenreHipHopStart to GenreHipHopEnd
    "Mezmur" -> GenreMezmurStart to GenreMezmurEnd
    else -> GenreReggaeStart to GenreReggaeEnd
}
