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
 * Battery-friendly heads-up reminder scheduler & custom/suggested notification tone manager.
 * - Uses WhatsApp-style IMPORTANCE_HIGH channels with vibration + custom sound URI.
 * - Schedules only the next 24 hours (max 15 alarms) using lightweight setAndAllowWhileIdle alarms.
 */
object ReminderScheduler {

    private const val CHANNEL_PREFIX = "tutor_heads_up_"
    private const val BASE_REQUEST_CODE = 4200
    private const val MAX_SCHEDULED_ALARMS = 15
    private val WHATSAPP_STYLE_VIBRATION = longArrayOf(0L, 220L, 120L, 220L)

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

    /**
     * Builds a curated list of real playable suggested tones on the user's device,
     * starting with Default Notification, Gentle Alarm, and Classic Ringtone plus
     * built-in system notification chimes.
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
        runCatching {
            activePreviewRingtone?.stop()
        }
        activePreviewRingtone = null
    }

    fun ensureReminderChannel(context: Context, toneUriString: String): String {
        val toneHash = abs(toneUriString.hashCode()).toString(36)
        val channelId = "$CHANNEL_PREFIX$toneHash"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // Clean up stale channels if the user switched notification tones
            nm.notificationChannels
                .filter { it.id.startsWith(CHANNEL_PREFIX) && it.id != channelId }
                .forEach { old -> nm.deleteNotificationChannel(old.id) }

            if (nm.getNotificationChannel(channelId) == null) {
                val soundUri = resolveSoundUri(toneUriString)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val channel = NotificationChannel(
                    channelId,
                    "Session Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Heads-up WhatsApp-style alerts before upcoming classes and blocked sessions."
                    enableVibration(true)
                    vibrationPattern = WHATSAPP_STYLE_VIBRATION
                    enableLights(true)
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
        toneUriString: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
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

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(WHATSAPP_STYLE_VIBRATION)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        if (soundUri != null) {
            builder.setSound(soundUri)
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        }.getOrDefault(false)
    }

    fun sendTestHeadsUpNotification(context: Context, settings: TutorSettings): Boolean {
        val lead = settings.reminderMinutesBefore.coerceIn(1, 180)
        return showHeadsUpReminder(
            context = context,
            notificationId = 4999,
            title = "Tutor Calendar · Reminder Preview",
            body = "Heads-up alert active (${lead} min before each session · ${settings.reminderToneTitle}).",
            toneUriString = settings.reminderToneUri
        )
    }

    /**
     * Schedules lightweight alarms for upcoming sessions in the next 24 hours.
     * Cancels stale alarms first so edits/deletions stay in sync with zero battery waste.
     */
    fun scheduleUpcomingReminders(
        context: Context,
        settings: TutorSettings,
        blocks: List<ScheduleBlock>,
        sourcesById: Map<String, ScheduleSource>
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        // Cancel existing scheduled slots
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

        if (!settings.reminderEnabled || !hasNotificationPermission(context)) return

        // Ensure notification channel exists with latest tone before alarms fire
        ensureReminderChannel(context, settings.reminderToneUri)

        val nowMs = Instant.now().toEpochMilli()
        val horizonMs = nowMs + 24L * 60L * 60L * 1000L
        val leadMinutes = settings.reminderMinutesBefore.coerceIn(1, 180)
        val todayIst = LocalDate.now(TimeZoneCatalog.IST_ZONE)
        val candidateDates = listOf(todayIst, todayIst.plusDays(1))

        data class PlannedAlarm(
            val triggerAtMs: Long,
            val title: String,
            val body: String
        )

        val planned = mutableListOf<PlannedAlarm>()
        for (date in candidateDates) {
            val dayBlocks = blocks.filter { AvailabilityEngine.occursOnDate(it, date) }
            for (block in dayBlocks) {
                val startZdt = ZonedDateTime.of(
                    date,
                    LocalTime.of(block.startMinuteIst / 60, block.startMinuteIst % 60),
                    TimeZoneCatalog.IST_ZONE
                )
                val startMs = startZdt.toInstant().toEpochMilli()
                val triggerMs = startMs - leadMinutes * 60_000L
                if (triggerMs in (nowMs + 5_000L)..horizonMs) {
                    val sourceName = sourcesById[block.sourceId]?.name ?: "Blocked"
                    val timeRange = "${TimeZoneCatalog.formatMinutesOfDay(block.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(block.endMinuteIst)} IST"
                    planned.add(
                        PlannedAlarm(
                            triggerAtMs = triggerMs,
                            title = "In $leadMinutes min · ${block.title}",
                            body = "$sourceName · $timeRange"
                        )
                    )
                }
            }
        }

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
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                runCatching {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.triggerAtMs, pi)
                }
            }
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
