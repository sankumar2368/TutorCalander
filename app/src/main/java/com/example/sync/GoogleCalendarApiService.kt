package com.example.sync

import com.example.domain.TimeZoneCatalog
import com.example.model.BlockKind
import com.example.model.GOOGLE_CALENDAR_SOURCE_ID
import com.example.model.PRIMARY_TIME_ZONE_ID
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.SyncOrigin
import com.example.security.SecurityValidator
import java.io.IOException
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class CalendarApiException(
    val httpCode: Int,
    override val message: String
) : IOException(message)

class GoogleCalendarApiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val baseUrl = "https://www.googleapis.com/calendar/v3/calendars/primary/events"

    /**
     * Fetches events from the logged-in Google account's primary calendar within [startDateIst]..[endDateIst].
     * Converts every timed event accurately into Asia/Kolkata (IST) wall-clock coordinates.
     */
    suspend fun fetchPrimaryEvents(
        accessToken: String,
        startDateIst: LocalDate,
        endDateIst: LocalDate,
        assignedSourceId: String = GOOGLE_CALENDAR_SOURCE_ID
    ): List<ScheduleBlock> = withContext(Dispatchers.IO) {
        val timeMin = startDateIst.atStartOfDay(TimeZoneCatalog.IST_ZONE).toInstant().toString()
        val timeMax = endDateIst.plusDays(1).atStartOfDay(TimeZoneCatalog.IST_ZONE).toInstant().toString()

        val results = mutableListOf<ScheduleBlock>()
        var pageToken: String? = null

        do {
            val urlBuilder = StringBuilder(baseUrl)
                .append("?singleEvents=true&orderBy=startTime&maxResults=250")
                .append("&timeMin=").append(URLEncoder.encode(timeMin, "UTF-8"))
                .append("&timeMax=").append(URLEncoder.encode(timeMax, "UTF-8"))
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.append("&pageToken=").append(URLEncoder.encode(pageToken, "UTF-8"))
            }

            val request = Request.Builder()
                .url(urlBuilder.toString())
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw CalendarApiException(
                        response.code,
                        extractApiError(body, "Google Calendar fetch failed (HTTP ${response.code})")
                    )
                }
                val root = JSONObject(body)
                val items = root.optJSONArray("items") ?: JSONArray()
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    parseGoogleEvent(item, assignedSourceId)?.let { results.add(it) }
                }
                pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
            }
        } while (pageToken != null)

        results
    }

    /**
     * Writes a new Tutor Calendar block onto the logged-in account's primary Google Calendar
     * and returns the created Google Calendar event ID.
     */
    suspend fun createEvent(
        accessToken: String,
        block: ScheduleBlock,
        sourceName: String?
    ): String = withContext(Dispatchers.IO) {
        val payload = buildEventJson(block, sourceName).toString()
        val request = Request.Builder()
            .url(baseUrl)
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw CalendarApiException(
                    response.code,
                    extractApiError(body, "Failed to create Google Calendar event (HTTP ${response.code})")
                )
            }
            val createdId = JSONObject(body).optString("id")
            if (createdId.isBlank()) {
                throw CalendarApiException(500, "Google Calendar did not return an event ID.")
            }
            createdId
        }
    }

    /**
     * Updates an existing event on the logged-in account's primary Google Calendar.
     */
    suspend fun updateEvent(
        accessToken: String,
        googleEventId: String,
        block: ScheduleBlock,
        sourceName: String?
    ) = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(googleEventId, "UTF-8")
        val payload = buildEventJson(block, sourceName).toString()
        val request = Request.Builder()
            .url("$baseUrl/$encodedId")
            .header("Authorization", "Bearer $accessToken")
            .patch(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw CalendarApiException(
                    response.code,
                    extractApiError(body, "Failed to update Google Calendar event (HTTP ${response.code})")
                )
            }
        }
    }

    /**
     * Deletes an event from the logged-in account's primary Google Calendar.
     * Treats HTTP 404/410 (already removed) as success.
     */
    suspend fun deleteEvent(
        accessToken: String,
        googleEventId: String
    ) = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(googleEventId, "UTF-8")
        val request = Request.Builder()
            .url("$baseUrl/$encodedId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 404 && response.code != 410) {
                val body = response.body?.string().orEmpty()
                throw CalendarApiException(
                    response.code,
                    extractApiError(body, "Failed to delete Google Calendar event (HTTP ${response.code})")
                )
            }
        }
    }

    internal fun parseGoogleEvent(
        item: JSONObject,
        assignedSourceId: String = GOOGLE_CALENDAR_SOURCE_ID
    ): ScheduleBlock? {
        if (item.optString("status") == "cancelled") return null
        if (item.optString("transparency") == "transparent") return null

        val eventId = item.optString("id").takeIf { it.isNotBlank() && it.length <= 256 } ?: return null
        val summary = SecurityValidator.sanitizeSingleLineText(item.optString("summary"), 120)
            .ifBlank { "Google Calendar Event" }
        val description = SecurityValidator.sanitizeMultiLineText(item.optString("description"), 500)
        val targetSource = assignedSourceId.ifBlank { GOOGLE_CALENDAR_SOURCE_ID }

        val startObj = item.optJSONObject("start") ?: return null
        val endObj = item.optJSONObject("end") ?: return null

        val startDateTimeRaw = startObj.optString("dateTime").takeIf { it.isNotBlank() }
        val endDateTimeRaw = endObj.optString("dateTime").takeIf { it.isNotBlank() }

        if (startDateTimeRaw != null && endDateTimeRaw != null) {
            val interval = parseOffsetIntervalToIst(startDateTimeRaw, endDateTimeRaw) ?: return null
            val (dateIst, startMin, rawEndMin) = interval

            return ScheduleBlock(
                title = summary,
                sourceId = targetSource,
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = dateIst.toString(),
                daysOfWeek = emptyList(),
                startMinuteIst = startMin,
                endMinuteIst = rawEndMin,
                notes = description,
                externalEventId = eventId,
                syncOrigin = SyncOrigin.GOOGLE_CALENDAR
            )
        }

        // All-day busy event
        val startDateRaw = startObj.optString("date").takeIf { it.isNotBlank() } ?: return null
        val parsedDate = runCatching { LocalDate.parse(startDateRaw) }.getOrNull() ?: return null
        return ScheduleBlock(
            title = "$summary (All Day)".take(120),
            sourceId = targetSource,
            blockKind = BlockKind.COMPANY_BLOCK,
            recurrenceType = RecurrenceType.SINGLE,
            dateIso = parsedDate.toString(),
            daysOfWeek = emptyList(),
            startMinuteIst = 0,
            endMinuteIst = 1440,
            notes = description,
            externalEventId = eventId,
            syncOrigin = SyncOrigin.GOOGLE_CALENDAR
        )
    }

    internal fun buildEventJson(block: ScheduleBlock, sourceName: String?): JSONObject {
        val anchorDateStr = if (block.recurrenceType == RecurrenceType.SINGLE) {
            block.dateIso ?: LocalDate.now(TimeZoneCatalog.IST_ZONE).toString()
        } else {
            block.startDateIso ?: LocalDate.now(TimeZoneCatalog.IST_ZONE).toString()
        }
        val anchorDate = runCatching { LocalDate.parse(anchorDateStr) }
            .getOrDefault(LocalDate.now(TimeZoneCatalog.IST_ZONE))

        val effectiveDate = if (block.recurrenceType == RecurrenceType.WEEKLY && block.daysOfWeek.isNotEmpty()) {
            // Align first occurrence to the first matching weekday on or after startDate
            var d = anchorDate
            repeat(7) {
                if (d.dayOfWeek !in block.daysOfWeek) d = d.plusDays(1)
            }
            d
        } else {
            anchorDate
        }

        val startZdt = ZonedDateTime.of(
            effectiveDate,
            LocalTime.of(block.startMinuteIst / 60, block.startMinuteIst % 60),
            TimeZoneCatalog.IST_ZONE
        )
        val endZdt = if (block.endMinuteIst >= 1440) {
            effectiveDate.plusDays(1).atStartOfDay(TimeZoneCatalog.IST_ZONE)
        } else {
            ZonedDateTime.of(
                effectiveDate,
                LocalTime.of(block.endMinuteIst / 60, block.endMinuteIst % 60),
                TimeZoneCatalog.IST_ZONE
            )
        }

        val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
        val taggedSummary = if (!sourceName.isNullOrBlank() &&
            !sourceName.equals("Google Calendar", ignoreCase = true) &&
            !block.title.startsWith("[")
        ) {
            "[$sourceName] ${block.title}"
        } else {
            block.title
        }

        val json = JSONObject().apply {
            put("summary", taggedSummary)
            put("description", block.notes)
            put(
                "start",
                JSONObject().apply {
                    put("dateTime", startZdt.format(isoFormatter))
                    put("timeZone", PRIMARY_TIME_ZONE_ID)
                }
            )
            put(
                "end",
                JSONObject().apply {
                    put("dateTime", endZdt.format(isoFormatter))
                    put("timeZone", PRIMARY_TIME_ZONE_ID)
                }
            )
        }

        if (block.recurrenceType == RecurrenceType.WEEKLY && block.daysOfWeek.isNotEmpty()) {
            val rrule = buildWeeklyRrule(block.daysOfWeek, block.endDateIso)
            json.put("recurrence", JSONArray(listOf(rrule)))
        }

        return json
    }

    internal fun parseOffsetIntervalToIst(
        startDateTimeRaw: String,
        endDateTimeRaw: String
    ): Triple<LocalDate, Int, Int>? {
        val startIst = runCatching {
            OffsetDateTime.parse(startDateTimeRaw).atZoneSameInstant(TimeZoneCatalog.IST_ZONE)
        }.getOrNull() ?: return null
        val endIst = runCatching {
            OffsetDateTime.parse(endDateTimeRaw).atZoneSameInstant(TimeZoneCatalog.IST_ZONE)
        }.getOrNull() ?: return null

        val dateIst = startIst.toLocalDate()
        val startMin = (startIst.hour * 60 + startIst.minute).coerceIn(0, 1439)
        val rawEndMin = if (endIst.toLocalDate().isAfter(dateIst)) {
            1440
        } else {
            (endIst.hour * 60 + endIst.minute).coerceIn(startMin + 1, 1440)
        }
        if (rawEndMin <= startMin) return null
        return Triple(dateIst, startMin, rawEndMin)
    }

    internal fun buildWeeklyRrule(daysOfWeek: List<DayOfWeek>, endDateIso: String?): String {
        val byDay = daysOfWeek.distinct().joinToString(",") { dayToRruleCode(it) }
        val untilClause = endDateIso?.let { endIso ->
            runCatching { LocalDate.parse(endIso) }.getOrNull()?.let { endDate ->
                val untilUtc = endDate.plusDays(1).atStartOfDay(TimeZoneCatalog.IST_ZONE)
                    .toInstant()
                    .atZone(java.time.ZoneOffset.UTC)
                    .format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))
                ";UNTIL=$untilUtc"
            }
        } ?: ""
        return "RRULE:FREQ=WEEKLY;BYDAY=$byDay$untilClause"
    }

    private fun dayToRruleCode(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "MO"
        DayOfWeek.TUESDAY -> "TU"
        DayOfWeek.WEDNESDAY -> "WE"
        DayOfWeek.THURSDAY -> "TH"
        DayOfWeek.FRIDAY -> "FR"
        DayOfWeek.SATURDAY -> "SA"
        DayOfWeek.SUNDAY -> "SU"
    }

    private fun extractApiError(body: String, fallback: String): String {
        return try {
            val msg = JSONObject(body).optJSONObject("error")?.optString("message")
            if (!msg.isNullOrBlank()) msg else fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
