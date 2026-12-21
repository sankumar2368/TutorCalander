package com.example.domain

import com.example.model.BlockKind
import com.example.model.PRIMARY_TIME_ZONE_ID
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.TutorSettings
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class SessionLiveStatus {
    NONE,
    LIVE,
    UPCOMING
}

data class SessionOccurrenceKey(
    val blockKey: String,
    val dateIso: String,
    val startMinuteIst: Int
)

data class IndexedScheduleBlocks(
    val singleByDateIso: Map<String, List<ScheduleBlock>>,
    val weeklyBlocks: List<ScheduleBlock>
) {
    fun blocksOnDate(dateIst: LocalDate): List<ScheduleBlock> {
        val singles = singleByDateIso[dateIst.toString()].orEmpty()
        val weeklies = weeklyBlocks.filter { AvailabilityEngine.occursOnDate(it, dateIst) }
        return if (weeklies.isEmpty()) singles
        else if (singles.isEmpty()) weeklies
        else singles + weeklies
    }
}

data class TimeMinuteRange(
    val startMinuteIst: Int,
    val endMinuteIst: Int
) {
    val durationMinutes: Int get() = (endMinuteIst - startMinuteIst).coerceAtLeast(0)
}

sealed interface TimelineEntry {
    val startMinuteIst: Int
    val endMinuteIst: Int
    val zoneIntervals: List<FormattedZoneInterval>

    data class BlockItem(
        val block: ScheduleBlock,
        val source: ScheduleSource?,
        val hasOverlap: Boolean = false,
        val studentZoneInterval: FormattedZoneInterval? = null,
        override val startMinuteIst: Int,
        override val endMinuteIst: Int,
        override val zoneIntervals: List<FormattedZoneInterval>
    ) : TimelineEntry

    data class AvailableSlot(
        override val startMinuteIst: Int,
        override val endMinuteIst: Int,
        override val zoneIntervals: List<FormattedZoneInterval>
    ) : TimelineEntry
}

data class ClashPair(
    val first: ScheduleBlock,
    val second: ScheduleBlock,
    val overlapStartMinuteIst: Int,
    val overlapEndMinuteIst: Int
)

data class DayScheduleResult(
    val dateIst: LocalDate,
    val workingHoursEnabled: Boolean,
    val workStartMinuteIst: Int,
    val workEndMinuteIst: Int,
    val workingSegmentsIst: List<TimeMinuteRange> = emptyList(),
    val blocksOnDate: List<ScheduleBlock>,
    val freeIntervalsIst: List<TimeMinuteRange>,
    val timelineEntries: List<TimelineEntry>,
    val totalBlockedMinutes: Int,
    val bookedMinutes: Int,
    val companyBlockMinutes: Int,
    val availableMinutes: Int,
    val clashPairs: List<ClashPair> = emptyList()
)

data class ShareFormatOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val zoneIds: List<String>,
    val formattedText: String
)

object AvailabilityEngine {

    private val IST_ZONE: ZoneId = ZoneId.of(PRIMARY_TIME_ZONE_ID)

    fun blockKeyFor(block: ScheduleBlock): String = block.id.ifBlank {
        "${block.title}_${block.startMinuteIst}_${block.endMinuteIst}"
    }

