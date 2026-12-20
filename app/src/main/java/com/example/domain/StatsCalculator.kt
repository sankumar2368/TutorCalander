package com.example.domain

import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.SyncOrigin
import com.example.model.TutorSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

enum class StatsRangeFilter(val label: String) {
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    LAST_30_DAYS("Last 30 Days"),
    LAST_90_DAYS("Last 90 Days")
}

enum class StatsOriginFilter(val label: String) {
    ALL("All Origins"),
    MANUAL("Manual"),
    GOOGLE_CALENDAR("Google Cal"),
    ICS_LINK("Calendar Link")
}

data class StatsBarBucket(
    val label: String,
    val detailLabel: String,
    val sessionCount: Int,
    val blockedMinutes: Int
)

data class CompanyStatSlice(
    val sourceId: String,
    val name: String,
    val colorHex: String,
    val sessionCount: Int,
    val blockedMinutes: Int,
    val percentage: Float
)

data class WeekdayLoadStat(
    val dayOfWeek: DayOfWeek,
    val shortLabel: String,
    val sessionCount: Int,
    val blockedMinutes: Int
)

data class TutorStatsSummary(
    val rangeStart: LocalDate,
    val rangeEnd: LocalDate,
    val rangeDays: Int,
    val totalSessions: Int,
    val totalBlockedMinutes: Int,
    val totalWorkMinutes: Int,
    val utilizationPercent: Int,
    val activeTeachingDays: Int,
    val avgSessionsPerActiveDay: Double,
    val busiestDayLabel: String,
    val busiestDayCount: Int,
    val clashCount: Int,
    val trendBuckets: List<StatsBarBucket>,
    val companySlices: List<CompanyStatSlice>,
    val weekdayLoad: List<WeekdayLoadStat>
)

/**
 * Pure JVM analytics engine computing session counts, blocked hours, utilization,
 * trend bar buckets, company breakdowns, and weekday heatmaps with full filter support.
 */
object StatsCalculator {

