package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.sync.CalendarBackgroundSyncScheduler
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Re-registers periodic background calendar sync and triggers an immediate reminder reschedule
 * after device reboot, app update, or system clock/timezone change.
 */
class BootAndReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        if (!relevant) return

        val appContext = context.applicationContext
        if (Firebase.auth.currentUser != null) {
            CalendarBackgroundSyncScheduler.schedulePeriodicSync(appContext)
            CalendarBackgroundSyncScheduler.triggerImmediateBackgroundSync(appContext)
        }
    }
}
