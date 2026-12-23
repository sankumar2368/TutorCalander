package com.example.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AvailabilityEngine
import com.example.domain.TimeZoneCatalog
import com.example.domain.TimeZoneOption
import com.example.model.AppThemeId
import com.example.model.DayWorkingHours
import com.example.model.PRIMARY_TIME_ZONE_ID
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.TutorSettings
import com.example.model.WorkingHourSegment
import com.example.ui.blocks.ClockTimePickerDialog
import com.example.ui.components.MandanaCornerBackdrop
import com.example.ui.components.MandanaPageBackground
import com.example.ui.components.MandanaStampStrip
import com.example.ui.components.NotificationBellButton
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SourceSwatchPalette
import com.example.ui.theme.parseHexColor
import com.example.update.RemoteReleaseInfo
import java.time.DayOfWeek
import java.time.Instant
import java.util.Locale

private data class SegmentPickerTarget(
    val day: DayOfWeek,
    val segmentIndex: Int,
    val isStart: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: TutorSettings,
    sources: List<ScheduleSource>,
    blocks: List<ScheduleBlock> = emptyList(),
    nowInstant: Instant,
    userEmail: String?,
    userDisplayName: String?,
    isSaving: Boolean,
    isSyncingCalendar: Boolean,
    isGoogleCalendarAuthorized: Boolean,
    snackbarHostState: SnackbarHostState,
    onSaveSettings: (TutorSettings) -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
    onUpdateReminderSettings: (enabled: Boolean, minutesBefore: Int, toneUri: String, toneTitle: String) -> Unit,
    onUpdateAlarmSettings: (enabled: Boolean, minutesBefore: Int, toneUri: String, toneTitle: String) -> Unit = { _, _, _, _ -> },
    onToggleAutoRefresh: (Boolean) -> Unit,
    onSetWeekStartDay: (DayOfWeek) -> Unit = {},
    onToggleAutoUpdate: (Boolean) -> Unit = {},
    onManualUpdateCheck: () -> Unit = {},
    isCheckingUpdate: Boolean = false,
    lastUpdateStatus: String? = null,
    availableRemoteUpdate: RemoteReleaseInfo? = null,
    onViewRemoteUpdateDetails: () -> Unit = {},
    unreadNotificationCount: Int = 0,
    onOpenNotificationsLog: () -> Unit = {},
    onConnectOrSyncGoogleCalendar: () -> Unit,
    onDisconnectGoogleCalendar: () -> Unit,
    onChangeGoogleSourceTag: (String) -> Unit,
    onAddCalendarLink: (label: String, url: String, sourceId: String) -> Unit,
    onRemoveCalendarLink: (String) -> Unit,
    onToggleCalendarLink: (String, Boolean) -> Unit,
    onChangeLinkSourceTag: (String, String) -> Unit,
    onSyncAllCalendars: () -> Unit,
    onAddSource: (name: String, colorHex: String, sortOrder: Int) -> Unit,
    onUpdateSource: (sourceId: String, name: String, colorHex: String, sortOrder: Int) -> Unit,
    onDeleteSource: (sourceId: String, name: String) -> Unit,
    onOpenTutorial: () -> Unit,
    onNotify: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val context = LocalContext.current

    // Draft state for Time Zones & Split Working Hours persisted on explicit "Save Settings"
    var draftSelectedZones by remember(settings) { mutableStateOf(settings.selectedTimeZoneIds) }
    var draftCustomZones by remember(settings) { mutableStateOf(settings.customTimeZoneIds) }
    var draftWorkingHours by remember(settings) { mutableStateOf(settings.workingHours) }

    var showInternationalSearch by remember { mutableStateOf(false) }
    var editingSource by remember { mutableStateOf<ScheduleSource?>(null) }
    var showCreateSourceDialog by remember { mutableStateOf(false) }
    var deletingSource by remember { mutableStateOf<ScheduleSource?>(null) }
    var activeSegmentPicker by remember { mutableStateOf<SegmentPickerTarget?>(null) }

    val hasUnsavedChanges = remember(settings, draftSelectedZones, draftCustomZones, draftWorkingHours) {
        draftSelectedZones != settings.selectedTimeZoneIds ||
            draftCustomZones != settings.customTimeZoneIds ||
            draftWorkingHours != settings.workingHours
    }

    // Auto-sort all selectable time zones: marked/selected first, unmarked shifted down
    val allSelectableZones = remember(draftCustomZones) {
        val builtIn = TimeZoneCatalog.BUILT_IN_US_ZONES.map { it to false }
        val custom = draftCustomZones
            .filter { id -> TimeZoneCatalog.BUILT_IN_US_ZONES.none { it.zoneId == id } }
            .map { TimeZoneCatalog.optionFor(it) to true }
        builtIn + custom
    }
    val markedZones = remember(allSelectableZones, draftSelectedZones) {
        allSelectableZones.filter { (opt, _) -> opt.zoneId in draftSelectedZones }
    }
    val unmarkedZones = remember(allSelectableZones, draftSelectedZones) {
        allSelectableZones.filter { (opt, _) -> opt.zoneId !in draftSelectedZones }
    }

    Scaffold(
        containerColor = palette.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(palette.surface)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = palette.surface,
                        titleContentColor = palette.ink
                    ),
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.label_settings),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Themes, reminders, calendars, zones & split hours",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )
                        }
                    },
                    actions = {
                        NotificationBellButton(
                            unreadCount = unreadNotificationCount,
                            onClick = onOpenNotificationsLog
                        )
                    }
                )
                MandanaStampStrip(height = 12.dp)
                HorizontalDivider(color = palette.border)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            MandanaPageBackground(modifier = Modifier.fillMaxSize())
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 960.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 0. APP UPDATES & UNIQUE VERSION INFO
                item(key = "app_updates") {
                    AppUpdateCard(
                        autoUpdateEnabled = settings.autoUpdateEnabled,
                        isCheckingUpdate = isCheckingUpdate,
                        lastUpdateStatus = lastUpdateStatus,
                        availableRemoteUpdate = availableRemoteUpdate,
                        onViewRemoteUpdateDetails = onViewRemoteUpdateDetails,
                        onToggleAutoUpdate = onToggleAutoUpdate,
                        onCheckForUpdate = onManualUpdateCheck,
                        onManualRefreshData = onSyncAllCalendars
                    )
                }

                // 0b. CONFIGURABLE WEEK START DAY
                item(key = "week_start_day") {
                    WeekStartDayCard(
                        selectedDay = settings.weekStartDay,
                        onSelectDay = onSetWeekStartDay
                    )
                }

                // 1. THEMES & MANDANA STYLE
                item(key = "app_themes") {
                    ThemeSelectorCard(
                        selectedThemeId = settings.themeId,
                        onSelectTheme = onSelectTheme
                    )
                }

                // 2. PUSH REMINDERS & CUSTOM/SUGGESTED TUNES
                item(key = "push_reminders") {
                    ReminderSettingsCard(
                        settings = settings,
                        onUpdateReminder = onUpdateReminderSettings,
                        onNotify = onNotify
                    )
                }

                // 2b. AUTOMATIC FIRST-CLASS ALARM & TUNES
                item(key = "first_class_alarm") {
                    FirstClassAlarmCard(
                        settings = settings,
                        blocks = blocks,
                        nowInstant = nowInstant,
                        onUpdateAlarm = onUpdateAlarmSettings,
                        onNotify = onNotify
                    )
                }

                // 3. GOOGLE CALENDAR + MULTIPLE LINKS SYNC (COMPANY TAGGED)
                item(key = "calendar_sync_links") {
                    CalendarSyncAndLinksCard(
                        settings = settings,
                        sources = sources,
                        userEmail = userEmail,
                        isSyncing = isSyncingCalendar,
                        isGoogleAuthorized = isGoogleCalendarAuthorized,
                        onConnectOrSyncGoogle = onConnectOrSyncGoogleCalendar,
                        onDisconnectGoogle = onDisconnectGoogleCalendar,
                        onChangeGoogleSourceTag = onChangeGoogleSourceTag,
                        onAddCalendarLink = onAddCalendarLink,
                        onRemoveCalendarLink = onRemoveCalendarLink,
                        onToggleCalendarLink = onToggleCalendarLink,
                        onChangeLinkSourceTag = onChangeLinkSourceTag,
                        onSyncAllCalendars = onSyncAllCalendars,
                        onToggleAutoRefresh = onToggleAutoRefresh
                    )
                }

                // 4. MY TIME ZONES (MARKED FIRST, UNMARKED SHIFTED DOWN)
                item(key = "my_time_zones") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.border)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.label_my_time_zones),
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.ink
                            )
                            Text(
                                text = "Selected time zones automatically move to the top; unmarked zones shift down. DST adjusts automatically by date.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // Fixed Primary Timezone: Asia/Kolkata (IST)
                            val (istClock, istAbbrev) = TimeZoneCatalog.formatLiveClock(PRIMARY_TIME_ZONE_ID, nowInstant)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.accentSoft,
                                border = BorderStroke(1.dp, palette.accentBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Fixed primary timezone",
                                            tint = palette.accentDark,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "Primary: Asia/Kolkata (IST)",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = palette.accentDark
                                            )
                                            Text(
                                                text = "Fixed primary timezone · Always pinned first",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.inkSecondary
                                            )
                                        }
                                    }
                                    Text(
                                        text = "$istClock $istAbbrev",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accentDark
                                    )
                                }
                            }

                            if (markedZones.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "SELECTED · SHOWN ON DASHBOARD (${markedZones.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.accentDark
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                markedZones.forEach { (option, isCustom) ->
                                    val (clock, abbrev) = TimeZoneCatalog.formatLiveClock(option.zoneId, nowInstant)
                                    TimeZoneCheckboxRow(
                                        option = option,
                                        checked = true,
                                        liveClockText = "$clock $abbrev",
                                        canRemove = isCustom,
                                        onToggle = { checked ->
                                            if (!checked) draftSelectedZones = draftSelectedZones - option.zoneId
                                        },
                                        onRemoveCustom = {
                                            draftCustomZones = draftCustomZones - option.zoneId
                                            draftSelectedZones = draftSelectedZones - option.zoneId
                                        }
                                    )
                                }
                            }

                            if (unmarkedZones.isNotEmpty()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = palette.border
                                )
                                Text(
                                    text = "UNMARKED · TAP TO ADD TO DASHBOARD (${unmarkedZones.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.inkMuted
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                unmarkedZones.forEach { (option, isCustom) ->
                                    val (clock, abbrev) = TimeZoneCatalog.formatLiveClock(option.zoneId, nowInstant)
                                    TimeZoneCheckboxRow(
                                        option = option,
                                        checked = false,
                                        liveClockText = "$clock $abbrev",
                                        canRemove = isCustom,
                                        onToggle = { checked ->
                                            if (checked) {
                                                draftSelectedZones = (draftSelectedZones + option.zoneId).distinct()
                                            }
                                        },
                                        onRemoveCustom = {
                                            draftCustomZones = draftCustomZones - option.zoneId
                                            draftSelectedZones = draftSelectedZones - option.zoneId
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedButton(
                                onClick = { showInternationalSearch = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_international_tz_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Search & Add International Time Zone")
                            }
                        }
                    }
                }

                // 5. SPLIT WORKING HOURS (IST) WITH MULTI-PART SHIFTS + COPY TO ALL DAYS
                item(key = "working_hours") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.border)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.label_working_hours),
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.ink
                            )
                            Text(
                                text = "Add multiple parts per day (e.g. 4:00–11:00 AM & 5:00–8:00 PM IST). Tap Copy All to mirror any day's shifts across the entire week.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            val orderedWeekdays = remember(settings.weekStartDay) {
                                AvailabilityEngine.weekdayOrderFrom(settings.weekStartDay)
                            }
                            orderedWeekdays.forEachIndexed { index, day ->
                                val hours = draftWorkingHours[day] ?: DayWorkingHours()
                                val segments = if (hours.segments.isNotEmpty()) {
                                    hours.segments
                                } else {
                                    listOf(WorkingHourSegment(hours.startMinute, hours.endMinute))
                                }
                                val dayLabel = day.name.lowercase(Locale.US)
                                    .replaceFirstChar { it.uppercase() }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Switch(
                                                checked = hours.enabled,
                                                onCheckedChange = { enabled ->
                                                    val updated = hours.copy(
                                                        enabled = enabled,
                                                        segments = segments
                                                    ).normalized()
                                                    draftWorkingHours = draftWorkingHours + (day to updated)
                                                }
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = dayLabel,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (hours.enabled) palette.ink else palette.inkMuted
                                                )
                                                if (!hours.enabled) {
                                                    Text(
                                                        text = "Day Off",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.inkMuted
                                                    )
                                                }
                                            }
                                        }

                                        if (hours.enabled) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                if (segments.size < 4) {
                                                    TextButton(
                                                        onClick = {
                                                            val lastEnd = segments.maxOfOrNull { it.endMinute } ?: 660
                                                            val nextStart = (lastEnd + 60).coerceAtMost(1320)
                                                            val nextEnd = (nextStart + 180).coerceAtMost(1440)
                                                            val nextSeg = if (nextEnd > nextStart) {
                                                                WorkingHourSegment(nextStart, nextEnd)
                                                            } else {
                                                                WorkingHourSegment(1020, 1200) // 5–8 PM fallback
                                                            }
                                                            val updated = hours.copy(
                                                                enabled = true,
                                                                segments = segments + nextSeg
                                                            ).normalized()
                                                            draftWorkingHours = draftWorkingHours + (day to updated)
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                        modifier = Modifier.testTag("add_shift_part_${day.name.lowercase()}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Add,
                                                            contentDescription = "Add shift part",
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(2.dp))
                                                        Text("Part", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                }

                                                TextButton(
                                                    onClick = {
                                                        val template = hours.copy(segments = segments).normalized()
                                                        draftWorkingHours = DayOfWeek.entries.associateWith { template }
                                                        onNotify("Copied $dayLabel hours to all 7 days — tap Save Settings")
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                    modifier = Modifier.testTag("copy_hours_all_days_${day.name.lowercase()}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ContentCopy,
                                                        contentDescription = "Copy $dayLabel to all days",
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("Copy All", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }

                                    if (hours.enabled) {
                                        segments.forEachIndexed { segIdx, seg ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 52.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Part ${segIdx + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.inkMuted,
                                                    modifier = Modifier.width(42.dp)
                                                )
                                                Surface(
                                                    onClick = {
                                                        activeSegmentPicker = SegmentPickerTarget(day, segIdx, true)
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = palette.background,
                                                    border = BorderStroke(1.dp, palette.border)
                                                ) {
                                                    Text(
                                                        text = TimeZoneCatalog.formatMinutesOfDay(seg.startMinute),
                                                        fontFamily = MonoFontFamily,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.ink,
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                                    )
                                                }
                                                Text("–", color = palette.inkMuted)
                                                Surface(
                                                    onClick = {
                                                        activeSegmentPicker = SegmentPickerTarget(day, segIdx, false)
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = palette.background,
                                                    border = BorderStroke(1.dp, palette.border)
                                                ) {
                                                    Text(
                                                        text = TimeZoneCatalog.formatMinutesOfDay(seg.endMinute),
                                                        fontFamily = MonoFontFamily,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = palette.ink,
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                                    )
                                                }
                                                if (segments.size > 1) {
                                                    IconButton(
                                                        onClick = {
                                                            val remaining = segments.filterIndexed { i, _ -> i != segIdx }
                                                            val updated = hours.copy(segments = remaining).normalized()
                                                            draftWorkingHours = draftWorkingHours + (day to updated)
                                                        }
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = "Remove shift part",
                                                            tint = palette.danger,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (index < DayOfWeek.entries.lastIndex) {
                                    HorizontalDivider(color = palette.border.copy(alpha = 0.65f))
                                }
                            }
                        }
                    }
                }

                // EXPLICIT SAVE SETTINGS BUTTON
                item(key = "save_settings_cta") {
                    Button(
                        onClick = {
                            val normalizedHours = draftWorkingHours.mapValues { (_, h) -> h.normalized() }
                            onSaveSettings(
                                settings.copy(
                                    selectedTimeZoneIds = draftSelectedZones,
                                    customTimeZoneIds = draftCustomZones,
                                    workingHours = normalizedHours
                                )
                            )
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_settings_button")
                    ) {
                        Text(
                            text = when {
                                isSaving -> "Saving Settings…"
                                hasUnsavedChanges -> stringResource(R.string.action_save_settings)
                                else -> "Save Settings (Up to date)"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // 6. SCHEDULE SOURCES (COMPANY TAGS)
                item(key = "schedule_sources") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.border)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.label_schedule_sources),
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.ink
                            )
                            Text(
                                text = "Company tags for manual blocks and linked calendars. No company logins required.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            sources.forEachIndexed { idx, source ->
                                val swatch = parseHexColor(source.colorHex, palette.accent)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(swatch)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = source.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = palette.ink
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = { editingSource = source }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Edit ${source.name}",
                                                tint = palette.inkSecondary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { deletingSource = source },
                                            enabled = sources.size > 1
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete ${source.name}",
                                                tint = if (sources.size > 1) palette.danger else palette.border,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                                if (idx < sources.lastIndex) {
                                    HorizontalDivider(color = palette.border.copy(alpha = 0.6f))
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedButton(
                                onClick = { showCreateSourceDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_custom_source_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Custom Company Tag")
                            }
                        }
                    }
                }

                // 7. SHARE APP (ZERO PERSONAL DATA) & TUTORIAL GUIDE
                item(key = "share_app_and_tutorial") {
                    val shareSubject = stringResource(R.string.share_app_subject)
                    val shareBody = stringResource(R.string.share_app_message)
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Share App & Quick Guide",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.ink
                            )
                            Text(
                                text = "Recommend Tutor Calendar to fellow tutors. App sharing sends only an invitation message — zero personal calendar or schedule data is ever included.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                                            putExtra(Intent.EXTRA_TEXT, shareBody)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Tutor Calendar"))
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.available,
                                        contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("share_app_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share App")
                                }

                                OutlinedButton(
                                    onClick = onOpenTutorial,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("replay_tutorial_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("App Tutorial")
                                }
                            }
                        }
                    }
                }

                // 8. PERSONAL ACCOUNT
                item(key = "account") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Personal Tutor Account",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.ink
                                )
                                Text(
                                    text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Signed-in Tutor",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.inkSecondary
                                )
                                if (!userEmail.isNullOrBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkMuted
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onSignOut,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.danger),
                                border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_sign_out))
                            }
                        }
                    }
                }

                // 9. FOOTER CREDIT — MADE WITH ❤️ SANDEEP KUMAR 2027 & SUGGESTIONS EMAIL
                item(key = "creator_footer") {
                    val supportEmail = stringResource(R.string.support_email)
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.accentSoft),
                        border = BorderStroke(1.dp, palette.accentBorder),
                        modifier = Modifier.testTag("settings_creator_footer")
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            MandanaCornerBackdrop(
                                modifier = Modifier.matchParentSize()
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = buildAnnotatedString {
                                        append("Made with ")
                                        withStyle(SpanStyle(color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)) {
                                            append("♥")
                                        }
                                        append(" Sandeep Kumar · 2027")
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.ink
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                                data = Uri.parse("mailto:$supportEmail")
                                                putExtra(Intent.EXTRA_SUBJECT, "Tutor Calendar Suggestion")
                                            }
                                            runCatching { context.startActivity(mailIntent) }
                                                .onFailure { onNotify("Email: $supportEmail") }
                                        }
                                        .padding(vertical = 4.dp)
                                        .testTag("suggestion_email_link")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Email,
                                        contentDescription = "Send suggestion email",
                                        tint = palette.accentDark,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = buildAnnotatedString {
                                            append("For suggestions, mail at ")
                                            withStyle(
                                                SpanStyle(
                                                    color = palette.accentDark,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textDecoration = TextDecoration.Underline
                                                )
                                            ) {
                                                append(supportEmail)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // International Time Zone Search Dialog
    if (showInternationalSearch) {
        InternationalZoneSearchDialog(
            nowInstant = nowInstant,
            excludeIds = draftCustomZones.toSet(),
            onDismiss = { showInternationalSearch = false },
            onSelectZone = { zoneId ->
                draftCustomZones = (draftCustomZones + zoneId).distinct()
                draftSelectedZones = (draftSelectedZones + zoneId).distinct()
                showInternationalSearch = false
            }
        )
    }

    // Working hours segment time picker
    val segTarget = activeSegmentPicker
    if (segTarget != null) {
        val current = draftWorkingHours[segTarget.day] ?: DayWorkingHours()
        val currentSegments = if (current.segments.isNotEmpty()) {
            current.segments
        } else {
            listOf(WorkingHourSegment(current.startMinute, current.endMinute))
        }
        val seg = currentSegments.getOrNull(segTarget.segmentIndex) ?: WorkingHourSegment()
        val dayName = segTarget.day.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() }

        ClockTimePickerDialog(
            title = "$dayName Part ${segTarget.segmentIndex + 1} ${if (segTarget.isStart) "Start" else "End"} (IST)",
            currentMinute = if (segTarget.isStart) seg.startMinute else seg.endMinute,
            allowMidnightEnd = !segTarget.isStart,
            onDismiss = { activeSegmentPicker = null },
            onSelect = { picked ->
                val updatedSeg = if (segTarget.isStart) {
                    val safeStart = picked.coerceIn(0, 1439)
                    val newEnd = if (seg.endMinute <= safeStart) (safeStart + 60).coerceAtMost(1440) else seg.endMinute
                    WorkingHourSegment(safeStart, newEnd)
                } else {
                    if (picked <= seg.startMinute) seg else seg.copy(endMinute = picked.coerceIn(1, 1440))
                }
                val nextSegments = currentSegments.toMutableList().apply {
                    if (segTarget.segmentIndex in indices) set(segTarget.segmentIndex, updatedSeg)
                }
                val updatedHours = current.copy(segments = nextSegments).normalized()
                draftWorkingHours = draftWorkingHours + (segTarget.day to updatedHours)
                activeSegmentPicker = null
            }
        )
    }

    // Create / Edit Schedule Source Dialog
    if (showCreateSourceDialog || editingSource != null) {
        SourceEditorDialog(
            existing = editingSource,
            onDismiss = {
                showCreateSourceDialog = false
                editingSource = null
            },
            onConfirm = { name, hex ->
                val existing = editingSource
                if (existing != null) {
                    onUpdateSource(existing.id, name, hex, existing.sortOrder.toInt())
                } else {
                    onAddSource(name, hex, sources.size)
                }
                showCreateSourceDialog = false
                editingSource = null
            }
        )
    }

    // Delete source confirmation
    val srcToDelete = deletingSource
    if (srcToDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingSource = null },
            title = { Text("Remove \"${srcToDelete.name}\"?") },
            text = { Text("Existing schedule blocks will stay on your calendar and continue affecting your availability calculation.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSource(srcToDelete.id, srcToDelete.name)
                        deletingSource = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.danger)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSource = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TimeZoneCheckboxRow(
    option: TimeZoneOption,
    checked: Boolean,
    liveClockText: String,
    canRemove: Boolean,
    onToggle: (Boolean) -> Unit,
    onRemoveCustom: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onToggle(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onToggle,
                colors = CheckboxDefaults.colors(checkedColor = palette.accent),
                modifier = Modifier.testTag("tz_checkbox_${option.shortCode.lowercase()}")
            )
            Column(modifier = Modifier.padding(end = 8.dp)) {
                Text(
                    text = option.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.ink
                )
                Text(
                    text = option.regionSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkMuted
                )
                val dstNote = remember(option.zoneId) {
                    TimeZoneCatalog.nextDstTransitionLabel(option.zoneId)
                }
                if (dstNote != null) {
                    val dstActive = TimeZoneCatalog.isDstActiveNow(option.zoneId)
                    Text(
                        text = if (dstActive) "Auto DST active · $dstNote" else "Auto DST · $dstNote",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.availableDark
                    )
                } else {
                    Text(
                        text = "Fixed offset · No DST",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkMuted
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = liveClockText,
                fontFamily = MonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary
            )
            if (canRemove) {
                IconButton(onClick = onRemoveCustom) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Remove ${option.displayName}",
                        tint = palette.inkMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InternationalZoneSearchDialog(
    nowInstant: Instant,
    excludeIds: Set<String>,
    onDismiss: () -> Unit,
    onSelectZone: (String) -> Unit
) {
    val palette = LocalTutorPalette.current
    var query by remember { mutableStateOf("") }
    val results = remember(query, excludeIds) {
        TimeZoneCatalog.searchInternationalZones(query, excludeIds)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add International Time Zone") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    placeholder = { Text("Search London, Dubai, Singapore, Sydney, Toronto…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("international_tz_search_input")
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (results.isEmpty()) {
                        Text(
                            text = "No matching IANA time zones found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted,
                            modifier = Modifier.padding(12.dp)
                        )
                    } else {
                        results.forEach { opt ->
                            val (clock, abbrev) = TimeZoneCatalog.formatLiveClock(opt.zoneId, nowInstant)
                            Surface(
                                onClick = { onSelectZone(opt.zoneId) },
                                shape = RoundedCornerShape(10.dp),
                                color = palette.background,
                                border = BorderStroke(1.dp, palette.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = opt.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = palette.ink
                                        )
                                        Text(
                                            text = opt.zoneId,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.inkMuted
                                        )
                                    }
                                    Text(
                                        text = "$clock $abbrev",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accentDark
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
private fun SourceEditorDialog(
    existing: ScheduleSource?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, colorHex: String) -> Unit
) {
    val palette = LocalTutorPalette.current
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var selectedHex by remember(existing) {
        mutableStateOf(existing?.colorHex ?: SourceSwatchPalette.first().first)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Company Tag" else "Edit Company Tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Company / Source Name") },
                    placeholder = { Text("e.g. Tutela, Preply, Private Batch") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("source_name_input")
                )

                Text(
                    text = "Calendar Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.inkSecondary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SourceSwatchPalette.forEach { (hex, _) ->
                        val color = parseHexColor(hex, palette.accent)
                        val chosen = selectedHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { selectedHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (chosen) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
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
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onConfirm(trimmed, selectedHex)
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.testTag("confirm_source_button")
            ) {
                Text(if (existing == null) "Add Tag" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
