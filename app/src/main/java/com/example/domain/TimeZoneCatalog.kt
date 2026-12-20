package com.example.domain

import com.example.model.PRIMARY_TIME_ZONE_ID
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class TimeZoneOption(
    val zoneId: String,
    val displayName: String,
    val shortCode: String,
    val regionSubtitle: String,
    val observesDst: Boolean,
    val isPrimary: Boolean = false
)

data class FormattedZoneInterval(
    val zoneId: String,
    val shortCode: String,
    val seasonalAbbrev: String,
    val startTimeText: String,
    val endTimeText: String,
    val rangeWithAbbrev: String,
    val dayOffsetFromIst: Int,
    val targetStartDate: LocalDate
) {
    val dayShiftLabel: String
        get() = when {
            dayOffsetFromIst < 0 -> "${dayOffsetFromIst}d"
            dayOffsetFromIst > 0 -> "+${dayOffsetFromIst}d"
            else -> ""
        }
}

object TimeZoneCatalog {

    val IST_ZONE: ZoneId = ZoneId.of(PRIMARY_TIME_ZONE_ID)

    private val clockTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    private val shortDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

    private val fullDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy", Locale.US)

    val PRIMARY_OPTION = TimeZoneOption(
        zoneId = PRIMARY_TIME_ZONE_ID,
        displayName = "IST – India",
        shortCode = "IST",
        regionSubtitle = "Asia/Kolkata · Fixed primary timezone",
        observesDst = false,
        isPrimary = true
    )

    val BUILT_IN_US_ZONES: List<TimeZoneOption> = listOf(
        TimeZoneOption(
            zoneId = "America/New_York",
            displayName = "Eastern Time – ET",
            shortCode = "ET",
            regionSubtitle = "America/New_York · Auto EST/EDT",
            observesDst = true
        ),
        TimeZoneOption(
            zoneId = "America/Chicago",
            displayName = "Central Time – CT",
            shortCode = "CT",
            regionSubtitle = "America/Chicago · Auto CST/CDT",
            observesDst = true
        ),
        TimeZoneOption(
            zoneId = "America/Denver",
            displayName = "Mountain Time – MT",
            shortCode = "MT",
            regionSubtitle = "America/Denver · Auto MST/MDT",
            observesDst = true
        ),
        TimeZoneOption(
            zoneId = "America/Los_Angeles",
            displayName = "Pacific Time – PT",
            shortCode = "PT",
            regionSubtitle = "America/Los_Angeles · Auto PST/PDT",
            observesDst = true
        ),
        TimeZoneOption(
            zoneId = "America/Anchorage",
            displayName = "Alaska Time – AKT",
            shortCode = "AKT",
            regionSubtitle = "America/Anchorage · Auto AKST/AKDT",
            observesDst = true
        ),
        TimeZoneOption(
            zoneId = "Pacific/Honolulu",
            displayName = "Hawaii Time – HST",
            shortCode = "HST",
            regionSubtitle = "Pacific/Honolulu · No Daylight Saving",
            observesDst = false
        ),
        TimeZoneOption(
            zoneId = "America/Phoenix",
            displayName = "Arizona Time – MST",
            shortCode = "AZ",
            regionSubtitle = "America/Phoenix · No DST in most of Arizona",
            observesDst = false
        )
    )

    private val builtInById: Map<String, TimeZoneOption> =
        (listOf(PRIMARY_OPTION) + BUILT_IN_US_ZONES).associateBy { it.zoneId }

    fun safeZoneId(id: String): ZoneId {
        if (id.isBlank()) return IST_ZONE
        return try {
            ZoneId.of(id.trim())
        } catch (_: Exception) {
            IST_ZONE
        }
    }

    /** Returns true if Daylight Saving Time is currently active in [zoneIdStr] at [instant]. */
    fun isDstActiveNow(zoneIdStr: String, instant: Instant = Instant.now()): Boolean {
        return runCatching {
            safeZoneId(zoneIdStr).rules.isDaylightSavings(instant)
        }.getOrDefault(false)
    }

