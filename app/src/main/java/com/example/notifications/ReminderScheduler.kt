package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.AvailabilityEngine
import com.example.domain.TimeZoneCatalog
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.TutorSettings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.math.abs

data class ReminderToneOption(
    val title: String,
    val uriString: String
)

/**
 * Reliable, battery-friendly heads-up reminder scheduler & custom/suggested notification tone manager.
 * Fixes:
 * - Uses proper monochrome vector drawable smallIcon (never adaptive mipmap icon) so notifications render on API 24-36.
 * - Uses exact alarms (USE_EXACT_ALARM / setExactAndAllowWhileIdle) so pre-class reminders fire right on time.
 * - Immediately alerts (deduplicated) if a newly added/synced session is already inside the lead-time window.
 * - Uses WhatsApp-style IMPORTANCE_HIGH channels with vibration + custom sound URI.
 */
object ReminderScheduler {

    private const val TAG = "ReminderScheduler"
    private const val CHANNEL_PREFIX = "tutor_heads_up_v2_"
    private const val BASE_REQUEST_CODE = 4200
    private const val TIMED_TEST_REQUEST_CODE = 4998
    private const val MAX_SCHEDULED_ALARMS = 20
    private const val PREFS_NAME = "tutor_reminder_dedup_prefs"
    private const val KEY_NOTIFIED_KEYS = "notified_session_keys"
    private val WHATSAPP_STYLE_VIBRATION = longArrayOf(0L, 250L, 120L, 250L)

    @Volatile
    private var activePreviewRingtone: Ringtone? = null

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areNotificationsEnabledInOs(context: Context): Boolean {
        return hasNotificationPermission(context) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                data = Uri.fromParts("package", context.packageName, null)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Builds a curated list of real playable suggested tones on the user's device.
     */
    fun loadSuggestedTones(context: Context): List<ReminderToneOption> {
        val result = mutableListOf<ReminderToneOption>()
        val seenUris = mutableSetOf<String>()

        fun addIfUnique(title: String, uri: Uri?) {
            val str = uri?.toString()?.takeIf { it.isNotBlank() } ?: return
            if (seenUris.add(str)) {
                result.add(ReminderToneOption(title = title.take(60), uriString = str))
            }
        }

        addIfUnique(
            "Default Notification",
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
        addIfUnique(
            "Crisp Alarm Chime",
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        )
        addIfUnique(
            "Classic Ring Alert",
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        )

        runCatching {
            val manager = RingtoneManager(context).apply {
                setType(RingtoneManager.TYPE_NOTIFICATION)
            }
            manager.cursor?.use { cursor ->
                var added = 0
                while (cursor.moveToNext() && added < 8) {
                    val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)
                        ?.takeIf { it.isNotBlank() } ?: continue
                    val uri = manager.getRingtoneUri(cursor.position) ?: continue
                    val before = result.size
                    addIfUnique(title, uri)
                    if (result.size > before) added++
                }
            }
        }
        return result
    }

    fun resolveToneTitle(context: Context, uri: Uri?): String {
        if (uri == null) return "Silent"
        return runCatching {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: "Custom Tone"
    }

    fun previewTone(context: Context, uriString: String) {
        stopTonePreview()
        runCatching {
            val targetUri = resolveSoundUri(uriString) ?: return
            val ringtone = RingtoneManager.getRingtone(context, targetUri) ?: return
            activePreviewRingtone = ringtone
            ringtone.play()
        }
    }

    fun stopTonePreview() {
        runCatching { activePreviewRingtone?.stop() }
        activePreviewRingtone = null
    }

    fun ensureReminderChannel(context: Context, toneUriString: String): String {
        val toneHash = abs(toneUriString.hashCode()).toString(36)
        val channelId = "$CHANNEL_PREFIX$toneHash"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // Remove older/stale Tutor reminder channels so the active tone always applies
            nm.notificationChannels
                .filter {
                    (it.id.startsWith("tutor_heads_up_") && it.id != channelId)
                }
                .forEach { old -> runCatching { nm.deleteNotificationChannel(old.id) } }

            if (nm.getNotificationChannel(channelId) == null) {
                val soundUri = resolveSoundUri(toneUriString)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val channel = NotificationChannel(
                    channelId,
                    "Session Heads-Up Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "WhatsApp-style top heads-up alerts before upcoming classes and newly synced sessions."
                    enableVibration(true)
                    vibrationPattern = WHATSAPP_STYLE_VIBRATION
                    enableLights(true)
                    setShowBadge(true)
                    setBypassDnd(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(soundUri, audioAttrs)
                }
                nm.createNotificationChannel(channel)
            }
        }
        return channelId
    }

    fun showHeadsUpReminder(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        toneUriString: String,
        logType: NotificationLogType = NotificationLogType.REMINDER,
        studentDetail: String = "",
        companyName: String = "",
        tutorTimeText: String = "",
        studentTimeText: String = ""
    ): Boolean {
        // Always record in the notification log with the exact pop-up time
        NotificationLogStore.append(
            context = context,
            type = logType,
            title = title,
            body = body,
            studentDetail = studentDetail,
            companyName = companyName,
            tutorTimeText = tutorTimeText,
            studentTimeText = studentTimeText
        )

        if (!hasNotificationPermission(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; skipping heads-up notification")
            return false
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Log.w(TAG, "Notifications disabled at OS level for this app")
            return false
        }

        val channelId = ensureReminderChannel(context, toneUriString)
        val soundUri = resolveSoundUri(toneUriString)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subText = companyName.takeIf { it.isNotBlank() }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_calendar)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(subText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body).setBigContentTitle(title))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(WHATSAPP_STYLE_VIBRATION)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        if (soundUri != null) {
            builder.setSound(soundUri)
        } else {
            builder.setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
        }

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post heads-up notification", e)
            false
        }
    }

