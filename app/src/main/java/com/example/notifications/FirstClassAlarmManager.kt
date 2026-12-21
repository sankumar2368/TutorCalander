package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.MainActivity
import com.example.domain.AvailabilityEngine
import com.example.domain.TimeZoneCatalog
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.TutorSettings
import java.time.Instant
import java.time.LocalDate

data class PlannedFirstClassAlarm(
    val dateIst: LocalDate,
    val block: ScheduleBlock,
    val classStartMs: Long,
    val triggerAtMs: Long,
    val leadMinutes: Int
)

data class AlarmToneOption(
    val title: String,
    val uriString: String
)

object FirstClassAlarmManager {
    private const val TAG = "FirstClassAlarmMgr"
    const val CHANNEL_ID = "tutor_first_class_alarm_v1"
    const val NOTIFICATION_ID = 9801
    private const val ALARM_REQUEST_CODE = 8801
    private const val TEST_REQUEST_CODE = 8802
    private const val SNOOZE_REQUEST_CODE = 8803

    const val ACTION_TRIGGER_ALARM = "com.aistudio.tutorcalendar.ACTION_TRIGGER_FIRST_CLASS_ALARM"
    const val ACTION_STOP_ALARM = "com.aistudio.tutorcalendar.ACTION_STOP_FIRST_CLASS_ALARM"
    const val ACTION_SNOOZE_ALARM = "com.aistudio.tutorcalendar.ACTION_SNOOZE_FIRST_CLASS_ALARM"

    const val EXTRA_TITLE = "extra_alarm_title"
    const val EXTRA_BODY = "extra_alarm_body"
    const val EXTRA_TONE_URI = "extra_alarm_tone_uri"
    const val EXTRA_STUDENT_DETAIL = "extra_alarm_student_detail"
    const val EXTRA_COMPANY_NAME = "extra_alarm_company_name"
    const val EXTRA_TUTOR_TIME = "extra_alarm_tutor_time"
    const val EXTRA_STUDENT_TIME = "extra_alarm_student_time"

    @Volatile
    private var activePlayer: MediaPlayer? = null

    @Volatile
    private var activeVibrator: Vibrator? = null

