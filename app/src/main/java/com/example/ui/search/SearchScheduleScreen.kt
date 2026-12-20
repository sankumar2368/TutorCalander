package com.example.ui.search

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AvailabilityEngine
import com.example.domain.TimeZoneCatalog
import com.example.model.PRIMARY_TIME_ZONE_ID
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.SyncOrigin
import com.example.model.TutorSettings
import com.example.ui.components.MandanaPageBackground
import com.example.ui.components.MandanaStampStrip
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.parseHexColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private enum class SearchDateScope(val label: String) {
    ALL("All Dates"),
    TODAY("Today"),
    THIS_WEEK("This Week"),
    UPCOMING_30("Upcoming 30d"),
    PAST("Past")
}

private enum class SearchOriginScope(val label: String) {
    ALL("All Origins"),
    MANUAL("Manual"),
    GOOGLE_CALENDAR("Google Cal"),
    ICS_LINK("Calendar Link")
}

private enum class SearchTypeScope(val label: String) {
    ALL("All Types"),
    SINGLE("One-Time"),
    WEEKLY("Weekly"),
    CLASHES("Clashes Only")
}

private data class SearchResultRow(
    val block: ScheduleBlock,
    val source: ScheduleSource?,
    val referenceDateIst: LocalDate,
    val hasClash: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScheduleScreen(
    settings: TutorSettings,
    sources: List<ScheduleSource>,
    blocks: List<ScheduleBlock>,
    todayIst: LocalDate,
    onBack: () -> Unit,
    onEditBlock: (ScheduleBlock) -> Unit,
    onJumpToDate: (LocalDate) -> Unit
) {
    BackHandler(onBack = onBack)

    val palette = LocalTutorPalette.current
    val sourcesById = remember(sources) { sources.associateBy { it.id } }

    var query by rememberSaveable { mutableStateOf("") }
    var dateScope by rememberSaveable { mutableStateOf(SearchDateScope.ALL) }
    var selectedSourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var originScope by rememberSaveable { mutableStateOf(SearchOriginScope.ALL) }
    var typeScope by rememberSaveable { mutableStateOf(SearchTypeScope.ALL) }

    val clashingBlockIds = remember(blocks) {
        blocks.filter { block ->
            AvailabilityEngine.detectConflicts(block, blocks).isNotEmpty()
        }.map { it.id }.toSet()
    }

    val results = remember(
        blocks,
        sourcesById,
        clashingBlockIds,
        todayIst,
        query,
        dateScope,
        selectedSourceId,
        originScope,
        typeScope
    ) {
        val trimmed = query.trim().lowercase(Locale.US)
        val weekStart = todayIst.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val next30End = todayIst.plusDays(30)

        blocks.mapNotNull { block ->
            val src = sourcesById[block.sourceId]
            val hasClash = block.id in clashingBlockIds

            // 1. Source tag filter
            if (!selectedSourceId.isNullOrBlank() && block.sourceId != selectedSourceId) {
                return@mapNotNull null
            }

            // 2. Origin filter
            val matchesOrigin = when (originScope) {
                SearchOriginScope.ALL -> true
                SearchOriginScope.MANUAL -> block.syncOrigin == SyncOrigin.MANUAL
                SearchOriginScope.GOOGLE_CALENDAR -> block.syncOrigin == SyncOrigin.GOOGLE_CALENDAR
                SearchOriginScope.ICS_LINK -> block.syncOrigin == SyncOrigin.ICS_LINK
            }
            if (!matchesOrigin) return@mapNotNull null

            // 3. Type / Clash filter
            val matchesType = when (typeScope) {
                SearchTypeScope.ALL -> true
                SearchTypeScope.SINGLE -> block.recurrenceType == RecurrenceType.SINGLE
                SearchTypeScope.WEEKLY -> block.recurrenceType == RecurrenceType.WEEKLY
                SearchTypeScope.CLASHES -> hasClash
            }
            if (!matchesType) return@mapNotNull null

            // 4. Date scope filter + resolve best reference date for jumping & timezone preview
            val refDate = resolveReferenceDate(block, todayIst)
            val matchesDateScope = when (dateScope) {
                SearchDateScope.ALL -> true
                SearchDateScope.TODAY -> AvailabilityEngine.occursOnDate(block, todayIst)
                SearchDateScope.THIS_WEEK -> occursInRange(block, weekStart, weekEnd)
                SearchDateScope.UPCOMING_30 -> occursInRange(block, todayIst, next30End)
                SearchDateScope.PAST -> {
                    if (block.recurrenceType == RecurrenceType.SINGLE) {
                        val d = parseIsoOrNull(block.dateIso)
                        d != null && d.isBefore(todayIst)
                    } else {
                        val end = parseIsoOrNull(block.endDateIso)
                        val start = parseIsoOrNull(block.startDateIso)
                        (end != null && end.isBefore(todayIst)) || (start != null && start.isBefore(todayIst))
                    }
                }
            }
            if (!matchesDateScope) return@mapNotNull null

            // 5. Text search match across title, notes, company name, dates, weekdays, origin
            if (trimmed.isNotEmpty()) {
                val haystack = buildString {
                    append(block.title).append(' ')
                    append(block.notes).append(' ')
                    append(src?.name ?: "").append(' ')
                    append(block.dateIso ?: "").append(' ')
                    append(TimeZoneCatalog.formatShortDate(refDate)).append(' ')
                    append(block.daysOfWeek.joinToString(" ") { it.name }).append(' ')
                    append(block.syncOrigin.displayLabel)
                }.lowercase(Locale.US)
                if (!haystack.contains(trimmed)) return@mapNotNull null
            }

            SearchResultRow(
                block = block,
                source = src,
                referenceDateIst = refDate,
                hasClash = hasClash
            )
        }.sortedWith(
            compareBy<SearchResultRow> { it.referenceDateIst }
                .thenBy { it.block.startMinuteIst }
        )
    }

    val hasAnyFilter = query.isNotBlank() ||
        dateScope != SearchDateScope.ALL ||
        selectedSourceId != null ||
        originScope != SearchOriginScope.ALL ||
        typeScope != SearchTypeScope.ALL

    val activeSecondaryZone = remember(settings) {
        settings.activeDashboardZoneIds().firstOrNull { it != PRIMARY_TIME_ZONE_ID }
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
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("search_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_navigate_back),
                                tint = palette.ink
                            )
                        }
                    },
                    title = {
                        Text(
                            text = stringResource(R.string.label_search),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.ink
                        )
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
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Search Box + Filter Panel
                item(key = "search_controls") {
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
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_query_input"),
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = "Search student, title, company, notes, date…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.inkMuted
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = palette.accent
                                    )
                                },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(onClick = { query = "" }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Clear,
                                                contentDescription = "Clear search",
                                                tint = palette.inkMuted
                                            )
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.borderStrong
                                )
                            )

                            // Date Scope Chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SearchDateScope.entries.forEach { scope ->
                                    FilterChip(
                                        selected = dateScope == scope,
                                        onClick = { dateScope = scope },
                                        label = { Text(scope.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = palette.accentSoft,
                                            selectedLabelColor = palette.accentDark
                                        )
                                    )
                                }
                            }

                            // Company Tag Chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedSourceId == null,
                                    onClick = { selectedSourceId = null },
                                    label = { Text("All Companies", style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = palette.accentSoft,
                                        selectedLabelColor = palette.accentDark
                                    )
                                )
                                sources.forEach { src ->
                                    val dot = parseHexColor(src.colorHex, palette.accent)
                                    FilterChip(
                                        selected = selectedSourceId == src.id,
                                        onClick = {
                                            selectedSourceId = if (selectedSourceId == src.id) null else src.id
                                        },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(dot)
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
                                            selectedContainerColor = dot.copy(alpha = 0.16f),
                                            selectedLabelColor = palette.ink
                                        )
                                    )
                                }
                            }

                            // Origin + Type / Clashes Chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SearchOriginScope.entries.forEach { origin ->
                                    FilterChip(
                                        selected = originScope == origin,
                                        onClick = { originScope = origin },
                                        label = { Text(origin.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = palette.surfaceMuted,
                                            selectedLabelColor = palette.ink
                                        )
                                    )
                                }
                                SearchTypeScope.entries.forEach { tScope ->
                                    if (tScope != SearchTypeScope.ALL) {
                                        FilterChip(
                                            selected = typeScope == tScope,
                                            onClick = {
                                                typeScope = if (typeScope == tScope) SearchTypeScope.ALL else tScope
                                            },
                                            label = { Text(tScope.label, style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = if (tScope == SearchTypeScope.CLASHES) {
                                                    palette.conflictSoft
                                                } else {
                                                    palette.accentSoft
                                                },
                                                selectedLabelColor = if (tScope == SearchTypeScope.CLASHES) {
                                                    palette.conflict
                                                } else {
                                                    palette.accentDark
                                                }
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Result Count Header
                item(key = "search_result_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${results.size} ${if (results.size == 1) "session" else "sessions"} found",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.inkSecondary
                        )
                        if (hasAnyFilter) {
                            Text(
                                text = "Clear filters",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        query = ""
                                        dateScope = SearchDateScope.ALL
                                        selectedSourceId = null
                                        originScope = SearchOriginScope.ALL
                                        typeScope = SearchTypeScope.ALL
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("search_clear_filters")
                            )
                        }
                    }
                }

                if (results.isEmpty()) {
                    item(key = "search_empty") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.surface.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, palette.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp, horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SearchOff,
                                    contentDescription = null,
                                    tint = palette.inkMuted,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "No matching sessions",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.ink
                                )
                                Text(
                                    text = "Try adjusting your search keywords, date range, or company tag filter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkMuted
                                )
                            }
                        }
                    }
                } else {
                    items(items = results, key = { it.block.id }) { row ->
                        SearchResultCard(
                            row = row,
                            secondaryZoneId = activeSecondaryZone,
                            onEdit = { onEditBlock(row.block) },
                            onJumpToDate = { onJumpToDate(row.referenceDateIst) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    row: SearchResultRow,
    secondaryZoneId: String?,
    onEdit: () -> Unit,
    onJumpToDate: () -> Unit
) {
    val palette = LocalTutorPalette.current
    val block = row.block
    val accent = parseHexColor(row.source?.colorHex ?: "#2563EB", palette.accent)

    val istRange = "${TimeZoneCatalog.formatMinutesOfDay(block.startMinuteIst)} – ${TimeZoneCatalog.formatMinutesOfDay(block.endMinuteIst)} IST"
    val effectiveSecondaryTz = block.studentTimeZoneId?.takeIf {
        it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id
    } ?: secondaryZoneId
    val secondaryPreview = remember(block, row.referenceDateIst, effectiveSecondaryTz) {
        effectiveSecondaryTz?.let { tzId ->
            TimeZoneCatalog.convertIstIntervalToZone(
                istDate = row.referenceDateIst,
                startMinuteIst = block.startMinuteIst,
                endMinuteIst = block.endMinuteIst,
                targetZoneIdStr = tzId
            ).rangeWithAbbrev
        }
    }

    val scheduleSummary = remember(block, row.referenceDateIst) {
        if (block.recurrenceType == RecurrenceType.WEEKLY) {
            val days = block.daysOfWeek.joinToString(", ") {
                it.name.take(3).lowercase(Locale.US).replaceFirstChar { c -> c.titlecase(Locale.US) }
            }
            "Weekly · $days"
        } else {
            TimeZoneCatalog.formatShortDate(row.referenceDateIst)
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, if (row.hasClash) palette.conflictBorder else palette.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("search_result_${block.id}")
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(112.dp)
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = block.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = row.source?.name ?: "Blocked",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // Time & secondary zone line
                Text(
                    text = if (secondaryPreview != null) "$istRange  ·  $secondaryPreview" else istRange,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = palette.inkSecondary
                )

                // Cadence, origin, clash badges + Jump to Day button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (block.recurrenceType == RecurrenceType.WEEKLY) {
                                Icons.Outlined.Repeat
                            } else {
                                Icons.Outlined.CalendarToday
                            },
                            contentDescription = null,
                            tint = palette.inkMuted,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$scheduleSummary · ${block.syncOrigin.displayLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (row.hasClash) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = "Overlap clash",
                                tint = palette.conflict,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = palette.accentSoft,
                        border = BorderStroke(1.dp, palette.accentBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(onClick = onJumpToDate)
                    ) {
                        Text(
                            text = "View Day",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentDark,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                if (block.notes.isNotBlank()) {
                    Text(
                        text = block.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun resolveReferenceDate(block: ScheduleBlock, todayIst: LocalDate): LocalDate {
    if (block.recurrenceType == RecurrenceType.SINGLE) {
        return parseIsoOrNull(block.dateIso) ?: todayIst
    }
    // For recurring weekly blocks, pick the next occurrence within 0..14 days, else startDateIso or today
    for (offset in 0L..14L) {
        val candidate = todayIst.plusDays(offset)
        if (AvailabilityEngine.occursOnDate(block, candidate)) {
            return candidate
        }
    }
    return parseIsoOrNull(block.startDateIso) ?: todayIst
}

private fun occursInRange(block: ScheduleBlock, start: LocalDate, end: LocalDate): Boolean {
    var d = start
    while (!d.isAfter(end)) {
        if (AvailabilityEngine.occursOnDate(block, d)) return true
        d = d.plusDays(1)
    }
    return false
}

private fun parseIsoOrNull(raw: String?): LocalDate? {
    if (raw.isNullOrBlank()) return null
    return try {
        LocalDate.parse(raw)
    } catch (_: Exception) {
        null
    }
}
