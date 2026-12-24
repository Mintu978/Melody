package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AppRelease
import com.example.data.NetworkStatus
import com.example.data.UserProfile
import com.example.data.formatBytes
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.MelodyBlack
import com.example.ui.theme.MelodyCyan
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodyRose
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary

@Composable
fun UpdateManagerDialog(
    profile: UserProfile?,
    networkStatus: NetworkStatus,
    latestRelease: AppRelease,
    syncedCommitSha: String,
    updateProgress: Float?,
    onDismiss: () -> Unit,
    onToggleDataSaver: (Boolean, String) -> Unit,
    onApplyPatch: (AppRelease) -> Unit,
    onSignOut: () -> Unit,
) {
    val dataSaver = profile?.dataSaverMode ?: true
    val networkPolicy = profile?.networkPolicy ?: "metered_patch_ok"
    val isSynced = syncedCommitSha == latestRelease.commitSha
    val blockedByWifiPolicy = networkStatus.metered && networkPolicy == "wifi_only"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MelodySurfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (isSynced) Icons.Rounded.CheckCircle else Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = if (isSynced) MelodyGreen else MelodyCyan,
                )
                Text("Commit Updates & Data", color = MelodyTextPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Live Network Indicator
                Surface(color = MelodySurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Wifi, null, tint = if (networkStatus.metered) MelodyCyan else MelodyGreen)
                            Column {
                                Text(networkStatus.transportLabel, style = MaterialTheme.typography.titleSmall, color = MelodyTextPrimary)
                                Text(
                                    text = if (networkStatus.metered) "Metered • Prefer delta patches" else "Unmetered connection",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MelodyTextSecondary,
                                )
                            }
                        }
                    }
                }

                // Verified Commit Release Manifest
                Surface(color = MelodySurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "v${latestRelease.versionName} • commit ${latestRelease.commitSha.take(7)}",
                            fontFamily = JetBrainsMonoFont,
                            color = MelodyCyan,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = "Delta (${latestRelease.patchType}): ${formatBytes(latestRelease.patchSizeBytes)}  vs  Full APK: ${formatBytes(latestRelease.fullSizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MelodyGreen,
                        )
                        Text(
                            text = latestRelease.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MelodyTextSecondary,
                        )
                        Text(
                            text = "SHA-256: ${latestRelease.sha256Hash.take(16)}…",
                            fontFamily = JetBrainsMonoFont,
                            style = MaterialTheme.typography.labelSmall,
                            color = MelodyTextSecondary,
                        )
                    }
                }

                if (updateProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { updateProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = MelodyGreen,
                        )
                        Text(
                            text = "Downloading delta & verifying SHA-256... ${(updateProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MelodyCyan,
                        )
                    }
                } else {
                    Button(
                        onClick = { onApplyPatch(latestRelease) },
                        enabled = !blockedByWifiPolicy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MelodyGreen,
                            contentColor = MelodyBlack,
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().testTag("apply_delta_patch_button"),
                    ) {
                        Text(
                            when {
                                blockedByWifiPolicy -> "Waiting for Wi-Fi"
                                isSynced -> "Re-verify Commit Sync (${syncedCommitSha.take(7)})"
                                else -> "Apply Delta Patch (${formatBytes(latestRelease.patchSizeBytes)})"
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Data-Saver Mode", color = MelodyTextPrimary, style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = dataSaver,
                        onCheckedChange = { onToggleDataSaver(it, networkPolicy) },
                        colors = SwitchDefaults.colors(checkedThumbColor = MelodyBlack, checkedTrackColor = MelodyGreen),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("metered_patch_ok" to "Allow Delta", "wifi_only" to "Wi-Fi Only").forEach { (pol, label) ->
                        FilterChip(
                            selected = networkPolicy == pol,
                            onClick = { onToggleDataSaver(dataSaver, pol) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MelodyCyan,
                                selectedLabelColor = MelodyBlack,
                                containerColor = MelodySurface,
                                labelColor = MelodyTextPrimary,
                            ),
                            border = null,
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = MelodyRose)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign out", color = MelodyRose)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = MelodyGreen)
            }
        },
    )
}