    /**
     * Returns a human-readable summary of the next automatic DST transition for [zoneIdStr],
     * or null when the timezone uses a fixed offset (e.g. IST, HST, Arizona).
     */
    fun nextDstTransitionLabel(zoneIdStr: String, fromInstant: Instant = Instant.now()): String? {
        return runCatching {
            val zone = safeZoneId(zoneIdStr)
            if (zone.rules.isFixedOffset) return@runCatching null
            val next = zone.rules.nextTransition(fromInstant) ?: return@runCatching null
            val localDate = next.instant.atZone(zone).toLocalDate()
            val formattedDate = localDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
            val isSpringForward = next.offsetAfter.totalSeconds > next.offsetBefore.totalSeconds
            if (isSpringForward) "DST starts $formattedDate" else "Standard starts $formattedDate"
        }.getOrNull()
    }

    fun optionFor(zoneId: String): TimeZoneOption {
        builtInById[zoneId]?.let { return it }
        val city = zoneId.substringAfterLast('/').replace('_', ' ')
        val region = zoneId.substringBefore('/', "").replace('_', ' ')
        val zone = safeZoneId(zoneId)
        val hasDst = !zone.rules.isFixedOffset && zone.rules.nextTransition(Instant.now()) != null
        val short = buildShortCode(zoneId, city)
        return TimeZoneOption(
            zoneId = zoneId,
            displayName = "$city ($short)",
            shortCode = short,
            regionSubtitle = if (region.isNotBlank() && region != city) "$zoneId · $region" else zoneId,
            observesDst = hasDst
        )
    }

    private fun buildShortCode(zoneId: String, city: String): String {
        val abbrev = seasonalAbbreviation(safeZoneId(zoneId), Instant.now())
        if (abbrev.length in 2..5 && abbrev.all { it.isLetter() }) {
            return abbrev
        }
        return city.take(3).uppercase(Locale.US)
    }

    /**
     * Resolves the true seasonal abbreviation for the exact [instant] using real IANA ZoneRules.
     * Distinguishes EST vs EDT, CST vs CDT, MST vs MDT, PST vs PDT, AKST vs AKDT,
     * and enforces no-DST rules for Hawaii (HST), Arizona (MST), and India (IST).
     */
    fun seasonalAbbreviation(zoneId: ZoneId, instant: Instant): String {
        val isDst = runCatching { zoneId.rules.isDaylightSavings(instant) }.getOrDefault(false)
        return when (zoneId.id) {
            "Asia/Kolkata", "Asia/Calcutta" -> "IST"
            "America/New_York" -> if (isDst) "EDT" else "EST"
            "America/Chicago" -> if (isDst) "CDT" else "CST"
            "America/Denver" -> if (isDst) "MDT" else "MST"
            "America/Los_Angeles" -> if (isDst) "PDT" else "PST"
            "America/Anchorage" -> if (isDst) "AKDT" else "AKST"
            "Pacific/Honolulu" -> "HST"
            "America/Phoenix" -> "MST"
            else -> {
                val zdt = instant.atZone(zoneId)
                val formatted = zdt.format(DateTimeFormatter.ofPattern("zzz", Locale.US))
                if (formatted.isNotBlank()) formatted
                else zoneId.getDisplayName(TextStyle.SHORT, Locale.US)
            }
        }
    }

    fun seasonalAbbreviationForDate(zoneIdStr: String, dateIst: LocalDate, minuteOfDayIst: Int = 720): String {
        val instant = istDateMinuteToInstant(dateIst, minuteOfDayIst)
        return seasonalAbbreviation(safeZoneId(zoneIdStr), instant)
    }

    fun formatLiveClock(zoneIdStr: String, now: Instant): Pair<String, String> {
        val zone = safeZoneId(zoneIdStr)
        val zdt = now.atZone(zone)
        val timeText = zdt.format(clockTimeFormatter)
        val abbrev = seasonalAbbreviation(zone, now)
        return timeText to abbrev
    }

