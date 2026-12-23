package com.example.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SystemUpdate
import com.example.domain.TimeZoneCatalog
import com.example.model.AppReleaseInfo
import com.example.model.AppThemeId
import com.example.model.CalendarLinkConfig
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.TutorSettings
import com.example.notifications.AlarmToneOption
import com.example.notifications.FirstClassAlarmManager
import com.example.notifications.ReminderScheduler
import com.example.ui.components.UpdateAvailableBanner
import com.example.update.RemoteReleaseInfo
import com.example.notifications.ReminderToneOption
import com.example.sync.CalendarBackgroundSyncScheduler
import com.example.ui.components.MandanaStampStrip
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.paletteForTheme
import com.example.ui.theme.parseHexColor
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ThemeSelectorCard(
    selectedThemeId: AppThemeId,
    onSelectTheme: (AppThemeId) -> Unit
) {
    val palette = LocalTutorPalette.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "App Theme & Mandana Style",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink
                )
                Text(
                    text = "Clean stamp & Mandana borders with light and OLED dark themes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )
            }

            val rows = AppThemeId.entries.chunked(2)
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { themeId ->
                        val preview = paletteForTheme(themeId)
                        val isChosen = themeId == selectedThemeId
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_option_${themeId.name.lowercase()}"),
                            onClick = { onSelectTheme(themeId) },
                            shape = RoundedCornerShape(14.dp),
                            color = preview.surface,
                            border = BorderStroke(
                                width = if (isChosen) 2.dp else 1.dp,
                                color = if (isChosen) preview.accent else preview.border
                            )
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(preview.accent)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(preview.available)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(preview.mandanaGold)
                                        )
                                    }
                                    if (isChosen) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected theme",
                                            tint = preview.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                MandanaStampStrip(
                                    height = 10.dp,
                                    patternColor = preview.mandanaPattern,
                                    dotColor = preview.mandanaGold.copy(alpha = 0.65f)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = themeId.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = preview.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = themeId.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = preview.inkMuted,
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderSettingsCard(
    settings: TutorSettings,
    onUpdateReminder: (enabled: Boolean, minutesBefore: Int, toneUri: String, toneTitle: String) -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalTutorPalette.current
    val context = LocalContext.current

    var customMinutesText by remember(settings.reminderMinutesBefore) {
        mutableStateOf(settings.reminderMinutesBefore.toString())
    }
    var showSuggestedTonesDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onUpdateReminder(
                true,
                settings.reminderMinutesBefore,
                settings.reminderToneUri,
                settings.reminderToneTitle
            )
            onNotify("Heads-up push reminders enabled!")
        } else {
            onNotify("Allow notification permission to receive WhatsApp-style top alerts.")
        }
    }

    val systemTonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            val uriStr = pickedUri?.toString() ?: ""
            val title = ReminderScheduler.resolveToneTitle(context, pickedUri)
            onUpdateReminder(
                settings.reminderEnabled,
                settings.reminderMinutesBefore,
                uriStr,
                title
            )
            onNotify("Reminder tone set to $title")
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Push Reminders & Tunes",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.ink
                        )
                        Text(
                            text = "WhatsApp-style top heads-up alerts before each class.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    }
                }
                Switch(
                    checked = settings.reminderEnabled,
                    onCheckedChange = { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !ReminderScheduler.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onUpdateReminder(
                                enable,
                                settings.reminderMinutesBefore,
                                settings.reminderToneUri,
                                settings.reminderToneTitle
                            )
                        }
                    },
                    modifier = Modifier.testTag("reminder_enabled_switch")
                )
            }

            val osNotificationsEnabled = ReminderScheduler.areNotificationsEnabledInOs(context)
            if (settings.reminderEnabled && !osNotificationsEnabled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.conflictSoft,
                    border = BorderStroke(1.dp, palette.conflictBorder),
                    modifier = Modifier.fillMaxWidth()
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
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.conflict,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Notifications are blocked in Android",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                        }
                        Text(
                            text = "Allow notifications so class reminders and background sync alerts appear as top banners.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !ReminderScheduler.hasNotificationPermission(context)
                            ) {
                                Button(
                                    onClick = {
                                        notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("enable_notifications_permission_button")
                                ) {
                                    Text("Allow Permission")
                                }
                            }
                            OutlinedButton(
                                onClick = { ReminderScheduler.openAppNotificationSettings(context) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("open_os_notification_settings_button")
                            ) {
                                Text("Android Settings")
                            }
                        }
                    }
                }
            }

            if (settings.reminderEnabled) {
                // Lead Time Presets + Custom Input
                Text(
                    text = "Remind Me Before Session",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.inkSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 10, 15, 30).forEach { mins ->
                        FilterChip(
                            selected = settings.reminderMinutesBefore == mins,
                            onClick = {
                                customMinutesText = mins.toString()
                                onUpdateReminder(
                                    true,
                                    mins,
                                    settings.reminderToneUri,
                                    settings.reminderToneTitle
                                )
                            },
                            label = { Text("$mins min") },
                            modifier = Modifier.testTag("reminder_preset_$mins")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customMinutesText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(3)
                            customMinutesText = digits
                        },
                        label = { Text("Custom minutes (1–180)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reminder_custom_minutes_input")
                    )
                    Button(
                        onClick = {
                            val parsed = customMinutesText.toIntOrNull()?.coerceIn(1, 180) ?: 5
                            customMinutesText = parsed.toString()
                            onUpdateReminder(
                                true,
                                parsed,
                                settings.reminderToneUri,
                                settings.reminderToneTitle
                            )
                            onNotify("Reminder lead time updated to $parsed min")
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("apply_custom_minutes_button")
                    ) {
                        Text("Apply")
                    }
                }

                // Current Tone Display + Suggested & Custom Pickers
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.background,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Alert Tone",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.inkMuted
                                )
                                Text(
                                    text = settings.reminderToneTitle.ifBlank { "Default Notification" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.ink
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showSuggestedTonesDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("suggested_tones_button")
                            ) {
                                Text("Suggested Tunes", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Reminder Tone")
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                        if (settings.reminderToneUri.isNotBlank()) {
                                            putExtra(
                                                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                                Uri.parse(settings.reminderToneUri)
                                            )
                                        }
                                    }
                                    systemTonePickerLauncher.launch(pickerIntent)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_tone_picker_button")
                            ) {
                                Text("Custom Tone", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Test instant & 5-second timed exact-alarm WhatsApp-style top notifications
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !ReminderScheduler.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val sent = ReminderScheduler.sendTestHeadsUpNotification(context, settings)
                                onNotify(
                                    if (sent) "Heads-up preview sent! Check top of screen."
                                    else "Please enable notifications for Tutor Calendar in Android Settings."
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_heads_up_alert_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Test Now", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !ReminderScheduler.hasNotificationPermission(context)
                            ) {
                                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val scheduled = ReminderScheduler.scheduleTimedTestNotification(context, settings, delaySeconds = 5)
                                onNotify(
                                    if (scheduled) "Exact alarm set! Close app or wait 5s for top alert."
                                    else "Enable notification permission to test timed alarm."
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_timed_alarm_button")
                    ) {
                        Text("Test Alarm (5s)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (showSuggestedTonesDialog) {
        SuggestedTonesDialog(
            currentToneUri = settings.reminderToneUri,
            onDismiss = {
                ReminderScheduler.stopTonePreview()
                showSuggestedTonesDialog = false
            },
            onSelectTone = { tone ->
                ReminderScheduler.stopTonePreview()
                onUpdateReminder(
                    settings.reminderEnabled,
                    settings.reminderMinutesBefore,
                    tone.uriString,
                    tone.title
                )
                onNotify("Reminder tune set to ${tone.title}")
                showSuggestedTonesDialog = false
            }
        )
    }
}

@Composable
private fun SuggestedTonesDialog(
    currentToneUri: String,
    onDismiss: () -> Unit,
    onSelectTone: (ReminderToneOption) -> Unit
) {
    val context = LocalContext.current
    val palette = LocalTutorPalette.current
    val tones = remember(context) { ReminderScheduler.loadSuggestedTones(context) }
    var playingUri by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { ReminderScheduler.stopTonePreview() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Suggested Notification Tunes") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (tones.isEmpty()) {
                    Text(
                        text = "No device notification tones found. Use Custom Tone or system default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted
                    )
                } else {
                    tones.forEach { tone ->
                        val isSelected = tone.uriString == currentToneUri ||
                            (currentToneUri.isBlank() && tone.title == "Default Notification")
                        val isPlaying = playingUri == tone.uriString
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) palette.accentSoft else palette.background,
                            border = BorderStroke(1.dp, if (isSelected) palette.accent else palette.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTone(tone) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = tone.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (isPlaying) {
                                            ReminderScheduler.stopTonePreview()
                                            playingUri = null
                                        } else {
                                            ReminderScheduler.previewTone(context, tone.uriString)
                                            playingUri = tone.uriString
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Stop preview" else "Preview tone",
                                        tint = palette.accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun CalendarSyncAndLinksCard(
    settings: TutorSettings,
    sources: List<ScheduleSource>,
    userEmail: String?,
    isSyncing: Boolean,
    isGoogleAuthorized: Boolean,
    onConnectOrSyncGoogle: () -> Unit,
    onDisconnectGoogle: () -> Unit,
    onChangeGoogleSourceTag: (String) -> Unit,
    onAddCalendarLink: (label: String, url: String, sourceId: String) -> Unit,
    onRemoveCalendarLink: (linkId: String) -> Unit,
    onToggleCalendarLink: (linkId: String, enabled: Boolean) -> Unit,
    onChangeLinkSourceTag: (linkId: String, newSourceId: String) -> Unit,
    onSyncAllCalendars: () -> Unit,
    onToggleAutoRefresh: (Boolean) -> Unit
) {
    val palette = LocalTutorPalette.current
    val sourcesById = remember(sources) { sources.associateBy { it.id } }
    val links = remember(settings) { settings.effectiveCalendarLinks() }
    val isTwoWayActive = settings.googleCalendarSyncEnabled && isGoogleAuthorized

    var showAddLinkDialog by remember { mutableStateOf(false) }
    var pickingTagForGoogle by remember { mutableStateOf(false) }
    var pickingTagForLink by remember { mutableStateOf<CalendarLinkConfig?>(null) }

    val lastSyncFormatted = remember(settings.lastCalendarSyncAt) {
        if (settings.lastCalendarSyncAt > 0L) {
            val zdt = Instant.ofEpochMilli(settings.lastCalendarSyncAt).atZone(TimeZoneCatalog.IST_ZONE)
            "Last synced ${zdt.format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US))} IST"
        } else {
            null
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "Calendar Sync & Multiple Links",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink
                )
                Text(
                    text = "Link Google Calendar (two-way) and unlimited secure HTTPS .ics feeds. Every linked calendar gets its own company tag and counts under Blocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )
            }

            // 30-Second Foreground Auto-Refresh toggle (Battery Safe)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.background,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatterySaver,
                            contentDescription = null,
                            tint = palette.available,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Auto-Refresh Every 30 Seconds",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            Text(
                                text = "Syncs live only while app is open · 0% background battery drain",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkMuted
                            )
                        }
                    }
                    Switch(
                        checked = settings.autoRefreshEnabled,
                        onCheckedChange = onToggleAutoRefresh,
                        modifier = Modifier.testTag("auto_refresh_switch")
                    )
                }
            }

            // Option 1: Logged-In Google Account (Two-Way Sync)
            val googleTag = sourcesById[settings.googleCalendarSourceId]
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isTwoWayActive) palette.availableSoft else palette.background,
                border = BorderStroke(
                    1.dp,
                    if (isTwoWayActive) palette.availableBorder else palette.border
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Logged-In Google Account",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isTwoWayActive) palette.availableDark else palette.ink
                            )
                            if (!userEmail.isNullOrBlank()) {
                                Text(
                                    text = userEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isTwoWayActive) palette.available else palette.surface,
                            border = if (isTwoWayActive) null else BorderStroke(1.dp, palette.border)
                        ) {
                            Text(
                                text = when {
                                    isTwoWayActive -> "Two-Way Active"
                                    settings.googleCalendarSyncEnabled -> "Reconnect"
                                    else -> "Not Connected"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isTwoWayActive) {
                                    if (palette.isDark) Color(0xFF0B1120) else Color.White
                                } else {
                                    palette.inkSecondary
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Assigned Company Tag selector for Google Calendar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Company Tag:",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.inkSecondary
                        )
                        val tagColor = parseHexColor(googleTag?.colorHex ?: "#16A34A", palette.accent)
                        Surface(
                            onClick = { pickingTagForGoogle = true },
                            shape = RoundedCornerShape(8.dp),
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.testTag("google_calendar_company_tag_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(tagColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${googleTag?.name ?: "Google Calendar"} · Change",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.ink
                                )
                            }
                        }
                    }

                    if (lastSyncFormatted != null) {
                        Text(
                            text = lastSyncFormatted,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkMuted
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = if (isTwoWayActive) onSyncAllCalendars else onConnectOrSyncGoogle,
                            enabled = !isSyncing,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isTwoWayActive) palette.available else palette.accent,
                                contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_sync_gcal_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = if (palette.isDark) Color(0xFF0B1120) else Color.White
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isSyncing -> "Syncing…"
                                    isTwoWayActive -> "Sync All Now"
                                    else -> "Connect & Pick Tag"
                                }
                            )
                        }

                        if (settings.googleCalendarSyncEnabled || isGoogleAuthorized) {
                            OutlinedButton(
                                onClick = onDisconnectGoogle,
                                enabled = !isSyncing,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                                border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("settings_disconnect_gcal_button")
                            ) {
                                Text("Disconnect")
                            }
                        }
                    }
                }
            }

            // Option 2: Multiple HTTPS Calendar Links (.ics) with Per-Link Company Tag
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.background,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Linked iCal Feeds (${links.size}/12)",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                        }
                        if (links.isNotEmpty()) {
                            TextButton(
                                onClick = onSyncAllCalendars,
                                enabled = !isSyncing
                            ) {
                                Text("Refresh All")
                            }
                        }
                    }

                    if (links.isEmpty()) {
                        Text(
                            text = "Add multiple secure HTTPS (.ics) calendar links from Tutela, Turito, Google Calendar, or Outlook. Each link asks for its company tag.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    } else {
                        links.forEachIndexed { idx, link ->
                            val tag = sourcesById[link.sourceId]
                            val tagColor = parseHexColor(tag?.colorHex ?: "#2563EB", palette.accent)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.surface,
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = link.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = palette.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = link.url.removePrefix("https://").take(42),
                                                fontFamily = MonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.inkMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Switch(
                                            checked = link.enabled,
                                            onCheckedChange = { onToggleCalendarLink(link.id, it) }
                                        )
                                        IconButton(onClick = { onRemoveCalendarLink(link.id) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove ${link.label}",
                                                tint = palette.danger,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Tag:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.inkMuted
                                        )
                                        Surface(
                                            onClick = { pickingTagForLink = link },
                                            shape = RoundedCornerShape(8.dp),
                                            color = tagColor.copy(alpha = 0.14f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(tagColor)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "${tag?.name ?: "Company"} · Edit",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tagColor,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (idx < links.lastIndex) {
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showAddLinkDialog = true },
                        enabled = !isSyncing && links.size < 12,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_calendar_link_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Calendar Link (.ics) with Company Tag")
                    }
                }
            }

            // Background Sync Status Strip (runs even when app is closed via Android JobScheduler)
            val bgContext = LocalContext.current
            val isBgScheduled = remember(settings.lastCalendarSyncAt, settings.googleCalendarSyncEnabled, links.size) {
                CalendarBackgroundSyncScheduler.isPeriodicSyncScheduled(bgContext)
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.availableSoft,
                border = BorderStroke(1.dp, palette.availableBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = palette.availableDark,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = if (isBgScheduled) "Background Sync Active (Every 15 min)" else "Background Sync Ready",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.availableDark
                            )
                        }
                        TextButton(
                            onClick = {
                                CalendarBackgroundSyncScheduler.schedulePeriodicSync(bgContext)
                                CalendarBackgroundSyncScheduler.triggerImmediateBackgroundSync(bgContext)
                                onSyncAllCalendars()
                            },
                            enabled = !isSyncing,
                            modifier = Modifier.testTag("run_background_sync_now_button")
                        ) {
                            Text("Sync Now", color = palette.availableDark)
                        }
                    }
                    Text(
                        text = "Checks linked calendars automatically even when the app is closed, alerts you on new sessions, and schedules on-time push reminders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
            }
        }
    }

    if (showAddLinkDialog) {
        AddCalendarLinkDialog(
            sources = sources,
            onDismiss = { showAddLinkDialog = false },
            onConfirm = { label, url, sourceId ->
                showAddLinkDialog = false
                onAddCalendarLink(label, url, sourceId)
            }
        )
    }

    if (pickingTagForGoogle) {
        CompanyTagPickerDialog(
            title = "Company Tag for Google Calendar",
            subtitle = "Choose which company tag will be assigned to events synced from your logged-in Google Calendar.",
            sources = sources,
            currentSourceId = settings.googleCalendarSourceId,
            onDismiss = { pickingTagForGoogle = false },
            onConfirm = { chosenId ->
                pickingTagForGoogle = false
                onChangeGoogleSourceTag(chosenId)
            }
        )
    }

    val linkForTag = pickingTagForLink
    if (linkForTag != null) {
        CompanyTagPickerDialog(
            title = "Company Tag for \"${linkForTag.label}\"",
            subtitle = "Events imported from this calendar link will use this company tag.",
            sources = sources,
            currentSourceId = linkForTag.sourceId,
            onDismiss = { pickingTagForLink = null },
            onConfirm = { chosenId ->
                pickingTagForLink = null
                onChangeLinkSourceTag(linkForTag.id, chosenId)
            }
        )
    }
}

