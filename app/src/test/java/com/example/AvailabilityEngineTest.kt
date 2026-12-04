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
}

