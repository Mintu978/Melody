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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AMHARIC_SONG_CATEGORIES
import com.example.data.DEFAULT_ETHIOPIAN_CHANNELS
import com.example.data.DEFAULT_ETHIOPIAN_PLAYLISTS
import com.example.data.ImportRunStatus
import com.example.data.MELODY_ADMIN_EMAIL
import com.example.data.YouTubeImportState
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyAmber
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodyGreenSoft
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodyRose
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import com.example.ui.theme.MelodyTextTertiary

/**
 * Built-in one-click Admin Importer (`/admin` equivalent inside the native Android app).
 * Runs client-side YouTube Data API v3 (`channels.list` + `playlistItems.list`, NO `search.list`)
 * directly into Firestore `songs/{youtubeId}` in 500-document write batches.
 */
@Composable
fun AdminImporterScreen(
    userEmail: String?,
    savedApiKey: String,
    savedExtraChannels: String,
    importState: YouTubeImportState,
    loadedSongsCount: Int,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onSaveExtraChannels: (String) -> Unit,
    onStartSync: (apiKey: String, extraChannelsRaw: String, enrichDurations: Boolean) -> Unit,
    onTogglePause: () -> Unit,
    onStopSync: () -> Unit,
    onAddSingleLink: (urlOrId: String, category: String) -> Unit,
    bottomPadding: PaddingValues,
) {
    val isAdmin = userEmail.equals(MELODY_ADMIN_EMAIL, ignoreCase = true)
    var apiKeyDraft by remember(savedApiKey) { mutableStateOf(savedApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var extraChannelsDraft by remember(savedExtraChannels) { mutableStateOf(savedExtraChannels) }
    var enrichDurations by remember { mutableStateOf(true) }
    var singleLinkDraft by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("New Releases") }
    val selectableCategories = remember { AMHARIC_SONG_CATEGORIES.filter { it != "All" } }

    val isRunning = importState.status == ImportRunStatus.RUNNING
    val isPaused = importState.status == ImportRunStatus.PAUSED
    val isActive = isRunning || isPaused

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MelodyCanvas),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 14.dp,
            bottom = bottomPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MelodyGreenSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = "Admin Importer",
                        tint = MelodyGreen,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Admin Importer",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                    )
                    Text(
                        text = "Zero-backend YouTube → Firestore sync • $loadedSongsCount loaded",
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                    )
                }
            }
        }

        // Auth & Firestore write rule status card
        item {
            val statusColor = if (isAdmin) MelodyGreen else MelodyAmber
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MelodySurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (isAdmin) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAdmin) "Admin Write Access Verified" else "Read-Only Account",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MelodyTextPrimary,
                        )
                        Text(
                            text = if (isAdmin) {
                                "Signed in as ${userEmail.orEmpty()}. Firestore songs writes enabled."
                            } else {
                                "Signed in as ${userEmail ?: "unknown"}. Firestore rules allow song writes only for $MELODY_ADMIN_EMAIL."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MelodyTextSecondary,
                        )
                    }
                }
            }
        }

        // Quick 1-Click Add Single YouTube Link
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MelodySurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MelodyDivider, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.AddLink, null, tint = MelodyGreen, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Add Single YouTube Link",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MelodyTextPrimary,
                        )
                    }
                    Text(
                        text = "Paste any YouTube watch, share, Shorts link, or video ID. Works with or without an API key (uses oEmbed fallback).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                    )

                    OutlinedTextField(
                        value = singleLinkDraft,
                        onValueChange = { singleLinkDraft = it },
                        placeholder = { Text("https://youtu.be/... or video ID") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_single_url_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = darkFieldColors(),
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selectableCategories, key = { "single_cat_$it" }) { cat ->
                            val selected = cat == selectedCategory
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) MelodyGreen else MelodySurfaceElevated)
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cat,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MelodyOnPrimary else MelodyTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val link = singleLinkDraft.trim()
                            if (link.isNotEmpty()) {
                                onAddSingleLink(link, selectedCategory)
                                singleLinkDraft = ""
                            }
                        },
                        enabled = !importState.singleAddBusy && singleLinkDraft.isNotBlank(),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MelodyGreen,
                            contentColor = MelodyOnPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_add_single_button"),
                    ) {
                        if (importState.singleAddBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MelodyOnPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Adding Song...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.AddLink, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Add Song to Firestore", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Automated 10,000 Song Channel Sync Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MelodySurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MelodyDivider, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.CloudSync, null, tint = MelodyGreen, modifier = Modifier.size(20.dp))
                        Text(
                            text = "YouTube Data API v3 Key",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MelodyTextPrimary,
                        )
                    }
                    Text(
                        text = "Stored only on your device (never uploaded or hardcoded). Uses channels.list + playlistItems.list (1 quota unit per 50 videos — never search.list).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MelodyTextSecondary,
                    )

                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        placeholder = { Text("Paste YouTube Data API v3 Key") },
                        leadingIcon = { Icon(Icons.Rounded.Key, null, tint = MelodyTextSecondary) },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showApiKey = !showApiKey },
                                    modifier = Modifier.testTag("admin_toggle_api_key_visibility"),
                                ) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                                        tint = MelodyTextSecondary,
                                    )
                                }
                                if (apiKeyDraft.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            apiKeyDraft = ""
                                            onClearApiKey()
                                        },
                                        modifier = Modifier.testTag("admin_clear_api_key"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Clear API key",
                                            tint = MelodyRose,
                                        )
                                    }
                                }
                            }
                        },
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_api_key_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = darkFieldColors(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (savedApiKey.isNotBlank()) "Key saved locally" else "No key saved yet",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (savedApiKey.isNotBlank()) MelodyGreen else MelodyTextTertiary,
                        )
                        TextButton(
                            onClick = { onSaveApiKey(apiKeyDraft) },
                            enabled = apiKeyDraft.trim() != savedApiKey.trim(),
                            modifier = Modifier.height(48.dp).testTag("admin_save_key_button"),
                        ) {
                            Text("Save Key", color = MelodyGreen, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedTextField(
                        value = extraChannelsDraft,
                        onValueChange = { extraChannelsDraft = it },
                        label = { Text("Extra channels (optional, comma-separated)") },
                        placeholder = { Text("@ChannelHandle, UC...") },
                        singleLine = false,
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_extra_channels_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = darkFieldColors(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fetch duration & tags",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MelodyTextPrimary,
                            )
                            Text(
                                text = "Adds +1 quota unit per 50 videos via videos.list",
                                style = MaterialTheme.typography.labelSmall,
                                color = MelodyTextSecondary,
                            )
                        }
                        Switch(
                            checked = enrichDurations,
                            onCheckedChange = { enrichDurations = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MelodyOnPrimary,
                                checkedTrackColor = MelodyGreen,
                            ),
                            modifier = Modifier.testTag("admin_enrich_switch"),
                        )
                    }

                    Text(
                        text = "Built-in sources: ${DEFAULT_ETHIOPIAN_PLAYLISTS.size} playlists + ${DEFAULT_ETHIOPIAN_CHANNELS.size} channels (uses quota-safe playlistItems.list)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MelodyTextTertiary,
                    )

                    // Primary Sync button
                    Button(
                        onClick = {
                            onSaveApiKey(apiKeyDraft)
                            onSaveExtraChannels(extraChannelsDraft)
                            onStartSync(apiKeyDraft.trim(), extraChannelsDraft.trim(), enrichDurations)
                        },
                        enabled = !isActive && apiKeyDraft.trim().isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MelodyGreen,
                            contentColor = MelodyOnPrimary,
                            disabledContainerColor = MelodySurfaceElevated,
                            disabledContentColor = MelodyTextTertiary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("admin_sync_button"),
                    ) {
                        Icon(Icons.Rounded.CloudSync, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Sync 10,000 Amharic Songs from YouTube",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (isActive) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onTogglePause,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("admin_pause_resume_button"),
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (isPaused) "Resume" else "Pause",
                                    tint = MelodyGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isPaused) "Resume" else "Pause",
                                    color = MelodyGreen,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            OutlinedButton(
                                onClick = onStopSync,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("admin_stop_button"),
                            ) {
                                Icon(Icons.Rounded.Stop, "Stop", tint = MelodyRose, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stop", color = MelodyRose, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Real-Time Progress & Rolling Logs Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MelodySurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MelodyDivider, RoundedCornerShape(18.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Sync Progress",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MelodyTextPrimary,
                        )
                        Text(
                            text = "${importState.docsSaved} / ${importState.targetCount}",
                            fontFamily = JetBrainsMonoFont,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MelodyGreen,
                        )
                    }

                    LinearProgressIndicator(
                        progress = { importState.progressFraction },
                        color = MelodyGreen,
                        trackColor = MelodySurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )

                    Text(
                        text = importState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (importState.status) {
                            ImportRunStatus.ERROR -> MelodyRose
                            ImportRunStatus.QUOTA_EXCEEDED -> MelodyAmber
                            ImportRunStatus.COMPLETED -> MelodyGreen
                            else -> MelodyTextSecondary
                        },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricPill("Fetched", importState.songsFetched.toString(), Modifier.weight(1f))
                        MetricPill("Batches", importState.batchesCommitted.toString(), Modifier.weight(1f))
                        MetricPill("Quota Est.", importState.estimatedQuotaUnits.toString(), Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricPill(
                            label = "Channel",
                            value = importState.currentChannel.ifBlank { "Idle" },
                            modifier = Modifier.weight(1.6f),
                        )
                        MetricPill("Dupes", importState.duplicatesSkipped.toString(), Modifier.weight(1f))
                    }

                    if (importState.logs.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MelodyCanvas)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            importState.logs.takeLast(12).forEach { line ->
                                Text(
                                    text = line,
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    color = when {
                                        line.contains("Error", ignoreCase = true) || line.contains("[HTTP") -> MelodyRose
                                        line.contains("[Quota]") -> MelodyAmber
                                        line.startsWith("Saved") || line.contains("complete", ignoreCase = true) -> MelodyGreen
                                        else -> MelodyTextSecondary
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Spark Plan note
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Info, null, tint = MelodyTextTertiary, modifier = Modifier.size(16.dp))
                Text(
                    text = "Free Spark Plan note: Home fetches 20 songs per page to minimize Firestore reads. Each sync writes batches of up to 500 documents with merge deduplication (~200–400 YouTube quota units per 10,000 songs without search.list).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MelodyTextTertiary,
                )
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MelodySurfaceElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MelodyTextTertiary,
            maxLines = 1,
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFont,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MelodyTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MelodyTextPrimary,
    unfocusedTextColor = MelodyTextPrimary,
    focusedBorderColor = MelodyGreen,
    unfocusedBorderColor = MelodyDivider,
    focusedContainerColor = MelodyCanvas,
    unfocusedContainerColor = MelodyCanvas,
    cursorColor = MelodyGreen,
    focusedLabelColor = MelodyGreen,
    unfocusedLabelColor = MelodyTextSecondary,
    focusedPlaceholderColor = MelodyTextTertiary,
    unfocusedPlaceholderColor = MelodyTextTertiary,
)
