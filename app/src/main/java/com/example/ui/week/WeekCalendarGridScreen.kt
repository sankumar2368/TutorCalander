package com.example.ui.week

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.AvailabilityEngine
import com.example.domain.ClashPair
import com.example.domain.SessionLiveStatus
import com.example.domain.SessionOccurrenceKey
import com.example.domain.TimeZoneCatalog
import com.example.model.PRIMARY_TIME_ZONE_ID
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.ui.components.MandanaPageBackground
import com.example.ui.components.MandanaStampStrip
import com.example.ui.components.NotificationBellButton
import com.example.ui.components.SessionDateStamp
import com.example.ui.components.SessionStatusPill
import com.example.ui.components.formatShortDayMonth
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.TutorWorkspaceData
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HOUR_HEIGHT_DP = 64.dp
private val TIME_AXIS_WIDTH_DP = 64.dp
private val HEADER_HEIGHT_DP = 52.dp
private val WEEK_RANGE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
private val LIVE_TS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("hh:mm a · MMM d, yyyy", Locale.US)

private data class PositionedGridBlock(
    val block: ScheduleBlock,
    val source: ScheduleSource?,
    val laneIndex: Int,
    val laneCount: Int,
    val hasOverlap: Boolean,
    val isCancelled: Boolean
)

