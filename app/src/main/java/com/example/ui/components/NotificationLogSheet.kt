package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.TimeZoneCatalog
import com.example.notifications.NotificationLogEntry
import com.example.notifications.NotificationLogType
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LOG_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM, h:mm:ss a", Locale.US)

/**
 * Top-bar bell icon button displaying a subtle unread badge when reminders or alarms have fired.
 */
@Composable
fun NotificationBellButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalTutorPalette.current
    IconButton(
        onClick = onClick,
        modifier = modifier.testTag("open_notifications_log_button")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (unreadCount > 0) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                contentDescription = stringResource(R.string.cd_notifications_log),
                tint = if (unreadCount > 0) palette.accent else palette.ink
            )
            if (unreadCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(palette.danger)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        lineHeight = 9.sp
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationLogDialog(
    entries: List<NotificationLogEntry>,
    onDismiss: () -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit
) {
    val palette = LocalTutorPalette.current
    var selectedType by remember { mutableStateOf<NotificationLogType?>(null) }

    val filtered = remember(entries, selectedType) {
        if (selectedType == null) entries else entries.filter { it.type == selectedType }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.label_notifications_log),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.ink
                    )
                    Text(
                        text = "Reminders, alarms & sync alerts (${entries.size})",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted
                    )
                }
                if (entries.isNotEmpty()) {
                    Row {
                        IconButton(
                            onClick = onMarkAllRead,
                            modifier = Modifier.testTag("notifications_mark_all_read_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = "Mark all read",
                                tint = palette.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onClearAll,
                            modifier = Modifier.testTag("notifications_clear_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear notification log",
                                tint = palette.danger,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedType == null,
                            onClick = { selectedType = null },
                            label = { Text("All (${entries.size})") }
                        )
                    }
                    NotificationLogType.entries.forEach { t ->
                        val count = entries.count { it.type == t }
                        item(key = t.name) {
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text("${t.label} ($count)") }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.background,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsNone,
                                contentDescription = null,
                                tint = palette.inkMuted,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = "No notifications logged yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            Text(
                                text = "Whenever a session reminder, alarm, or sync alert pops up, it will appear here with the exact pop-up time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(filtered, key = { it.id }) { entry ->
                            NotificationLogRow(entry = entry)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun NotificationLogRow(entry: NotificationLogEntry) {
    val palette = LocalTutorPalette.current
    val typeAccent = when (entry.type) {
        NotificationLogType.ALARM -> palette.danger
        NotificationLogType.REMINDER -> palette.accent
        NotificationLogType.SYNC -> palette.availableDark
    }
    val typeIcon = when (entry.type) {
        NotificationLogType.ALARM -> Icons.Rounded.Alarm
        NotificationLogType.REMINDER -> Icons.Rounded.NotificationsActive
        NotificationLogType.SYNC -> Icons.Rounded.Sync
    }
    val timeLabel = remember(entry.timestampMs) {
        Instant.ofEpochMilli(entry.timestampMs)
            .atZone(TimeZoneCatalog.IST_ZONE)
            .format(LOG_TIME_FORMATTER) + " IST"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (!entry.isRead) palette.accentSoft.copy(alpha = 0.65f) else palette.background,
        border = BorderStroke(1.dp, if (!entry.isRead) palette.accentBorder else palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = null,
                        tint = typeAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = entry.type.label.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = typeAccent
                    )
                    if (!entry.isRead) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.danger)
                        )
                    }
                }
                Text(
                    text = timeLabel,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    color = palette.inkMuted
                )
            }

            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (entry.body.isNotBlank()) {
                Text(
                    text = entry.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
            }

            if (entry.companyName.isNotBlank() || entry.tutorTimeText.isNotBlank() || entry.studentTimeText.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (entry.companyName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.border)
                        ) {
                            Text(
                                text = entry.companyName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = palette.ink,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (entry.studentTimeText.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = palette.accentDark,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = entry.studentTimeText,
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = palette.accentDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
