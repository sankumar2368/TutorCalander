package com.example.ui.month

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Repeat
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
import com.example.domain.TimeZoneCatalog
import com.example.domain.TimelineEntry
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.ui.components.MandanaStampStrip
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.TutorWorkspaceData
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthCalendarScreen(
    data: TutorWorkspaceData,
    snackbarHostState: SnackbarHostState,
    onSelectDate: (LocalDate) -> Unit,
    onShiftMonth: (Long) -> Unit,
    onJumpToToday: () -> Unit,
    onOpenDayViewForSelectedDate: () -> Unit,
    onOpenShareAvailability: () -> Unit,
    onAddBlock: () -> Unit,
    onTapBlock: (ScheduleBlock) -> Unit
) {
    val palette = LocalTutorPalette.current
    val todayIst = remember { LocalDate.now(TimeZoneCatalog.IST_ZONE) }
    val monthTitle = remember(data.visibleMonth) {
        data.visibleMonth.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
    }
    val sourcesById = remember(data.sources) { data.sources.associateBy { it.id } }

    // Precompute month cells (leading blanks + days of month) and per-day block counts/colors
    val monthGridRows = remember(data.visibleMonth) {
        buildMonthCalendarGrid(data.visibleMonth)
    }

    val dayMetaByDate = remember(data.visibleMonth, data.blocks, data.settings) {
        val map = mutableMapOf<LocalDate, MonthDaySummary>()
        val daysInMonth = data.visibleMonth.lengthOfMonth()
        for (d in 1..daysInMonth) {
            val date = data.visibleMonth.atDay(d)
            val blocksOnDay = data.blocks.filter { AvailabilityEngine.occursOnDate(it, date) }
            val freeSlots = AvailabilityEngine.computeFreeIntervals(date, data.settings, blocksOnDay)
            val dotColors = blocksOnDay
                .map { blk -> sourcesById[blk.sourceId]?.colorHex ?: "#2563EB" }
                .distinct()
                .take(3)
            map[date] = MonthDaySummary(
                blockedCount = blocksOnDay.size,
                hasOpenSlots = freeSlots.isNotEmpty(),
                dotHexColors = dotColors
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Full Month Calendar Card
                item(key = "month_grid_card") {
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

                            // Weekday headers (Mon - Sun)
                            Row(modifier = Modifier.fillMaxWidth()) {
                                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { dayLabel ->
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
                                            text = "Open slots",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.inkMuted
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

                // Selected Day Summary Strip
                item(key = "selected_day_summary") {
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

                // Selected Day Blocked Events List
                if (selectedDayBlocks.isEmpty()) {
                    item(key = "month_no_blocks") {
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
                } else {
                    items(
                        items = selectedDayBlocks,
                        key = { "mblk_${it.block.id}_${it.startMinuteIst}" }
                    ) { item ->
                        MonthDayBlockRow(
                            item = item,
                            onClick = { onTapBlock(item.block) }
                        )
                    }
                }
            }
        }
    }
}

private data class MonthDaySummary(
    val blockedCount: Int,
    val hasOpenSlots: Boolean,
    val dotHexColors: List<String>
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
    val bgColor = when {
        isSelected -> palette.accent
        isToday -> palette.accentSoft
        else -> palette.background
    }
    val borderColor = when {
        isSelected -> palette.accent
        isToday -> palette.accentBorder
        else -> palette.border.copy(alpha = 0.7f)
    }
    val textColor = when {
        isSelected -> if (palette.isDark) Color(0xFF0B1120) else Color.White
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
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )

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

            // Tiny blocked count pill if 2+ sessions
            val count = summary?.blockedCount ?: 0
            if (count > 0) {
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
    onClick: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val sourceColor = parseHexColor(item.source?.colorHex ?: "#2563EB", palette.accent)
    val primaryRange = item.zoneIntervals.firstOrNull()?.rangeWithAbbrev
        ?: "${TimeZoneCatalog.formatMinutesOfDay(item.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(item.endMinuteIst)} IST"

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
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(42.dp)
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
            }
        }
    }
}

private fun buildMonthCalendarGrid(yearMonth: YearMonth): List<List<LocalDate?>> {
    val firstOfMonth = yearMonth.atDay(1)
    // Monday = 1 -> 0 leading blanks; Sunday = 7 -> 6 leading blanks
    val leadingBlanks = (firstOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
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
