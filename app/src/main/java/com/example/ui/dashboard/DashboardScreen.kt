package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AvailabilityEngine
import com.example.domain.DayScheduleResult
import com.example.domain.TimeZoneCatalog
import com.example.domain.TimelineEntry
import com.example.model.PRIMARY_TIME_ZONE_ID
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.SyncOrigin
import com.example.model.TutorSettings
import com.example.domain.SessionLiveStatus
import com.example.domain.SessionOccurrenceKey
import com.example.ui.components.MandanaPageBackground
import com.example.ui.components.MandanaStampStrip
import com.example.ui.components.NotificationBellButton
import com.example.ui.components.SessionDateStamp
import com.example.ui.components.SessionStatusPill
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.DashboardViewMode
import com.example.viewmodel.ScheduleFilter
import com.example.viewmodel.TutorWorkspaceData
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_YEAR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    data: TutorWorkspaceData,
    nowInstant: Instant,
    isSyncingCalendar: Boolean,
    isPullRefreshing: Boolean = false,
    isGoogleCalendarAuthorized: Boolean,
    snackbarHostState: SnackbarHostState,
    onSelectDate: (LocalDate) -> Unit,
    onShiftWeek: (Long) -> Unit,
    onJumpToToday: () -> Unit,
    onViewModeChange: (DashboardViewMode) -> Unit,
    onFilterChange: (ScheduleFilter) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenShareAvailability: () -> Unit,
    unreadNotificationCount: Int = 0,
    onOpenNotificationsLog: () -> Unit = {},
    onConnectOrSyncGoogleCalendar: () -> Unit,
    onSyncAllCalendars: () -> Unit,
    onPullToRefresh: () -> Unit = {},
    onAddBlock: () -> Unit,
    onTapAvailableSlot: (Int, Int) -> Unit,
    onTapBlock: (ScheduleBlock) -> Unit,
    onRescheduleBlock: (ScheduleBlock, LocalDate) -> Unit = { _, _ -> },
    onCancelBlock: (ScheduleBlock, LocalDate) -> Unit = { _, _ -> }
) {
    val palette = LocalTutorPalette.current
    val activeZoneIds = remember(data.settings) { data.settings.activeDashboardZoneIds() }
    val monthTitle = remember(data.selectedDateIst) {
        data.selectedDateIst.format(MONTH_YEAR_FORMATTER)
    }
    val sourcesById = remember(data.sources) { data.sources.associateBy { it.id } }
    val (liveKeys, nextUpcomingKey) = remember(data.blocks, nowInstant) {
        AvailabilityEngine.computeLiveAndUpcomingKeys(data.blocks, nowInstant)
    }

    val filteredEntries = remember(data.daySchedule.timelineEntries, data.filter) {
        when (val f = data.filter) {
            ScheduleFilter.All -> data.daySchedule.timelineEntries
            ScheduleFilter.AvailableOnly -> data.daySchedule.timelineEntries.filterIsInstance<TimelineEntry.AvailableSlot>()
            ScheduleFilter.BlockedOnly -> data.daySchedule.timelineEntries.filterIsInstance<TimelineEntry.BlockItem>()
            ScheduleFilter.ClashesOnly -> data.daySchedule.timelineEntries.filter {
                it is TimelineEntry.BlockItem && it.hasOverlap
            }
            is ScheduleFilter.BySource -> data.daySchedule.timelineEntries.filter {
                it is TimelineEntry.BlockItem && it.block.sourceId == f.sourceId
            }
        }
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
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Day Schedule · $monthTitle · IST",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("open_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.cd_search),
                                tint = palette.ink
                            )
                        }
                        NotificationBellButton(
                            unreadCount = unreadNotificationCount,
                            onClick = onOpenNotificationsLog
                        )
                        // Exact same top-right Share Availability button position as MonthCalendarScreen
                        Surface(
                            onClick = onOpenShareAvailability,
                            shape = RoundedCornerShape(10.dp),
                            color = palette.availableSoft,
                            border = BorderStroke(1.dp, palette.availableBorder),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("share_availability_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.cd_share_availability),
                                    tint = palette.availableDark,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.action_share),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.availableDark
                                )
                            }
                        }
                    }
                )
                MandanaStampStrip(height = 12.dp)
                HorizontalDivider(color = palette.border)
            }
        },
        floatingActionButton = {
            // Exact same bottom-right + Add Block FAB position as MonthCalendarScreen
            ExtendedFloatingActionButton(
                onClick = onAddBlock,
                containerColor = palette.accent,
                contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("add_block_fab"),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.cd_add_block)
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.action_add_block),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            MandanaPageBackground(modifier = Modifier.fillMaxSize())
            PullToRefreshBox(
                isRefreshing = isPullRefreshing,
                onRefresh = onPullToRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                // 1. Live Multi-Timezone Clocks Strip
                item(key = "live_clocks") {
                    LiveTimeZonesStrip(
                        zoneIds = activeZoneIds,
                        nowInstant = nowInstant,
                        onOpenSettings = onOpenSettings
                    )
                }

                // 2. Week Strip Selector (Calendar link status moved to Settings tab)
                item(key = "week_strip") {
                    WeekSelectorCard(
                        selectedDateIst = data.selectedDateIst,
                        weekStartDay = data.settings.weekStartDay,
                        blocks = data.blocks,
                        onSelectDate = onSelectDate,
                        onShiftWeek = onShiftWeek,
                        onJumpToToday = onJumpToToday
                    )
                }

                // 3. Daily Summary Metrics (Unified Blocked / Sessions / Open)
                item(key = "daily_summary") {
                    DailySummaryBar(
                        daySchedule = data.daySchedule,
                        onOpenShare = onOpenShareAvailability
                    )
                }

                // 3b. Prominent Clash Alert Banner listing every overlapping pair separately
                if (data.daySchedule.clashPairs.isNotEmpty()) {
                    item(key = "clash_alert_banner") {
                        DayClashAlertBanner(
                            clashPairs = data.daySchedule.clashPairs,
                            sourcesById = sourcesById,
                            onShowClashesOnly = { onFilterChange(ScheduleFilter.ClashesOnly) }
                        )
                    }
                }

                // 4. View Mode Toggle + Source Filter Chips
                item(key = "controls") {
                    ScheduleControlsSection(
                        viewMode = data.viewMode,
                        filter = data.filter,
                        sources = data.sources,
                        clashCount = data.daySchedule.clashPairs.size,
                        onViewModeChange = onViewModeChange,
                        onFilterChange = onFilterChange
                    )
                }

                // 5. Schedule Content: Timeline OR Multi-Zone Comparison Table
                if (data.viewMode == DashboardViewMode.MULTI_ZONE_COLUMNS) {
                    item(key = "multi_zone_table") {
                        MultiZoneAvailabilityTable(
                            dateIst = data.selectedDateIst,
                            activeZoneIds = activeZoneIds,
                            entries = filteredEntries,
                            workingHoursEnabled = data.daySchedule.workingHoursEnabled,
                            liveKeys = liveKeys,
                            nextUpcomingKey = nextUpcomingKey,
                            onTapAvailableSlot = onTapAvailableSlot,
                            onTapBlock = onTapBlock
                        )
                    }
                } else {
                    if (filteredEntries.isEmpty()) {
                        item(key = "empty_state") {
                            EmptyScheduleCard(
                                workingHoursEnabled = data.daySchedule.workingHoursEnabled,
                                filter = data.filter,
                                onOpenSettings = onOpenSettings,
                                onClearFilter = { onFilterChange(ScheduleFilter.All) },
                                onAddBlock = onAddBlock
                            )
                        }
                    } else {
                        items(
                            items = filteredEntries,
                            key = { entry ->
                                when (entry) {
                                    is TimelineEntry.BlockItem -> "blk_${entry.block.id}_${entry.startMinuteIst}"
                                    is TimelineEntry.AvailableSlot -> "free_${entry.startMinuteIst}_${entry.endMinuteIst}"
                                }
                            }
                        ) { entry ->
                            when (entry) {
                                is TimelineEntry.AvailableSlot -> AvailableSlotCard(
                                    slot = entry,
                                    onClick = { onTapAvailableSlot(entry.startMinuteIst, entry.endMinuteIst) }
                                )
                                is TimelineEntry.BlockItem -> {
                                    val status = AvailabilityEngine.sessionLiveStatus(
                                        block = entry.block,
                                        dateIst = data.selectedDateIst,
                                        liveKeys = liveKeys,
                                        nextUpcomingKey = nextUpcomingKey
                                    )
                                    ScheduleBlockCard(
                                        item = entry,
                                        dateIst = data.selectedDateIst,
                                        liveStatus = status,
                                        onClick = { onTapBlock(entry.block) },
                                        onReschedule = { onRescheduleBlock(entry.block, data.selectedDateIst) },
                                        onCancel = { onCancelBlock(entry.block, data.selectedDateIst) }
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun LiveTimeZonesStrip(
    zoneIds: List<String>,
    nowInstant: Instant,
    onOpenSettings: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .padding(top = 10.dp, bottom = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.available)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "LIVE CLOCKS",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkMuted
                )
            }
            Text(
                text = "${zoneIds.size} active zones · Edit",
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(zoneIds, key = { it }) { zoneId ->
                val opt = remember(zoneId) { TimeZoneCatalog.optionFor(zoneId) }
                val (timeStr, abbrev) = remember(zoneId, nowInstant) {
                    TimeZoneCatalog.formatLiveClock(zoneId, nowInstant)
                }
                val dateShort = remember(zoneId, nowInstant) {
                    TimeZoneCatalog.formatLiveDateShort(zoneId, nowInstant)
                }
                val isPrimary = zoneId == PRIMARY_TIME_ZONE_ID

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isPrimary) palette.accentSoft else palette.background,
                    border = BorderStroke(
                        1.dp,
                        if (isPrimary) palette.accentBorder else palette.border
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 122.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = opt.shortCode,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isPrimary) palette.accentDark else palette.ink
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isPrimary) palette.accent else palette.surface,
                                border = if (isPrimary) null else BorderStroke(1.dp, palette.border)
                            ) {
                                Text(
                                    text = abbrev,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPrimary) {
                                        if (palette.isDark) Color(0xFF0B1120) else Color.White
                                    } else {
                                        palette.inkSecondary
                                    },
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = timeStr,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.ink
                        )
                        Text(
                            text = dateShort,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    }
                }
            }
        }
    }
    HorizontalDivider(color = palette.border)
}

