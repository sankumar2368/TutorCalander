package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.time.DayOfWeek

const val PRIMARY_TIME_ZONE_ID = "Asia/Kolkata"
const val GOOGLE_CALENDAR_SOURCE_ID = "src_google_cal"

enum class BlockKind(val displayLabel: String) {
    BOOKED_CLASS("Blocked · Session"),
    COMPANY_BLOCK("Blocked · Hold");

    companion object {
        fun fromRaw(raw: String?): BlockKind =
            entries.firstOrNull { it.name == raw } ?: COMPANY_BLOCK
    }
}

enum class RecurrenceType(val displayLabel: String) {
    SINGLE("One-Time"),
    WEEKLY("Weekly");

    companion object {
        fun fromRaw(raw: String?): RecurrenceType =
            entries.firstOrNull { it.name == raw } ?: SINGLE
    }
}

enum class SyncOrigin(val displayLabel: String) {
    MANUAL("Manual"),
    GOOGLE_CALENDAR("Google Calendar"),
    ICS_LINK("Calendar Link");

    companion object {
        fun fromRaw(raw: String?): SyncOrigin =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class AppThemeId(val displayName: String, val subtitle: String) {
    DAYLIGHT_STUDIO("Daylight Studio", "Crisp porcelain & cobalt"),
    JAIPUR_TERRACOTTA("Jaipur Mandana", "Warm sandstone & terracotta"),
    ROYAL_INDIGO("Royal Indigo", "Soft mist & temple indigo"),
    MIDNIGHT_SLATE("Midnight Slate", "OLED dark battery-saver"),
    EMERALD_GARDEN("Emerald Haveli", "Sage parchment & jewel emerald"),
    SAFFRON_LOTUS("Saffron Lotus", "Warm ivory & marigold crimson"),
    PEACOCK_TEAL("Peacock Courtyard", "Alabaster & deep Jaipur teal"),
    OBSIDIAN_GOLD("Obsidian Mandana", "Charcoal OLED & temple gold");

    companion object {
        fun fromRaw(raw: String?): AppThemeId =
            entries.firstOrNull { it.name == raw } ?: DAYLIGHT_STUDIO
    }
}

/**
 * A single working-hour shift within a weekday (e.g. 04:00–11:00 IST or 17:00–20:00 IST).
 */
data class WorkingHourSegment(
    val startMinute: Int = 360, // 06:00 IST
    val endMinute: Int = 1380   // 23:00 IST
)

/**
 * Working hours for a single weekday.
 * Supports multi-part split shifts (e.g. 4–11 AM and 5–8 PM) while preserving
 * backwards-compatible [startMinute] and [endMinute] bounds.
 */
data class DayWorkingHours(
    val enabled: Boolean = true,
    val startMinute: Int = 360,
    val endMinute: Int = 1380,
    val segments: List<WorkingHourSegment> = emptyList()
) {
    /**
     * Returns normalized, valid, sorted working segments for this day.
     * Falls back seamlessly to [startMinute]..[endMinute] when [segments] is empty.
     */
    fun effectiveSegments(): List<WorkingHourSegment> {
        if (!enabled) return emptyList()
        val raw = if (segments.isNotEmpty()) {
            segments
        } else {
            listOf(WorkingHourSegment(startMinute, endMinute))
        }
        return raw
            .mapNotNull { seg ->
                val s = seg.startMinute.coerceIn(0, 1439)
                val e = seg.endMinute.coerceIn(0, 1440)
                if (e > s) WorkingHourSegment(s, e) else null
            }
            .sortedBy { it.startMinute }
    }

    fun normalized(): DayWorkingHours {
        val cleanSegments = if (segments.isNotEmpty()) {
            segments.mapNotNull { seg ->
                val s = seg.startMinute.coerceIn(0, 1439)
                val e = seg.endMinute.coerceIn(0, 1440)
                if (e > s) WorkingHourSegment(s, e) else null
            }.sortedBy { it.startMinute }.take(4)
        } else {
            val s = startMinute.coerceIn(0, 1439)
            val e = endMinute.coerceIn(s + 1, 1440)
            listOf(WorkingHourSegment(s, e))
        }
        val firstStart = cleanSegments.firstOrNull()?.startMinute ?: startMinute.coerceIn(0, 1439)
        val lastEnd = cleanSegments.lastOrNull()?.endMinute ?: endMinute.coerceIn(firstStart + 1, 1440)
        return copy(
            startMinute = firstStart,
            endMinute = lastEnd.coerceAtLeast(firstStart + 1),
            segments = cleanSegments
        )
    }
}

/**
 * A linked external iCal (.ics) calendar feed assigned to a specific company tag ([sourceId]).
 */
data class CalendarLinkConfig(
    val id: String = "",
    val label: String = "",
    val url: String = "",
    val sourceId: String = GOOGLE_CALENDAR_SOURCE_ID,
    val enabled: Boolean = true
)

data class TutorSettings(
    val userId: String = "",
    val primaryTimeZoneId: String = PRIMARY_TIME_ZONE_ID,
    val selectedTimeZoneIds: List<String> = DEFAULT_SELECTED_TIME_ZONES,
    val customTimeZoneIds: List<String> = emptyList(),
    val workingHours: Map<DayOfWeek, DayWorkingHours> = defaultWorkingHours(),
    val seededDefaults: Boolean = false,
    val googleCalendarSyncEnabled: Boolean = false,
    val googleCalendarSourceId: String = GOOGLE_CALENDAR_SOURCE_ID,
    val calendarIcsUrl: String = "",
    val calendarLinks: List<CalendarLinkConfig> = emptyList(),
    val lastCalendarSyncAt: Long = 0L,
    val themeId: AppThemeId = AppThemeId.DAYLIGHT_STUDIO,
    val reminderEnabled: Boolean = true,
    val reminderMinutesBefore: Int = 5,
    val reminderToneUri: String = "",
    val reminderToneTitle: String = "Default Notification",
    val alarmEnabled: Boolean = false,
    val alarmMinutesBefore: Int = 15,
    val alarmToneUri: String = "",
    val alarmToneTitle: String = "Default Alarm",
    val autoRefreshEnabled: Boolean = true,
    val autoUpdateEnabled: Boolean = true,
    val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
    val tutorialCompleted: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    /** Ordered list of all dashboard display zones: primary IST first, then unique selected zones. */
    fun activeDashboardZoneIds(): List<String> {
        val ordered = LinkedHashSet<String>()
        ordered.add(PRIMARY_TIME_ZONE_ID)
        selectedTimeZoneIds.forEach { if (it.isNotBlank()) ordered.add(it) }
        return ordered.toList()
    }

    /** Returns all active iCal calendar links, transparently migrating any legacy single calendarIcsUrl. */
    fun effectiveCalendarLinks(): List<CalendarLinkConfig> {
        if (calendarLinks.isNotEmpty()) return calendarLinks
        return if (calendarIcsUrl.isNotBlank()) {
            listOf(
                CalendarLinkConfig(
                    id = "legacy_ics",
                    label = "Google Calendar Link",
                    url = calendarIcsUrl,
                    sourceId = googleCalendarSourceId.ifBlank { GOOGLE_CALENDAR_SOURCE_ID },
                    enabled = true
                )
            )
        } else {
            emptyList()
        }
    }

    companion object {
        val DEFAULT_SELECTED_TIME_ZONES: List<String> = listOf(
            "America/New_York",
            "America/Chicago",
            "America/Denver",
            "America/Los_Angeles"
        )

        fun defaultWorkingHours(): Map<DayOfWeek, DayWorkingHours> = mapOf(
            DayOfWeek.MONDAY to DayWorkingHours(
                enabled = true,
                startMinute = 360,
                endMinute = 1380,
                segments = listOf(WorkingHourSegment(360, 1380))
            ),
            DayOfWeek.TUESDAY to DayWorkingHours(
                enabled = true,
                startMinute = 360,
                endMinute = 1380,
                segments = listOf(WorkingHourSegment(360, 1380))
            ),
            DayOfWeek.WEDNESDAY to DayWorkingHours(
                enabled = true,
                startMinute = 360,
                endMinute = 1380,
                segments = listOf(WorkingHourSegment(360, 1380))
            ),
            DayOfWeek.THURSDAY to DayWorkingHours(
                enabled = true,
                startMinute = 360,
                endMinute = 1380,
                segments = listOf(WorkingHourSegment(360, 1380))
            ),
            DayOfWeek.FRIDAY to DayWorkingHours(
                enabled = true,
                startMinute = 360,
                endMinute = 1380,
                segments = listOf(WorkingHourSegment(360, 1380))
            ),
            DayOfWeek.SATURDAY to DayWorkingHours(
                enabled = true,
                startMinute = 420,
                endMinute = 1320,
                segments = listOf(WorkingHourSegment(420, 1320))
            ),
            DayOfWeek.SUNDAY to DayWorkingHours(
                enabled = false,
                startMinute = 480,
                endMinute = 1200,
                segments = listOf(WorkingHourSegment(480, 1200))
            )
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ScheduleSource(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val colorHex: String = "#2563EB",
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        data class StarterSource(val slug: String, val name: String, val colorHex: String, val sortOrder: Int)

        val DEFAULT_STARTER_SOURCES: List<StarterSource> = listOf(
            StarterSource("src_tutela", "Tutela", "#2563EB", 0),
            StarterSource("src_turito", "Turito", "#0D9488", 1),
            StarterSource("src_vedantu", "Vedantu", "#D97706", 2),
            StarterSource("src_byjus", "BYJU'S", "#7C3AED", 3),
            StarterSource("src_personal", "Personal Classes", "#E11D48", 4),
            StarterSource("src_private", "Private Students", "#0284C7", 5),
            StarterSource("src_other", "Other Company", "#475569", 6),
            StarterSource(GOOGLE_CALENDAR_SOURCE_ID, "Google Calendar", "#16A34A", 7)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ScheduleBlockDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val sourceId: String = "",
    val blockKind: String = BlockKind.COMPANY_BLOCK.name,
    val recurrenceType: String = RecurrenceType.SINGLE.name,
    val dateIso: String? = null,
    val daysOfWeek: List<String> = emptyList(),
    val startDateIso: String? = null,
    val endDateIso: String? = null,
    val startMinuteIst: Long = 0L,
    val endMinuteIst: Long = 60L,
    val notes: String = "",
    val externalEventId: String? = null,
    val syncOrigin: String? = null,
    val studentTimeZoneId: String? = null,
    val excludedDatesIso: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): ScheduleBlock = ScheduleBlock(
        id = id,
        userId = userId,
        title = title,
        sourceId = sourceId,
        blockKind = BlockKind.fromRaw(blockKind),
        recurrenceType = RecurrenceType.fromRaw(recurrenceType),
        dateIso = dateIso,
        daysOfWeek = daysOfWeek.mapNotNull { raw ->
            DayOfWeek.entries.firstOrNull { it.name == raw }
        },
        startDateIso = startDateIso,
        endDateIso = endDateIso,
        startMinuteIst = startMinuteIst.toInt().coerceIn(0, 1439),
        endMinuteIst = endMinuteIst.toInt().coerceIn(1, 1440),
        notes = notes,
        externalEventId = externalEventId?.takeIf { it.isNotBlank() },
        syncOrigin = SyncOrigin.fromRaw(syncOrigin),
        studentTimeZoneId = studentTimeZoneId?.takeIf { it.isNotBlank() },
        excludedDatesIso = excludedDatesIso.filter { it.length == 10 }.distinct(),
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

data class ScheduleBlock(
    val id: String = "",
    val userId: String = "",
    val title: String = "",
    val sourceId: String = "",
    val blockKind: BlockKind = BlockKind.COMPANY_BLOCK,
    val recurrenceType: RecurrenceType = RecurrenceType.SINGLE,
    val dateIso: String? = null,
    val daysOfWeek: List<DayOfWeek> = emptyList(),
    val startDateIso: String? = null,
    val endDateIso: String? = null,
    val startMinuteIst: Int = 1080, // 6:00 PM IST
    val endMinuteIst: Int = 1140,   // 7:00 PM IST
    val notes: String = "",
    val externalEventId: String? = null,
    val syncOrigin: SyncOrigin = SyncOrigin.MANUAL,
    val studentTimeZoneId: String? = null,
    val excludedDatesIso: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val isGoogleCalendarBacked: Boolean
        get() = !externalEventId.isNullOrBlank() && !externalEventId.startsWith("ics:")

    val isManualBlock: Boolean
        get() = syncOrigin == SyncOrigin.MANUAL
}
