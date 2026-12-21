package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives scheduled local session reminder alarms and posts a WhatsApp-style
 * high-importance heads-up banner notification with the tutor's selected tone.
 */
class SessionReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: "Upcoming Tutoring Session"
        val body = intent.getStringExtra(EXTRA_BODY)?.takeIf { it.isNotBlank() }
            ?: "Your scheduled session is starting soon."
        val toneUri = intent.getStringExtra(EXTRA_TONE_URI).orEmpty()
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 4100)
        val studentDetail = intent.getStringExtra(EXTRA_STUDENT_DETAIL).orEmpty()
        val companyName = intent.getStringExtra(EXTRA_COMPANY_NAME).orEmpty()
        val tutorTime = intent.getStringExtra(EXTRA_TUTOR_TIME).orEmpty()
        val studentTime = intent.getStringExtra(EXTRA_STUDENT_TIME).orEmpty()

        ReminderScheduler.showHeadsUpReminder(
            context = context.applicationContext,
            notificationId = notifId,
            title = title,
            body = body,
            toneUriString = toneUri,
            logType = NotificationLogType.REMINDER,
            studentDetail = studentDetail,
            companyName = companyName,
            tutorTimeText = tutorTime,
            studentTimeText = studentTime
        )
    }

    companion object {
        const val EXTRA_TITLE = "extra_reminder_title"
        const val EXTRA_BODY = "extra_reminder_body"
        const val EXTRA_TONE_URI = "extra_reminder_tone_uri"
        const val EXTRA_NOTIF_ID = "extra_reminder_notif_id"
        const val EXTRA_STUDENT_DETAIL = "extra_reminder_student_detail"
        const val EXTRA_COMPANY_NAME = "extra_reminder_company_name"
        const val EXTRA_TUTOR_TIME = "extra_reminder_tutor_time"
        const val EXTRA_STUDENT_TIME = "extra_reminder_student_time"
    }
}