@Composable
private fun CalendarSyncStatusCard(
    settings: TutorSettings,
    googleTagName: String,
    isSyncing: Boolean,
    isGoogleAuthorized: Boolean,
    onConnectOrSyncGoogle: () -> Unit,
    onSyncAllCalendars: () -> Unit,
    onOpenCalendarSettings: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val isTwoWayConnected = settings.googleCalendarSyncEnabled && isGoogleAuthorized
    val activeLinksCount = remember(settings) { settings.effectiveCalendarLinks().count { it.enabled } }
    val hasAnyActiveSync = isTwoWayConnected || activeLinksCount > 0

    val lastSyncLabel = remember(settings.lastCalendarSyncAt) {
        if (settings.lastCalendarSyncAt > 0L) {
            val zdt = Instant.ofEpochMilli(settings.lastCalendarSyncAt).atZone(TimeZoneCatalog.IST_ZONE)
            "Synced ${zdt.format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US))} IST"
        } else {
            null
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hasAnyActiveSync) palette.availableSoft else palette.surface
        ),
        border = BorderStroke(
            1.dp,
            if (hasAnyActiveSync) palette.availableBorder else palette.border
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isTwoWayConnected -> palette.available
                                    activeLinksCount > 0 -> palette.accent
                                    else -> palette.inkMuted
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = when {
                                    isTwoWayConnected && activeLinksCount > 0 ->
                                        "Google ($googleTagName) + $activeLinksCount Link${if (activeLinksCount == 1) "" else "s"}"
                                    isTwoWayConnected -> "Google Calendar · $googleTagName"
                                    activeLinksCount > 0 -> "$activeLinksCount Calendar Link${if (activeLinksCount == 1) "" else "s"} Active"
                                    settings.googleCalendarSyncEnabled -> "Google Calendar · Reconnect"
                                    else -> "Sync Google & Company Calendars"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (hasAnyActiveSync) palette.availableDark else palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val autoNote = if (hasAnyActiveSync && settings.autoRefreshEnabled) " · live sync" else ""
                        Text(
                            text = (lastSyncLabel ?: when {
                                isTwoWayConnected -> "Two-way sync active · all events count as Blocked"
                                activeLinksCount > 0 -> "Multi-link .ics sync active · all events count as Blocked"
                                else -> "Connect Google Calendar or add multiple company .ics links"
                            }) + autoNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (hasAnyActiveSync) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        onClick = { if (!isSyncing) onSyncAllCalendars() },
                        shape = RoundedCornerShape(10.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.availableBorder),
                        modifier = Modifier.testTag("dashboard_sync_gcal_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.availableDark
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sync all calendars",
                                    tint = palette.availableDark,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isSyncing) "Syncing" else "Sync",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.availableDark
                            )
                        }
                    }
                }
            }

            if (!isTwoWayConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onConnectOrSyncGoogle,
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_connect_gcal_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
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
                            text = if (settings.googleCalendarSyncEnabled) "Reconnect Google" else "Connect Google",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenCalendarSettings,
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("dashboard_ics_link_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (activeLinksCount > 0) "Links ($activeLinksCount)" else "Add Links",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekSelectorCard(
    selectedDateIst: LocalDate,
    weekStartDay: DayOfWeek,
    blocks: List<ScheduleBlock>,
    onSelectDate: (LocalDate) -> Unit,
    onShiftWeek: (Long) -> Unit,
    onJumpToToday: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val todayIst = remember { LocalDate.now(TimeZoneCatalog.IST_ZONE) }
    val weekStart = remember(selectedDateIst, weekStartDay) {
        AvailabilityEngine.weekStartFor(selectedDateIst, weekStartDay)
    }
    val weekDays = remember(weekStart) { (0L..6L).map { weekStart.plusDays(it) } }
    val indexedBlocks = remember(blocks) { AvailabilityEngine.indexBlocks(blocks) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { onShiftWeek(-1) },
                    modifier = Modifier.testTag("previous_week_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_previous_week),
                        tint = palette.ink
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = TimeZoneCatalog.formatDateHeading(selectedDateIst),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.ink
                    )
                    if (selectedDateIst != todayIst) {
                        TextButton(
                            onClick = onJumpToToday,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text(
                                text = "Jump to Today",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.accent
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { onShiftWeek(1) },
                    modifier = Modifier.testTag("next_week_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_week),
                        tint = palette.ink
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                weekDays.forEach { day ->
                    val isSelected = day == selectedDateIst
                    val isToday = day == todayIst
                    val dayBlocks = remember(day, indexedBlocks) {
                        indexedBlocks.blocksOnDate(day)
                    }
                    val hasBlocks = dayBlocks.isNotEmpty()
                    val hasClash = remember(dayBlocks) {
                        AvailabilityEngine.computeClashPairs(dayBlocks).isNotEmpty()
                    }
                    val dayLetter = remember(day) {
                        day.dayOfWeek.name.take(3).lowercase(Locale.US)
                            .replaceFirstChar { it.uppercase() }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isSelected && hasClash -> palette.conflict
                                    isSelected -> palette.accent
                                    hasClash -> palette.conflictSoft
                                    isToday -> palette.accentSoft
                                    else -> Color.Transparent
                                }
                            )
                            .clickable { onSelectDate(day) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val selectedFg = if (palette.isDark && !hasClash) Color(0xFF0B1120) else Color.White
                        Text(
                            text = dayLetter,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (hasClash) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isSelected -> selectedFg.copy(alpha = 0.9f)
                                hasClash -> palette.conflict
                                isToday -> palette.accentDark
                                else -> palette.inkMuted
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = day.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (isSelected || isToday || hasClash) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isSelected -> selectedFg
                                hasClash -> palette.conflict
                                isToday -> palette.accentDark
                                else -> palette.ink
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(if (hasClash) 7.dp else 5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        hasClash && isSelected -> Color.White
                                        hasClash -> palette.conflict
                                        !hasBlocks -> Color.Transparent
                                        isSelected -> selectedFg
                                        else -> palette.accent
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayClashAlertBanner(
    clashPairs: List<com.example.domain.ClashPair>,
    sourcesById: Map<String, ScheduleSource>,
    onShowClashesOnly: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .testTag("day_clash_alert_banner"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.conflictSoft),
        border = BorderStroke(1.5.dp, palette.conflict)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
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
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Timing clash detected",
                        tint = palette.conflict,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "${clashPairs.size} Timing Clash${if (clashPairs.size > 1) "es" else ""} on This Day",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.conflict
                    )
                }
                TextButton(
                    onClick = onShowClashesOnly,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("day_show_clashes_only_button")
                ) {
                    Text(
                        text = "View Only",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.conflict
                    )
                }
            }
            clashPairs.forEach { pair ->
                val srcA = sourcesById[pair.first.sourceId]?.name?.let { " [$it]" } ?: ""
                val srcB = sourcesById[pair.second.sourceId]?.name?.let { " [$it]" } ?: ""
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.conflictBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${pair.first.title}$srcA  ↔  ${pair.second.title}$srcB",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink
                        )
                        Text(
                            text = "Overlaps ${TimeZoneCatalog.formatMinutesOfDay(pair.overlapStartMinuteIst)} – ${TimeZoneCatalog.formatMinutesOfDay(pair.overlapEndMinuteIst)} IST",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.conflict
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailySummaryBar(
    daySchedule: DayScheduleResult,
    onOpenShare: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SummaryMetricTile(
            modifier = Modifier.weight(1.1f),
            label = "Blocked",
            value = AvailabilityEngine.formatDurationHours(daySchedule.totalBlockedMinutes),
            accentColor = palette.conflict,
            containerColor = palette.surface,
            borderColor = palette.border
        )
        SummaryMetricTile(
            modifier = Modifier.weight(0.95f),
            label = "Events",
            value = "${daySchedule.blocksOnDate.size}",
            accentColor = palette.accent,
            containerColor = palette.surface,
            borderColor = palette.border
        )
        SummaryMetricTile(
            modifier = Modifier
                .weight(1.2f)
                .clickable(onClick = onOpenShare),
            label = "Open (${daySchedule.freeIntervalsIst.size})",
            value = AvailabilityEngine.formatDurationHours(daySchedule.availableMinutes),
            accentColor = palette.availableDark,
            containerColor = palette.availableSoft,
            borderColor = palette.availableBorder
        )
    }
}

@Composable
private fun SummaryMetricTile(
    modifier: Modifier,
    label: String,
    value: String,
    accentColor: Color,
    containerColor: Color,
    borderColor: Color
) {
    val palette = LocalTutorPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
                color = accentColor
            )
        }
    }
}

@Composable
private fun ScheduleControlsSection(
    viewMode: DashboardViewMode,
    filter: ScheduleFilter,
    sources: List<ScheduleSource>,
    clashCount: Int,
    onViewModeChange: (DashboardViewMode) -> Unit,
    onFilterChange: (ScheduleFilter) -> Unit
) {
    val palette = LocalTutorPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 8.dp)
    ) {
        // Segmented view toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ViewModeToggleButton(
                modifier = Modifier
                    .weight(1f)
                    .testTag("view_mode_timeline"),
                selected = viewMode == DashboardViewMode.TIMELINE,
                icon = Icons.Rounded.ViewAgenda,
                label = "Day Timeline",
                onClick = { onViewModeChange(DashboardViewMode.TIMELINE) }
            )
            ViewModeToggleButton(
                modifier = Modifier
                    .weight(1f)
                    .testTag("view_mode_columns"),
                selected = viewMode == DashboardViewMode.MULTI_ZONE_COLUMNS,
                icon = Icons.Rounded.GridView,
                label = "Multi-Zone Columns",
                onClick = { onViewModeChange(DashboardViewMode.MULTI_ZONE_COLUMNS) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = filter == ScheduleFilter.All,
                    onClick = { onFilterChange(ScheduleFilter.All) },
                    label = { Text("All Slots") }
                )
            }
            if (clashCount > 0 || filter == ScheduleFilter.ClashesOnly) {
                item {
                    FilterChip(
                        selected = filter == ScheduleFilter.ClashesOnly,
                        onClick = { onFilterChange(ScheduleFilter.ClashesOnly) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.conflict,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Clashes ($clashCount)",
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = palette.conflictSoft.copy(alpha = 0.65f),
                            labelColor = palette.conflict,
                            selectedContainerColor = palette.conflict,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        modifier = Modifier.testTag("filter_clashes_only_chip")
                    )
                }
            }
            item {
                FilterChip(
                    selected = filter == ScheduleFilter.AvailableOnly,
                    onClick = { onFilterChange(ScheduleFilter.AvailableOnly) },
                    label = { Text("Available Only") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.availableSoft,
                        selectedLabelColor = palette.availableDark
                    )
                )
            }
            item {
                FilterChip(
                    selected = filter == ScheduleFilter.BlockedOnly,
                    onClick = { onFilterChange(ScheduleFilter.BlockedOnly) },
                    label = { Text("Blocked Only") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.conflictSoft,
                        selectedLabelColor = palette.conflict
                    )
                )
            }
            items(sources, key = { it.id }) { source ->
                val sourceColor = parseHexColor(source.colorHex, palette.accent)
                FilterChip(
                    selected = filter == ScheduleFilter.BySource(source.id),
                    onClick = { onFilterChange(ScheduleFilter.BySource(source.id)) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(sourceColor)
                        )
                    },
                    label = { Text(source.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    }
}

@Composable
private fun ViewModeToggleButton(
    modifier: Modifier,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val activeFg = if (palette.isDark) Color(0xFF0B1120) else Color.White
    Surface(
        modifier = modifier.height(44.dp),
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.ink else palette.surface,
        border = BorderStroke(1.dp, if (selected) palette.ink else palette.border)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) activeFg else palette.inkSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) activeFg else palette.inkSecondary
            )
        }
    }
}

@Composable
private fun AvailableSlotCard(
    slot: TimelineEntry.AvailableSlot,
    onClick: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val primary = slot.zoneIntervals.firstOrNull()
    val secondary = slot.zoneIntervals.drop(1)
    val duration = AvailabilityEngine.formatDurationHours(slot.endMinuteIst - slot.startMinuteIst)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.availableSoft),
        border = BorderStroke(1.dp, palette.availableBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircleOutline,
                        contentDescription = null,
                        tint = palette.availableDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "AVAILABLE · $duration",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.availableDark,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "+ Block slot",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.availableDark
                )
            }

            if (primary != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = primary.rangeWithAbbrev,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.ink
                )
            }

            if (secondary.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    secondary.forEach { z ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.availableBorder)
                        ) {
                            val shift = if (z.dayShiftLabel.isNotEmpty()) " (${z.dayShiftLabel})" else ""
                            Text(
                                text = "${z.rangeWithAbbrev}$shift",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleBlockCard(
    item: TimelineEntry.BlockItem,
    dateIst: LocalDate,
    liveStatus: SessionLiveStatus,
    onClick: () -> Unit,
    onReschedule: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val sourceColor = parseHexColor(item.source?.colorHex ?: "#2563EB", palette.accent)
    val primary = item.zoneIntervals.firstOrNull()
    val secondary = item.zoneIntervals.drop(1)
    val studentZone = item.studentZoneInterval
    val duration = AvailabilityEngine.formatDurationHours(item.endMinuteIst - item.startMinuteIst)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(
            1.dp,
            if (item.hasOverlap) palette.conflictBorder else palette.border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Subtle source color accent stripe matching full card height
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(sourceColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = sourceColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = item.source?.name ?: "Blocked",
                                style = MaterialTheme.typography.labelMedium,
                                color = sourceColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.surfaceMuted
                        ) {
                            Text(
                                text = "Blocked",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }

                        if (liveStatus != SessionLiveStatus.NONE) {
                            SessionStatusPill(status = liveStatus)
                        }

                        if (item.hasOverlap) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.conflictSoft,
                                border = BorderStroke(1.dp, palette.conflictBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = "Timing clash",
                                        tint = palette.conflict,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "CLASH",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.conflict
                                    )
                                }
                            }
                        }

                        if (item.block.recurrenceType == RecurrenceType.WEEKLY) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = "Weekly recurring",
                                tint = palette.inkMuted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        if (item.block.syncOrigin == SyncOrigin.GOOGLE_CALENDAR) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Synced with Google Calendar",
                                tint = palette.available,
                                modifier = Modifier.size(14.dp)
                            )
                        } else if (item.block.syncOrigin == SyncOrigin.ICS_LINK) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = "Synced from calendar link",
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        SessionDateStamp(date = dateIst)
                        Text(
                            text = duration,
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = item.block.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (primary != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = primary.rangeWithAbbrev,
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.inkSecondary
                    )
                }

                // If a Student / Session Time Zone is assigned, display IST + ONLY that student timezone!
                if (studentZone != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val shift = if (studentZone.dayShiftLabel.isNotEmpty()) " (${studentZone.dayShiftLabel})" else ""
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = palette.accentSoft,
                        border = BorderStroke(1.dp, palette.accentBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = "Student time zone",
                                tint = palette.accentDark,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "${studentZone.shortCode}: ${studentZone.rangeWithAbbrev}$shift",
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accentDark
                            )
                        }
                    }
                } else if (secondary.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        secondary.forEach { z ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.background,
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                val shift = if (z.dayShiftLabel.isNotEmpty()) " (${z.dayShiftLabel})" else ""
                                Text(
                                    text = "${z.rangeWithAbbrev}$shift",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.inkSecondary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (item.block.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.block.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Reschedule & Cancel strictly for manually blocked sessions (never synced calendar links)
                if (item.block.isManualBlock) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = onReschedule,
                            shape = RoundedCornerShape(9.dp),
                            color = palette.background,
                            border = BorderStroke(1.dp, palette.borderStrong),
                            modifier = Modifier.testTag("reschedule_block_${item.block.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = "Reschedule class",
                                    tint = palette.accentDark,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Reschedule",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.ink
                                )
                            }
                        }

                        Surface(
                            onClick = onCancel,
                            shape = RoundedCornerShape(9.dp),
                            color = palette.danger.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("cancel_block_${item.block.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cancel,
                                    contentDescription = "Cancel class",
                                    tint = palette.danger,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.danger
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiZoneAvailabilityTable(
    dateIst: LocalDate,
    activeZoneIds: List<String>,
    entries: List<TimelineEntry>,
    workingHoursEnabled: Boolean,
    liveKeys: Set<SessionOccurrenceKey>,
    nextUpcomingKey: SessionOccurrenceKey?,
    onTapAvailableSlot: (Int, Int) -> Unit,
    onTapBlock: (ScheduleBlock) -> Unit
) {
    val palette = LocalTutorPalette.current
    val zoneHeaders = remember(activeZoneIds, dateIst) {
        activeZoneIds.map { tzId ->
            val opt = TimeZoneCatalog.optionFor(tzId)
            val abbrev = TimeZoneCatalog.seasonalAbbreviationForDate(tzId, dateIst)
            opt.shortCode to abbrev
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        if (!workingHoursEnabled && entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Day marked Off in Settings — enable working hours to generate availability columns.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkMuted
                )
            }
            return@Card
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            // Table Header Row
            Row(
                modifier = Modifier
                    .background(palette.surfaceMuted)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STATUS / SOURCE",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkSecondary,
                    modifier = Modifier.width(156.dp)
                )
                zoneHeaders.forEachIndexed { index, (shortCode, abbrev) ->
                    Column(
                        modifier = Modifier
                            .width(142.dp)
                            .padding(start = 8.dp)
                    ) {
                        Text(
                            text = if (index == 0) "$shortCode · Primary" else shortCode,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (index == 0) palette.accentDark else palette.ink
                        )
                        Text(
                            text = abbrev,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkMuted
                        )
                    }
                }
            }
            HorizontalDivider(color = palette.border)

            if (entries.isEmpty()) {
                Text(
                    text = "No slots match this filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkMuted,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                entries.forEachIndexed { idx, entry ->
                    val rowBg = when (entry) {
                        is TimelineEntry.AvailableSlot -> palette.availableSoft
                        is TimelineEntry.BlockItem -> if (entry.hasOverlap) palette.conflictSoft.copy(alpha = 0.5f) else palette.surface
                    }
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .clickable {
                                when (entry) {
                                    is TimelineEntry.AvailableSlot -> onTapAvailableSlot(entry.startMinuteIst, entry.endMinuteIst)
                                    is TimelineEntry.BlockItem -> onTapBlock(entry.block)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.width(156.dp)) {
                            when (entry) {
                                is TimelineEntry.AvailableSlot -> {
                                    Text(
                                        text = "OPEN SLOT",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.availableDark,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = AvailabilityEngine.formatDurationHours(entry.endMinuteIst - entry.startMinuteIst),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.availableDark
                                    )
                                }
                                is TimelineEntry.BlockItem -> {
                                    val srcColor = parseHexColor(entry.source?.colorHex ?: "#2563EB", palette.accent)
                                    val rowStatus = AvailabilityEngine.sessionLiveStatus(
                                        block = entry.block,
                                        dateIst = dateIst,
                                        liveKeys = liveKeys,
                                        nextUpcomingKey = nextUpcomingKey
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = (entry.source?.name ?: "Blocked") + if (entry.hasOverlap) " · CLASH" else "",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (entry.hasOverlap) palette.conflict else srcColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (rowStatus != SessionLiveStatus.NONE) {
                                            SessionStatusPill(status = rowStatus, compact = true)
                                        }
                                    }
                                    Text(
                                        text = entry.block.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        entry.zoneIntervals.forEach { z ->
                            Column(
                                modifier = Modifier
                                    .width(142.dp)
                                    .padding(start = 8.dp)
                            ) {
                                Text(
                                    text = "${z.startTimeText} – ${z.endTimeText}",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.ink
                                )
                                val sub = buildString {
                                    append(z.seasonalAbbrev)
                                    if (z.dayShiftLabel.isNotEmpty()) {
                                        append(" · ")
                                        append(z.dayShiftLabel)
                                    }
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.inkMuted
                                )
                            }
                        }
                    }
                    if (idx < entries.lastIndex) {
                        HorizontalDivider(color = palette.border)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyScheduleCard(
    workingHoursEnabled: Boolean,
    filter: ScheduleFilter,
    onOpenSettings: () -> Unit,
    onClearFilter: () -> Unit,
    onAddBlock: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (!workingHoursEnabled) Icons.Rounded.EventBusy else Icons.Rounded.Schedule,
                contentDescription = null,
                tint = palette.inkMuted,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = when {
                    filter != ScheduleFilter.All -> "No slots match this filter"
                    !workingHoursEnabled -> "Marked as Day Off"
                    else -> "No blocked sessions scheduled"
                },
                style = MaterialTheme.typography.titleMedium,
                color = palette.ink
            )
            Text(
                text = when {
                    filter != ScheduleFilter.All -> "Switch back to All Slots to inspect your full schedule."
                    !workingHoursEnabled -> "Enable working hours for this weekday in Settings to open availability."
                    else -> "Add a blocked session or connect a calendar in Settings."
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkMuted
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (filter != ScheduleFilter.All) {
                    TextButton(onClick = onClearFilter) { Text("Show All Slots") }
                } else if (!workingHoursEnabled) {
                    TextButton(onClick = onOpenSettings) { Text("Edit Working Hours") }
                }
                TextButton(onClick = onAddBlock) { Text("+ Add Blocked Session") }
            }
        }
    }
}