@Composable
fun CompanyTagPickerDialog(
    title: String,
    subtitle: String,
    sources: List<ScheduleSource>,
    currentSourceId: String,
    confirmLabel: String = "Assign Tag",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val palette = LocalTutorPalette.current
    var chosenId by remember(currentSourceId, sources) {
        mutableStateOf(
            sources.firstOrNull { it.id == currentSourceId }?.id
                ?: sources.firstOrNull()?.id
                ?: ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
                sources.forEach { src ->
                    val selected = src.id == chosenId
                    val swatch = parseHexColor(src.colorHex, palette.accent)
                    Surface(
                        onClick = { chosenId = src.id },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) palette.accentSoft else palette.background,
                        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = src.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = palette.ink
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (chosenId.isNotBlank()) onConfirm(chosenId) },
                enabled = chosenId.isNotBlank(),
                modifier = Modifier.testTag("confirm_company_tag_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddCalendarLinkDialog(
    sources: List<ScheduleSource>,
    onDismiss: () -> Unit,
    onConfirm: (label: String, url: String, sourceId: String) -> Unit
) {
    val palette = LocalTutorPalette.current
    var label by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var selectedSourceId by remember(sources) { mutableStateOf(sources.firstOrNull()?.id ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link External Calendar (.ics)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 60) label = it },
                    label = { Text("Calendar Name") },
                    placeholder = { Text("e.g. Tutela Teaching Feed") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_link_label_input")
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = { if (it.length <= 1000) url = it },
                    label = { Text("Secure HTTPS iCal (.ics) URL") },
                    placeholder = { Text("https://calendar.google.com/calendar/ical/.../basic.ics") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_link_url_input")
                )

                Text(
                    text = "Assign Company Tag (Required)",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.ink
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sources.forEach { src ->
                        val swatch = parseHexColor(src.colorHex, palette.accent)
                        FilterChip(
                            selected = selectedSourceId == src.id,
                            onClick = { selectedSourceId = src.id },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                )
                            },
                            label = { Text(src.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUrl = url.trim()
                    val cleanLabel = label.trim().ifBlank {
                        sources.firstOrNull { it.id == selectedSourceId }?.name?.let { "$it Feed" }
                            ?: "Calendar Link"
                    }
                    if (cleanUrl.isNotBlank() && selectedSourceId.isNotBlank()) {
                        onConfirm(cleanLabel, cleanUrl, selectedSourceId)
                    }
                },
                enabled = url.trim().startsWith("https://", ignoreCase = true) && selectedSourceId.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_calendar_link_button")
            ) {
                Text("Link & Sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirstClassAlarmCard(
    settings: TutorSettings,
    blocks: List<ScheduleBlock>,
    nowInstant: Instant,
    onUpdateAlarm: (enabled: Boolean, minutesBefore: Int, toneUri: String, toneTitle: String) -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalTutorPalette.current
    val context = LocalContext.current

    var customMinutesText by remember(settings.alarmMinutesBefore) {
        mutableStateOf(settings.alarmMinutesBefore.toString())
    }
    var showAlarmTonesDialog by remember { mutableStateOf(false) }

    val nextPlannedAlarm = remember(settings.alarmEnabled, settings.alarmMinutesBefore, blocks, nowInstant) {
        FirstClassAlarmManager.computeNextFirstClassAlarm(
            settings = settings,
            blocks = blocks,
            nowMs = nowInstant.toEpochMilli()
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onUpdateAlarm(true, settings.alarmMinutesBefore, settings.alarmToneUri, settings.alarmToneTitle)
            onNotify("Automatic first-class alarm enabled!")
        } else {
            onNotify("Allow notifications so your first-class alarm shows Stop & Snooze controls.")
        }
    }

    val alarmTonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            val uriStr = pickedUri?.toString() ?: ""
            val title = ReminderScheduler.resolveToneTitle(context, pickedUri)
                .replace("Default Notification", "Default Alarm")
            onUpdateAlarm(settings.alarmEnabled, settings.alarmMinutesBefore, uriStr, title)
            onNotify("Alarm tune set to $title")
        }
    }

    DisposableEffect(Unit) {
        onDispose { FirstClassAlarmManager.stopAlarmSound() }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, if (settings.alarmEnabled) palette.accentBorder else palette.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = if (settings.alarmEnabled) palette.accent else palette.inkMuted,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "First-Class Alarm & Tunes",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.ink
                        )
                        Text(
                            text = "Auto-creates an exact alarm before your earliest class each day.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    }
                }
                Switch(
                    checked = settings.alarmEnabled,
                    onCheckedChange = { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !ReminderScheduler.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onUpdateAlarm(enable, settings.alarmMinutesBefore, settings.alarmToneUri, settings.alarmToneTitle)
                            onNotify(if (enable) "First-class alarm turned ON" else "First-class alarm turned OFF")
                        }
                    },
                    modifier = Modifier.testTag("first_class_alarm_switch")
                )
            }

            // Live Next First-Class Alarm preview
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (settings.alarmEnabled && nextPlannedAlarm != null) palette.accentSoft else palette.background,
                border = BorderStroke(
                    1.dp,
                    if (settings.alarmEnabled && nextPlannedAlarm != null) palette.accentBorder else palette.border
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "NEXT FIRST-CLASS ALARM",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.alarmEnabled && nextPlannedAlarm != null) palette.accentDark else palette.inkMuted
                    )
                    if (nextPlannedAlarm != null) {
                        val alarmTimeZdt = Instant.ofEpochMilli(nextPlannedAlarm.triggerAtMs).atZone(TimeZoneCatalog.IST_ZONE)
                        val alarmTimeLabel = alarmTimeZdt.format(DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a", Locale.US))
                        val classStartLabel = TimeZoneCatalog.formatMinutesOfDay(nextPlannedAlarm.block.startMinuteIst)
                        Text(
                            text = if (settings.alarmEnabled) {
                                "$alarmTimeLabel IST"
                            } else {
                                "Would ring $alarmTimeLabel IST (currently off)"
                            },
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (settings.alarmEnabled) palette.accentDark else palette.inkSecondary
                        )
                        Text(
                            text = "${nextPlannedAlarm.leadMinutes} min before \"${nextPlannedAlarm.block.title}\" at $classStartLabel IST",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                    } else {
                        Text(
                            text = "No upcoming classes found in the next 14 days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    }
                }
            }

            // Lead-time chips (5, 10, 15, 20, 30, 45 min)
            Text(
                text = "Ring before first class",
                style = MaterialTheme.typography.titleSmall,
                color = palette.ink
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(5, 10, 15, 20, 30, 45).forEach { min ->
                    FilterChip(
                        selected = settings.alarmMinutesBefore == min,
                        onClick = {
                            customMinutesText = min.toString()
                            onUpdateAlarm(settings.alarmEnabled, min, settings.alarmToneUri, settings.alarmToneTitle)
                        },
                        label = { Text("$min min") },
                        modifier = Modifier.testTag("alarm_lead_${min}m")
                    )
                }
            }

            // Custom minutes input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customMinutesText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        customMinutesText = digits
                    },
                    label = { Text("Custom minutes (1–180)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val parsed = customMinutesText.toIntOrNull()?.coerceIn(1, 180)
                        if (parsed != null) {
                            onUpdateAlarm(settings.alarmEnabled, parsed, settings.alarmToneUri, settings.alarmToneTitle)
                            onNotify("Alarm set to $parsed min before first class")
                        }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Apply")
                }
            }

            // Alarm Tune selector + System Ringtone Picker + Preview
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.background,
                border = BorderStroke(1.dp, palette.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Alarm Tune",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.inkMuted
                            )
                            Text(
                                text = settings.alarmToneTitle.ifBlank { "Default Alarm" },
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = {
                                FirstClassAlarmManager.playAlarmSoundLoop(context, settings.alarmToneUri)
                                onNotify("Playing alarm preview — tap Stop to silence")
                            },
                            modifier = Modifier.testTag("alarm_preview_play_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Preview alarm tune",
                                tint = palette.accent
                            )
                        }
                        IconButton(
                            onClick = {
                                FirstClassAlarmManager.stopAlarmSound()
                                FirstClassAlarmManager.dismissActiveAlarmNotification(context)
                            },
                            modifier = Modifier.testTag("alarm_preview_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop alarm tune",
                                tint = palette.danger
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showAlarmTonesDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Suggested Tunes")
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val currentUri = settings.alarmToneUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose First-Class Alarm Tune")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
                            }
                            alarmTonePickerLauncher.launch(intent)
                        }.onFailure {
                            onNotify("System alarm picker unavailable on this device.")
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Device Tones")
                }
            }

            // Test Alarm (5 seconds) & Stop Active Alarm
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        FirstClassAlarmManager.scheduleTestAlarm(context, settings, delaySeconds = 5)
                        onNotify("Test alarm scheduled — rings in 5 seconds!")
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_first_class_alarm_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Alarm (5s)")
                }
                OutlinedButton(
                    onClick = {
                        FirstClassAlarmManager.stopAlarmSound()
                        FirstClassAlarmManager.dismissActiveAlarmNotification(context)
                        onNotify("Alarm stopped")
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("stop_active_alarm_button")
                ) {
                    Text("Stop")
                }
            }
        }
    }

    if (showAlarmTonesDialog) {
        val tones = remember(context) { FirstClassAlarmManager.loadAlarmTones(context) }
        AlertDialog(
            onDismissRequest = {
                FirstClassAlarmManager.stopAlarmSound()
                showAlarmTonesDialog = false
            },
            title = { Text("Suggested Alarm Tunes") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tones.forEach { tone: AlarmToneOption ->
                        val selected = tone.uriString == settings.alarmToneUri
                        Surface(
                            onClick = {
                                onUpdateAlarm(settings.alarmEnabled, settings.alarmMinutesBefore, tone.uriString, tone.title)
                                FirstClassAlarmManager.playAlarmSoundLoop(context, tone.uriString)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) palette.accentSoft else palette.background,
                            border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = tone.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) palette.accentDark else palette.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = palette.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        FirstClassAlarmManager.stopAlarmSound()
                        showAlarmTonesDialog = false
                    }
                ) {
                    Text("Done")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekStartDayCard(
    selectedDay: DayOfWeek,
    onSelectDay: (DayOfWeek) -> Unit
) {
    val palette = LocalTutorPalette.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Week Starts On",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.ink
                    )
                    Text(
                        text = "Applies to Day strip, Week grid, Month calendar, and Working Hours order.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DayOfWeek.entries.forEach { day ->
                    val shortLabel = day.name.take(3).lowercase(Locale.US)
                        .replaceFirstChar { it.uppercase() }
                    FilterChip(
                        selected = day == selectedDay,
                        onClick = { onSelectDay(day) },
                        label = {
                            Text(
                                text = shortLabel,
                                fontWeight = if (day == selectedDay) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier.testTag("week_start_day_${day.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
fun AppUpdateCard(
    autoUpdateEnabled: Boolean,
    isCheckingUpdate: Boolean,
    lastUpdateStatus: String?,
    availableRemoteUpdate: RemoteReleaseInfo? = null,
    onViewRemoteUpdateDetails: () -> Unit = {},
    onToggleAutoUpdate: (Boolean) -> Unit,
    onCheckForUpdate: () -> Unit,
    onManualRefreshData: () -> Unit
) {
    val palette = LocalTutorPalette.current
    var showReleaseNotes by remember { mutableStateOf(false) }
    val currentRelease = remember { AppReleaseInfo.changelog.firstOrNull() }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "App Updates & Version",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.ink
                        )
                        Text(
                            text = "Version ${AppReleaseInfo.currentVersionLabel}",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accentDark
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.availableSoft,
                    border = BorderStroke(1.dp, palette.availableBorder)
                ) {
                    Text(
                        text = "v${AppReleaseInfo.currentVersionName}",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.availableDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Update Check",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.ink
                    )
                    Text(
                        text = if (autoUpdateEnabled) {
                            "Automatically checks release info & refreshes synced schedule on launch."
                        } else {
                            "Manual only — tap Check for Update whenever you want."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = autoUpdateEnabled,
                    onCheckedChange = onToggleAutoUpdate,
                    modifier = Modifier.testTag("auto_update_switch")
                )
            }

            if (availableRemoteUpdate != null) {
                UpdateAvailableBanner(
                    remote = availableRemoteUpdate,
                    onViewDetails = onViewRemoteUpdateDetails
                )
            }

            if (currentRelease != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.background,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "What's New in v${currentRelease.versionName} (${currentRelease.releaseDate})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.accentDark
                        )
                        currentRelease.highlights.take(3).forEach { highlight ->
                            Text(
                                text = "• $highlight",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (!lastUpdateStatus.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.background,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = lastUpdateStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCheckForUpdate,
                    enabled = !isCheckingUpdate,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("check_for_update_button")
                ) {
                    if (isCheckingUpdate) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = if (palette.isDark) Color(0xFF0B1120) else Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCheckingUpdate) "Checking…" else "Check for Update",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onManualRefreshData,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("manual_refresh_update_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = "Refresh schedule",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sync")
                }
            }

            TextButton(
                onClick = { showReleaseNotes = true },
                modifier = Modifier.testTag("view_release_notes_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("View Release Notes & Version History")
            }
        }
    }

    if (showReleaseNotes) {
        AlertDialog(
            onDismissRequest = { showReleaseNotes = false },
            title = { Text("Release Notes") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppReleaseInfo.changelog.forEach { release ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.background,
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "v${release.versionName} (Build ${release.versionCode})",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.accentDark
                                    )
                                    Text(
                                        text = release.releaseDate,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.inkMuted
                                    )
                                }
                                release.highlights.forEach { bullet ->
                                    Text(
                                        text = "• $bullet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showReleaseNotes = false }) {
                    Text("Close")
                }
            }
        )
    }
}