    private val shortDayFormatter = DateTimeFormatter.ofPattern("EEE", Locale.US)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)

    fun dateRangeFor(filter: StatsRangeFilter, anchorDateIst: LocalDate): Pair<LocalDate, LocalDate> {
        return when (filter) {
            StatsRangeFilter.THIS_WEEK -> {
                val start = anchorDateIst.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val end = start.plusDays(6)
                start to end
            }
            StatsRangeFilter.THIS_MONTH -> {
                val start = anchorDateIst.withDayOfMonth(1)
                val end = anchorDateIst.withDayOfMonth(anchorDateIst.lengthOfMonth())
                start to end
            }
            StatsRangeFilter.LAST_30_DAYS -> {
                anchorDateIst.minusDays(29) to anchorDateIst
            }
            StatsRangeFilter.LAST_90_DAYS -> {
                anchorDateIst.minusDays(89) to anchorDateIst
            }
        }
    }

    fun compute(
        blocks: List<ScheduleBlock>,
        sourcesById: Map<String, ScheduleSource>,
        settings: TutorSettings,
        anchorDateIst: LocalDate,
        rangeFilter: StatsRangeFilter = StatsRangeFilter.THIS_MONTH,
        sourceIdFilter: String? = null,
        originFilter: StatsOriginFilter = StatsOriginFilter.ALL
    ): TutorStatsSummary {
        val (startDate, endDate) = dateRangeFor(rangeFilter, anchorDateIst)

        val filteredBlocks = blocks.filter { block ->
            val matchesSource = sourceIdFilter.isNullOrBlank() || block.sourceId == sourceIdFilter
            val matchesOrigin = when (originFilter) {
                StatsOriginFilter.ALL -> true
                StatsOriginFilter.MANUAL -> block.syncOrigin == SyncOrigin.MANUAL
                StatsOriginFilter.GOOGLE_CALENDAR -> block.syncOrigin == SyncOrigin.GOOGLE_CALENDAR
                StatsOriginFilter.ICS_LINK -> block.syncOrigin == SyncOrigin.ICS_LINK
            }
            matchesSource && matchesOrigin
        }

        val dates = buildList {
            var d = startDate
            while (!d.isAfter(endDate)) {
                add(d)
                d = d.plusDays(1)
            }
        }

        var totalSessions = 0
        var totalBlockedMinutes = 0
        var totalWorkMinutes = 0
        var activeDays = 0
        var clashCount = 0

        var busiestDate: LocalDate? = null
        var busiestDateCount = 0

        val companySessionCounts = mutableMapOf<String, Int>()
        val companyMinutes = mutableMapOf<String, Int>()
        val weekdayCounts = mutableMapOf<DayOfWeek, Int>()
        val weekdayMinutes = mutableMapOf<DayOfWeek, Int>()
        val perDateStats = LinkedHashMap<LocalDate, Pair<Int, Int>>()

        for (date in dates) {
            val workDay = settings.workingHours[date.dayOfWeek]
            if (workDay?.enabled == true) {
                totalWorkMinutes += workDay.effectiveSegments()
                    .sumOf { (it.endMinute - it.startMinute).coerceAtLeast(0) }
            }

            val occurring = filteredBlocks
                .filter { AvailabilityEngine.occursOnDate(it, date) }
                .sortedWith(compareBy<ScheduleBlock> { it.startMinuteIst }.thenBy { it.endMinuteIst })

            val daySessionCount = occurring.size
            val dayMergedBlocked = mergeIntervalMinutes(occurring)
            perDateStats[date] = daySessionCount to dayMergedBlocked

            if (daySessionCount > 0) {
                activeDays++
                totalSessions += daySessionCount
                totalBlockedMinutes += dayMergedBlocked
                if (daySessionCount > busiestDateCount) {
                    busiestDateCount = daySessionCount
                    busiestDate = date
                }
            }

            // Count distinct overlapping session pairs on this date
            for (i in occurring.indices) {
                for (j in i + 1 until occurring.size) {
                    val a = occurring[i]
                    val b = occurring[j]
                    if (a.startMinuteIst < b.endMinuteIst && b.startMinuteIst < a.endMinuteIst) {
                        clashCount++
                    }
                }
            }

            for (block in occurring) {
                val mins = (block.endMinuteIst - block.startMinuteIst).coerceAtLeast(0)
                val key = block.sourceId.ifBlank { "other" }
                companySessionCounts[key] = (companySessionCounts[key] ?: 0) + 1
                companyMinutes[key] = (companyMinutes[key] ?: 0) + mins

                val dow = date.dayOfWeek
                weekdayCounts[dow] = (weekdayCounts[dow] ?: 0) + 1
                weekdayMinutes[dow] = (weekdayMinutes[dow] ?: 0) + mins
            }
        }

        // Build trend buckets: daily for THIS_WEEK, weekly chunks for Month/30d/90d
        val trendBuckets = buildTrendBuckets(rangeFilter, dates, perDateStats)

        // Build ranked company slices
        val companySlices = companySessionCounts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenByDescending { companyMinutes[it.key] ?: 0 }
            )
            .map { (sourceId, count) ->
                val source = sourcesById[sourceId]
                val mins = companyMinutes[sourceId] ?: 0
                val pct = if (totalSessions > 0) (count.toFloat() / totalSessions.toFloat()) * 100f else 0f
                CompanyStatSlice(
                    sourceId = sourceId,
                    name = source?.name ?: "Other",
                    colorHex = source?.colorHex ?: "#475569",
                    sessionCount = count,
                    blockedMinutes = mins,
                    percentage = pct
                )
            }

        val orderedDays = listOf(
            DayOfWeek.MONDAY to "Mon",
            DayOfWeek.TUESDAY to "Tue",
            DayOfWeek.WEDNESDAY to "Wed",
            DayOfWeek.THURSDAY to "Thu",
            DayOfWeek.FRIDAY to "Fri",
            DayOfWeek.SATURDAY to "Sat",
            DayOfWeek.SUNDAY to "Sun"
        )
        val weekdayLoad = orderedDays.map { (dow, shortLabel) ->
            WeekdayLoadStat(
                dayOfWeek = dow,
                shortLabel = shortLabel,
                sessionCount = weekdayCounts[dow] ?: 0,
                blockedMinutes = weekdayMinutes[dow] ?: 0
            )
        }

        val utilization = if (totalWorkMinutes > 0) {
            ((totalBlockedMinutes.toDouble() / totalWorkMinutes.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        } else {
            0
        }

        val avgPerActiveDay = if (activeDays > 0) {
            totalSessions.toDouble() / activeDays.toDouble()
        } else {
            0.0
        }

        val busiestLabel = busiestDate?.format(shortDateFormatter) ?: "—"

        return TutorStatsSummary(
            rangeStart = startDate,
            rangeEnd = endDate,
            rangeDays = dates.size,
            totalSessions = totalSessions,
            totalBlockedMinutes = totalBlockedMinutes,
            totalWorkMinutes = totalWorkMinutes,
            utilizationPercent = utilization,
            activeTeachingDays = activeDays,
            avgSessionsPerActiveDay = avgPerActiveDay,
            busiestDayLabel = busiestLabel,
            busiestDayCount = busiestDateCount,
            clashCount = clashCount,
            trendBuckets = trendBuckets,
            companySlices = companySlices,
            weekdayLoad = weekdayLoad
        )
    }

    private fun buildTrendBuckets(
        rangeFilter: StatsRangeFilter,
        dates: List<LocalDate>,
        perDateStats: Map<LocalDate, Pair<Int, Int>>
    ): List<StatsBarBucket> {
        if (dates.isEmpty()) return emptyList()

        return when (rangeFilter) {
            StatsRangeFilter.THIS_WEEK -> {
                dates.map { d ->
                    val (count, mins) = perDateStats[d] ?: (0 to 0)
                    StatsBarBucket(
                        label = d.format(shortDayFormatter),
                        detailLabel = "${d.format(shortDayFormatter)}, ${d.format(shortDateFormatter)}",
                        sessionCount = count,
                        blockedMinutes = mins
                    )
                }
            }
            StatsRangeFilter.THIS_MONTH,
            StatsRangeFilter.LAST_30_DAYS -> {
                // Group into 7-day windows (4-5 clean bars)
                dates.chunked(7).mapIndexed { index, chunk ->
                    var count = 0
                    var mins = 0
                    chunk.forEach { d ->
                        val (c, m) = perDateStats[d] ?: (0 to 0)
                        count += c
                        mins += m
                    }
                    val first = chunk.first()
                    val last = chunk.last()
                    StatsBarBucket(
                        label = "W${index + 1}",
                        detailLabel = "${first.format(shortDateFormatter)} – ${last.format(shortDateFormatter)}",
                        sessionCount = count,
                        blockedMinutes = mins
                    )
                }
            }
            StatsRangeFilter.LAST_90_DAYS -> {
                // Group into 15-day half-month windows (6 clean bars)
                dates.chunked(15).mapIndexed { index, chunk ->
                    var count = 0
                    var mins = 0
                    chunk.forEach { d ->
                        val (c, m) = perDateStats[d] ?: (0 to 0)
                        count += c
                        mins += m
                    }
                    val first = chunk.first()
                    val last = chunk.last()
                    StatsBarBucket(
                        label = "P${index + 1}",
                        detailLabel = "${first.format(shortDateFormatter)} – ${last.format(shortDateFormatter)}",
                        sessionCount = count,
                        blockedMinutes = mins
                    )
                }
            }
        }
    }

    private fun mergeIntervalMinutes(blocks: List<ScheduleBlock>): Int {
        if (blocks.isEmpty()) return 0
        val sorted = blocks
            .map { it.startMinuteIst to it.endMinuteIst }
            .filter { it.second > it.first }
            .sortedBy { it.first }
        if (sorted.isEmpty()) return 0

        var total = 0
        var curStart = sorted[0].first
        var curEnd = sorted[0].second
        for (i in 1 until sorted.size) {
            val (s, e) = sorted[i]
            if (s <= curEnd) {
                curEnd = maxOf(curEnd, e)
            } else {
                total += (curEnd - curStart)
                curStart = s
                curEnd = e
            }
        }
        total += (curEnd - curStart)
        return total
    }
}
