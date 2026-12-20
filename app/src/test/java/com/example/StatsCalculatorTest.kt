package com.example

import com.example.domain.StatsCalculator
import com.example.domain.StatsOriginFilter
import com.example.domain.StatsRangeFilter
import com.example.model.BlockKind
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.SyncOrigin
import com.example.model.TutorSettings
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsCalculatorTest {

    private val sources = mapOf(
        "src_tutela" to ScheduleSource(id = "src_tutela", name = "Tutela", colorHex = "#2563EB"),
        "src_turito" to ScheduleSource(id = "src_turito", name = "Turito", colorHex = "#0D9488")
    )

    private val settings = TutorSettings()

    @Test
    fun weeklyStatsCountSessionsAndCompanyBreakdownAccurately() {
        // Anchor: Wed, Dec 2, 2026 -> Week Mon Nov 30 .. Sun Dec 6
        val anchor = LocalDate.of(2026, 12, 2)
        val blocks = listOf(
            // Recurring Mon/Wed/Fri 60m -> 3 sessions this week (180m)
            ScheduleBlock(
                id = "b1",
                title = "AP Calculus",
                sourceId = "src_tutela",
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.WEEKLY,
                daysOfWeek = listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                startDateIso = "2026-11-01",
                startMinuteIst = 1080, // 6:00 PM
                endMinuteIst = 1140,   // 7:00 PM
                syncOrigin = SyncOrigin.MANUAL
            ),
            // One-time Tue 90m -> 1 session (90m)
            ScheduleBlock(
                id = "b2",
                title = "SAT Prep",
                sourceId = "src_turito",
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = "2026-12-01",
                startMinuteIst = 600,
                endMinuteIst = 690,
                syncOrigin = SyncOrigin.GOOGLE_CALENDAR
            ),
            // One-time Wed overlapping b1 by 30m (6:30 PM - 7:30 PM) -> +1 session, +30m net blocked, +1 clash
            ScheduleBlock(
                id = "b3",
                title = "Physics Trial",
                sourceId = "src_turito",
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = "2026-12-02",
                startMinuteIst = 1110,
                endMinuteIst = 1170,
                syncOrigin = SyncOrigin.ICS_LINK
            )
        )

        val stats = StatsCalculator.compute(
            blocks = blocks,
            sourcesById = sources,
            settings = settings,
            anchorDateIst = anchor,
            rangeFilter = StatsRangeFilter.THIS_WEEK
        )

        assertEquals(5, stats.totalSessions)
        // Mon 60 + Tue 90 + Wed merged(1080..1170=90) + Fri 60 = 300m
        assertEquals(300, stats.totalBlockedMinutes)
        assertEquals(4, stats.activeTeachingDays)
        assertEquals(1, stats.clashCount)
        assertEquals(2, stats.busiestDayCount)
        assertEquals(7, stats.trendBuckets.size)
        assertEquals(2, stats.companySlices.size)
        assertEquals("src_tutela", stats.companySlices[0].sourceId)
        assertEquals(3, stats.companySlices[0].sessionCount)
        assertEquals(60f, stats.companySlices[0].percentage, 0.01f)
        assertEquals("src_turito", stats.companySlices[1].sourceId)
        assertEquals(2, stats.companySlices[1].sessionCount)
    }

    @Test
    fun filtersByCompanyAndSyncOrigin() {
        val anchor = LocalDate.of(2026, 12, 2)
        val blocks = listOf(
            ScheduleBlock(
                id = "b1",
                title = "Manual Class",
                sourceId = "src_tutela",
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = "2026-12-02",
                startMinuteIst = 600,
                endMinuteIst = 660,
                syncOrigin = SyncOrigin.MANUAL
            ),
            ScheduleBlock(
                id = "b2",
                title = "Google Synced Class",
                sourceId = "src_turito",
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = "2026-12-03",
                startMinuteIst = 720,
                endMinuteIst = 780,
                syncOrigin = SyncOrigin.GOOGLE_CALENDAR
            )
        )

        val onlyGoogle = StatsCalculator.compute(
            blocks = blocks,
            sourcesById = sources,
            settings = settings,
            anchorDateIst = anchor,
            rangeFilter = StatsRangeFilter.THIS_MONTH,
            originFilter = StatsOriginFilter.GOOGLE_CALENDAR
        )
        assertEquals(1, onlyGoogle.totalSessions)
        assertEquals(60, onlyGoogle.totalBlockedMinutes)

        val onlyTutela = StatsCalculator.compute(
            blocks = blocks,
            sourcesById = sources,
            settings = settings,
            anchorDateIst = anchor,
            rangeFilter = StatsRangeFilter.THIS_MONTH,
            sourceIdFilter = "src_tutela"
        )
        assertEquals(1, onlyTutela.totalSessions)
        assertTrue(onlyTutela.companySlices.single().name == "Tutela")
    }
}