    fun weekStartFor(date: LocalDate, weekStartDay: DayOfWeek): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(weekStartDay))

    fun weekdayOrderFrom(weekStartDay: DayOfWeek): List<DayOfWeek> =
        (0L..6L).map { weekStartDay.plus(it) }

    fun indexBlocks(blocks: List<ScheduleBlock>): IndexedScheduleBlocks {
        val singles = HashMap<String, MutableList<ScheduleBlock>>()
        val weeklies = mutableListOf<ScheduleBlock>()
        for (block in blocks) {
            if (block.recurrenceType == RecurrenceType.SINGLE) {
                val key = block.dateIso ?: continue
                singles.getOrPut(key) { mutableListOf() }.add(block)
            } else {
                weeklies.add(block)
            }
        }
        return IndexedScheduleBlocks(singleByDateIso = singles, weeklyBlocks = weeklies)
    }

    /**
     * Returns all ongoing sessions (`LIVE`) and the single earliest future session (`UPCOMING`)
     * within [lookaheadDays] IST days from [nowInstant].
     */
    fun computeLiveAndUpcomingKeys(
        blocks: List<ScheduleBlock>,
        nowInstant: Instant,
        lookaheadDays: Long = 7L
    ): Pair<Set<SessionOccurrenceKey>, SessionOccurrenceKey?> {
        if (blocks.isEmpty()) return emptySet<SessionOccurrenceKey>() to null
        val nowMs = nowInstant.toEpochMilli()
        val todayIst = nowInstant.atZone(IST_ZONE).toLocalDate()
        val indexed = indexBlocks(blocks)

        val liveKeys = mutableSetOf<SessionOccurrenceKey>()
        var nextUpcomingKey: SessionOccurrenceKey? = null
        var nextUpcomingStartMs = Long.MAX_VALUE

        for (offset in 0L..lookaheadDays) {
            val date = todayIst.plusDays(offset)
            val dateIso = date.toString()
            val dayStartEpochMs = date.atStartOfDay(IST_ZONE).toInstant().toEpochMilli()
            val dayBlocks = indexed.blocksOnDate(date)
            for (block in dayBlocks) {
                val startMs = dayStartEpochMs + block.startMinuteIst * 60_000L
                val endMs = dayStartEpochMs + block.endMinuteIst * 60_000L
                val key = SessionOccurrenceKey(
                    blockKey = blockKeyFor(block),
                    dateIso = dateIso,
                    startMinuteIst = block.startMinuteIst
                )
                if (nowMs in startMs until endMs) {
                    liveKeys.add(key)
                } else if (startMs > nowMs && startMs < nextUpcomingStartMs) {
                    nextUpcomingStartMs = startMs
                    nextUpcomingKey = key
                }
            }
            if (offset >= 1L && nextUpcomingKey != null && nextUpcomingStartMs <= dayStartEpochMs + 86_400_000L) {
                break
            }
        }
        return liveKeys to nextUpcomingKey
    }

    fun sessionLiveStatus(
        block: ScheduleBlock,
        dateIst: LocalDate,
        liveKeys: Set<SessionOccurrenceKey>,
        nextUpcomingKey: SessionOccurrenceKey?
    ): SessionLiveStatus {
        val key = SessionOccurrenceKey(
            blockKey = blockKeyFor(block),
            dateIso = dateIst.toString(),
            startMinuteIst = block.startMinuteIst
        )
        return when {
            key in liveKeys -> SessionLiveStatus.LIVE
            key == nextUpcomingKey -> SessionLiveStatus.UPCOMING
            else -> SessionLiveStatus.NONE
        }
    }

    fun occursOnDate(block: ScheduleBlock, dateIst: LocalDate): Boolean {
        return when (block.recurrenceType) {
            RecurrenceType.SINGLE -> {
                block.dateIso == dateIst.toString()
            }
            RecurrenceType.WEEKLY -> {
                if (dateIst.dayOfWeek !in block.daysOfWeek) return false
                val startDate = block.startDateIso?.let { parseIsoDateOrNull(it) }
                if (startDate != null && dateIst.isBefore(startDate)) return false
                val endDate = block.endDateIso?.let { parseIsoDateOrNull(it) }
                if (endDate != null && dateIst.isAfter(endDate)) return false
                if (block.excludedDatesIso.isNotEmpty() && dateIst.toString() in block.excludedDatesIso) {
                    return false
                }
                true
            }
        }
    }

    /** Returns true when a weekly block would normally occur on [dateIst] but was cancelled/excluded. */
    fun isCancelledOccurrence(block: ScheduleBlock, dateIst: LocalDate): Boolean {
        if (block.recurrenceType != RecurrenceType.WEEKLY) return false
        if (dateIst.dayOfWeek !in block.daysOfWeek) return false
        if (block.excludedDatesIso.isEmpty() || dateIst.toString() !in block.excludedDatesIso) return false
        val startDate = block.startDateIso?.let { parseIsoDateOrNull(it) }
        if (startDate != null && dateIst.isBefore(startDate)) return false
        val endDate = block.endDateIso?.let { parseIsoDateOrNull(it) }
        if (endDate != null && dateIst.isAfter(endDate)) return false
        return true
    }

    /** Returns all distinct overlapping pairs among active sessions occurring on the same date. */
    fun computeClashPairs(dayBlocks: List<ScheduleBlock>): List<ClashPair> {
        if (dayBlocks.size < 2) return emptyList()
        val sorted = dayBlocks.sortedWith(
            compareBy<ScheduleBlock> { it.startMinuteIst }.thenBy { it.endMinuteIst }
        )
        val pairs = mutableListOf<ClashPair>()
        for (i in sorted.indices) {
            val a = sorted[i]
            for (j in i + 1 until sorted.size) {
                val b = sorted[j]
                if (b.startMinuteIst >= a.endMinuteIst) break
                val overlapStart = maxOf(a.startMinuteIst, b.startMinuteIst)
                val overlapEnd = minOf(a.endMinuteIst, b.endMinuteIst)
                if (overlapEnd > overlapStart) {
                    pairs.add(ClashPair(a, b, overlapStart, overlapEnd))
                }
            }
        }
        return pairs
    }

    /** Computes all dates in [startDate]..[endDate] inclusive that have at least one timing clash. */
    fun computeClashDatesInRange(
        startDate: LocalDate,
        endDate: LocalDate,
        blocks: List<ScheduleBlock>
    ): Set<LocalDate> {
        if (blocks.size < 2 || endDate.isBefore(startDate)) return emptySet()
        val result = mutableSetOf<LocalDate>()
        var cursor = startDate
        while (!cursor.isAfter(endDate)) {
            val dayBlocks = blocks.filter { occursOnDate(it, cursor) }
            if (computeClashPairs(dayBlocks).isNotEmpty()) {
                result.add(cursor)
            }
            cursor = cursor.plusDays(1)
        }
        return result
    }

    /**
     * Computes open teaching intervals by merging all working-hour parts for [dateIst]
     * (e.g. 4:00–11:00 AM and 5:00–8:00 PM) and subtracting every blocked event/session on that date.
     */
    fun computeFreeIntervals(
        dateIst: LocalDate,
        settings: TutorSettings,
        blocks: List<ScheduleBlock>
    ): List<TimeMinuteRange> {
        val dayHours = settings.workingHours[dateIst.dayOfWeek] ?: return emptyList()
        if (!dayHours.enabled) return emptyList()

        val rawWorkSegments = dayHours.effectiveSegments()
            .map { TimeMinuteRange(it.startMinute, it.endMinute) }
            .sortedBy { it.startMinuteIst }
        if (rawWorkSegments.isEmpty()) return emptyList()

        val mergedWorkWindows = mergeRanges(rawWorkSegments)
        val dayBlocks = blocks.filter { occursOnDate(it, dateIst) }

        val free = mutableListOf<TimeMinuteRange>()
        for (window in mergedWorkWindows) {
            val workStart = window.startMinuteIst
            val workEnd = window.endMinuteIst

            val busyClipped = dayBlocks
                .asSequence()
                .map { b ->
                    val s = b.startMinuteIst.coerceIn(workStart, workEnd)
                    val e = b.endMinuteIst.coerceIn(workStart, workEnd)
                    TimeMinuteRange(s, e)
                }
                .filter { it.endMinuteIst > it.startMinuteIst }
                .sortedBy { it.startMinuteIst }
                .toList()

            val mergedBusy = mergeRanges(busyClipped)
            var cursor = workStart
            for (busy in mergedBusy) {
                if (busy.startMinuteIst > cursor) {
                    free.add(TimeMinuteRange(cursor, busy.startMinuteIst))
                }
                if (busy.endMinuteIst > cursor) {
                    cursor = busy.endMinuteIst
                }
            }
            if (cursor < workEnd) {
                free.add(TimeMinuteRange(cursor, workEnd))
            }
        }
        return free
    }

    fun computeDaySchedule(
        dateIst: LocalDate,
        settings: TutorSettings,
        blocks: List<ScheduleBlock>,
        sourcesById: Map<String, ScheduleSource>
    ): DayScheduleResult {
        val activeZoneIds = settings.activeDashboardZoneIds()
        val dayHours = settings.workingHours[dateIst.dayOfWeek]
        val workingEnabled = dayHours?.enabled ?: false
        val workSegments = dayHours?.effectiveSegments()
            ?.map { TimeMinuteRange(it.startMinute, it.endMinute) }
            .orEmpty()
        val workStart = workSegments.firstOrNull()?.startMinuteIst ?: (dayHours?.startMinute ?: 360)
        val workEnd = workSegments.lastOrNull()?.endMinuteIst ?: (dayHours?.endMinute ?: 1380)

        val dayBlocks = blocks
            .filter { occursOnDate(it, dateIst) }
            .sortedWith(compareBy<ScheduleBlock> { it.startMinuteIst }.thenBy { it.endMinuteIst })

        val freeIntervals = computeFreeIntervals(dateIst, settings, dayBlocks)

        // Identify any blocks on this day that overlap another block (clash detection)
        val overlappingIds = mutableSetOf<String>()
        for (i in dayBlocks.indices) {
            for (j in i + 1 until dayBlocks.size) {
                val a = dayBlocks[i]
                val b = dayBlocks[j]
                if (a.startMinuteIst < b.endMinuteIst && b.startMinuteIst < a.endMinuteIst) {
                    overlappingIds.add(a.id.ifBlank { "idx_$i" })
                    overlappingIds.add(b.id.ifBlank { "idx_$j" })
                }
            }
        }

        val entries = mutableListOf<TimelineEntry>()
        for ((idx, block) in dayBlocks.withIndex()) {
            val zones = activeZoneIds.map { tzId ->
                TimeZoneCatalog.convertIstIntervalToZone(
                    istDate = dateIst,
                    startMinuteIst = block.startMinuteIst,
                    endMinuteIst = block.endMinuteIst,
                    targetZoneIdStr = tzId
                )
            }
            val studentZoneInterval = block.studentTimeZoneId
                ?.takeIf { it.isNotBlank() && it != PRIMARY_TIME_ZONE_ID }
                ?.let { studentTz ->
                    zones.firstOrNull { it.zoneId == studentTz }
                        ?: TimeZoneCatalog.convertIstIntervalToZone(
                            istDate = dateIst,
                            startMinuteIst = block.startMinuteIst,
                            endMinuteIst = block.endMinuteIst,
                            targetZoneIdStr = studentTz
                        )
                }
            val blockKey = block.id.ifBlank { "idx_$idx" }
            entries.add(
                TimelineEntry.BlockItem(
                    block = block,
                    source = sourcesById[block.sourceId],
                    hasOverlap = blockKey in overlappingIds,
                    studentZoneInterval = studentZoneInterval,
                    startMinuteIst = block.startMinuteIst,
                    endMinuteIst = block.endMinuteIst,
                    zoneIntervals = zones
                )
            )
        }

        for (slot in freeIntervals) {
            val zones = activeZoneIds.map { tzId ->
                TimeZoneCatalog.convertIstIntervalToZone(
                    istDate = dateIst,
                    startMinuteIst = slot.startMinuteIst,
                    endMinuteIst = slot.endMinuteIst,
                    targetZoneIdStr = tzId
                )
            }
            entries.add(
                TimelineEntry.AvailableSlot(
                    startMinuteIst = slot.startMinuteIst,
                    endMinuteIst = slot.endMinuteIst,
                    zoneIntervals = zones
                )
            )
        }

        val sortedEntries = entries.sortedWith(
            compareBy<TimelineEntry> { it.startMinuteIst }
                .thenBy { if (it is TimelineEntry.BlockItem) 0 else 1 }
        )

        // All events and manual sessions count under unified Blocked duration
        val allBlockedRanges = mergeRanges(
            dayBlocks
                .map { TimeMinuteRange(it.startMinuteIst, it.endMinuteIst) }
                .sortedBy { it.startMinuteIst }
        )
        val bookedRanges = mergeRanges(
            dayBlocks
                .filter { it.blockKind == BlockKind.BOOKED_CLASS }
                .map { TimeMinuteRange(it.startMinuteIst, it.endMinuteIst) }
                .sortedBy { it.startMinuteIst }
        )
        val companyBlockRanges = mergeRanges(
            dayBlocks
                .filter { it.blockKind == BlockKind.COMPANY_BLOCK }
                .map { TimeMinuteRange(it.startMinuteIst, it.endMinuteIst) }
                .sortedBy { it.startMinuteIst }
        )

        val clashPairs = computeClashPairs(dayBlocks)

        return DayScheduleResult(
            dateIst = dateIst,
            workingHoursEnabled = workingEnabled,
            workStartMinuteIst = workStart,
            workEndMinuteIst = workEnd,
            workingSegmentsIst = workSegments,
            blocksOnDate = dayBlocks,
            freeIntervalsIst = freeIntervals,
            timelineEntries = sortedEntries,
            totalBlockedMinutes = allBlockedRanges.sumOf { it.durationMinutes },
            bookedMinutes = bookedRanges.sumOf { it.durationMinutes },
            companyBlockMinutes = companyBlockRanges.sumOf { it.durationMinutes },
            availableMinutes = freeIntervals.sumOf { it.durationMinutes },
            clashPairs = clashPairs
        )
    }

    fun detectConflicts(
        candidate: ScheduleBlock,
        existingBlocks: List<ScheduleBlock>
    ): List<ScheduleBlock> {
        return existingBlocks.filter { other ->
            if (candidate.id.isNotBlank() && other.id == candidate.id) return@filter false
            val timeOverlaps = candidate.startMinuteIst < other.endMinuteIst &&
                other.startMinuteIst < candidate.endMinuteIst
            if (!timeOverlaps) return@filter false

            when {
                candidate.recurrenceType == RecurrenceType.SINGLE && other.recurrenceType == RecurrenceType.SINGLE -> {
                    candidate.dateIso != null && candidate.dateIso == other.dateIso
                }
                candidate.recurrenceType == RecurrenceType.SINGLE && other.recurrenceType == RecurrenceType.WEEKLY -> {
                    val date = candidate.dateIso?.let { parseIsoDateOrNull(it) } ?: return@filter false
                    occursOnDate(other, date)
                }
                candidate.recurrenceType == RecurrenceType.WEEKLY && other.recurrenceType == RecurrenceType.SINGLE -> {
                    val date = other.dateIso?.let { parseIsoDateOrNull(it) } ?: return@filter false
                    occursOnDate(candidate, date)
                }
                else -> {
                    val sharedDays = candidate.daysOfWeek.intersect(other.daysOfWeek.toSet())
                    if (sharedDays.isEmpty()) return@filter false
                    val cStart = candidate.startDateIso?.let { parseIsoDateOrNull(it) }
                    val cEnd = candidate.endDateIso?.let { parseIsoDateOrNull(it) }
                    val oStart = other.startDateIso?.let { parseIsoDateOrNull(it) }
                    val oEnd = other.endDateIso?.let { parseIsoDateOrNull(it) }
                    val endsBeforeOtherStarts = cEnd != null && oStart != null && cEnd.isBefore(oStart)
                    val startsAfterOtherEnds = cStart != null && oEnd != null && cStart.isAfter(oEnd)
                    !endsBeforeOtherStarts && !startsAfterOtherEnds
                }
            }
        }
    }

    /**
     * Builds all copy-ready availability formats based on the tutor's configured Settings timezones
     * and custom selected output zones.
     * Example when IST, ET, CT, PT are configured:
     *   - Custom selection (if user toggled a specific subset)
     *   - IST only, ET only, CT only, PT only
     *   - IST + ET, IST + CT, IST + PT
     *   - IST + ET + CT + PT (All Selected)
     */
    fun buildShareFormats(
        dates: List<LocalDate>,
        settings: TutorSettings,
        blocks: List<ScheduleBlock>,
        customSelectedZoneIds: List<String>
    ): List<ShareFormatOption> {
        val sortedDates = dates.distinct().sorted()
        val configuredZones = settings.activeDashboardZoneIds()
        val secondaryZones = configuredZones.filter { it != PRIMARY_TIME_ZONE_ID }

        val formats = mutableListOf<ShareFormatOption>()
        val seenKeys = mutableSetOf<String>()

        fun addFormat(id: String, title: String, subtitle: String, zoneIds: List<String>) {
            val clean = zoneIds.distinct()
            if (clean.isEmpty()) return
            val key = clean.joinToString("|")
            if (!seenKeys.add(key)) return
            formats.add(
                ShareFormatOption(
                    id = id,
                    title = title,
                    subtitle = subtitle,
                    zoneIds = clean,
                    formattedText = formatAvailabilityText(sortedDates, settings, blocks, clean)
                )
            )
        }

        // 1. Custom selection at top when tutor toggles a specific multi-zone mix
        val validCustom = customSelectedZoneIds.filter { it in configuredZones }
        if (validCustom.isNotEmpty()) {
            val codes = validCustom.joinToString(" + ") { TimeZoneCatalog.optionFor(it).shortCode }
            addFormat(
                id = "custom_selected",
                title = if (validCustom.size == 1) "$codes only" else codes,
                subtitle = "Selected output format",
                zoneIds = validCustom
            )
        }

        // 2. All configured zones combined (e.g. IST + ET + CT + PT)
        if (configuredZones.size > 1) {
            val allCodes = configuredZones.joinToString(" + ") { TimeZoneCatalog.optionFor(it).shortCode }
            addFormat(
                id = "all_configured",
                title = allCodes,
                subtitle = "All active dashboard time zones",
                zoneIds = configuredZones
            )
        }

        // 3. Individual single-zone outputs (IST only, ET only, CT only, PT only, ...)
        configuredZones.forEach { tzId ->
            val opt = TimeZoneCatalog.optionFor(tzId)
            addFormat(
                id = "single_${opt.shortCode}",
                title = "${opt.shortCode} only",
                subtitle = opt.displayName,
                zoneIds = listOf(tzId)
            )
        }

        // 4. Primary IST + each secondary zone pair (IST + ET, IST + CT, IST + PT, ...)
        secondaryZones.forEach { tzId ->
            val opt = TimeZoneCatalog.optionFor(tzId)
            addFormat(
                id = "pair_IST_${opt.shortCode}",
                title = "IST + ${opt.shortCode}",
                subtitle = "India & ${opt.displayName}",
                zoneIds = listOf(PRIMARY_TIME_ZONE_ID, tzId)
            )
        }

        return formats
    }

    fun formatAvailabilityText(
        dates: List<LocalDate>,
        settings: TutorSettings,
        blocks: List<ScheduleBlock>,
        zoneIds: List<String>
    ): String {
        if (dates.isEmpty()) return "No dates selected."
        if (zoneIds.isEmpty()) return "Select at least one time zone."

        val sb = StringBuilder()
        val headerZones = zoneIds.joinToString(" / ") { TimeZoneCatalog.optionFor(it).shortCode }
        sb.appendLine("Available Teaching Slots ($headerZones)")
        sb.appendLine()

        var anyOpenSlots = false
        for ((idx, date) in dates.distinct().sorted().withIndex()) {
            val freeIntervals = computeFreeIntervals(date, settings, blocks)
            sb.appendLine(TimeZoneCatalog.formatDateHeading(date))
            if (freeIntervals.isEmpty()) {
                val enabled = settings.workingHours[date.dayOfWeek]?.enabled ?: false
                sb.appendLine(if (enabled) "  • Fully booked" else "  • Off / Not scheduled")
            } else {
                anyOpenSlots = true
                for (slot in freeIntervals) {
                    val parts = zoneIds.map { tzId ->
                        val converted = TimeZoneCatalog.convertIstIntervalToZone(
                            istDate = date,
                            startMinuteIst = slot.startMinuteIst,
                            endMinuteIst = slot.endMinuteIst,
                            targetZoneIdStr = tzId
                        )
                        val dayNote = if (converted.dayOffsetFromIst != 0 && tzId != PRIMARY_TIME_ZONE_ID) {
                            " (${TimeZoneCatalog.formatShortDate(converted.targetStartDate)})"
                        } else {
                            ""
                        }
                        "${converted.rangeWithAbbrev}$dayNote"
                    }
                    sb.appendLine("  • ${parts.joinToString("  |  ")}")
                }
            }
            if (idx < dates.lastIndex) {
                sb.appendLine()
            }
        }

        if (!anyOpenSlots) {
            sb.appendLine()
            sb.append("No open slots available in the selected dates.")
        }
        return sb.toString().trimEnd()
    }

    fun formatDurationHours(minutes: Int): String {
        if (minutes <= 0) return "0h"
        val hrs = minutes / 60
        val rem = minutes % 60
        return when {
            hrs == 0 -> "${rem}m"
            rem == 0 -> "${hrs}h"
            else -> "${hrs}h ${rem}m"
        }
    }

    private fun mergeRanges(sorted: List<TimeMinuteRange>): List<TimeMinuteRange> {
        if (sorted.isEmpty()) return emptyList()
        val merged = mutableListOf<TimeMinuteRange>()
        var current = sorted.first()
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.startMinuteIst <= current.endMinuteIst) {
                current = TimeMinuteRange(
                    startMinuteIst = current.startMinuteIst,
                    endMinuteIst = maxOf(current.endMinuteIst, next.endMinuteIst)
                )
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    private fun parseIsoDateOrNull(iso: String): LocalDate? {
        return try {
            LocalDate.parse(iso)
        } catch (_: Exception) {
            null
        }
    }
}
