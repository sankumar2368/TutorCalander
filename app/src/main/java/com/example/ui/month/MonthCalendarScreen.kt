package com.example.ui.month

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AvailabilityEngine
import com.example.domain.SessionLiveStatus
import com.example.domain.TimeZoneCatalog
import com.example.domain.TimelineEntry
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.ui.components.MandanaPageBackground
import com.example.ui.components.MandanaStampStrip
import com.example.ui.components.NotificationBellButton
import com.example.ui.components.SessionDateStamp
import com.example.ui.components.SessionStatusPill
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.TutorWorkspaceData
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_TITLE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthCalendarScreen(
    data: TutorWorkspaceData,
    nowInstant: Instant = Instant.now(),
    isPullRefreshing: Boolean = false,
    snackbarHostState: SnackbarHostState,
    onSelectDate: (LocalDate) -> Unit,
    onShiftMonth: (Long) -> Unit,
    onJumpToToday: () -> Unit,
    onOpenDayViewForSelectedDate: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenShareAvailability: () -> Unit,
    unreadNotificationCount: Int = 0,
    onOpenNotificationsLog: () -> Unit = {},
    onPullToRefresh: () -> Unit = {},
    onAddBlock: () -> Unit,
    onTapBlock: (ScheduleBlock) -> Unit,
    onRescheduleBlock: (ScheduleBlock, LocalDate) -> Unit = { _, _ -> },
    onCancelBlock: (ScheduleBlock, LocalDate) -> Unit = { _, _ -> }
) {
    val palette = LocalTutorPalette.current
    val todayIst = remember(nowInstant) { nowInstant.atZone(TimeZoneCatalog.IST_ZONE).toLocalDate() }
    val monthTitle = remember(data.visibleMonth) {
        data.visibleMonth.atDay(1).format(MONTH_TITLE_FMT)
    }
    val sourcesById = remember(data.sources) { data.sources.associateBy { it.id } }
    val weekStartDay = data.settings.weekStartDay
    val weekdayHeaders = remember(weekStartDay) {
        AvailabilityEngine.weekdayOrderFrom(weekStartDay).map { d ->
            d.name.take(3).lowercase(Locale.US).replaceFirstChar { it.uppercase() }
        }
    }
    val (liveKeys, nextUpcomingKey) = remember(data.blocks, nowInstant) {
        AvailabilityEngine.computeLiveAndUpcomingKeys(data.blocks, nowInstant)
    }

    // Precompute month cells (leading blanks + days of month) using configured week start day
    val monthGridRows = remember(data.visibleMonth, weekStartDay) {
        buildMonthCalendarGrid(data.visibleMonth, weekStartDay)
    }

    // Pre-index single blocks by dateIso for O(1) lookup per day in month (fast scrolling/switching)
    val dayMetaByDate = remember(data.visibleMonth, data.blocks, data.settings, sourcesById) {
        val singlesByDateIso = HashMap<String, MutableList<ScheduleBlock>>()
        val weeklyBlocks = ArrayList<ScheduleBlock>()
        for (blk in data.blocks) {
            if (blk.recurrenceType == RecurrenceType.WEEKLY) {
                weeklyBlocks.add(blk)
            } else {
                val iso = blk.dateIso ?: continue
                singlesByDateIso.getOrPut(iso) { ArrayList() }.add(blk)
            }
        }
        val map = HashMap<LocalDate, MonthDaySummary>(31)
        val daysInMonth = data.visibleMonth.lengthOfMonth()
        for (d in 1..daysInMonth) {
            val date = data.visibleMonth.atDay(d)
            val dateIso = date.toString()
            val singles = singlesByDateIso[dateIso]
            val blocksOnDay = ArrayList<ScheduleBlock>((singles?.size ?: 0) + weeklyBlocks.size)
            if (singles != null) blocksOnDay.addAll(singles)
            for (wb in weeklyBlocks) {
                if (AvailabilityEngine.occursOnDate(wb, date)) {
                    blocksOnDay.add(wb)
                }
            }
            val freeSlots = AvailabilityEngine.computeFreeIntervals(date, data.settings, blocksOnDay)
            val dotColors = blocksOnDay
                .map { blk -> sourcesById[blk.sourceId]?.colorHex ?: "#2563EB" }
                .distinct()
                .take(3)
            val clashCount = AvailabilityEngine.computeClashPairs(blocksOnDay).size
            map[date] = MonthDaySummary(
                blockedCount = blocksOnDay.size,
                hasOpenSlots = freeSlots.isNotEmpty(),
                dotHexColors = dotColors,
                clashCount = clashCount
            )
        }
        map
    }

    val selectedDayBlocks = remember(data.daySchedule.timelineEntries) {
        data.daySchedule.timelineEntries.filterIsInstance<TimelineEntry.BlockItem>()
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
                                text = "Month Overview · $monthTitle",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("month_open_search_button")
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
                        // Identical position & visual styling as Day screen Share Availability button
                        Surface(
                            onClick = onOpenShareAvailability,
                            shape = RoundedCornerShape(10.dp),
                            color = palette.availableSoft,
                            border = BorderStroke(1.dp, palette.availableBorder),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("month_share_availability_button")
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
            // Identical position & style as Day screen + Add Block FAB
            ExtendedFloatingActionButton(
                onClick = onAddBlock,
                containerColor = palette.accent,
                contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("month_add_block_fab"),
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
                modifier = Modifier.fillMaxSize()
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isTabletSplit = maxWidth >= 760.dp

                    val monthGridCardContent: @Composable () -> Unit = {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.surface),
                            border = BorderStroke(1.dp, palette.border)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(
                                    onClick = { onShiftMonth(-1) },
                                    modifier = Modifier.testTag("previous_month_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.cd_previous_month),
                                        tint = palette.ink
                                    )
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = monthTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = palette.ink
                                    )
                                    if (data.visibleMonth != YearMonth.from(todayIst) || data.selectedDateIst != todayIst) {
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
                                    onClick = { onShiftMonth(1) },
                                    modifier = Modifier.testTag("next_month_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.cd_next_month),
                                        tint = palette.ink
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Weekday headers following configured weekStartDay
                            Row(modifier = Modifier.fillMaxWidth()) {
                                weekdayHeaders.forEach { dayLabel ->
                                    Text(
                                        text = dayLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.inkMuted,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Month grid rows
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                monthGridRows.forEach { week ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        week.forEach { date ->
                                            if (date == null) {
                                                Spacer(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(0.95f)
                                                )
                                            } else {
                                                val meta = dayMetaByDate[date]
                                                val isSelected = date == data.selectedDateIst
                                                val isToday = date == todayIst
                                                MonthDateCell(
                                                    modifier = Modifier.weight(1f),
                                                    date = date,
                                                    isSelected = isSelected,
                                                    isToday = isToday,
                                                    summary = meta,
                                                    onClick = { onSelectDate(date) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = palette.border)
                            Spacer(modifier = Modifier.height(8.dp))

                            // Compact legend
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(palette.accent)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Blocked events",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.inkMuted
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(palette.available)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Open",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.inkMuted
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(palette.conflict)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Clash",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.conflict
                                        )
                                    }
                                }
                                Text(
                                    text = "IST",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.inkMuted
                                )
                            }
                        }
                    }
                    }

                    val selectedDaySummaryCard: @Composable () -> Unit = {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.surface),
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = TimeZoneCatalog.formatDateHeading(data.selectedDateIst),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = palette.ink
                                        )
                                        Text(
                                            text = "${selectedDayBlocks.size} blocked · ${AvailabilityEngine.formatDurationHours(data.daySchedule.totalBlockedMinutes)} busy · ${AvailabilityEngine.formatDurationHours(data.daySchedule.availableMinutes)} open",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.inkSecondary
                                        )
                                    }
                                    Surface(
                                        onClick = onOpenDayViewForSelectedDate,
                                        shape = RoundedCornerShape(10.dp),
                                        color = palette.accentSoft,
                                        border = BorderStroke(1.dp, palette.accentBorder),
                                        modifier = Modifier.testTag("month_open_day_view_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Day View",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = palette.accentDark
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInNew,
                                                contentDescription = "Open in Day View",
                                                tint = palette.accentDark,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val selectedDayClashCard: @Composable () -> Unit = {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.conflictSoft),
                            border = BorderStroke(1.5.dp, palette.conflict),
                            modifier = Modifier.testTag("month_clash_alert_banner")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = "Timing clash",
                                        tint = palette.conflict,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${data.daySchedule.clashPairs.size} Timing Clash${if (data.daySchedule.clashPairs.size > 1) "es" else ""} Highlighted",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.conflict
                                    )
                                }
                                data.daySchedule.clashPairs.forEach { pair ->
                                    Text(
                                        text = "• \"${pair.first.title}\" ↔ \"${pair.second.title}\" (${TimeZoneCatalog.formatMinutesOfDay(pair.overlapStartMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(pair.overlapEndMinuteIst)} IST)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.ink
                                    )
                                }
                            }
                        }
                    }

                    val emptyDayCard: @Composable () -> Unit = {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.surface),
                            border = BorderStroke(1.dp, palette.border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = palette.available,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "No blocked sessions on this day",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.ink
                                    )
                                    Text(
                                        text = if (data.daySchedule.workingHoursEnabled) {
                                            "All configured working hours (${AvailabilityEngine.formatDurationHours(data.daySchedule.availableMinutes)}) are open."
                                        } else {
                                            "Marked as Day Off in Settings."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkMuted
                                    )
                                }
                            }
                        }
                    }

                    if (isTabletSplit) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(modifier = Modifier.weight(1.05f)) {
                                monthGridCardContent()
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .weight(0.95f)
                                    .fillMaxHeight(),
                                contentPadding = PaddingValues(bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item(key = "selected_day_summary") { selectedDaySummaryCard() }
                                if (data.daySchedule.clashPairs.isNotEmpty()) {
                                    item(key = "month_clash_banner") { selectedDayClashCard() }
                                }
                                if (selectedDayBlocks.isEmpty()) {
                                    item(key = "month_no_blocks") { emptyDayCard() }
                                } else {
                                    items(
                                        items = selectedDayBlocks,
                                        key = { "mblk_${it.block.id}_${it.startMinuteIst}" }
                                    ) { item ->
                                        val status = AvailabilityEngine.sessionLiveStatus(
                                            block = item.block,
                                            dateIst = data.selectedDateIst,
                                            liveKeys = liveKeys,
                                            nextUpcomingKey = nextUpcomingKey
                                        )
                                        MonthDayBlockRow(
                                            item = item,
                                            dateIst = data.selectedDateIst,
                                            liveStatus = status,
                                            onClick = { onTapBlock(item.block) },
                                            onReschedule = { onRescheduleBlock(item.block, data.selectedDateIst) },
                                            onCancel = { onCancelBlock(item.block, data.selectedDateIst) }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 760.dp),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item(key = "month_grid_card") { monthGridCardContent() }
                                item(key = "selected_day_summary") { selectedDaySummaryCard() }
                                if (data.daySchedule.clashPairs.isNotEmpty()) {
                                    item(key = "month_clash_banner") { selectedDayClashCard() }
                                }
                                if (selectedDayBlocks.isEmpty()) {
                                    item(key = "month_no_blocks") { emptyDayCard() }
                                } else {
                                    items(
                                        items = selectedDayBlocks,
                                        key = { "mblk_${it.block.id}_${it.startMinuteIst}" }
                                    ) { item ->
                                        val status = AvailabilityEngine.sessionLiveStatus(
                                            block = item.block,
                                            dateIst = data.selectedDateIst,
                                            liveKeys = liveKeys,
                                            nextUpcomingKey = nextUpcomingKey
                                        )
                                        MonthDayBlockRow(
                                            item = item,
                                            dateIst = data.selectedDateIst,
                                            liveStatus = status,
                                            onClick = { onTapBlock(item.block) },
                                            onReschedule = { onRescheduleBlock(item.block, data.selectedDateIst) },
                                            onCancel = { onCancelBlock(item.block, data.selectedDateIst) }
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

private data class MonthDaySummary(
    val blockedCount: Int,
    val hasOpenSlots: Boolean,
    val dotHexColors: List<String>,
    val clashCount: Int = 0
)

@Composable
private fun MonthDateCell(
    modifier: Modifier,
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    summary: MonthDaySummary?,
    onClick: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val hasClash = (summary?.clashCount ?: 0) > 0
    val bgColor = when {
        isSelected && hasClash -> palette.conflict
        isSelected -> palette.accent
        hasClash -> palette.conflictSoft
        isToday -> palette.accentSoft
        else -> palette.background
    }
    val borderColor = when {
        isSelected && hasClash -> palette.conflict
        isSelected -> palette.accent
        hasClash -> palette.conflict
        isToday -> palette.accentBorder
        else -> palette.border.copy(alpha = 0.7f)
    }
    val textColor = when {
        isSelected -> if (palette.isDark && !hasClash) Color(0xFF0B1120) else Color.White
        hasClash -> palette.conflict
        isToday -> palette.accentDark
        else -> palette.ink
    }

    Surface(
        modifier = modifier
            .aspectRatio(0.92f)
            .testTag("month_date_${date}"),
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (hasClash) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected || isToday || hasClash) FontWeight.Bold else FontWeight.Medium,
                    color = textColor
                )
                if (hasClash) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Clash on $date",
                        tint = if (isSelected) Color.White else palette.conflict,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }

            // Colored dots for blocked sources + open indicator dot
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dots = summary?.dotHexColors.orEmpty()
                dots.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) textColor.copy(alpha = 0.9f)
                                else parseHexColor(hex, palette.accent)
                            )
                    )
                }
                if (dots.isEmpty() && summary?.hasOpenSlots == true) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) textColor.copy(alpha = 0.75f)
                                else palette.available.copy(alpha = 0.7f)
                            )
                    )
                }
            }

            // Clash indicator or blocked count pill
            val count = summary?.blockedCount ?: 0
            if (hasClash) {
                Text(
                    text = "!${summary?.clashCount}",
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) Color.White else palette.conflict
                )
            } else if (count > 0) {
                Text(
                    text = "${count}b",
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) textColor.copy(alpha = 0.85f) else palette.inkMuted
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun MonthDayBlockRow(
    item: TimelineEntry.BlockItem,
    dateIst: LocalDate,
    liveStatus: SessionLiveStatus,
    onClick: () -> Unit,
    onReschedule: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val sourceColor = parseHexColor(item.source?.colorHex ?: "#2563EB", palette.accent)
    val primaryRange = item.zoneIntervals.firstOrNull()?.rangeWithAbbrev
        ?: "${TimeZoneCatalog.formatMinutesOfDay(item.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(item.endMinuteIst)} IST"
    val studentZone = item.studentZoneInterval

    Card(
        modifier = Modifier
            .fillMaxWidth()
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
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(sourceColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.source?.name ?: "Blocked",
                        style = MaterialTheme.typography.labelMedium,
                        color = sourceColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (liveStatus != SessionLiveStatus.NONE) {
                        SessionStatusPill(status = liveStatus, compact = true)
                    }
                    SessionDateStamp(date = dateIst)
                    if (item.block.recurrenceType == RecurrenceType.WEEKLY) {
                        Icon(
                            imageVector = Icons.Rounded.Repeat,
                            contentDescription = "Weekly",
                            tint = palette.inkMuted,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    if (item.hasOverlap) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.conflictSoft,
                            border = BorderStroke(1.dp, palette.conflictBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Timing clash",
                                    tint = palette.conflict,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "CLASH",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.conflict
                                )
                            }
                        }
                    }
                }
                Text(
                    text = item.block.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = primaryRange,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )

                if (studentZone != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val shift = if (studentZone.dayShiftLabel.isNotEmpty()) " (${studentZone.dayShiftLabel})" else ""
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = palette.accentSoft,
                        border = BorderStroke(1.dp, palette.accentBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = "Student time zone",
                                tint = palette.accentDark,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${studentZone.shortCode}: ${studentZone.rangeWithAbbrev}$shift",
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accentDark
                            )
                        }
                    }
                }

                // Reschedule & Cancel strictly for manually blocked classes
                if (item.block.isManualBlock) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = onReschedule,
                            shape = RoundedCornerShape(8.dp),
                            color = palette.background,
                            border = BorderStroke(1.dp, palette.borderStrong),
                            modifier = Modifier.testTag("month_reschedule_${item.block.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = "Reschedule",
                                    tint = palette.accentDark,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Reschedule",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.ink
                                )
                            }
                        }
                        Surface(
                            onClick = onCancel,
                            shape = RoundedCornerShape(8.dp),
                            color = palette.danger.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("month_cancel_${item.block.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cancel,
                                    contentDescription = "Cancel",
                                    tint = palette.danger,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelSmall,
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

private fun buildMonthCalendarGrid(
    yearMonth: YearMonth,
    weekStartDay: DayOfWeek
): List<List<LocalDate?>> {
    val firstOfMonth = yearMonth.atDay(1)
    val leadingBlanks = (firstOfMonth.dayOfWeek.value - weekStartDay.value + 7) % 7
    val totalDays = yearMonth.lengthOfMonth()
    val cells = mutableListOf<LocalDate?>()
    repeat(leadingBlanks) { cells.add(null) }
    for (day in 1..totalDays) {
        cells.add(yearMonth.atDay(day))
    }
    while (cells.size % 7 != 0) {
        cells.add(null)
    }
    return cells.chunked(7)
}