    fun formatLiveDateShort(zoneIdStr: String, now: Instant): String {
        val zdt = now.atZone(safeZoneId(zoneIdStr))
        return zdt.format(shortDateFormatter)
    }

    fun formatDateHeading(date: LocalDate): String = date.format(fullDateFormatter)

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    fun formatMinutesOfDay(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1440)
        return if (clamped == 1440) {
            "12:00 AM"
        } else {
            LocalTime.of(clamped / 60, clamped % 60).format(clockTimeFormatter)
        }
    }

    fun istDateMinuteToInstant(dateIst: LocalDate, minuteIst: Int): Instant {
        val clamped = minuteIst.coerceIn(0, 1440)
        return if (clamped == 1440) {
            dateIst.plusDays(1).atStartOfDay(IST_ZONE).toInstant()
        } else {
            ZonedDateTime.of(dateIst, LocalTime.of(clamped / 60, clamped % 60), IST_ZONE).toInstant()
        }
    }

    fun convertIstIntervalToZone(
        istDate: LocalDate,
        startMinuteIst: Int,
        endMinuteIst: Int,
        targetZoneIdStr: String
    ): FormattedZoneInterval {
        val targetZone = safeZoneId(targetZoneIdStr)
        val startInstant = istDateMinuteToInstant(istDate, startMinuteIst)
        val endInstant = istDateMinuteToInstant(istDate, endMinuteIst)

        val startZdt = startInstant.atZone(targetZone)
        val endZdt = endInstant.atZone(targetZone)

        val startAbbrev = seasonalAbbreviation(targetZone, startInstant)
        val endAbbrev = seasonalAbbreviation(targetZone, endInstant.minusSeconds(1))
        val abbrevDisplay = if (startAbbrev == endAbbrev) startAbbrev else "$startAbbrev/$endAbbrev"

        val startText = startZdt.format(clockTimeFormatter)
        val endText = endZdt.format(clockTimeFormatter)
        val dayDiff = (startZdt.toLocalDate().toEpochDay() - istDate.toEpochDay()).toInt()
        val option = optionFor(targetZoneIdStr)

        return FormattedZoneInterval(
            zoneId = targetZoneIdStr,
            shortCode = option.shortCode,
            seasonalAbbrev = abbrevDisplay,
            startTimeText = startText,
            endTimeText = endText,
            rangeWithAbbrev = "$startText – $endText $abbrevDisplay",
            dayOffsetFromIst = dayDiff,
            targetStartDate = startZdt.toLocalDate()
        )
    }

    /**
     * Searches all IANA timezone IDs (excluding legacy aliases & built-in US/IST zones)
     * for international timezone additions in Settings.
     */
    fun searchInternationalZones(query: String, excludeIds: Set<String> = emptySet()): List<TimeZoneOption> {
        val normalized = query.trim().lowercase(Locale.US)
        val builtInIds = builtInById.keys
        val popularInternational = listOf(
            "Europe/London",
            "Europe/Paris",
            "Europe/Berlin",
            "Asia/Dubai",
            "Asia/Singapore",
            "Asia/Tokyo",
            "Australia/Sydney",
            "Australia/Melbourne",
            "Pacific/Auckland",
            "America/Toronto",
            "America/Vancouver",
            "Europe/Dublin",
            "Asia/Riyadh",
            "Asia/Hong_Kong",
            "Africa/Johannesburg"
        )

        val candidateIds = if (normalized.isBlank()) {
            popularInternational.filter { it !in builtInIds && it !in excludeIds }
        } else {
            ZoneId.getAvailableZoneIds()
                .asSequence()
                .filter { id ->
                    id.contains('/') &&
                        !id.startsWith("Etc/") &&
                        !id.startsWith("SystemV/") &&
                        id !in builtInIds &&
                        id !in excludeIds
                }
                .filter { id ->
                    val readable = id.replace('_', ' ').lowercase(Locale.US)
                    readable.contains(normalized)
                }
                .sorted()
                .take(40)
                .toList()
        }

        return candidateIds.map { optionFor(it) }
    }
}
