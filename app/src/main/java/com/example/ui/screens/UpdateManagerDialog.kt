package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppRelease
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyCoralGlow
import com.example.ui.theme.MelodyCrimson
import com.example.ui.theme.MelodyOnPrimary
import com.example.ui.theme.MelodyDivider
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

/**
 * Minimal Settings Gear Update Dialog:
 * Shows only the New Update, a very short description, and a download button
 * that runs over any active connection (no sign out, no data-saver toggle, no Wi-Fi status).
 */
@Composable
fun UpdateManagerDialog(
    latestRelease: AppRelease,
    syncedCommitSha: String,
    updateProgress: Float?,
    onDismiss: () -> Unit,
    onApplyPatch: (AppRelease) -> Unit,
) {
    val isSynced = syncedCommitSha == latestRelease.commitSha
    val shortDescription = latestRelease.releaseNotes
        .lineSequence()
        .firstOrNull { it.isNotBlank() }
        ?.take(96)
        ?: "Fresh light scarlet UI, artist pages, and Amharic catalog streaming."

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MelodySurface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(MelodyCrimson, MelodyCoralGlow))
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isSynced) Icons.Rounded.CheckCircle else Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MelodyOnPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column {
                    Text(
                        text = "New Update",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MelodyTextPrimary,
                    )
                    Text(
                        text = "v${latestRelease.versionName} • ${latestRelease.commitSha.take(7)}",
                        fontFamily = JetBrainsMonoFont,
                        style = MaterialTheme.typography.labelSmall,
                        color = MelodyCrimson,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MelodyCanvas)
                    .border(0.75.dp, MelodyDivider, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = shortDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MelodyTextSecondary,
                )

                if (updateProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { updateProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = MelodyCrimson,
                            trackColor = MelodySurfaceElevated,
                        )
                        Text(
                            text = "Downloading update… ${(updateProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MelodyCrimson,
                        )
                    }
                } else {
                    Button(
                        onClick = { onApplyPatch(latestRelease) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MelodyCrimson,
                            contentColor = MelodyOnPrimary,
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("apply_delta_patch_button"),
                    ) {
                        Text(
                            text = if (isSynced) "Up to date — Reinstall" else "Download Update",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MelodyTextSecondary)
            }
        },
    )
}
