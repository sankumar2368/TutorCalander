package com.example

import com.example.domain.AvailabilityEngine
import com.example.domain.TimeZoneCatalog
import com.example.model.BlockKind
import com.example.model.DayWorkingHours
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.TutorSettings
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailabilityEngineTest {

    @Test
    fun usTimeZonesAutoSwitchDstAndRespectHawaiiArizonaExceptions() {
        val winterDate = LocalDate.of(2026, 1, 15)
        val summerDate = LocalDate.of(2026, 7, 15)

        // Eastern: EST in winter, EDT in summer
        assertEquals("EST", TimeZoneCatalog.seasonalAbbreviationForDate("America/New_York", winterDate))
        assertEquals("EDT", TimeZoneCatalog.seasonalAbbreviationForDate("America/New_York", summerDate))

        // Central: CST in winter, CDT in summer
        assertEquals("CST", TimeZoneCatalog.seasonalAbbreviationForDate("America/Chicago", winterDate))
        assertEquals("CDT", TimeZoneCatalog.seasonalAbbreviationForDate("America/Chicago", summerDate))

        // Mountain: MST in winter, MDT in summer
        assertEquals("MST", TimeZoneCatalog.seasonalAbbreviationForDate("America/Denver", winterDate))
        assertEquals("MDT", TimeZoneCatalog.seasonalAbbreviationForDate("America/Denver", summerDate))

        // Pacific: PST in winter, PDT in summer
        assertEquals("PST", TimeZoneCatalog.seasonalAbbreviationForDate("America/Los_Angeles", winterDate))
        assertEquals("PDT", TimeZoneCatalog.seasonalAbbreviationForDate("America/Los_Angeles", summerDate))

        // Alaska: AKST in winter, AKDT in summer
        assertEquals("AKST", TimeZoneCatalog.seasonalAbbreviationForDate("America/Anchorage", winterDate))
        assertEquals("AKDT", TimeZoneCatalog.seasonalAbbreviationForDate("America/Anchorage", summerDate))

        // Hawaii: HST year-round (no DST)
        assertEquals("HST", TimeZoneCatalog.seasonalAbbreviationForDate("Pacific/Honolulu", winterDate))
        assertEquals("HST", TimeZoneCatalog.seasonalAbbreviationForDate("Pacific/Honolulu", summerDate))

        // Arizona: MST year-round (no DST)
        assertEquals("MST", TimeZoneCatalog.seasonalAbbreviationForDate("America/Phoenix", winterDate))
        assertEquals("MST", TimeZoneCatalog.seasonalAbbreviationForDate("America/Phoenix", summerDate))

        // IST: always IST
        assertEquals("IST", TimeZoneCatalog.seasonalAbbreviationForDate("Asia/Kolkata", winterDate))
        assertEquals("IST", TimeZoneCatalog.seasonalAbbreviationForDate("Asia/Kolkata", summerDate))
    }

    @Test
    fun availabilityEngineSubtractsSingleAndWeeklyBlocksAcrossSources() {
        val monday = LocalDate.of(2026, 12, 7) // Monday
        val settings = TutorSettings(
            workingHours = TutorSettings.defaultWorkingHours() + (
                DayOfWeek.MONDAY to DayWorkingHours(enabled = true, startMinute = 480, endMinute = 1200) // 8:00 AM - 8:00 PM IST
            )
        )
        val blocks = listOf(
            // Tutela single booked class: 10:00 AM - 11:00 AM IST (600..660)
            ScheduleBlock(
                id = "b1",
                title = "Aarav Math",
                sourceId = "src_tutela",
                blockKind = BlockKind.BOOKED_CLASS,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = monday.toString(),
                startMinuteIst = 600,
                endMinuteIst = 660
            ),
            // Turito weekly company block: 10:30 AM - 12:00 PM IST (630..720) overlapping with b1
            ScheduleBlock(
                id = "b2",
                title = "Turito Hold",
                sourceId = "src_turito",
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.WEEKLY,
                daysOfWeek = listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
                startDateIso = "2026-12-01",
                startMinuteIst = 630,
                endMinuteIst = 720
            ),
            // Private student evening class: 6:00 PM - 7:00 PM IST (1080..1140)
            ScheduleBlock(
                id = "b3",
                title = "Private SAT",
                sourceId = "src_private",
                blockKind = BlockKind.BOOKED_CLASS,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = monday.toString(),
                startMinuteIst = 1080,
                endMinuteIst = 1140
            )
        )

        val free = AvailabilityEngine.computeFreeIntervals(monday, settings, blocks)
        assertEquals(3, free.size)
        assertEquals(480 to 600, free[0].startMinuteIst to free[0].endMinuteIst)   // 8:00 AM - 10:00 AM
        assertEquals(720 to 1080, free[1].startMinuteIst to free[1].endMinuteIst) // 12:00 PM - 6:00 PM
        assertEquals(1140 to 1200, free[2].startMinuteIst to free[2].endMinuteIst) // 7:00 PM - 8:00 PM
    }

    @Test
    fun conflictDetectorFindsOverlapBetweenSingleAndWeeklyBlocks() {
        val weekly = ScheduleBlock(
            id = "w1",
            title = "Weekly Vedantu",
            sourceId = "src_vedantu",
            recurrenceType = RecurrenceType.WEEKLY,
            daysOfWeek = listOf(DayOfWeek.TUESDAY),
            startDateIso = "2026-12-01",
            startMinuteIst = 1080,
            endMinuteIst = 1140
        )
        val candidateConflict = ScheduleBlock(
            title = "Overlap Single",
            sourceId = "src_tutela",
            recurrenceType = RecurrenceType.SINGLE,
            dateIso = "2026-12-08", // Tuesday
            startMinuteIst = 1110,
            endMinuteIst = 1170
        )
        val candidateClean = candidateConflict.copy(
            dateIso = "2026-12-09" // Wednesday
        )

        assertEquals(1, AvailabilityEngine.detectConflicts(candidateConflict, listOf(weekly)).size)
        assertTrue(AvailabilityEngine.detectConflicts(candidateClean, listOf(weekly)).isEmpty())
    }

    @Test
    fun shareFormatsGenerateDynamicMultiZoneTextWithSeasonalDstLabels() {
        val winterDate = LocalDate.of(2026, 1, 15) // Thursday (EST)
        val summerDate = LocalDate.of(2026, 7, 16) // Thursday (EDT)
        val settings = TutorSettings(
            selectedTimeZoneIds = listOf("America/New_York", "America/Chicago", "America/Los_Angeles"),
            workingHours = TutorSettings.defaultWorkingHours() + (
                DayOfWeek.THURSDAY to DayWorkingHours(enabled = true, startMinute = 1140, endMinute = 1260) // 7:00 PM - 9:00 PM IST
            )
        )

        val winterFormats = AvailabilityEngine.buildShareFormats(
            dates = listOf(winterDate),
            settings = settings,
            blocks = emptyList(),
            customSelectedZoneIds = listOf("Asia/Kolkata", "America/New_York")
        )
        val winterIstEt = winterFormats.first { it.title == "IST + ET" }
        assertTrue(winterIstEt.formattedText.contains("IST"))
        assertTrue(winterIstEt.formattedText.contains("EST"))
        assertFalse(winterIstEt.formattedText.contains("EDT"))

        val summerFormats = AvailabilityEngine.buildShareFormats(
            dates = listOf(summerDate),
            settings = settings,
            blocks = emptyList(),
            customSelectedZoneIds = listOf("Asia/Kolkata", "America/New_York")
        )
        val summerIstEt = summerFormats.first { it.title == "IST + ET" }
        assertTrue(summerIstEt.formattedText.contains("EDT"))
        assertFalse(summerIstEt.formattedText.contains("EST"))
    }

    @Test
    fun splitWorkingHoursComputeSeparateWindowsAndCountAllSessionsAsBlocked() {
        val tuesday = LocalDate.of(2026, 12, 8) // Tuesday
        // Split shift: 4:00 AM - 11:00 AM (240..660) AND 5:00 PM - 8:00 PM (1020..1200)
        val splitDay = DayWorkingHours(
            enabled = true,
            startMinute = 240,
            endMinute = 1200,
            segments = listOf(
                com.example.model.WorkingHourSegment(240, 660),
                com.example.model.WorkingHourSegment(1020, 1200)
            )
        )
        val settings = TutorSettings(
            workingHours = TutorSettings.defaultWorkingHours() + (DayOfWeek.TUESDAY to splitDay)
        )
        val blocks = listOf(
            // Morning session: 6:00 AM - 7:00 AM (360..420)
            ScheduleBlock(
                id = "m1",
                title = "Morning SAT",
                sourceId = "src_tutela",
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = tuesday.toString(),
                startMinuteIst = 360,
                endMinuteIst = 420
            ),
            // Evening overlapping sessions: 6:00 PM - 7:00 PM (1080..1140) and 6:30 PM - 7:30 PM (1110..1170)
            ScheduleBlock(
                id = "e1",
                title = "Evening Class A",
                sourceId = "src_turito",
                blockKind = BlockKind.BOOKED_CLASS,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = tuesday.toString(),
                startMinuteIst = 1080,
                endMinuteIst = 1140
            ),
            ScheduleBlock(
                id = "e2",
                title = "Evening Clash B",
                sourceId = "src_private",
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = tuesday.toString(),
                startMinuteIst = 1110,
                endMinuteIst = 1170
            )
        )

        val dayResult = AvailabilityEngine.computeDaySchedule(
            dateIst = tuesday,
            settings = settings,
            blocks = blocks,
            sourcesById = emptyMap()
        )

        // Open slots should only come from 4-11 AM and 5-8 PM (gap 11 AM - 5 PM is NOT available)
        assertEquals(4, dayResult.freeIntervalsIst.size)
        assertEquals(240 to 360, dayResult.freeIntervalsIst[0].startMinuteIst to dayResult.freeIntervalsIst[0].endMinuteIst)
        assertEquals(420 to 660, dayResult.freeIntervalsIst[1].startMinuteIst to dayResult.freeIntervalsIst[1].endMinuteIst)
        assertEquals(1020 to 1080, dayResult.freeIntervalsIst[2].startMinuteIst to dayResult.freeIntervalsIst[2].endMinuteIst)
        assertEquals(1170 to 1200, dayResult.freeIntervalsIst[3].startMinuteIst to dayResult.freeIntervalsIst[3].endMinuteIst)

        // Unified totalBlockedMinutes merges 60m + 90m = 150m across all block kinds
        assertEquals(150, dayResult.totalBlockedMinutes)

        // Clash flag set on overlapping blocks e1 & e2, false on m1
        val blockItems = dayResult.timelineEntries.filterIsInstance<com.example.domain.TimelineEntry.BlockItem>()
        assertFalse(blockItems.first { it.block.id == "m1" }.hasOverlap)
        assertTrue(blockItems.first { it.block.id == "e1" }.hasOverlap)
        assertTrue(blockItems.first { it.block.id == "e2" }.hasOverlap)
    }

    @Test
    fun excludedDatesHideOnlyCancelledOrRescheduledOccurrenceOfWeeklyBlock() {
        val dec8 = LocalDate.of(2026, 12, 8)   // Tuesday (excluded)
        val dec15 = LocalDate.of(2026, 12, 15) // Next Tuesday (still active)
        val weekly = ScheduleBlock(
            id = "w_ex",
            title = "Weekly Physics",
            sourceId = "src_tutela",
            recurrenceType = RecurrenceType.WEEKLY,
            daysOfWeek = listOf(DayOfWeek.TUESDAY),
            startDateIso = "2026-12-01",
            startMinuteIst = 1080,
            endMinuteIst = 1140,
            excludedDatesIso = listOf("2026-12-08")
        )

        assertFalse(AvailabilityEngine.occursOnDate(weekly, dec8))
        assertTrue(AvailabilityEngine.occursOnDate(weekly, dec15))

        // Booking a single class on the excluded Tuesday at the same time must NOT trigger a clash
        val replacement = ScheduleBlock(
            id = "s_rep",
            title = "New Class",
            sourceId = "src_private",
            recurrenceType = RecurrenceType.SINGLE,
            dateIso = "2026-12-08",
            startMinuteIst = 1080,
            endMinuteIst = 1140
        )
        assertTrue(AvailabilityEngine.detectConflicts(replacement, listOf(weekly)).isEmpty())
    }

    @Test
    fun studentTimeZoneIdPopulatesSeasonalStudentZoneIntervalEvenOutsideDashboardZones() {
        val winterDate = LocalDate.of(2026, 1, 15) // EST
        val summerDate = LocalDate.of(2026, 7, 16) // EDT
        // Dashboard only tracks IST (no secondary zones enabled)
        val settings = TutorSettings(selectedTimeZoneIds = emptyList())
        val block = ScheduleBlock(
            id = "s_tz",
            title = "Maya SAT",
            sourceId = "src_tutela",
            recurrenceType = RecurrenceType.SINGLE,
            dateIso = winterDate.toString(),
            startMinuteIst = 1140, // 7:00 PM IST
            endMinuteIst = 1200,   // 8:00 PM IST
            studentTimeZoneId = "America/New_York"
        )

        val winterSchedule = AvailabilityEngine.computeDaySchedule(winterDate, settings, listOf(block), emptyMap())
        val winterItem = winterSchedule.timelineEntries.filterIsInstance<com.example.domain.TimelineEntry.BlockItem>().first()
        assertEquals("EST", winterItem.studentZoneInterval?.seasonalAbbrev)
        assertEquals("ET", winterItem.studentZoneInterval?.shortCode)

        val summerBlock = block.copy(dateIso = summerDate.toString())
        val summerSchedule = AvailabilityEngine.computeDaySchedule(summerDate, settings, listOf(summerBlock), emptyMap())
        val summerItem = summerSchedule.timelineEntries.filterIsInstance<com.example.domain.TimelineEntry.BlockItem>().first()
        assertEquals("EDT", summerItem.studentZoneInterval?.seasonalAbbrev)
    }

    @Test
    fun clashPairsAndRangeDetectionIdentifyOverlappingDaysAndIgnoreExcludedDates() {
        val dec14 = LocalDate.of(2026, 12, 14) // Monday
        val dec15 = LocalDate.of(2026, 12, 15) // Tuesday
        val dec16 = LocalDate.of(2026, 12, 16) // Wednesday (excluded on weekly)

        val weekly = ScheduleBlock(
            id = "w1",
            title = "Weekly Math",
            sourceId = "src_tutela",
            recurrenceType = RecurrenceType.WEEKLY,
            daysOfWeek = listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY),
            startDateIso = "2026-12-01",
            startMinuteIst = 180, // 3:00 AM
            endMinuteIst = 240,   // 4:00 AM
            excludedDatesIso = listOf(dec16.toString())
        )
        val clashMon = ScheduleBlock(
            id = "s_mon",
            title = "SAT Overlap",
            sourceId = "src_turito",
            recurrenceType = RecurrenceType.SINGLE,
            dateIso = dec14.toString(),
            startMinuteIst = 210, // 3:30 AM
            endMinuteIst = 270    // 4:30 AM
        )
        val wedSingle = clashMon.copy(id = "s_wed", dateIso = dec16.toString())

        val pairsMon = AvailabilityEngine.computeClashPairs(listOf(weekly, clashMon))
        assertEquals(1, pairsMon.size)
        assertEquals(210 to 240, pairsMon.first().overlapStartMinuteIst to pairsMon.first().overlapEndMinuteIst)

        val clashDates = AvailabilityEngine.computeClashDatesInRange(dec14, dec16, listOf(weekly, clashMon, wedSingle))
        assertEquals(setOf(dec14), clashDates)
        assertFalse(dec15 in clashDates)
        assertFalse(dec16 in clashDates)
        assertTrue(AvailabilityEngine.isCancelledOccurrence(weekly, dec16))
    }

    @Test
    fun firstClassAlarmPicksEarliestActiveClassAndSubtractsLeadMinutes() {
        val dec20 = LocalDate.of(2026, 12, 20)
        val dec21 = LocalDate.of(2026, 12, 21)
        val nowMs = TimeZoneCatalog.istDateMinuteToInstant(dec20, 720).toEpochMilli() // Dec 20 12:00 PM IST

        val earlyExcluded = ScheduleBlock(
            id = "ex",
            title = "Cancelled 2 AM",
            sourceId = "src_tutela",
            recurrenceType = RecurrenceType.WEEKLY,
            daysOfWeek = listOf(DayOfWeek.MONDAY),
            startDateIso = "2026-12-01",
            startMinuteIst = 120,
            endMinuteIst = 180,
            excludedDatesIso = listOf(dec21.toString())
        )
        val firstActive = ScheduleBlock(
            id = "first",
            title = "Math class 3 AM",
            sourceId = "src_tutela",
            recurrenceType = RecurrenceType.SINGLE,
            dateIso = dec21.toString(),
            startMinuteIst = 180, // 3:00 AM IST
            endMinuteIst = 240
        )
        val laterClass = firstActive.copy(id = "later", title = "SAT 4:30 AM", startMinuteIst = 270, endMinuteIst = 330)

        val settings = TutorSettings(alarmEnabled = true, alarmMinutesBefore = 15)
        val planned = com.example.notifications.FirstClassAlarmManager.computeNextFirstClassAlarm(
            settings = settings,
            blocks = listOf(laterClass, earlyExcluded, firstActive),
            nowMs = nowMs
        )

        val expectedTrigger = TimeZoneCatalog.istDateMinuteToInstant(dec21, 165).toEpochMilli() // 2:45 AM IST
        assertEquals(dec21, planned?.dateIst)
        assertEquals("first", planned?.block?.id)
        assertEquals(expectedTrigger, planned?.triggerAtMs)
    }

    @Test
    fun automaticDstTransitionLabelsDistinguishDstAndFixedTimeZones() {
        val winterInstant = TimeZoneCatalog.istDateMinuteToInstant(LocalDate.of(2026, 1, 15), 720)
        val summerInstant = TimeZoneCatalog.istDateMinuteToInstant(LocalDate.of(2026, 7, 15), 720)

        assertFalse(TimeZoneCatalog.isDstActiveNow("America/New_York", winterInstant))
        assertTrue(TimeZoneCatalog.isDstActiveNow("America/New_York", summerInstant))
        assertEquals(true, TimeZoneCatalog.nextDstTransitionLabel("America/New_York", winterInstant)?.startsWith("DST starts"))
        assertEquals(true, TimeZoneCatalog.nextDstTransitionLabel("America/New_York", summerInstant)?.startsWith("Standard starts"))

        assertEquals(null, TimeZoneCatalog.nextDstTransitionLabel("Asia/Kolkata", winterInstant))
        assertEquals(null, TimeZoneCatalog.nextDstTransitionLabel("Pacific/Honolulu", winterInstant))
    }

    @Test
    fun computeLiveAndUpcomingKeysTagsOngoingAsLiveAndOnlyNextAsUpcoming() {
        val date = LocalDate.of(2026, 12, 22)
        val nowInstant = TimeZoneCatalog.istDateMinuteToInstant(date, 630) // 10:30 AM IST

        val past = ScheduleBlock(
            id = "past",
            title = "Past Class",
            sourceId = "src_tutela",
            recurrenceType = RecurrenceType.SINGLE,
            dateIso = date.toString(),
            startMinuteIst = 540, // 9:00 AM
            endMinuteIst = 600    // 10:00 AM
        )
        val ongoing = past.copy(id = "live", title = "Ongoing Class", startMinuteIst = 600, endMinuteIst = 660)
        val next = past.copy(id = "next", title = "Next Class", startMinuteIst = 720, endMinuteIst = 780)
        val later = past.copy(id = "later", title = "Later Class", startMinuteIst = 840, endMinuteIst = 900)

        val (liveKeys, nextKey) = AvailabilityEngine.computeLiveAndUpcomingKeys(
            blocks = listOf(later, past, next, ongoing),
            nowInstant = nowInstant
        )

        assertEquals(
            com.example.domain.SessionLiveStatus.NONE,
            AvailabilityEngine.sessionLiveStatus(past, date, liveKeys, nextKey)
        )
        assertEquals(
            com.example.domain.SessionLiveStatus.LIVE,
            AvailabilityEngine.sessionLiveStatus(ongoing, date, liveKeys, nextKey)
        )
        assertEquals(
            com.example.domain.SessionLiveStatus.UPCOMING,
            AvailabilityEngine.sessionLiveStatus(next, date, liveKeys, nextKey)
        )
        assertEquals(
            com.example.domain.SessionLiveStatus.NONE,
            AvailabilityEngine.sessionLiveStatus(later, date, liveKeys, nextKey)
        )
    }

    @Test
    fun configurableWeekStartDayComputesExpectedStartDateAndOrder() {
        val wednesday = LocalDate.of(2026, 12, 23) // Wednesday
        assertEquals(LocalDate.of(2026, 12, 21), AvailabilityEngine.weekStartFor(wednesday, DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 12, 20), AvailabilityEngine.weekStartFor(wednesday, DayOfWeek.SUNDAY))
        assertEquals(LocalDate.of(2026, 12, 23), AvailabilityEngine.weekStartFor(wednesday, DayOfWeek.WEDNESDAY))

        val sundayOrder = AvailabilityEngine.weekdayOrderFrom(DayOfWeek.SUNDAY)
        assertEquals(DayOfWeek.SUNDAY, sundayOrder.first())
        assertEquals(DayOfWeek.SATURDAY, sundayOrder.last())
        assertEquals(7, sundayOrder.size)

        val mondayOrder = AvailabilityEngine.weekdayOrderFrom(DayOfWeek.MONDAY)
        assertEquals(DayOfWeek.MONDAY, mondayOrder.first())
        assertEquals(DayOfWeek.SUNDAY, mondayOrder.last())
    }
}
