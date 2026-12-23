package com.example

import com.example.model.RecurrenceType
import com.example.model.SyncOrigin
import com.example.sync.GoogleCalendarApiService
import com.example.sync.IcsCalendarSyncService
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class CalendarSyncParserTest {

    private val googleApi = GoogleCalendarApiService()
    private val icsService = IcsCalendarSyncService()

    @Test
    fun googleCalendarOffsetTimestampConvertsToIstAccurately() {
        // 2026-07-15 09:00-10:00 EDT (-04:00) == 18:30-19:30 IST (+05:30) -> 1110..1170
        val summer = googleApi.parseOffsetIntervalToIst(
            startDateTimeRaw = "2026-07-15T09:00:00-04:00",
            endDateTimeRaw = "2026-07-15T10:00:00-04:00"
        )
        assertNotNull(summer)
        assertEquals(LocalDate.of(2026, 7, 15), summer!!.first)
        assertEquals(1110, summer.second)
        assertEquals(1170, summer.third)

        // 2026-01-15 09:00-10:00 EST (-05:00) == 19:30-20:30 IST (+05:30) -> 1170..1230
        val winter = googleApi.parseOffsetIntervalToIst(
            startDateTimeRaw = "2026-01-15T09:00:00-05:00",
            endDateTimeRaw = "2026-01-15T10:00:00-05:00"
        )
        assertNotNull(winter)
        assertEquals(LocalDate.of(2026, 1, 15), winter!!.first)
        assertEquals(1170, winter.second)
        assertEquals(1230, winter.third)
    }

    @Test
    fun googleCalendarWeeklyRruleBuilderFormatsDaysAndUntil() {
        val rruleNoEnd = googleApi.buildWeeklyRrule(
            daysOfWeek = listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            endDateIso = null
        )
        assertEquals("RRULE:FREQ=WEEKLY;BYDAY=MO,WE,FR", rruleNoEnd)

        val rruleWithEnd = googleApi.buildWeeklyRrule(
            daysOfWeek = listOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
            endDateIso = "2026-12-31"
        )
        assertEquals("RRULE:FREQ=WEEKLY;BYDAY=TU,TH;UNTIL=20261231T183000Z", rruleWithEnd)
    }

    @Test
    fun parseIcsContentHandlesUtcTzidFoldedLinesAndWeeklyRrule() {
        val rawIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Google Inc//Google Calendar 70.9054//EN
            BEGIN:VEVENT
            UID:utc-event-1@google.com
            SUMMARY:SAT Math Review - Long
              Folded Title
            DTSTART:20261208T123000Z
            DTEND:20261208T133000Z
            STATUS:CONFIRMED
            END:VEVENT
            BEGIN:VEVENT
            UID:et-weekly-2@google.com
            SUMMARY:Turito Weekly Batch
            DTSTART;TZID=America/New_York:20260715T090000
            DTEND;TZID=America/New_York:20260715T103000
            RRULE:FREQ=WEEKLY;BYDAY=MO,WE,FR
            END:VEVENT
            BEGIN:VEVENT
            UID:cancelled-3@google.com
            SUMMARY:Should Skip
            DTSTART:20261208T100000Z
            DTEND:20261208T110000Z
            STATUS:CANCELLED
            END:VEVENT
            BEGIN:VEVENT
            UID:free-4@google.com
            SUMMARY:Free Reminder
            DTSTART:20261208T110000Z
            DTEND:20261208T120000Z
            TRANSP:TRANSPARENT
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val events = icsService.parseIcsContent(
            rawIcs = rawIcs,
            windowStartIst = LocalDate.of(2026, 12, 1),
            windowEndIst = LocalDate.of(2026, 12, 31)
        )

        assertEquals(2, events.size)

        // 12:30 UTC == 18:00 IST (1080) to 19:00 IST (1140)
        val utcEvt = events.first { it.externalEventId == "ics:utc-event-1@google.com" }
        assertEquals("SAT Math Review - Long Folded Title", utcEvt.title)
        assertEquals("2026-12-08", utcEvt.dateIso)
        assertEquals(1080, utcEvt.startMinuteIst)
        assertEquals(1140, utcEvt.endMinuteIst)
        assertEquals(SyncOrigin.ICS_LINK, utcEvt.syncOrigin)
        assertFalse(utcEvt.isGoogleCalendarBacked)

        // 09:00 EDT (July) == 18:30 IST (1110) to 20:00 IST (1200)
        val weeklyEvt = events.first { it.externalEventId == "ics:et-weekly-2@google.com" }
        assertEquals(RecurrenceType.WEEKLY, weeklyEvt.recurrenceType)
        assertEquals(
            listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            weeklyEvt.daysOfWeek
        )
        assertEquals(1110, weeklyEvt.startMinuteIst)
        assertEquals(1200, weeklyEvt.endMinuteIst)
    }

    @Test
    fun securityValidatorRejectsHttpAndPrivateHostsAndMultiLinkTagsEvents() {
        // Reject HTTP, loopback, RFC1918 private IPs, and cloud metadata endpoints
        assertFalse(com.example.security.SecurityValidator.validateSecureCalendarUrl("http://calendar.google.com/a.ics").isValid)
        assertFalse(com.example.security.SecurityValidator.validateSecureCalendarUrl("https://localhost/feed.ics").isValid)
        assertFalse(com.example.security.SecurityValidator.validateSecureCalendarUrl("https://127.0.0.1/feed.ics").isValid)
        assertFalse(com.example.security.SecurityValidator.validateSecureCalendarUrl("https://192.168.1.10/feed.ics").isValid)
        assertFalse(com.example.security.SecurityValidator.validateSecureCalendarUrl("https://169.254.169.254/latest/meta-data").isValid)

        // Accept valid HTTPS external calendar URL
        val ok = com.example.security.SecurityValidator.validateSecureCalendarUrl("https://calendar.google.com/calendar/ical/example/basic.ics")
        assertEquals(true, ok.isValid)

        // Multi-link parsing namespaces externalEventId by linkId and assigns chosen company tag
        val miniIcs = """
            BEGIN:VCALENDAR
            BEGIN:VEVENT
            UID:demo-99@tutela.com
            SUMMARY:Tutela Mock Test
            DTSTART:20261210T123000Z
            DTEND:20261210T133000Z
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val tagged = icsService.parseIcsContent(
            rawIcs = miniIcs,
            windowStartIst = LocalDate.of(2026, 12, 1),
            windowEndIst = LocalDate.of(2026, 12, 31),
            linkId = "lnk_tutela1",
            assignedSourceId = "src_tutela"
        )
        assertEquals(1, tagged.size)
        assertEquals("ics:lnk_tutela1:demo-99@tutela.com", tagged.first().externalEventId)
        assertEquals("src_tutela", tagged.first().sourceId)
        assertEquals(com.example.model.BlockKind.COMPANY_BLOCK, tagged.first().blockKind)
    }

    @Test
    fun icsLinkMatcherHandlesLinkRemovalAndOrphanCleanupWithoutTouchingOtherOrigins() {
        val matcher = com.example.data.IcsLinkMatcher

        // Owner extraction
        assertEquals("lnk_alpha", matcher.extractOwnerLinkId("ics:lnk_alpha:evt1@google.com"))
        assertEquals("legacy_ics", matcher.extractOwnerLinkId("ics:evt-legacy@google.com"))
        assertEquals(null, matcher.extractOwnerLinkId("gcal_evt_123"))
        assertEquals(null, matcher.extractOwnerLinkId("ics:"))

        // Legacy link must NOT match namespaced links
        assertEquals(true, matcher.matchesLink("ics:evt-legacy@google.com", "legacy_ics"))
        assertFalse(matcher.matchesLink("ics:lnk_alpha:evt1@google.com", "legacy_ics"))
        assertEquals(true, matcher.matchesLink("ics:lnk_alpha:evt1@google.com", "lnk_alpha"))
        assertFalse(matcher.matchesLink("ics:lnk_beta:evt1@google.com", "lnk_alpha"))

        // Orphan detection: deleted link removed, active link kept, Google & Manual untouched
        val activeIds = setOf("lnk_alpha")
        assertFalse(matcher.isOrphanedIcsBlock("ICS_LINK", "ics:lnk_alpha:evt1", activeIds))
        assertEquals(true, matcher.isOrphanedIcsBlock("ICS_LINK", "ics:lnk_removed:evt2", activeIds))
        assertEquals(true, matcher.isOrphanedIcsBlock("ICS_LINK", "ics:evt-legacy", activeIds))
        assertEquals(true, matcher.isOrphanedIcsBlock("ICS_LINK", null, activeIds))
        assertEquals(true, matcher.isOrphanedIcsBlock("ICS_LINK", "ics:lnk_alpha:evt1", emptySet()))
        assertFalse(matcher.isOrphanedIcsBlock("GOOGLE_CALENDAR", "gcal_abc", emptySet()))
        assertFalse(matcher.isOrphanedIcsBlock("MANUAL", null, emptySet()))
    }
}


