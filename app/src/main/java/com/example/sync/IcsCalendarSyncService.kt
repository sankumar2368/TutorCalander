package com.example.sync

import com.example.domain.TimeZoneCatalog
import com.example.model.BlockKind
import com.example.model.GOOGLE_CALENDAR_SOURCE_ID
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.SyncOrigin
import com.example.security.SecurityValidator
import java.io.IOException
import java.net.InetAddress
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request

class IcsCalendarSyncService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                if (SecurityValidator.isBlockedHost(hostname)) {
                    throw IOException("Blocked private or local calendar host.")
                }
                val resolved = Dns.SYSTEM.lookup(hostname)
                if (resolved.any { !SecurityValidator.isSafeResolvedAddress(it) }) {
                    throw IOException("Blocked calendar host resolving to a private network address.")
                }
                return resolved
            }
        })
        .build()
) {
    private val basicDateFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val basicDateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    suspend fun fetchAndParseIcsUrl(
        icsUrl: String,
        windowStartIst: LocalDate,
        windowEndIst: LocalDate,
        linkId: String = "default",
        assignedSourceId: String = GOOGLE_CALENDAR_SOURCE_ID
    ): List<ScheduleBlock> = withContext(Dispatchers.IO) {
        val validation = SecurityValidator.validateSecureCalendarUrl(icsUrl)
        if (!validation.isValid) {
            throw IllegalArgumentException(
                validation.errorMessage ?: "Enter a valid HTTPS Google Calendar iCal (.ics) link."
            )
        }

        val request = Request.Builder()
            .url(validation.normalizedUrl)
            .header("Accept", "text/calendar, text/plain, */*")
            .get()
            .build()

        val rawIcs = client.newCall(request).execute().use { response ->
            // Verify final redirected URL is still HTTPS and safe
            if (!response.request.url.isHttps || SecurityValidator.isBlockedHost(response.request.url.host)) {
                throw IOException("Calendar link redirected to an insecure or blocked address.")
            }
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch calendar link (HTTP ${response.code})")
            }
            val body = response.body ?: return@use ""
            val contentLength = body.contentLength()
            if (contentLength > SecurityValidator.MAX_ICS_RESPONSE_BYTES) {
                throw IOException("Calendar feed exceeds maximum allowed size (4 MB).")
            }
            val source = body.source()
            source.request(SecurityValidator.MAX_ICS_RESPONSE_BYTES + 1)
            val buffer = source.buffer
            if (buffer.size > SecurityValidator.MAX_ICS_RESPONSE_BYTES) {
                throw IOException("Calendar feed exceeds maximum allowed size (4 MB).")
            }
            buffer.readUtf8()
        }

        if (!rawIcs.contains("BEGIN:VCALENDAR", ignoreCase = true)) {
            throw IOException("The link did not return a valid iCal (.ics) calendar feed.")
        }

        parseIcsContent(
            rawIcs = rawIcs,
            windowStartIst = windowStartIst,
            windowEndIst = windowEndIst,
            linkId = linkId,
            assignedSourceId = assignedSourceId
        )
    }

    internal fun parseIcsContent(
        rawIcs: String,
        windowStartIst: LocalDate,
        windowEndIst: LocalDate,
        linkId: String = "",
        assignedSourceId: String = GOOGLE_CALENDAR_SOURCE_ID
    ): List<ScheduleBlock> {
        val unfoldedLines = unfoldLines(rawIcs)
        val parsedBlocks = mutableListOf<ScheduleBlock>()

        var inEvent = false
        var eventLines = mutableListOf<String>()

        for (line in unfoldedLines) {
            when {
                line.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    eventLines = mutableListOf()
                }
                line.equals("END:VEVENT", ignoreCase = true) && inEvent -> {
                    inEvent = false
                    parseVEvent(
                        lines = eventLines,
                        windowStartIst = windowStartIst,
                        windowEndIst = windowEndIst,
                        linkId = linkId,
                        assignedSourceId = assignedSourceId
                    )?.let { parsedBlocks.add(it) }
                }
                inEvent -> eventLines.add(line)
            }
        }
        return parsedBlocks
    }

    private fun unfoldLines(raw: String): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val rawLines = normalized.split("\n")
        val result = mutableListOf<String>()
        for (line in rawLines) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && result.isNotEmpty()) {
                result[result.lastIndex] = result.last() + line.substring(1)
            } else if (line.isNotBlank()) {
                result.add(line)
            }
        }
        return result
    }

    private fun parseVEvent(
        lines: List<String>,
        windowStartIst: LocalDate,
        windowEndIst: LocalDate,
        linkId: String,
        assignedSourceId: String
    ): ScheduleBlock? {
        var uid = ""
        var summary = ""
        var description = ""
        var status = ""
        var transp = ""
        var dtStartLine: Pair<String, String>? = null
        var dtEndLine: Pair<String, String>? = null
        var rrule = ""

        for (line in lines) {
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) continue
            val propPart = line.substring(0, colonIdx)
            val value = line.substring(colonIdx + 1).trim()
            val propName = propPart.substringBefore(';').uppercase()

            when (propName) {
                "UID" -> uid = value
                "SUMMARY" -> summary = unescapeIcsText(value)
                "DESCRIPTION" -> description = unescapeIcsText(value)
                "STATUS" -> status = value.uppercase()
                "TRANSP" -> transp = value.uppercase()
                "DTSTART" -> dtStartLine = propPart to value
                "DTEND" -> dtEndLine = propPart to value
                "RRULE" -> rrule = value.uppercase()
            }
        }

        if (status == "CANCELLED" || transp == "TRANSPARENT") return null
        val startPair = dtStartLine ?: return null

        val startParsed = parseIcsDateTime(startPair.first, startPair.second) ?: return null
        val endParsed = dtEndLine?.let { parseIcsDateTime(it.first, it.second) }

        val startZdtIst = startParsed.first
        val isAllDay = startParsed.second
        val startDateIst = startZdtIst.toLocalDate()

        val startMinIst: Int
        val endMinIst: Int
        if (isAllDay) {
            startMinIst = 0
            endMinIst = 1440
        } else {
            startMinIst = (startZdtIst.hour * 60 + startZdtIst.minute).coerceIn(0, 1439)
            val endZdtIst = endParsed?.first ?: startZdtIst.plusHours(1)
            endMinIst = if (endZdtIst.toLocalDate().isAfter(startDateIst)) {
                1440
            } else {
                (endZdtIst.hour * 60 + endZdtIst.minute).coerceIn(startMinIst + 1, 1440)
            }
        }
        if (endMinIst <= startMinIst) return null

        val cleanTitle = SecurityValidator.sanitizeSingleLineText(summary, 120)
            .ifBlank { "Synced Calendar Event" }
        val cleanNotes = SecurityValidator.sanitizeMultiLineText(description, 500)
        val rawUid = uid.ifBlank { "${startDateIst}_${startMinIst}_${cleanTitle.hashCode()}" }
        val idPrefix = if (linkId.isBlank()) "ics:" else "ics:${linkId}:"
        val stableId = "$idPrefix$rawUid".take(256)
        val targetSource = assignedSourceId.ifBlank { GOOGLE_CALENDAR_SOURCE_ID }

        if (rrule.contains("FREQ=WEEKLY")) {
            val parts = rrule.split(';').associate { part ->
                val eq = part.indexOf('=')
                if (eq > 0) part.substring(0, eq) to part.substring(eq + 1) else part to ""
            }
            val byDays = parts["BYDAY"]
                ?.split(',')
                ?.mapNotNull { rruleDayToDayOfWeek(it.trim()) }
                ?.distinct()
                ?.takeIf { it.isNotEmpty() }
                ?: listOf(startDateIst.dayOfWeek)

            val untilDateIso = parts["UNTIL"]?.let { parseUntilDateIso(it) }
            if (untilDateIso != null) {
                val untilLocal = runCatching { LocalDate.parse(untilDateIso) }.getOrNull()
                if (untilLocal != null && untilLocal.isBefore(windowStartIst)) return null
            }

            return ScheduleBlock(
                title = cleanTitle,
                sourceId = targetSource,
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.WEEKLY,
                dateIso = null,
                daysOfWeek = byDays,
                startDateIso = startDateIst.toString(),
                endDateIso = untilDateIso,
                startMinuteIst = startMinIst,
                endMinuteIst = endMinIst,
                notes = cleanNotes,
                externalEventId = stableId,
                syncOrigin = SyncOrigin.ICS_LINK
            )
        }

        if (startDateIst.isBefore(windowStartIst) || startDateIst.isAfter(windowEndIst)) {
            return null
        }

        return ScheduleBlock(
            title = if (isAllDay) "$cleanTitle (All Day)".take(120) else cleanTitle,
            sourceId = targetSource,
            blockKind = BlockKind.COMPANY_BLOCK,
            recurrenceType = RecurrenceType.SINGLE,
            dateIso = startDateIst.toString(),
            daysOfWeek = emptyList(),
            startMinuteIst = startMinIst,
            endMinuteIst = endMinIst,
            notes = cleanNotes,
            externalEventId = stableId,
            syncOrigin = SyncOrigin.ICS_LINK
        )
    }

    private fun parseIcsDateTime(propHeader: String, value: String): Pair<ZonedDateTime, Boolean>? {
        return try {
            val upperHeader = propHeader.uppercase()
            if (upperHeader.contains("VALUE=DATE") || value.length == 8) {
                val localDate = LocalDate.parse(value.take(8), basicDateFormatter)
                localDate.atStartOfDay(TimeZoneCatalog.IST_ZONE) to true
            } else if (value.endsWith("Z")) {
                val ldt = LocalDateTime.parse(value.dropLast(1), basicDateTimeFormatter)
                val zdtIst = ldt.atZone(ZoneOffset.UTC).withZoneSameInstant(TimeZoneCatalog.IST_ZONE)
                zdtIst to false
            } else {
                val tzParam = propHeader.split(';')
                    .firstOrNull { it.startsWith("TZID=", ignoreCase = true) }
                    ?.substringAfter('=')
                    ?.trim('"')
                val zone = if (!tzParam.isNullOrBlank()) {
                    runCatching { ZoneId.of(tzParam) }.getOrDefault(TimeZoneCatalog.IST_ZONE)
                } else {
                    TimeZoneCatalog.IST_ZONE
                }
                val ldt = LocalDateTime.parse(value.take(15), basicDateTimeFormatter)
                val zdtIst = ldt.atZone(zone).withZoneSameInstant(TimeZoneCatalog.IST_ZONE)
                zdtIst to false
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseUntilDateIso(raw: String): String? {
        return try {
            when {
                raw.endsWith("Z") && raw.length >= 16 -> {
                    val ldt = LocalDateTime.parse(raw.dropLast(1).take(15), basicDateTimeFormatter)
                    ldt.atZone(ZoneOffset.UTC).withZoneSameInstant(TimeZoneCatalog.IST_ZONE).toLocalDate().toString()
                }
                raw.length >= 8 -> {
                    LocalDate.parse(raw.take(8), basicDateFormatter).toString()
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun rruleDayToDayOfWeek(code: String): DayOfWeek? = when (code.takeLast(2)) {
        "MO" -> DayOfWeek.MONDAY
        "TU" -> DayOfWeek.TUESDAY
        "WE" -> DayOfWeek.WEDNESDAY
        "TH" -> DayOfWeek.THURSDAY
        "FR" -> DayOfWeek.FRIDAY
        "SA" -> DayOfWeek.SATURDAY
        "SU" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun unescapeIcsText(raw: String): String = raw
        .replace("\\n", "\n")
        .replace("\\N", "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")
        .trim()
}