private data class WeekDayGridModel(
    val date: LocalDate,
    val activeBlocks: List<ScheduleBlock>,
    val cancelledBlocks: List<ScheduleBlock>,
    val clashPairs: List<ClashPair>,
    val positionedBlocks: List<PositionedGridBlock>,
    val totalWorkingMinutes: Int,
    val blockedMinutes: Int,
    val openMinutes: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekCalendarGridScreen(
    data: TutorWorkspaceData,
    nowInstant: Instant,
    isPullRefreshing: Boolean = false,
    snackbarHostState: SnackbarHostState,
    onSelectDate: (LocalDate) -> Unit,
    onShiftWeek: (Long) -> Unit,
    onJumpToToday: () -> Unit,
    onSwitchToMonth: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenShareAvailability: () -> Unit,
    unreadNotificationCount: Int = 0,
    onOpenNotificationsLog: () -> Unit = {},
    onPullToRefresh: () -> Unit = {},
    onAddBlock: () -> Unit,
    onTapEmptySlot: (LocalDate, Int, Int) -> Unit,
    onTapBlock: (ScheduleBlock) -> Unit,
    onRescheduleBlock: (ScheduleBlock, LocalDate) -> Unit = { _, _ -> },
    onCancelBlock: (ScheduleBlock, LocalDate) -> Unit = { _, _ -> }
) {
    val palette = LocalTutorPalette.current
    val sourcesById = remember(data.sources) { data.sources.associateBy { it.id } }
    val activeZoneIds = remember(data.settings) { data.settings.activeDashboardZoneIds() }

    var hideCancelled by rememberSaveable { mutableStateOf(true) }
    var isListView by rememberSaveable { mutableStateOf(false) }
    var selectedGridZoneId by rememberSaveable { mutableStateOf(PRIMARY_TIME_ZONE_ID) }
    val activeGridZoneId = if (selectedGridZoneId in activeZoneIds) selectedGridZoneId else PRIMARY_TIME_ZONE_ID
    val activeZoneOption = remember(activeGridZoneId) { TimeZoneCatalog.optionFor(activeGridZoneId) }
    val activeZoneObj = remember(activeGridZoneId) { ZoneId.of(activeGridZoneId) }

    val nowZdtIst = remember(nowInstant) { nowInstant.atZone(TimeZoneCatalog.IST_ZONE) }
    val nowZdtActive = remember(nowInstant, activeZoneObj) { nowInstant.atZone(activeZoneObj) }
    val todayIst = nowZdtIst.toLocalDate()
    val currentMinuteOfDayActive = nowZdtActive.hour * 60 + nowZdtActive.minute
    val liveTimestampLabel = remember(nowInstant, activeGridZoneId) {
        val abbrev = TimeZoneCatalog.seasonalAbbreviationForDate(activeGridZoneId, nowZdtActive.toLocalDate())
        "${nowZdtActive.format(LIVE_TS_FMT)} $abbrev"
    }

    val weekStart = remember(data.selectedDateIst, data.settings.weekStartDay) {
        AvailabilityEngine.weekStartFor(data.selectedDateIst, data.settings.weekStartDay)
    }
    val weekEnd = remember(weekStart) { weekStart.plusDays(6) }
    val weekRangeLabel = remember(weekStart, weekEnd) {
        "${weekStart.format(WEEK_RANGE_FMT)} – ${weekEnd.format(WEEK_RANGE_FMT)}"
    }

    val (liveKeys, nextUpcomingKey) = remember(data.blocks, nowInstant) {
        AvailabilityEngine.computeLiveAndUpcomingKeys(data.blocks, nowInstant)
    }

    val indexedBlocks = remember(data.blocks) { AvailabilityEngine.indexBlocks(data.blocks) }
    val dayModels = remember(weekStart, indexedBlocks, data.blocks, data.settings, sourcesById, hideCancelled) {
        (0L..6L).map { offset ->
            val date = weekStart.plusDays(offset)
            val activeBlocks = indexedBlocks.blocksOnDate(date)
                .sortedWith(compareBy<ScheduleBlock> { it.startMinuteIst }.thenBy { it.endMinuteIst })
            val cancelledBlocks = if (hideCancelled) {
                emptyList()
            } else {
                indexedBlocks.weeklyBlocks
                    .filter { AvailabilityEngine.isCancelledOccurrence(it, date) }
                    .sortedWith(compareBy<ScheduleBlock> { it.startMinuteIst }.thenBy { it.endMinuteIst })
            }
            val clashPairs = AvailabilityEngine.computeClashPairs(activeBlocks)
            val dayResult = AvailabilityEngine.computeDaySchedule(date, data.settings, activeBlocks, sourcesById)
            val workingMinutes = if (dayResult.workingHoursEnabled) {
                dayResult.workingSegmentsIst.sumOf { it.durationMinutes }
            } else {
                0
            }
            val positionedActive = assignOverlapLanes(
                blocks = activeBlocks,
                sourcesById = sourcesById,
                clashPairs = clashPairs,
                isCancelled = false
            )
            val positionedCancelled = assignOverlapLanes(
                blocks = cancelledBlocks,
                sourcesById = sourcesById,
                clashPairs = emptyList(),
                isCancelled = true
            )
            WeekDayGridModel(
                date = date,
                activeBlocks = activeBlocks,
                cancelledBlocks = cancelledBlocks,
                clashPairs = clashPairs,
                positionedBlocks = positionedActive + positionedCancelled,
                totalWorkingMinutes = workingMinutes,
                blockedMinutes = dayResult.totalBlockedMinutes,
                openMinutes = dayResult.availableMinutes
            )
        }
    }

    val totalMarkedMinutes = remember(dayModels) { dayModels.sumOf { it.totalWorkingMinutes } }
    val totalBlockedMinutes = remember(dayModels) { dayModels.sumOf { it.blockedMinutes } }
    val totalOpenMinutes = remember(dayModels) { dayModels.sumOf { it.openMinutes } }
    val totalClashCount = remember(dayModels) { dayModels.sumOf { it.clashPairs.size } }
    val firstClashDate = remember(dayModels) { dayModels.firstOrNull { it.clashPairs.isNotEmpty() }?.date }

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
                                text = stringResource(R.string.label_week_calendar),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = liveTimestampLabel,
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("week_open_search_button")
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
                        Surface(
                            onClick = onOpenShareAvailability,
                            shape = RoundedCornerShape(10.dp),
                            color = palette.availableSoft,
                            border = BorderStroke(1.dp, palette.availableBorder),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("week_share_availability_button")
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
                MandanaStampStrip(height = 10.dp)
                HorizontalDivider(color = palette.border)
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddBlock,
                containerColor = palette.accent,
                contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("week_add_block_fab"),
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
                .padding(innerPadding)
        ) {
            MandanaPageBackground(modifier = Modifier.fillMaxSize())
            PullToRefreshBox(
                isRefreshing = isPullRefreshing,
                onRefresh = onPullToRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Controls Bar matching the reference screenshot
                    Surface(
                        color = palette.surface,
                        border = BorderStroke(0.5.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Week | Month pill toggle
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = palette.background,
                                    border = BorderStroke(1.dp, palette.border)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = palette.danger,
                                            modifier = Modifier.padding(2.dp)
                                        ) {
                                            Text(
                                                text = "Week",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                        Text(
                                            text = "Month",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.inkSecondary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(9.dp))
                                                .clickable(onClick = onSwitchToMonth)
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("week_switch_to_month")
                                        )
                                    }
                                }

                                // Date range stepper
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    IconButton(
                                        onClick = { onShiftWeek(-1) },
                                        modifier = Modifier.testTag("week_grid_prev")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                            contentDescription = stringResource(R.string.cd_previous_week),
                                            tint = palette.ink
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = weekRangeLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (todayIst.isBefore(weekStart) || todayIst.isAfter(weekEnd)) {
                                            Text(
                                                text = "Jump to Today",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.accent,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .clickable(onClick = onJumpToToday)
                                                    .padding(horizontal = 4.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onShiftWeek(1) },
                                        modifier = Modifier.testTag("week_grid_next")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.cd_next_week),
                                            tint = palette.ink
                                        )
                                    }
                                }
                            }

                            // Second row: Hide cancelled checkbox + Calendar View | List View toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { hideCancelled = !hideCancelled }
                                        .padding(end = 8.dp)
                                        .testTag("week_hide_cancelled_toggle")
                                ) {
                                    Checkbox(
                                        checked = hideCancelled,
                                        onCheckedChange = { hideCancelled = it },
                                        colors = CheckboxDefaults.colors(checkedColor = palette.accent)
                                    )
                                    Text(
                                        text = "Hide cancelled",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.ink
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = palette.background,
                                    border = BorderStroke(1.dp, palette.border)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(2.dp)
                                    ) {
                                        Surface(
                                            onClick = { isListView = false },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (!isListView) palette.accent else Color.Transparent,
                                            modifier = Modifier.testTag("week_mode_calendar_view")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CalendarViewWeek,
                                                    contentDescription = "Calendar view",
                                                    tint = if (!isListView) {
                                                        if (palette.isDark) Color(0xFF0B1120) else Color.White
                                                    } else palette.inkSecondary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Calendar",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (!isListView) {
                                                        if (palette.isDark) Color(0xFF0B1120) else Color.White
                                                    } else palette.inkSecondary
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = { isListView = true },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isListView) palette.accent else Color.Transparent,
                                            modifier = Modifier.testTag("week_mode_list_view")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.FormatListBulleted,
                                                    contentDescription = "List view",
                                                    tint = if (isListView) {
                                                        if (palette.isDark) Color(0xFF0B1120) else Color.White
                                                    } else palette.inkSecondary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "List",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isListView) {
                                                        if (palette.isDark) Color(0xFF0B1120) else Color.White
                                                    } else palette.inkSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (activeZoneIds.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = "Active time zones",
                                        tint = palette.inkMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    activeZoneIds.forEach { tzId ->
                                        val opt = remember(tzId) { TimeZoneCatalog.optionFor(tzId) }
                                        val abbrev = remember(tzId, weekStart) {
                                            TimeZoneCatalog.seasonalAbbreviationForDate(tzId, weekStart)
                                        }
                                        val isActive = tzId == activeGridZoneId
                                        Surface(
                                            onClick = { selectedGridZoneId = tzId },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isActive) palette.accent else palette.background,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isActive) palette.accent else palette.border
                                            ),
                                            modifier = Modifier.testTag("week_tz_toggle_${opt.shortCode.lowercase()}")
                                        ) {
                                            Text(
                                                text = "${opt.shortCode} ($abbrev)",
                                                fontFamily = MonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isActive) {
                                                    if (palette.isDark) Color(0xFF0B1120) else Color.White
                                                } else palette.inkSecondary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // KPI Summary Strip (Total marked, Utilised, Non-utilised, Clashes)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WeekKpiPill(
                            label = "Marked",
                            value = AvailabilityEngine.formatDurationHours(totalMarkedMinutes),
                            valueColor = palette.ink
                        )
                        WeekKpiPill(
                            label = "Utilised",
                            value = AvailabilityEngine.formatDurationHours(totalBlockedMinutes),
                            valueColor = palette.accentDark
                        )
                        WeekKpiPill(
                            label = "Open",
                            value = AvailabilityEngine.formatDurationHours(totalOpenMinutes),
                            valueColor = palette.availableDark
                        )
                        Surface(
                            onClick = { if (firstClashDate != null) onSelectDate(firstClashDate) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (totalClashCount > 0) palette.conflictSoft else palette.surface,
                            border = BorderStroke(
                                1.dp,
                                if (totalClashCount > 0) palette.conflictBorder else palette.border
                            ),
                            modifier = Modifier.testTag("week_clash_kpi_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (totalClashCount > 0) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = "Clashes detected",
                                        tint = palette.conflict,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = "Clashes: ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (totalClashCount > 0) palette.conflict else palette.inkSecondary
                                )
                                Text(
                                    text = "$totalClashCount",
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (totalClashCount > 0) palette.conflict else palette.ink
                                )
                            }
                        }
                    }

                    // Main Content: Calendar Grid OR List View
                    if (isListView) {
                        WeekListView(
                            dayModels = dayModels,
                            todayIst = todayIst,
                            activeGridZoneId = activeGridZoneId,
                            activeZoneShortCode = activeZoneOption.shortCode,
                            liveKeys = liveKeys,
                            nextUpcomingKey = nextUpcomingKey,
                            sourcesById = sourcesById,
                            onTapBlock = onTapBlock,
                            onTapAddForDate = { d -> onTapEmptySlot(d, 540, 600) },
                            onRescheduleBlock = onRescheduleBlock,
                            onCancelBlock = onCancelBlock
                        )
                    } else {
                        WeekTimeGridBody(
                            dayModels = dayModels,
                            selectedDateIst = data.selectedDateIst,
                            todayIst = todayIst,
                            activeGridZoneId = activeGridZoneId,
                            activeZoneShortCode = activeZoneOption.shortCode,
                            currentMinuteOfDayActive = currentMinuteOfDayActive,
                            liveKeys = liveKeys,
                            nextUpcomingKey = nextUpcomingKey,
                            onSelectDate = onSelectDate,
                            onTapEmptySlot = onTapEmptySlot,
                            onTapBlock = onTapBlock
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekKpiPill(
    label: String,
    value: String,
    valueColor: Color
) {
    val palette = LocalTutorPalette.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$label: ",
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkSecondary
            )
            Text(
                text = value,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                color = valueColor
            )
        }
    }
}