    fun ensureAlarmChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "First-Class Alarm",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Wakes you up before your first scheduled class of the day."
                        enableVibration(true)
                        lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                        // Sound is controlled explicitly by MediaPlayer with USAGE_ALARM so Stop/Snooze work reliably
                        setSound(null, null)
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }
    }

    /**
     * Pure calculation returning the next upcoming first-class alarm across the next 14 IST days.
     * For example, if Dec 21's earliest class is 3:00 AM IST and lead is 15 min, trigger is 2:45 AM IST.
     */
    fun computeNextFirstClassAlarm(
        settings: TutorSettings,
        blocks: List<ScheduleBlock>,
        nowMs: Long = System.currentTimeMillis(),
        lookaheadDays: Long = 14L
    ): PlannedFirstClassAlarm? {
        if (blocks.isEmpty()) return null
        val leadMinutes = settings.alarmMinutesBefore.coerceIn(1, 180)
        val todayIst = Instant.ofEpochMilli(nowMs).atZone(TimeZoneCatalog.IST_ZONE).toLocalDate()

        for (dayOffset in 0L..lookaheadDays) {
            val date = todayIst.plusDays(dayOffset)
            val earliestBlock = blocks
                .asSequence()
                .filter { AvailabilityEngine.occursOnDate(it, date) }
                .minWithOrNull(compareBy<ScheduleBlock> { it.startMinuteIst }.thenBy { it.endMinuteIst })
                ?: continue

            val classStartMs = TimeZoneCatalog
                .istDateMinuteToInstant(date, earliestBlock.startMinuteIst)
                .toEpochMilli()
            val triggerAtMs = classStartMs - leadMinutes * 60_000L

            if (triggerAtMs > nowMs + 1_000L) {
                return PlannedFirstClassAlarm(
                    dateIst = date,
                    block = earliestBlock,
                    classStartMs = classStartMs,
                    triggerAtMs = triggerAtMs,
                    leadMinutes = leadMinutes
                )
            }
        }
        return null
    }

    fun scheduleNextFirstClassAlarm(
        context: Context,
        settings: TutorSettings,
        blocks: List<ScheduleBlock>,
        sourcesById: Map<String, ScheduleSource>
    ): PlannedFirstClassAlarm? {
        if (!settings.alarmEnabled) {
            cancelFirstClassAlarm(context)
            return null
        }
        ensureAlarmChannel(context)
        val planned = computeNextFirstClassAlarm(settings, blocks)
        if (planned == null) {
            cancelFirstClassAlarm(context)
            return null
        }

        val srcName = sourcesById[planned.block.sourceId]?.name ?: "Scheduled"
        val startStr = TimeZoneCatalog.formatMinutesOfDay(planned.block.startMinuteIst)
        val endStr = TimeZoneCatalog.formatMinutesOfDay(planned.block.endMinuteIst)
        val dateStr = TimeZoneCatalog.formatShortDate(planned.dateIst)
        val tutorTimeText = "$dateStr · $startStr–$endStr IST"
        val studentTzId = planned.block.studentTimeZoneId
            ?.takeIf { it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id }
            ?: settings.selectedTimeZoneIds.firstOrNull { it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id }
        val studentTimeText = studentTzId?.let { tzId ->
            runCatching {
                val conv = TimeZoneCatalog.convertIstIntervalToZone(
                    istDate = planned.dateIst,
                    startMinuteIst = planned.block.startMinuteIst,
                    endMinuteIst = planned.block.endMinuteIst,
                    targetZoneIdStr = tzId
                )
                val shift = if (conv.dayShiftLabel.isNotEmpty()) " (${conv.dayShiftLabel})" else ""
                "${conv.shortCode}: ${conv.rangeWithAbbrev}$shift"
            }.getOrNull()
        }.orEmpty()

        val title = "First Class in ${planned.leadMinutes} min · ${planned.block.title} [$srcName]"
        val body = buildString {
            append("Student/Session: ").append(planned.block.title)
            append("\nCompany: ").append(srcName)
            append("\nTutor: ").append(tutorTimeText)
            if (studentTimeText.isNotBlank()) {
                append("\nStudent: ").append(studentTimeText)
            }
            if (planned.block.notes.isNotBlank()) {
                append("\nNotes: ").append(planned.block.notes.take(100))
            }
        }

        val intent = Intent(context, FirstClassAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_TONE_URI, settings.alarmToneUri)
            putExtra(EXTRA_STUDENT_DETAIL, planned.block.title)
            putExtra(EXTRA_COMPANY_NAME, srcName)
            putExtra(EXTRA_TUTOR_TIME, tutorTimeText)
            putExtra(EXTRA_STUDENT_TIME, studentTimeText)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactAlarmClock(context, planned.triggerAtMs, pi)
        return planned
    }

    fun scheduleTestAlarm(
        context: Context,
        settings: TutorSettings,
        delaySeconds: Int = 5
    ) {
        ensureAlarmChannel(context)
        val triggerMs = System.currentTimeMillis() + delaySeconds.coerceIn(1, 60) * 1_000L
        val intent = Intent(context, FirstClassAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_TITLE, "Test First-Class Alarm")
            putExtra(EXTRA_BODY, "This is how your morning alarm (${settings.alarmMinutesBefore} min before first class) rings.")
            putExtra(EXTRA_TONE_URI, settings.alarmToneUri)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            TEST_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAlarmClock(context, triggerMs, pi)
    }

    fun scheduleSnoozeAlarm(
        context: Context,
        title: String,
        body: String,
        toneUriString: String,
        snoozeMinutes: Int = 5
    ) {
        ensureAlarmChannel(context)
        val triggerMs = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 30) * 60_000L
        val intent = Intent(context, FirstClassAlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_TITLE, "$title (Snoozed)")
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_TONE_URI, toneUriString)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAlarmClock(context, triggerMs, pi)
    }

    fun cancelFirstClassAlarm(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            listOf(ALARM_REQUEST_CODE, TEST_REQUEST_CODE, SNOOZE_REQUEST_CODE).forEach { reqCode ->
                val intent = Intent(context, FirstClassAlarmReceiver::class.java).apply {
                    action = ACTION_TRIGGER_ALARM
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) {
                    am.cancel(pi)
                    pi.cancel()
                }
            }
        }
    }

    private fun scheduleExactAlarmClock(
        context: Context,
        triggerAtMs: Long,
        operation: PendingIntent
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val showIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPi = PendingIntent.getActivity(
            context,
            8800,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            val info = AlarmManager.AlarmClockInfo(triggerAtMs, showPi)
            am.setAlarmClock(info, operation)
        } catch (sec: SecurityException) {
            Log.w(TAG, "setAlarmClock denied, falling back to exact/inexact", sec)
            runCatching {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule alarm clock", e)
            runCatching {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, operation)
            }
        }
    }

    fun playAlarmSoundLoop(context: Context, toneUriString: String) {
        stopAlarmSound()
        val targetUri: Uri? = resolveAlarmUri(toneUriString)
        if (targetUri != null) {
            runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context.applicationContext, targetUri)
                    isLooping = true
                    prepare()
                    start()
                }
                activePlayer = player
            }.onFailure { err ->
                Log.w(TAG, "Custom alarm tone failed, falling back to default alarm", err)
                runCatching {
                    val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    if (fallback != null) {
                        val player = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build()
                            )
                            setDataSource(context.applicationContext, fallback)
                            isLooping = true
                            prepare()
                            start()
                        }
                        activePlayer = player
                    }
                }
            }
        }

        // Gentle repeating vibration pattern while alarm rings
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                val pattern = longArrayOf(0, 600, 400, 600, 800)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, 0)
                }
                activeVibrator = vibrator
            }
        }
    }

    fun stopAlarmSound() {
        runCatching {
            activePlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.reset()
                p.release()
            }
        }
        activePlayer = null
        runCatching { activeVibrator?.cancel() }
        activeVibrator = null
    }

    fun dismissActiveAlarmNotification(context: Context) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }

    fun loadAlarmTones(context: Context): List<AlarmToneOption> {
        val result = mutableListOf(AlarmToneOption("Default Alarm", ""))
        var cursor: Cursor? = null
        try {
            val rm = RingtoneManager(context).apply { setType(RingtoneManager.TYPE_ALARM) }
            cursor = rm.cursor
            var count = 0
            while (cursor != null && cursor.moveToNext() && count < 12) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)?.trim().orEmpty()
                val uri = rm.getRingtoneUri(cursor.position)?.toString().orEmpty()
                if (title.isNotBlank() && uri.isNotBlank() && result.none { it.uriString == uri }) {
                    result.add(AlarmToneOption(title, uri))
                    count++
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not enumerate alarm tones", e)
        } finally {
            runCatching { cursor?.close() }
        }
        return result
    }

    private fun resolveAlarmUri(toneUriString: String): Uri? {
        if (toneUriString.isNotBlank()) {
            val parsed = runCatching { Uri.parse(toneUriString) }.getOrNull()
            if (parsed != null) return parsed
        }
        return runCatching {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }.getOrNull()
    }
}
