package com.example.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AvailabilityEngine
import com.example.domain.CompanyStatSlice
import com.example.domain.StatsBarBucket
import com.example.domain.StatsCalculator
import com.example.domain.StatsOriginFilter
import com.example.domain.StatsRangeFilter
import com.example.domain.WeekdayLoadStat
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.TutorSettings
import com.example.ui.components.MandanaPageBackground
import com.example.ui.components.MandanaStampStrip
import com.example.ui.components.NotificationBellButton
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.parseHexColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class TrendMetricMode(val label: String) {
    SESSIONS("Sessions"),
    HOURS("Hours")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    settings: TutorSettings,
    sources: List<ScheduleSource>,
    blocks: List<ScheduleBlock>,
    todayIst: LocalDate,
    onOpenSearch: () -> Unit,
    onOpenShare: () -> Unit,
    unreadNotificationCount: Int = 0,
    onOpenNotificationsLog: () -> Unit = {}
) {
    val palette = LocalTutorPalette.current
    val sourcesById = remember(sources) { sources.associateBy { it.id } }

    var rangeFilter by rememberSaveable { mutableStateOf(StatsRangeFilter.THIS_MONTH) }
    var selectedSourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var originFilter by rememberSaveable { mutableStateOf(StatsOriginFilter.ALL) }
    var trendMode by rememberSaveable { mutableStateOf(TrendMetricMode.SESSIONS) }

    val stats = remember(blocks, sourcesById, settings, todayIst, rangeFilter, selectedSourceId, originFilter) {
        StatsCalculator.compute(
            blocks = blocks,
            sourcesById = sourcesById,
            settings = settings,
            anchorDateIst = todayIst,
            rangeFilter = rangeFilter,
            sourceIdFilter = selectedSourceId,
            originFilter = originFilter
        )
    }

    val rangeFormatter = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val dateSpanSubtitle = remember(stats.rangeStart, stats.rangeEnd) {
        "${stats.rangeStart.format(rangeFormatter)} – ${stats.rangeEnd.format(rangeFormatter)}"
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = palette.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = palette.surface,
                        titleContentColor = palette.ink
                    ),
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.label_stats),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.ink
                            )
                            Text(
                                text = "$dateSpanSubtitle · ${rangeFilter.label}",
                                style = MaterialTheme.typography.labelSmall,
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
                                imageVector = Icons.Outlined.Search,
                                contentDescription = stringResource(R.string.cd_search),
                                tint = palette.ink
                            )
                        }
                        NotificationBellButton(
                            unreadCount = unreadNotificationCount,
                            onClick = onOpenNotificationsLog
                        )
                        IconButton(
                            onClick = onOpenShare,
                            modifier = Modifier.testTag("share_availability_top_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.cd_share_availability),
                                tint = palette.accent
                            )
                        }
                    }
                )
                MandanaStampStrip()
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            MandanaPageBackground(modifier = Modifier.fillMaxSize())

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Multi-facet Filters Card
                item(key = "stats_filters") {
                    StatsFiltersCard(
                        rangeFilter = rangeFilter,
                        onRangeSelected = { rangeFilter = it },
                        sources = sources,
                        selectedSourceId = selectedSourceId,
                        onSourceSelected = { selectedSourceId = it },
                        originFilter = originFilter,
                        onOriginSelected = { originFilter = it },
                        onResetFilters = {
                            rangeFilter = StatsRangeFilter.THIS_MONTH
                            selectedSourceId = null
                            originFilter = StatsOriginFilter.ALL
                        }
                    )
                }

                // 2. KPI Summary 2x2 Grid
                item(key = "stats_kpis") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiMetricCard(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.BarChart,
                                label = "Total Sessions",
                                value = stats.totalSessions.toString(),
                                subtitle = "${stats.activeTeachingDays} active days",
                                tint = palette.accent
                            )
                            KpiMetricCard(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Schedule,
                                label = "Blocked Time",
                                value = AvailabilityEngine.formatDurationHours(stats.totalBlockedMinutes),
                                subtitle = "${stats.utilizationPercent}% of work hrs",
                                tint = palette.available
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiMetricCard(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.CalendarToday,
                                label = "Busiest Day",
                                value = stats.busiestDayLabel,
                                subtitle = if (stats.busiestDayCount > 0) "${stats.busiestDayCount} sessions" else "No sessions",
                                tint = palette.mandanaGold
                            )
                            KpiMetricCard(
                                modifier = Modifier.weight(1f),
                                icon = if (stats.clashCount > 0) Icons.Outlined.WarningAmber else Icons.Outlined.TrendingUp,
                                label = if (stats.clashCount > 0) "Overlap Alerts" else "Daily Average",
                                value = if (stats.clashCount > 0) {
                                    stats.clashCount.toString()
                                } else {
                                    String.format(Locale.US, "%.1f", stats.avgSessionsPerActiveDay)
                                },
                                subtitle = if (stats.clashCount > 0) {
                                    "clashing pairs"
                                } else {
                                    "sessions / active day"
                                },
                                tint = if (stats.clashCount > 0) palette.conflict else palette.accent
                            )
                        }
                    }
                }

                // 3. Trend Bar Graph Card
                item(key = "stats_trend_chart") {
                    StatsTrendBarChartCard(
                        buckets = stats.trendBuckets,
                        metricMode = trendMode,
                        onMetricModeChanged = { trendMode = it }
                    )
                }

                // 4. Company / Source Breakdown Donut Chart
                item(key = "stats_company_donut") {
                    CompanyDonutChartCard(
                        slices = stats.companySlices,
                        totalSessions = stats.totalSessions
                    )
                }

                // 5. Weekday Teaching Load Horizontal Bars
                item(key = "stats_weekday_load") {
                    WeekdayLoadCard(weekdayLoad = stats.weekdayLoad)
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun StatsFiltersCard(
    rangeFilter: StatsRangeFilter,
    onRangeSelected: (StatsRangeFilter) -> Unit,
    sources: List<ScheduleSource>,
    selectedSourceId: String?,
    onSourceSelected: (String?) -> Unit,
    originFilter: StatsOriginFilter,
    onOriginSelected: (StatsOriginFilter) -> Unit,
    onResetFilters: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val hasActiveFilter = selectedSourceId != null || originFilter != StatsOriginFilter.ALL || rangeFilter != StatsRangeFilter.THIS_MONTH

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Icon(
                        imageVector = Icons.Outlined.FilterList,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Statistics Filters",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                }
                if (hasActiveFilter) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetFilters)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("stats_reset_filters")
                    )
                }
            }

            // Time Range Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatsRangeFilter.entries.forEach { option ->
                    FilterChip(
                        selected = rangeFilter == option,
                        onClick = { onRangeSelected(option) },
                        label = { Text(option.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accentSoft,
                            selectedLabelColor = palette.accentDark
                        ),
                        modifier = Modifier.testTag("stats_range_${option.name.lowercase()}")
                    )
                }
            }

            // Company Tag Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedSourceId == null,
                    onClick = { onSourceSelected(null) },
                    label = { Text("All Companies", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.accentSoft,
                        selectedLabelColor = palette.accentDark
                    )
                )
                sources.forEach { src ->
                    val swatch = parseHexColor(src.colorHex, palette.accent)
                    FilterChip(
                        selected = selectedSourceId == src.id,
                        onClick = { onSourceSelected(if (selectedSourceId == src.id) null else src.id) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                            )
                        },
                        label = {
                            Text(
                                text = src.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = swatch.copy(alpha = 0.16f),
                            selectedLabelColor = palette.ink
                        )
                    )
                }
            }

            // Origin Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatsOriginFilter.entries.forEach { origin ->
                    FilterChip(
                        selected = originFilter == origin,
                        onClick = { onOriginSelected(origin) },
                        label = { Text(origin.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.surfaceMuted,
                            selectedLabelColor = palette.ink
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiMetricCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String,
    subtitle: String,
    tint: Color
) {
    val palette = LocalTutorPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = palette.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatsTrendBarChartCard(
    buckets: List<StatsBarBucket>,
    metricMode: TrendMetricMode,
    onMetricModeChanged: (TrendMetricMode) -> Unit
) {
    val palette = LocalTutorPalette.current
    var selectedIdx by remember(buckets) {
        val peakIdx = buckets.indices.maxByOrNull { buckets[it].sessionCount } ?: -1
        mutableIntStateOf(peakIdx)
    }

    val maxVal = remember(buckets, metricMode) {
        val raw = when (metricMode) {
            TrendMetricMode.SESSIONS -> buckets.maxOfOrNull { it.sessionCount } ?: 0
            TrendMetricMode.HOURS -> buckets.maxOfOrNull { it.blockedMinutes } ?: 0
        }
        raw.coerceAtLeast(1)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Session Trend",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                    Text(
                        text = "Tap any bar to inspect exact volume",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkMuted
                    )
                }

                // Metric Toggle Pill
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.surfaceMuted,
                    border = BorderStroke(1.dp, palette.border)
                ) {
                    Row(modifier = Modifier.padding(2.dp)) {
                        TrendMetricMode.entries.forEach { mode ->
                            val isSelected = mode == metricMode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) palette.surface else Color.Transparent)
                                    .clickable { onMetricModeChanged(mode) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) palette.accent else palette.inkMuted
                                )
                            }
                        }
                    }
                }
            }

            // Selected bucket highlight readout
            val inspected = buckets.getOrNull(selectedIdx)
            if (inspected != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.accentSoft,
                    border = BorderStroke(1.dp, palette.accentBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = inspected.detailLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentDark
                        )
                        Text(
                            text = "${inspected.sessionCount} sessions · ${AvailabilityEngine.formatDurationHours(inspected.blockedMinutes)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.ink
                        )
                    }
                }
            }

            if (buckets.isEmpty()) {
                Text(
                    text = "No sessions match the current filters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkMuted,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                // Bar Graph Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    buckets.forEachIndexed { idx, bucket ->
                        val rawValue = when (metricMode) {
                            TrendMetricMode.SESSIONS -> bucket.sessionCount
                            TrendMetricMode.HOURS -> bucket.blockedMinutes
                        }
                        val fraction = (rawValue.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                        val isSelected = idx == selectedIdx
                        val barColor = if (isSelected) palette.accent else palette.accent.copy(alpha = 0.42f)
                        val topText = when (metricMode) {
                            TrendMetricMode.SESSIONS -> bucket.sessionCount.toString()
                            TrendMetricMode.HOURS -> if (bucket.blockedMinutes == 0) "0" else String.format(
                                Locale.US,
                                "%.1fh",
                                bucket.blockedMinutes / 60f
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedIdx = idx }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                text = topText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) palette.accentDark else palette.inkMuted,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(114.dp),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val barWidth = (size.width * 0.66f).coerceAtMost(32.dp.toPx())
                                    val x = (size.width - barWidth) / 2f
                                    // Subtle background track
                                    drawRoundRect(
                                        color = palette.surfaceMuted,
                                        topLeft = Offset(x, 0f),
                                        size = Size(barWidth, size.height),
                                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                    )
                                    val barHeight = if (rawValue > 0) {
                                        (size.height * fraction).coerceAtLeast(8.dp.toPx())
                                    } else {
                                        3.dp.toPx()
                                    }
                                    drawRoundRect(
                                        color = if (rawValue > 0) barColor else palette.borderStrong,
                                        topLeft = Offset(x, size.height - barHeight),
                                        size = Size(barWidth, barHeight),
                                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = bucket.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) palette.ink else palette.inkMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompanyDonutChartCard(
    slices: List<CompanyStatSlice>,
    totalSessions: Int
) {
    val palette = LocalTutorPalette.current

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Sessions by Company Tag",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.ink
            )

            if (slices.isEmpty() || totalSessions == 0) {
                Text(
                    text = "No blocked sessions in this period yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkMuted
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Donut Canvas
                    Box(
                        modifier = Modifier.size(134.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 20.dp.toPx()
                            val diameter = minOf(size.width, size.height) - strokeWidth
                            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                            val arcSize = Size(diameter, diameter)

                            // Track ring
                            drawArc(
                                color = palette.surfaceMuted,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth)
                            )

                            var startAngle = -90f
                            val gap = if (slices.size > 1) 2.5f else 0f
                            slices.forEach { slice ->
                                val sweep = (slice.percentage / 100f) * 360f
                                val drawSweep = (sweep - gap).coerceAtLeast(1.5f)
                                drawArc(
                                    color = parseHexColor(slice.colorHex, palette.accent),
                                    startAngle = startAngle,
                                    sweepAngle = drawSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = totalSessions.toString(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.ink
                            )
                            Text(
                                text = if (totalSessions == 1) "session" else "sessions",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkMuted
                            )
                        }
                    }

                    // Legend Column
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        slices.take(6).forEach { slice ->
                            val dotColor = parseHexColor(slice.colorHex, palette.accent)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Column {
                                        Text(
                                            text = slice.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${slice.sessionCount} · ${AvailabilityEngine.formatDurationHours(slice.blockedMinutes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.inkMuted
                                        )
                                    }
                                }
                                Text(
                                    text = "${slice.percentage.toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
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

@Composable
private fun WeekdayLoadCard(weekdayLoad: List<WeekdayLoadStat>) {
    val palette = LocalTutorPalette.current
    val maxSessions = remember(weekdayLoad) {
        (weekdayLoad.maxOfOrNull { it.sessionCount } ?: 0).coerceAtLeast(1)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Weekday Teaching Load",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.ink
            )
            weekdayLoad.forEach { day ->
                val frac = (day.sessionCount.toFloat() / maxSessions.toFloat()).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = day.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.inkSecondary,
                        modifier = Modifier.width(34.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.surfaceMuted)
                    ) {
                        if (day.sessionCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac.coerceAtLeast(0.06f))
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.accent)
                            )
                        }
                    }
                    Text(
                        text = "${day.sessionCount} · ${AvailabilityEngine.formatDurationHours(day.blockedMinutes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkMuted,
                        modifier = Modifier.width(74.dp)
                    )
                }
            }
        }
    }
}