    fun sendTestHeadsUpNotification(context: Context, settings: TutorSettings): Boolean {
        val lead = settings.reminderMinutesBefore.coerceIn(1, 180)
        return showHeadsUpReminder(
            context = context,
            notificationId = 4999,
            title = "Tutor Calendar · Heads-Up Active",
            body = "You'll get a top alert $lead min before each session (${settings.reminderToneTitle}).",
            toneUriString = settings.reminderToneUri
        )
    }

    /**
     * Schedules a real AlarmManager test notification 5 seconds from now so the tutor
     * can lock/minimize the app and verify end-to-end timed push delivery.
     */
    fun scheduleTimedTestNotification(context: Context, settings: TutorSettings, delaySeconds: Int = 5): Boolean {
        if (!areNotificationsEnabledInOs(context)) return false
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        ensureReminderChannel(context, settings.reminderToneUri)

        val triggerAtMs = System.currentTimeMillis() + delaySeconds * 1000L
        val intent = Intent(context, SessionReminderReceiver::class.java).apply {
            putExtra(SessionReminderReceiver.EXTRA_TITLE, "Tutor Calendar · Timed Alert Working!")
            putExtra(
                SessionReminderReceiver.EXTRA_BODY,
                "Background alarm delivered on time (${settings.reminderMinutesBefore} min lead · ${settings.reminderToneTitle})."
            )
            putExtra(SessionReminderReceiver.EXTRA_TONE_URI, settings.reminderToneUri)
            putExtra(SessionReminderReceiver.EXTRA_NOTIF_ID, TIMED_TEST_REQUEST_CODE)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            TIMED_TEST_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return scheduleAlarmSafely(alarmManager, triggerAtMs, pi)
    }

    /**
     * Posts a heads-up notification when background sync discovers newly assigned sessions
     * while the app was closed.
     */
    fun notifyBackgroundNewSessions(
        context: Context,
        settings: TutorSettings,
        newBlocks: List<ScheduleBlock>,
        sourcesById: Map<String, ScheduleSource>
    ) {
        if (!settings.reminderEnabled || newBlocks.isEmpty()) return
        if (!areNotificationsEnabledInOs(context)) return

        val first = newBlocks.first()
        val srcName = sourcesById[first.sourceId]?.name ?: "Synced Calendar"
        val dateObj = first.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.now(TimeZoneCatalog.IST_ZONE)
        val tutorTime = "${TimeZoneCatalog.formatMinutesOfDay(first.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(first.endMinuteIst)} IST"
        val studentTzId = first.studentTimeZoneId?.takeIf { it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id }
            ?: settings.selectedTimeZoneIds.firstOrNull { it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id }
        val studentTime = studentTzId?.let { tzId ->
            runCatching {
                val conv = TimeZoneCatalog.convertIstIntervalToZone(dateObj, first.startMinuteIst, first.endMinuteIst, tzId)
                "${conv.shortCode}: ${conv.rangeWithAbbrev}"
            }.getOrNull()
        }.orEmpty()

        val title = if (newBlocks.size == 1) {
            "New Session · ${first.title}"
        } else {
            "${newBlocks.size} New Sessions Synced"
        }
        val body = buildString {
            append("Company: ").append(srcName)
            append("\nTutor: ").append(tutorTime)
            if (studentTime.isNotBlank()) append("\nStudent: ").append(studentTime)
            if (newBlocks.size == 1 && first.notes.isNotBlank()) {
                append("\nDetails: ").append(first.notes.take(120))
            } else if (newBlocks.size > 1) {
                append("\nIncludes ${first.title} and ${newBlocks.size - 1} more.")
            }
        }

        showHeadsUpReminder(
            context = context,
            notificationId = 4850,
            title = title,
            body = body,
            toneUriString = settings.reminderToneUri,
            logType = NotificationLogType.SYNC,
            studentDetail = first.title,
            companyName = srcName,
            tutorTimeText = tutorTime,
            studentTimeText = studentTime
        )
    }

    /**
     * Schedules exact on-time alarms for upcoming sessions in the next 36 hours.
     * Also immediately fires (once) for any session already inside its pre-class reminder window.
     */
    fun cancelAllScheduledReminders(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (slotIdx in 0 until MAX_SCHEDULED_ALARMS) {
            val cancelIntent = Intent(context, SessionReminderReceiver::class.java)
            val existingPi = PendingIntent.getBroadcast(
                context,
                BASE_REQUEST_CODE + slotIdx,
                cancelIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existingPi != null) {
                alarmManager.cancel(existingPi)
                existingPi.cancel()
            }
        }
    }

    fun scheduleUpcomingReminders(
        context: Context,
        settings: TutorSettings,
        blocks: List<ScheduleBlock>,
        sourcesById: Map<String, ScheduleSource>
    ): Int {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0

        // Cancel previously scheduled reminder slots
        cancelAllScheduledReminders(context)

        if (!settings.reminderEnabled || !areNotificationsEnabledInOs(context)) return 0

        ensureReminderChannel(context, settings.reminderToneUri)

        val nowMs = Instant.now().toEpochMilli()
        val horizonMs = nowMs + 36L * 60L * 60L * 1000L
        val leadMinutes = settings.reminderMinutesBefore.coerceIn(1, 180)
        val todayIst = LocalDate.now(TimeZoneCatalog.IST_ZONE)
        val candidateDates = listOf(todayIst, todayIst.plusDays(1), todayIst.plusDays(2))

        data class PlannedAlarm(
            val dedupKey: String,
            val triggerAtMs: Long,
            val startMs: Long,
            val title: String,
            val body: String,
            val studentDetail: String,
            val companyName: String,
            val tutorTimeText: String,
            val studentTimeText: String
        )

        val fallbackSecondaryTz = settings.selectedTimeZoneIds.firstOrNull {
            it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id
        }

        val planned = mutableListOf<PlannedAlarm>()
        for (date in candidateDates) {
            val dayBlocks = blocks.filter { AvailabilityEngine.occursOnDate(it, date) }
            val dateShort = TimeZoneCatalog.formatShortDate(date)
            for (block in dayBlocks) {
                val startZdt = ZonedDateTime.of(
                    date,
                    LocalTime.of(block.startMinuteIst / 60, block.startMinuteIst % 60),
                    TimeZoneCatalog.IST_ZONE
                )
                val startMs = startZdt.toInstant().toEpochMilli()
                val triggerMs = startMs - leadMinutes * 60_000L
                val sourceName = sourcesById[block.sourceId]?.name ?: "Blocked"
                val tutorTimeText = "$dateShort · ${TimeZoneCatalog.formatMinutesOfDay(block.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(block.endMinuteIst)} IST"
                val studentTzId = block.studentTimeZoneId
                    ?.takeIf { it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id }
                    ?: fallbackSecondaryTz
                val studentTimeText = studentTzId?.let { tzId ->
                    runCatching {
                        val converted = TimeZoneCatalog.convertIstIntervalToZone(
                            istDate = date,
                            startMinuteIst = block.startMinuteIst,
                            endMinuteIst = block.endMinuteIst,
                            targetZoneIdStr = tzId
                        )
                        val shift = if (converted.dayShiftLabel.isNotEmpty()) " (${converted.dayShiftLabel})" else ""
                        "${converted.shortCode}: ${converted.rangeWithAbbrev}$shift"
                    }.getOrNull()
                }.orEmpty()

                val notesSnippet = block.notes.trim().take(110)
                val richBody = buildString {
                    append("Student/Session: ").append(block.title)
                    append("\nCompany: ").append(sourceName)
                    append("\nTutor: ").append(tutorTimeText)
                    if (studentTimeText.isNotBlank()) {
                        append("\nStudent: ").append(studentTimeText)
                    }
                    if (notesSnippet.isNotBlank()) {
                        append("\nNotes: ").append(notesSnippet)
                    }
                }
                val dedupKey = "${block.id.ifBlank { block.title }}_${date}_${block.startMinuteIst}_$leadMinutes"

                if (nowMs in triggerMs until startMs) {
                    if (markAsNotifiedIfNew(context, dedupKey)) {
                        val minsLeft = ((startMs - nowMs) / 60_000L).coerceAtLeast(1L)
                        showHeadsUpReminder(
                            context = context,
                            notificationId = BASE_REQUEST_CODE + abs(dedupKey.hashCode()) % 500,
                            title = "In $minsLeft min · ${block.title} [$sourceName]",
                            body = richBody,
                            toneUriString = settings.reminderToneUri,
                            logType = NotificationLogType.REMINDER,
                            studentDetail = block.title,
                            companyName = sourceName,
                            tutorTimeText = tutorTimeText,
                            studentTimeText = studentTimeText
                        )
                    }
                } else if (triggerMs in (nowMs + 2_000L)..horizonMs) {
                    planned.add(
                        PlannedAlarm(
                            dedupKey = dedupKey,
                            triggerAtMs = triggerMs,
                            startMs = startMs,
                            title = "In $leadMinutes min · ${block.title} [$sourceName]",
                            body = richBody,
                            studentDetail = block.title,
                            companyName = sourceName,
                            tutorTimeText = tutorTimeText,
                            studentTimeText = studentTimeText
                        )
                    )
                }
            }
        }

        var scheduledCount = 0
        planned
            .sortedBy { it.triggerAtMs }
            .take(MAX_SCHEDULED_ALARMS)
            .forEachIndexed { idx, alarm ->
                val reqCode = BASE_REQUEST_CODE + idx
                val intent = Intent(context, SessionReminderReceiver::class.java).apply {
                    putExtra(SessionReminderReceiver.EXTRA_TITLE, alarm.title)
                    putExtra(SessionReminderReceiver.EXTRA_BODY, alarm.body)
                    putExtra(SessionReminderReceiver.EXTRA_TONE_URI, settings.reminderToneUri)
                    putExtra(SessionReminderReceiver.EXTRA_NOTIF_ID, reqCode)
                    putExtra(SessionReminderReceiver.EXTRA_STUDENT_DETAIL, alarm.studentDetail)
                    putExtra(SessionReminderReceiver.EXTRA_COMPANY_NAME, alarm.companyName)
                    putExtra(SessionReminderReceiver.EXTRA_TUTOR_TIME, alarm.tutorTimeText)
                    putExtra(SessionReminderReceiver.EXTRA_STUDENT_TIME, alarm.studentTimeText)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                if (scheduleAlarmSafely(alarmManager, alarm.triggerAtMs, pi)) {
                    scheduledCount++
                }
            }
        return scheduledCount
    }

    private fun scheduleAlarmSafely(
        alarmManager: AlarmManager,
        triggerAtMs: Long,
        pendingIntent: PendingIntent
    ): Boolean {
        return try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            }
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm unavailable, falling back to setAndAllowWhileIdle", se)
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                true
            }.getOrDefault(false)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule reminder alarm", e)
            false
        }
    }

    private fun markAsNotifiedIfNew(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet(KEY_NOTIFIED_KEYS, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (key in existing) return false
        if (existing.size > 80) existing.clear()
        existing.add(key)
        prefs.edit().putStringSet(KEY_NOTIFIED_KEYS, existing).apply()
        return true
    }

    private fun resolveSoundUri(toneUriString: String): Uri? {
        return if (toneUriString.isBlank()) {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        } else {
            runCatching { Uri.parse(toneUriString) }.getOrNull()
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
    }
}
