package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.update.AppUpdateManager
import com.example.update.RemoteReleaseInfo

/**
 * Dialog displaying full details for either a newly installed app version ("What's New")
 * or a newer version published via read-only `app_meta/latest_release` metadata.
 */
@Composable
fun UpdateDetailsDialog(
    release: RemoteReleaseInfo,
    isRemoteAvailableUpdate: Boolean,
    onDismiss: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val context = LocalContext.current
    val hasSafeLink = isRemoteAvailableUpdate && AppUpdateManager.isSafeUpdateUrl(release.updateUrl)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isRemoteAvailableUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.NewReleases,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isRemoteAvailableUpdate) "New Update Available" else "What's New",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink
                )
                Text(
                    text = "${release.versionLabel} · ${release.releaseDate}",
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accentDark
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.accentSoft,
                    border = BorderStroke(1.dp, palette.accentBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = release.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.accentDark,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                Text(
                    text = if (isRemoteAvailableUpdate) {
                        "Update Details"
                    } else {
                        "Included in this installed version:"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink
                )

                release.highlights.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.accent
                        )
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (hasSafeLink) {
                Button(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(release.updateUrl))
                            context.startActivity(intent)
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                    ),
                    modifier = Modifier.testTag("open_update_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Update")
                }
            } else {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                    ),
                    modifier = Modifier.testTag("dismiss_update_details_button")
                ) {
                    Text(if (isRemoteAvailableUpdate) "Close" else "Got It")
                }
            }
        },
        dismissButton = {
            if (hasSafeLink) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_update_details_button")
                ) {
                    Text("Later")
                }
            }
        }
    )
}

/**
 * Compact banner shown in Settings whenever a newer version is published remotely.
 */
@Composable
fun UpdateAvailableBanner(
    remote: RemoteReleaseInfo,
    onViewDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTutorPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.accentSoft,
        border = BorderStroke(1.dp, palette.accentBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("update_available_banner")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = "Update available",
                    tint = palette.accentDark,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "New Version Available: ${remote.versionLabel}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.accentDark
                    )
                    Text(
                        text = "${remote.releaseDate} · ${remote.highlights.firstOrNull().orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary,
                        maxLines = 2
                    )
                }
            }
            OutlinedButton(
                onClick = onViewDetails,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("view_new_update_details_button")
            ) {
                Text("View New Version Details")
            }
        }
    }
}
