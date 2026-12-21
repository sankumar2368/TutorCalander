package com.example.notifications

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class NotificationLogType(val label: String) {
    REMINDER("Reminder"),
    ALARM("Alarm"),
    SYNC("Sync Alert")
}

data class NotificationLogEntry(
    val id: String,
    val type: NotificationLogType,
    val title: String,
    val body: String,
    val studentDetail: String = "",
    val companyName: String = "",
    val tutorTimeText: String = "",
    val studentTimeText: String = "",
    val timestampMs: Long,
    val isRead: Boolean = false
)

/**
 * Lightweight, thread-safe local notification log persisted in SharedPreferences.
 * Works reliably even when the app process is woken up in the background or when the phone is locked.
 */
object NotificationLogStore {
    private const val PREFS_NAME = "tutor_notification_log_prefs"
    private const val KEY_ENTRIES_JSON = "entries_json_v1"
    private const val MAX_ENTRIES = 100

    private val _entries = MutableStateFlow<List<NotificationLogEntry>>(emptyList())
    val entries: StateFlow<List<NotificationLogEntry>> = _entries.asStateFlow()

    @Volatile
    private var loadedFromDisk = false

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loadedFromDisk) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ENTRIES_JSON, null)
        _entries.value = parseJson(raw)
        loadedFromDisk = true
    }

    @Synchronized
    fun append(
        context: Context,
        type: NotificationLogType,
        title: String,
        body: String,
        studentDetail: String = "",
        companyName: String = "",
        tutorTimeText: String = "",
        studentTimeText: String = "",
        timestampMs: Long = System.currentTimeMillis()
    ) {
        ensureLoaded(context)
        val newEntry = NotificationLogEntry(
            id = UUID.randomUUID().toString(),
            type = type,
            title = title.trim().take(160),
            body = body.trim().take(480),
            studentDetail = studentDetail.trim().take(160),
            companyName = companyName.trim().take(80),
            tutorTimeText = tutorTimeText.trim().take(80),
            studentTimeText = studentTimeText.trim().take(80),
            timestampMs = timestampMs,
            isRead = false
        )
        val updated = (listOf(newEntry) + _entries.value).take(MAX_ENTRIES)
        _entries.value = updated
        persist(context, updated)
    }

    @Synchronized
    fun markAllRead(context: Context) {
        ensureLoaded(context)
        val updated = _entries.value.map { if (it.isRead) it else it.copy(isRead = true) }
        _entries.value = updated
        persist(context, updated)
    }

    @Synchronized
    fun clearAll(context: Context) {
        ensureLoaded(context)
        _entries.value = emptyList()
        persist(context, emptyList())
    }

    private fun persist(context: Context, list: List<NotificationLogEntry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { entry ->
                arr.put(
                    JSONObject().apply {
                        put("id", entry.id)
                        put("type", entry.type.name)
                        put("title", entry.title)
                        put("body", entry.body)
                        put("studentDetail", entry.studentDetail)
                        put("companyName", entry.companyName)
                        put("tutorTimeText", entry.tutorTimeText)
                        put("studentTimeText", entry.studentTimeText)
                        put("timestampMs", entry.timestampMs)
                        put("isRead", entry.isRead)
                    }
                )
            }
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ENTRIES_JSON, arr.toString())
                .apply()
        }
    }

    private fun parseJson(raw: String?): List<NotificationLogEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val result = ArrayList<NotificationLogEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val typeRaw = obj.optString("type")
                val type = NotificationLogType.entries.firstOrNull { it.name == typeRaw }
                    ?: NotificationLogType.REMINDER
                result.add(
                    NotificationLogEntry(
                        id = obj.optString("id").ifBlank { "log_$i" },
                        type = type,
                        title = obj.optString("title"),
                        body = obj.optString("body"),
                        studentDetail = obj.optString("studentDetail"),
                        companyName = obj.optString("companyName"),
                        tutorTimeText = obj.optString("tutorTimeText"),
                        studentTimeText = obj.optString("studentTimeText"),
                        timestampMs = obj.optLong("timestampMs", 0L),
                        isRead = obj.optBoolean("isRead", false)
                    )
                )
            }
            result.sortedByDescending { it.timestampMs }
        }.getOrDefault(emptyList())
    }
}
