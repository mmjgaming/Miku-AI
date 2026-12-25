package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.update.AppUpdateInfo
import com.example.data.update.UpdateDownloadState
import java.util.Locale

private fun formatBytesMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

@Composable
fun TopUpdateBanner(
    updateInfo: AppUpdateInfo?,
    downloadState: UpdateDownloadState,
    language: AppLanguage,
    onUpdateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBn = language == AppLanguage.BN
    AnimatedVisibility(
        visible = updateInfo != null,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        val info = updateInfo ?: return@AnimatedVisibility
        val isDownloading = downloadState is UpdateDownloadState.Downloading
        val pct = if (downloadState is UpdateDownloadState.Downloading && downloadState.progress >= 0f) {
            (downloadState.progress * 100).toInt()
        } else {
            -1
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("top_update_banner"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = "App update available",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isDownloading && pct >= 0 ->
                                    if (isBn) "ডাউনলোড হচ্ছে… $pct%" else "Downloading ${info.latestLabel}… $pct%"
                                isDownloading ->
                                    if (isBn) "ডাউনলোড হচ্ছে…" else "Downloading ${info.latestLabel}…"
                                downloadState is UpdateDownloadState.NeedsInstallPermission ->
                                    if (isBn) "ইনস্টলের অনুমতি দিন" else "Allow install to finish"
                                downloadState is UpdateDownloadState.ReadyToInstall ->
                                    if (isBn) "ইনস্টলের জন্য প্রস্তুত" else "Ready to install ${info.latestLabel}"
                                downloadState is UpdateDownloadState.Installing ->
                                    if (isBn) "আপডেট ইনস্টল হচ্ছে…" else "Installing ${info.latestLabel}…"
                                downloadState is UpdateDownloadState.SignatureMismatch ->
                                    if (isBn) "নতুন কী-তে আপডেট · সমাধান করুন" else "Signature differs · Resolve ${info.latestLabel}"
                                else ->
                                    if (isBn) "নতুন আপডেট এসেছে · ${info.latestLabel}"
                                    else "Update available · ${info.latestLabel}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isBn) "বর্তমান: ${info.currentLabel}"
                            else "Current: ${info.currentLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onUpdateClick,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("top_update_button")
                    ) {
                        Text(
                            text = when {
                                isDownloading -> if (isBn) "দেখুন" else "Progress"
                                downloadState is UpdateDownloadState.Installing ->
                                    if (isBn) "দেখুন" else "Installing"
                                downloadState is UpdateDownloadState.ReadyToInstall ->
                                    if (isBn) "ইনস্টল" else "Install"
                                downloadState is UpdateDownloadState.NeedsInstallPermission ->
                                    if (isBn) "অনুমতি" else "Allow"
                                downloadState is UpdateDownloadState.SignatureMismatch ->
                                    if (isBn) "সমাধান" else "Fix"
                                else -> if (isBn) "আপডেট" else "Update"
                            }
                        )
                    }
                }
                if (downloadState is UpdateDownloadState.Downloading) {
                    if (downloadState.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { downloadState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateDetailsDialog(
    info: AppUpdateInfo,
    downloadState: UpdateDownloadState,
    language: AppLanguage,
    onStartUpdate: () -> Unit,
    onAllowInstallPermission: () -> Unit,
    onInstallNow: () -> Unit,
    onSaveMismatchApk: () -> Unit,
    onUninstallForCleanUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val isBn = language == AppLanguage.BN
    val isDownloading = downloadState is UpdateDownloadState.Downloading
    val clipboard = LocalClipboardManager.current
    var copiedSha by remember(downloadState) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { onDismiss() },
        icon = {
            Icon(
                imageVector = if (downloadState is UpdateDownloadState.ReadyToInstall ||
                    downloadState is UpdateDownloadState.NeedsInstallPermission ||
                    downloadState is UpdateDownloadState.Installing
                ) {
                    Icons.Rounded.InstallMobile
                } else {
                    Icons.Rounded.SystemUpdate
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isBn) "Miku AI ${info.latestLabel} প্রস্তুত"
                else "Miku AI ${info.latestLabel}"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${info.currentLabel} → ${info.latestLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                when (downloadState) {
                    UpdateDownloadState.Idle -> {
                        Text(
                            text = info.releaseNotes.ifBlank {
                                if (isBn) {
                                    "আপডেটটি সরাসরি অ্যাপের ভেতরেই ডাউনলোড ও ইনস্টল হবে।"
                                } else {
                                    "Downloads and installs directly inside Miku AI without opening a browser."
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is UpdateDownloadState.Downloading -> {
                        val sizeText = if (downloadState.totalBytes > 0) {
                            "${formatBytesMb(downloadState.bytesRead)} / ${formatBytesMb(downloadState.totalBytes)}"
                        } else {
                            formatBytesMb(downloadState.bytesRead)
                        }
                        val pctText = if (downloadState.progress >= 0f) {
                            "${(downloadState.progress * 100).toInt()}%"
                        } else {
                            ""
                        }
                        Text(
                            text = if (isBn) "অ্যাপের ভেতরে ডাউনলোড হচ্ছে… $pctText"
                            else "Downloading update inside app… $pctText",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (downloadState.progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { downloadState.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            text = sizeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is UpdateDownloadState.NeedsInstallPermission -> {
                        Text(
                            text = if (isBn) {
                                "আপডেট ডাউনলোড শেষ! শেষ করতে Miku AI থেকে ইনস্টল করার অনুমতি চালু করুন, ফিরে এলেই স্বয়ংক্রিয়ভাবে ইনস্টলার চালু হবে।"
                            } else {
                                "Download complete! Enable \"Install unknown apps\" for Miku AI once—when you return, the installer opens automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        Text(
                            text = if (isBn) {
                                "আপডেট প্রস্তুত! ইনস্টল শেষ করতে নিচের বাটনে ট্যাপ করুন।"
                            } else {
                                "Download verified. Tap Install to finish updating in place."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is UpdateDownloadState.Installing -> {
                        Text(
                            text = if (isBn) {
                                "আপডেট ইনস্টল হচ্ছে… Android নিশ্চিতকরণ পপআপ এলে Update চাপুন।"
                            } else {
                                "Installing APK package… Confirm the Android prompt if it appears."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    is UpdateDownloadState.SignatureMismatch -> {
                        Text(
                            text = if (isBn) {
                                "ডাউনলোড করা APK-এর সিগনেচার ফোনের পুরনো অ্যাপটির সাথে মেলেনি, তাই Android সরাসরি ওভাররাইট করতে দিচ্ছে না। নিচের APK-টি Downloads-এ সেভ করে একবার পুরনো কপিটি আনইনস্টল করুন—এরপরের সব আপডেট আর আনইনস্টল ছাড়াই ইনস্টল হবে।"
                            } else {
                                "Android blocked updating in-place because this phone's installed copy uses a different signing key than ${info.latestLabel}. Save the downloaded APK to Downloads once, uninstall the old copy, and install the saved APK—all future updates will install in-place without uninstalling."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (downloadState.installedSha1.isNotBlank() || downloadState.updateSha1.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (downloadState.installedSha1.isNotBlank()) {
                                        Text(
                                            text = "Installed: ${downloadState.installedSha1}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (downloadState.updateSha1.isNotBlank()) {
                                        Text(
                                            text = "Update:    ${downloadState.updateSha1}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            clipboard.setText(
                                                AnnotatedString(
                                                    "Installed SHA-1: ${downloadState.installedSha1}\nUpdate APK SHA-1: ${downloadState.updateSha1}"
                                                )
                                            )
                                            copiedSha = true
                                        },
                                        modifier = Modifier.testTag("copy_mismatch_sha_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy SHA-1 fingerprints",
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(if (copiedSha) "SHA-1 copied" else "Copy SHA-1s")
                                    }
                                }
                            }
                        }

                        if (!downloadState.savedToDownloadsPath.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DownloadDone,
                                        contentDescription = "Saved APK",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isBn) {
                                            "সেভ হয়েছে: ${downloadState.savedToDownloadsPath}। এবার পুরনো অ্যাপ আনইনস্টল করে ওটা থেকে ইনস্টল করুন।"
                                        } else {
                                            "Saved to ${downloadState.savedToDownloadsPath}. Now uninstall the old copy and tap the saved APK."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = onUninstallForCleanUpdate,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_uninstall_secondary_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (isBn) "আগে পুরনো অ্যাপ আনইনস্টল" else "Uninstall old copy")
                            }
                        }
                    }

                    is UpdateDownloadState.Error -> {
                        Text(
                            text = downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                UpdateDownloadState.Idle -> {
                    Button(
                        onClick = onStartUpdate,
                        modifier = Modifier.testTag("update_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (isBn) "আপডেট করুন" else "Update now")
                    }
                }

                is UpdateDownloadState.Downloading -> {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("update_hide_button")
                    ) {
                        Text(if (isBn) "ব্যাকগ্রাউন্ডে চলুক" else "Hide")
                    }
                }

                is UpdateDownloadState.NeedsInstallPermission -> {
                    Button(
                        onClick = onAllowInstallPermission,
                        modifier = Modifier.testTag("update_allow_install_button")
                    ) {
                        Text(if (isBn) "অনুমতি ও ইনস্টল" else "Allow & Install")
                    }
                }

                is UpdateDownloadState.ReadyToInstall -> {
                    Button(
                        onClick = onInstallNow,
                        modifier = Modifier.testTag("update_install_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (isBn) "ইনস্টল করুন" else "Install now")
                    }
                }

                is UpdateDownloadState.Installing -> {
                    Button(
                        onClick = onInstallNow,
                        modifier = Modifier.testTag("update_reopen_installer_button")
                    ) {
                        Text(if (isBn) "ইনস্টলার খুলুন" else "Open installer")
                    }
                }

                is UpdateDownloadState.SignatureMismatch -> {
                    if (downloadState.savedToDownloadsPath.isNullOrBlank()) {
                        Button(
                            onClick = onSaveMismatchApk,
                            modifier = Modifier.testTag("update_save_downloads_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SaveAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (isBn) "APK সেভ করুন" else "Save APK")
                        }
                    } else {
                        Button(
                            onClick = onUninstallForCleanUpdate,
                            modifier = Modifier.testTag("update_uninstall_primary_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(if (isBn) "পুরনো আনইনস্টল" else "Uninstall old")
                        }
                    }
                }

                is UpdateDownloadState.Error -> {
                    Button(
                        onClick = onStartUpdate,
                        modifier = Modifier.testTag("update_retry_button")
                    ) {
                        Text(if (isBn) "আবার চেষ্টা" else "Retry")
                    }
                }
            }
        },
        dismissButton = {
            if (isDownloading) {
                TextButton(onClick = onCancelDownload) {
                    Text(if (isBn) "বাতিল" else "Cancel")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(if (isBn) "পরে" else "Later")
                }
            }
        }
    )
}