@Composable
private fun WeekTimeGridBody(
    dayModels: List<WeekDayGridModel>,
    selectedDateIst: LocalDate,
    todayIst: LocalDate,
    activeGridZoneId: String,
    activeZoneShortCode: String,
    currentMinuteOfDayActive: Int,
    liveKeys: Set<SessionOccurrenceKey>,
    nextUpcomingKey: SessionOccurrenceKey?,
    onSelectDate: (LocalDate) -> Unit,
    onTapEmptySlot: (LocalDate, Int, Int) -> Unit,
    onTapBlock: (ScheduleBlock) -> Unit
) {
    val palette = LocalTutorPalette.current
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val density = LocalDensity.current

    // Compute offset delta from IST to selected active timezone for left-axis labels (DST-aware for weekStart)
    val anchorDate = dayModels.firstOrNull()?.date ?: todayIst
    val axisOffsetMinutes = remember(activeGridZoneId, anchorDate) {
        if (activeGridZoneId == PRIMARY_TIME_ZONE_ID) 0
        else {
            val zdtIst = anchorDate.atTime(12, 0).atZone(TimeZoneCatalog.IST_ZONE)
            val zdtTarget = zdtIst.withZoneSameInstant(ZoneId.of(activeGridZoneId))
            (zdtTarget.offset.totalSeconds - zdtIst.offset.totalSeconds) / 60
        }
    }

    // Auto-scroll smoothly near the earliest class of the week (or current hour minus 1h)
    val initialScrollMinute = remember(dayModels.firstOrNull()?.date) {
        val earliest = dayModels.flatMap { it.activeBlocks }.minOfOrNull { it.startMinuteIst }
        val anchor = earliest ?: (currentMinuteOfDayActive - 60).coerceAtLeast(0)
        (anchor - 45).coerceIn(0, 1200)
    }
    LaunchedEffect(initialScrollMinute) {
        val px = with(density) { (HOUR_HEIGHT_DP * (initialScrollMinute / 60f)).roundToPx() }
        verticalScroll.scrollTo(px)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
    ) {
        val availableForDays = (maxWidth - TIME_AXIS_WIDTH_DP).coerceAtLeast(136.dp * 7)
        val dayColumnWidth: Dp = maxOf(136.dp, availableForDays / 7f)
        val totalGridHeight: Dp = HOUR_HEIGHT_DP * 24

        Column(modifier = Modifier.fillMaxSize()) {
            // Sticky Header Row: corner + 7 day headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP)
                    .background(palette.surface)
            ) {
                Box(
                    modifier = Modifier
                        .width(TIME_AXIS_WIDTH_DP)
                        .fillMaxHeight()
                        .background(palette.background),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeZoneShortCode,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accentDark
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScroll)
                ) {
                    dayModels.forEach { dayModel ->
                        val date = dayModel.date
                        val isToday = date == todayIst
                        val isSelected = date == selectedDateIst
                        val isSunday = date.dayOfWeek == DayOfWeek.SUNDAY
                        val hasClash = dayModel.clashPairs.isNotEmpty()
                        val dayAbbrev = date.dayOfWeek.name.take(3).lowercase(Locale.US)
                            .replaceFirstChar { it.uppercase() }

                        Box(
                            modifier = Modifier
                                .width(dayColumnWidth)
                                .fillMaxHeight()
                                .background(
                                    when {
                                        hasClash -> palette.conflictSoft
                                        isToday -> palette.accentSoft
                                        isSelected -> palette.background
                                        else -> palette.surface
                                    }
                                )
                                .border(
                                    width = if (hasClash) 1.dp else 0.5.dp,
                                    color = if (hasClash) palette.conflictBorder else palette.border
                                )
                                .clickable { onSelectDate(date) }
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "$dayAbbrev ${date.dayOfMonth}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isToday || hasClash) FontWeight.Bold else FontWeight.SemiBold,
                                        color = when {
                                            hasClash -> palette.conflict
                                            isToday -> palette.accentDark
                                            isSunday -> palette.danger
                                            else -> palette.ink
                                        }
                                    )
                                    if (hasClash) {
                                        Surface(
                                            shape = CircleShape,
                                            color = palette.conflict
                                        ) {
                                            Text(
                                                text = "!${dayModel.clashPairs.size}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                if (dayModel.activeBlocks.isNotEmpty()) {
                                    Text(
                                        text = "${dayModel.activeBlocks.size} cls · ${AvailabilityEngine.formatDurationHours(dayModel.blockedMinutes)}",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 9.sp,
                                        color = if (hasClash) palette.conflict else palette.inkMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.borderStrong)

            // Scrollable 24-hour body with sticky left time axis
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll)
                    .padding(bottom = 96.dp)
            ) {
                // Sticky left time labels (12:00 AM .. 11:00 PM)
                Column(
                    modifier = Modifier
                        .width(TIME_AXIS_WIDTH_DP)
                        .height(totalGridHeight)
                        .background(palette.background)
                ) {
                    for (hour in 0..23) {
                        val axisMinute = ((hour * 60 + axisOffsetMinutes) % 1440 + 1440) % 1440
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HOUR_HEIGHT_DP)
                                .padding(end = 6.dp, top = 2.dp),
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Text(
                                text = TimeZoneCatalog.formatMinutesOfDay(axisMinute),
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = palette.inkMuted,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Horizontally scrollable 7 day columns
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScroll)
                ) {
                    Row(modifier = Modifier.height(totalGridHeight)) {
                        dayModels.forEach { dayModel ->
                            val isToday = dayModel.date == todayIst
                            val hasClash = dayModel.clashPairs.isNotEmpty()
                            DayGridColumn(
                                dayModel = dayModel,
                                columnWidth = dayColumnWidth,
                                totalHeight = totalGridHeight,
                                isToday = isToday,
                                hasClash = hasClash,
                                activeGridZoneId = activeGridZoneId,
                                currentMinuteOfDayActive = currentMinuteOfDayActive,
                                axisOffsetMinutes = axisOffsetMinutes,
                                liveKeys = liveKeys,
                                nextUpcomingKey = nextUpcomingKey,
                                onTapEmptySlot = onTapEmptySlot,
                                onTapBlock = onTapBlock
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayGridColumn(
    dayModel: WeekDayGridModel,
    columnWidth: Dp,
    totalHeight: Dp,
    isToday: Boolean,
    hasClash: Boolean,
    activeGridZoneId: String,
    currentMinuteOfDayActive: Int,
    axisOffsetMinutes: Int,
    liveKeys: Set<SessionOccurrenceKey>,
    nextUpcomingKey: SessionOccurrenceKey?,
    onTapEmptySlot: (LocalDate, Int, Int) -> Unit,
    onTapBlock: (ScheduleBlock) -> Unit
) {
    val palette = LocalTutorPalette.current
    val dashedStrokeColor = palette.accent.copy(alpha = if (palette.isDark) 0.45f else 0.55f)
    val solidBorderColor = if (hasClash) palette.conflictBorder else palette.border

    Box(
        modifier = Modifier
            .width(columnWidth)
            .height(totalHeight)
            .background(
                when {
                    hasClash -> palette.conflictSoft.copy(alpha = 0.45f)
                    isToday -> palette.accentSoft.copy(alpha = 0.25f)
                    else -> palette.surface
                }
            )
            .border(0.5.dp, solidBorderColor)
    ) {
        // Dashed horizontal half-hour borders (matching screenshot)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            val totalSlots = 48 // 30-min intervals across 24h
            val slotH = size.height / totalSlots
            for (slot in 0..totalSlots) {
                val y = slot * slotH
                val isHourLine = slot % 2 == 0
                drawLine(
                    color = dashedStrokeColor.copy(alpha = if (isHourLine) 0.55f else 0.28f),
                    start = Offset(3f, y),
                    end = Offset(size.width - 3f, y),
                    strokeWidth = if (isHourLine) 1.5f else 1f,
                    pathEffect = dashEffect
                )
            }
        }

        // Interactive 30-minute empty slot tap targets (defaulting to 1-hour duration)
        Column(modifier = Modifier.fillMaxSize()) {
            for (slot in 0 until 48) {
                val slotStartMin = slot * 30
                val slotEndMin = (slotStartMin + 60).coerceAtMost(1440)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HOUR_HEIGHT_DP / 2f)
                        .clickable { onTapEmptySlot(dayModel.date, slotStartMin, slotEndMin) }
                )
            }
        }

        // Render session blocks proportionally with side-by-side overlap splitting
        val horizontalPadding = 3.dp
        val innerGap = 2.dp
        val usableWidth = columnWidth - (horizontalPadding * 2)

        dayModel.positionedBlocks.forEach { positioned ->
            val blk = positioned.block
            val startMin = blk.startMinuteIst.coerceIn(0, 1439)
            val endMin = blk.endMinuteIst.coerceIn(startMin + 15, 1440)
            val topDp = HOUR_HEIGHT_DP * (startMin / 60f)
            val heightDp = (HOUR_HEIGHT_DP * ((endMin - startMin) / 60f)).coerceAtLeast(32.dp)
            val laneCount = positioned.laneCount.coerceAtLeast(1)
            val laneWidth = (usableWidth - innerGap * (laneCount - 1)) / laneCount
            val leftOffset = horizontalPadding + (laneWidth + innerGap) * positioned.laneIndex

            val baseColor = if (positioned.isCancelled) {
                palette.inkMuted.copy(alpha = 0.22f)
            } else {
                parseHexColor(positioned.source?.colorHex ?: "#EA580C", palette.accent)
            }
            val darkPillColor = if (positioned.isCancelled) {
                palette.inkMuted.copy(alpha = 0.55f)
            } else {
                baseColor.copy(
                    red = (baseColor.red * 0.68f).coerceIn(0f, 1f),
                    green = (baseColor.green * 0.68f).coerceIn(0f, 1f),
                    blue = (baseColor.blue * 0.68f).coerceIn(0f, 1f),
                    alpha = 0.92f
                )
            }
            val contentTextColor = if (positioned.isCancelled) palette.ink else Color.White
            val sourceLabel = positioned.source?.name ?: "Blocked"
            val liveStatus = if (positioned.isCancelled) SessionLiveStatus.NONE else {
                AvailabilityEngine.sessionLiveStatus(
                    block = blk,
                    dateIst = dayModel.date,
                    liveKeys = liveKeys,
                    nextUpcomingKey = nextUpcomingKey
                )
            }
            val displayTimeText = remember(dayModel.date, startMin, endMin, activeGridZoneId) {
                if (activeGridZoneId == PRIMARY_TIME_ZONE_ID) {
                    "${TimeZoneCatalog.formatMinutesOfDay(startMin)}–${TimeZoneCatalog.formatMinutesOfDay(endMin)}"
                } else {
                    val conv = TimeZoneCatalog.convertIstIntervalToZone(
                        istDate = dayModel.date,
                        startMinuteIst = startMin,
                        endMinuteIst = endMin,
                        targetZoneIdStr = activeGridZoneId
                    )
                    val shift = if (conv.dayShiftLabel.isNotEmpty()) " ${conv.dayShiftLabel}" else ""
                    "${conv.startTimeText}–${conv.endTimeText}$shift"
                }
            }
            val studentTimeShort = blk.studentTimeZoneId
                ?.takeIf { it.isNotBlank() && it != activeGridZoneId }
                ?.let { tzId ->
                    val conv = TimeZoneCatalog.convertIstIntervalToZone(
                        istDate = dayModel.date,
                        startMinuteIst = startMin,
                        endMinuteIst = endMin,
                        targetZoneIdStr = tzId
                    )
                    "${conv.shortCode}: ${conv.startTimeText}"
                }

            Surface(
                onClick = { onTapBlock(blk) },
                shape = RoundedCornerShape(8.dp),
                color = baseColor,
                border = when {
                    liveStatus == SessionLiveStatus.LIVE -> BorderStroke(2.dp, palette.danger)
                    positioned.hasOverlap -> BorderStroke(2.dp, palette.conflict)
                    positioned.isCancelled -> BorderStroke(1.dp, palette.inkMuted.copy(alpha = 0.5f))
                    else -> BorderStroke(0.5.dp, Color.Black.copy(alpha = 0.12f))
                },
                modifier = Modifier
                    .offset(x = leftOffset, y = topDp)
                    .width(laneWidth)
                    .height(heightDp)
                    .padding(vertical = 1.dp)
                    .testTag("week_grid_block_${blk.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Darker pill header inside the card (matching screenshot)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = darkPillColor,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = if (positioned.isCancelled) "CANCELLED" else sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                        if (liveStatus != SessionLiveStatus.NONE) {
                            Spacer(modifier = Modifier.width(2.dp))
                            SessionStatusPill(
                                status = liveStatus,
                                compact = true,
                                onDarkBackground = true
                            )
                        } else if (positioned.hasOverlap) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = palette.conflict
                            ) {
                                Text(
                                    text = "CLASH",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = blk.title,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentTextColor,
                        textDecoration = if (positioned.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = displayTimeText,
                        fontFamily = MonoFontFamily,
                        fontSize = 8.5.sp,
                        color = contentTextColor.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (studentTimeShort != null && heightDp >= 64.dp && laneCount == 1) {
                        Text(
                            text = "${formatShortDayMonth(dayModel.date)} · $studentTimeShort",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.5.sp,
                            color = contentTextColor.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (heightDp >= 64.dp && laneCount == 1) {
                        Text(
                            text = formatShortDayMonth(dayModel.date),
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            color = contentTextColor.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Red current-time indicator line with dot (positioned relative to IST axis aligned with active zone offset)
        if (isToday) {
            val nowYMinute = ((currentMinuteOfDayActive - axisOffsetMinutes) % 1440 + 1440) % 1440
            val nowYDp = HOUR_HEIGHT_DP * (nowYMinute / 60f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (nowYDp - 4.dp).coerceAtLeast(0.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.danger)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .background(palette.danger)
                )
            }
        }
    }
}

@Composable
private fun WeekListView(
    dayModels: List<WeekDayGridModel>,
    todayIst: LocalDate,
    activeGridZoneId: String,
    activeZoneShortCode: String,
    liveKeys: Set<SessionOccurrenceKey>,
    nextUpcomingKey: SessionOccurrenceKey?,
    sourcesById: Map<String, ScheduleSource>,
    onTapBlock: (ScheduleBlock) -> Unit,
    onTapAddForDate: (LocalDate) -> Unit,
    onRescheduleBlock: (ScheduleBlock, LocalDate) -> Unit,
    onCancelBlock: (ScheduleBlock, LocalDate) -> Unit
) {
    val palette = LocalTutorPalette.current
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 1040.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(dayModels, key = { it.date.toString() }) { model ->
            val hasClash = model.clashPairs.isNotEmpty()
            val isToday = model.date == todayIst
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                border = BorderStroke(
                    width = if (hasClash) 1.5.dp else 1.dp,
                    color = if (hasClash) palette.conflict else if (isToday) palette.accentBorder else palette.border
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = TimeZoneCatalog.formatDateHeading(model.date),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (hasClash) palette.conflict else if (isToday) palette.accentDark else palette.ink
                                )
                                if (hasClash) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = palette.conflict
                                    ) {
                                        Text(
                                            text = "${model.clashPairs.size} CLASH",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${model.activeBlocks.size} blocked · ${AvailabilityEngine.formatDurationHours(model.blockedMinutes)} busy · ${AvailabilityEngine.formatDurationHours(model.openMinutes)} open",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                        TextButton(onClick = { onTapAddForDate(model.date) }) {
                            Text("+ Add")
                        }
                    }

                    if (hasClash) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.conflictSoft,
                            border = BorderStroke(1.dp, palette.conflictBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(9.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                model.clashPairs.forEach { pair ->
                                    Text(
                                        text = "⚠ \"${pair.first.title}\" overlaps \"${pair.second.title}\" (${TimeZoneCatalog.formatMinutesOfDay(pair.overlapStartMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(pair.overlapEndMinuteIst)} IST)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.conflict,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    if (model.activeBlocks.isEmpty() && model.cancelledBlocks.isEmpty()) {
                        Text(
                            text = if (model.totalWorkingMinutes > 0) "All working hours open." else "Day off.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkMuted
                        )
                    } else {
                        val clashIds = model.clashPairs.flatMap { listOf(it.first.id, it.second.id) }.toSet()
                        model.activeBlocks.forEach { blk ->
                            val src = sourcesById[blk.sourceId]
                            val srcColor = parseHexColor(src?.colorHex ?: "#2563EB", palette.accent)
                            val isClashing = blk.id in clashIds
                            Surface(
                                onClick = { onTapBlock(blk) },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.background,
                                border = BorderStroke(1.dp, if (isClashing) palette.conflictBorder else palette.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isClashing) palette.conflict else srcColor)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = src?.name ?: "Blocked",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = srcColor,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            val rowStatus = AvailabilityEngine.sessionLiveStatus(
                                                block = blk,
                                                dateIst = model.date,
                                                liveKeys = liveKeys,
                                                nextUpcomingKey = nextUpcomingKey
                                            )
                                            if (rowStatus != SessionLiveStatus.NONE) {
                                                SessionStatusPill(status = rowStatus, compact = true)
                                            }
                                            SessionDateStamp(date = model.date)
                                            if (isClashing) {
                                                Text(
                                                    text = "CLASH",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.conflict,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = blk.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = palette.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val rowTimeLabel = if (activeGridZoneId == PRIMARY_TIME_ZONE_ID) {
                                            "${TimeZoneCatalog.formatMinutesOfDay(blk.startMinuteIst)} – ${TimeZoneCatalog.formatMinutesOfDay(blk.endMinuteIst)} IST"
                                        } else {
                                            val conv = TimeZoneCatalog.convertIstIntervalToZone(
                                                model.date, blk.startMinuteIst, blk.endMinuteIst, activeGridZoneId
                                            )
                                            val shift = if (conv.dayShiftLabel.isNotEmpty()) " (${conv.dayShiftLabel})" else ""
                                            "$activeZoneShortCode: ${conv.rangeWithAbbrev}$shift · IST ${TimeZoneCatalog.formatMinutesOfDay(blk.startMinuteIst)}"
                                        }
                                        Text(
                                            text = rowTimeLabel,
                                            fontFamily = MonoFontFamily,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.inkSecondary
                                        )
                                        blk.studentTimeZoneId?.takeIf { it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id }?.let { tzId ->
                                            val conv = TimeZoneCatalog.convertIstIntervalToZone(
                                                model.date, blk.startMinuteIst, blk.endMinuteIst, tzId
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(top = 2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Public,
                                                    contentDescription = "Student time zone",
                                                    tint = palette.accentDark,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "${conv.shortCode}: ${conv.rangeWithAbbrev}",
                                                    fontFamily = MonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.accentDark
                                                )
                                            }
                                        }
                                        if (blk.isManualBlock) {
                                            Row(
                                                modifier = Modifier.padding(top = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    onClick = { onRescheduleBlock(blk, model.date) },
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = palette.surface,
                                                    border = BorderStroke(1.dp, palette.borderStrong)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Schedule,
                                                            contentDescription = "Reschedule",
                                                            tint = palette.accentDark,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Reschedule", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                                Surface(
                                                    onClick = { onCancelBlock(blk, model.date) },
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = palette.danger.copy(alpha = 0.08f),
                                                    border = BorderStroke(1.dp, palette.danger.copy(alpha = 0.35f))
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Cancel,
                                                            contentDescription = "Cancel",
                                                            tint = palette.danger,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            "Cancel",
                                                            style = MaterialTheme.typography.labelSmall,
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

                        model.cancelledBlocks.forEach { blk ->
                            Surface(
                                onClick = { onTapBlock(blk) },
                                shape = RoundedCornerShape(10.dp),
                                color = palette.background.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, palette.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${blk.title} (Cancelled)",
                                        style = MaterialTheme.typography.bodySmall,
                                        textDecoration = TextDecoration.LineThrough,
                                        color = palette.inkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${TimeZoneCatalog.formatMinutesOfDay(blk.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(blk.endMinuteIst)}",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.inkMuted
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

/**
 * Splits overlapping blocks inside a day column into side-by-side horizontal lanes
 * so every clashing session is separately visible and tappable.
 */
private fun assignOverlapLanes(
    blocks: List<ScheduleBlock>,
    sourcesById: Map<String, ScheduleSource>,
    clashPairs: List<ClashPair>,
    isCancelled: Boolean
): List<PositionedGridBlock> {
    if (blocks.isEmpty()) return emptyList()
    val sorted = blocks.sortedWith(
        compareBy<ScheduleBlock> { it.startMinuteIst }.thenByDescending { it.endMinuteIst }
    )
    val overlappingRefs = clashPairs.flatMap { listOf(it.first.id.ifBlank { it.first.title }, it.second.id.ifBlank { it.second.title }) }.toSet()

    // Group into connected overlapping clusters
    val clusters = mutableListOf<MutableList<ScheduleBlock>>()
    var currentCluster = mutableListOf<ScheduleBlock>()
    var clusterEnd = -1
    for (blk in sorted) {
        if (currentCluster.isEmpty()) {
            currentCluster.add(blk)
            clusterEnd = blk.endMinuteIst
        } else if (blk.startMinuteIst < clusterEnd) {
            currentCluster.add(blk)
            clusterEnd = maxOf(clusterEnd, blk.endMinuteIst)
        } else {
            clusters.add(currentCluster)
            currentCluster = mutableListOf(blk)
            clusterEnd = blk.endMinuteIst
        }
    }
    if (currentCluster.isNotEmpty()) clusters.add(currentCluster)

    val result = mutableListOf<PositionedGridBlock>()
    for (cluster in clusters) {
        val laneEndTimes = mutableListOf<Int>()
        val placed = mutableListOf<Pair<ScheduleBlock, Int>>()
        for (blk in cluster) {
            var assignedLane = laneEndTimes.indexOfFirst { it <= blk.startMinuteIst }
            if (assignedLane == -1) {
                assignedLane = laneEndTimes.size
                laneEndTimes.add(blk.endMinuteIst)
            } else {
                laneEndTimes[assignedLane] = blk.endMinuteIst
            }
            placed.add(blk to assignedLane)
        }
        val totalLanes = laneEndTimes.size.coerceAtLeast(1)
        for ((blk, lane) in placed) {
            val key = blk.id.ifBlank { blk.title }
            result.add(
                PositionedGridBlock(
                    block = blk,
                    source = sourcesById[blk.sourceId],
                    laneIndex = lane,
                    laneCount = totalLanes,
                    hasOverlap = !isCancelled && key in overlappingRefs,
                    isCancelled = isCancelled
                )
            )
        }
    }
    return result
}
