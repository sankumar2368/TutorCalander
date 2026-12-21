package com.example.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * BroadcastReceiver that rings the automatic first-class alarm,
 * and handles Stop Alarm and Snooze 5 min actions directly from the notification.
 */
class FirstClassAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FirstClassAlarmManager.ACTION_STOP_ALARM -> {
                FirstClassAlarmManager.stopAlarmSound()
                FirstClassAlarmManager.dismissActiveAlarmNotification(context)
            }

            FirstClassAlarmManager.ACTION_SNOOZE_ALARM -> {
                val title = intent.getStringExtra(FirstClassAlarmManager.EXTRA_TITLE) ?: "First-Class Alarm"
                val body = intent.getStringExtra(FirstClassAlarmManager.EXTRA_BODY) ?: "Time to prepare for class!"
                val toneUri = intent.getStringExtra(FirstClassAlarmManager.EXTRA_TONE_URI) ?: ""
                FirstClassAlarmManager.stopAlarmSound()
                FirstClassAlarmManager.dismissActiveAlarmNotification(context)
                FirstClassAlarmManager.scheduleSnoozeAlarm(
                    context = context,
                    title = title,
                    body = body,
                    toneUriString = toneUri,
                    snoozeMinutes = 5
                )
            }

            else -> {
                val title = intent.getStringExtra(FirstClassAlarmManager.EXTRA_TITLE) ?: "First Class Soon"
                val body = intent.getStringExtra(FirstClassAlarmManager.EXTRA_BODY) ?: "Your first scheduled class starts soon."
                val toneUri = intent.getStringExtra(FirstClassAlarmManager.EXTRA_TONE_URI) ?: ""
                val studentDetail = intent.getStringExtra(FirstClassAlarmManager.EXTRA_STUDENT_DETAIL).orEmpty()
                val companyName = intent.getStringExtra(FirstClassAlarmManager.EXTRA_COMPANY_NAME).orEmpty()
                val tutorTime = intent.getStringExtra(FirstClassAlarmManager.EXTRA_TUTOR_TIME).orEmpty()
                val studentTime = intent.getStringExtra(FirstClassAlarmManager.EXTRA_STUDENT_TIME).orEmpty()

                NotificationLogStore.append(
                    context = context,
                    type = NotificationLogType.ALARM,
                    title = title,
                    body = body,
                    studentDetail = studentDetail,
                    companyName = companyName,
                    tutorTimeText = tutorTime,
                    studentTimeText = studentTime
                )

                FirstClassAlarmManager.ensureAlarmChannel(context)
                FirstClassAlarmManager.playAlarmSoundLoop(context, toneUri)

                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openAppPi = PendingIntent.getActivity(
                    context,
                    9810,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val stopIntent = Intent(context, FirstClassAlarmReceiver::class.java).apply {
                    action = FirstClassAlarmManager.ACTION_STOP_ALARM
                }
                val stopPi = PendingIntent.getBroadcast(
                    context,
                    9811,
                    stopIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val snoozeIntent = Intent(context, FirstClassAlarmReceiver::class.java).apply {
                    action = FirstClassAlarmManager.ACTION_SNOOZE_ALARM
                    putExtra(FirstClassAlarmManager.EXTRA_TITLE, title)
                    putExtra(FirstClassAlarmManager.EXTRA_BODY, body)
                    putExtra(FirstClassAlarmManager.EXTRA_TONE_URI, toneUri)
                    putExtra(FirstClassAlarmManager.EXTRA_STUDENT_DETAIL, studentDetail)
                    putExtra(FirstClassAlarmManager.EXTRA_COMPANY_NAME, companyName)
                    putExtra(FirstClassAlarmManager.EXTRA_TUTOR_TIME, tutorTime)
                    putExtra(FirstClassAlarmManager.EXTRA_STUDENT_TIME, studentTime)
                }
                val snoozePi = PendingIntent.getBroadcast(
                    context,
                    9812,
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notification = NotificationCompat.Builder(context, FirstClassAlarmManager.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification_calendar)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setSubText(companyName.takeIf { it.isNotBlank() })
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body).setBigContentTitle(title))
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setContentIntent(openAppPi)
                    .addAction(0, "Stop Alarm", stopPi)
                    .addAction(0, "Snooze 5m", snoozePi)
                    .build()

                runCatching {
                    context.getSystemService(NotificationManager::class.java)
                        ?.notify(FirstClassAlarmManager.NOTIFICATION_ID, notification)
                }
            }
        }
    }
}
