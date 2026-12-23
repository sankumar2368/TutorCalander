package com.example.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.example.data.TutorCalendarRepository
import com.example.domain.TimeZoneCatalog
import com.example.model.ScheduleBlock
import com.example.model.SyncOrigin
import com.example.notifications.FirstClassAlarmManager
import com.example.notifications.ReminderScheduler
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Schedules OS-managed, battery-efficient background calendar sync jobs so newly assigned sessions
 * sync automatically even when the user has not opened Tutor Calendar, and trigger on-time push notifications.
 */
object CalendarBackgroundSyncScheduler {

    private const val TAG = "BgSyncScheduler"
    const val PERIODIC_SYNC_JOB_ID = 7301
    const val IMMEDIATE_SYNC_JOB_ID = 7302
    private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L // Android JobScheduler battery-safe minimum (15 min)

    fun schedulePeriodicSync(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val existing = scheduler.getPendingJob(PERIODIC_SYNC_JOB_ID)
        if (existing != null) return

        val component = ComponentName(context, CalendarBackgroundSyncJobService::class.java)
        val jobInfo = JobInfo.Builder(PERIODIC_SYNC_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(PERIODIC_INTERVAL_MS)
            .setPersisted(true)
            .build()

        val result = scheduler.schedule(jobInfo)
        Log.d(TAG, "Scheduled periodic background calendar sync (result=$result)")
    }

    fun triggerImmediateBackgroundSync(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val component = ComponentName(context, CalendarBackgroundSyncJobService::class.java)
        val jobInfo = JobInfo.Builder(IMMEDIATE_SYNC_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setOverrideDeadline(15_000L)
            .build()

        val result = scheduler.schedule(jobInfo)
        Log.d(TAG, "Triggered immediate background sync job (result=$result)")
    }

    fun cancelBackgroundSync(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        scheduler.cancel(PERIODIC_SYNC_JOB_ID)
        scheduler.cancel(IMMEDIATE_SYNC_JOB_ID)
    }

    fun isPeriodicSyncScheduled(context: Context): Boolean {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return false
        return scheduler.getPendingJob(PERIODIC_SYNC_JOB_ID) != null
    }
}

/**
 * Android JobService that runs cleanly in the background (even when the app is closed):
 * 1. Fetches new/updated sessions from Google Calendar (silent OAuth) & all enabled HTTPS .ics links.
 * 2. Reconciles changes to the user's named Firestore database.
 * 3. Schedules exact upcoming heads-up push reminders for all newly discovered & existing sessions.
 * 4. Sends an immediate heads-up alert if brand-new sessions were assigned while the app was closed.
 */
class CalendarBackgroundSyncJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        runningJob?.cancel()
        runningJob = serviceScope.launch {
            var needsReschedule = false
            try {
                performBackgroundSync()
            } catch (e: Exception) {
                Log.w(TAG, "Background calendar sync encountered an error", e)
                needsReschedule = false
            } finally {
                jobFinished(params, needsReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        runningJob?.cancel()
        return true // Reschedule cleanly if system interrupted mid-sync
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun performBackgroundSync() {
        val appContext = applicationContext
        val user = Firebase.auth.currentUser ?: return
        val userId = user.uid

        val repository = TutorCalendarRepository(appContext)
        val googleApi = GoogleCalendarApiService()
        val icsService = IcsCalendarSyncService()

        val initialSnapshot = repository.fetchWorkspaceSnapshot(userId).getOrNull() ?: return
        val (settings, sources, _) = initialSnapshot
        val sourcesById = sources.associateBy { it.id }

        val todayIst = LocalDate.now(TimeZoneCatalog.IST_ZONE)
        val windowStart = todayIst.minusDays(3)
        val windowEndGoogle = todayIst.plusDays(45)
        val windowEndIcs = todayIst.plusDays(60)

        val newlyDiscoveredBlocks = mutableListOf<ScheduleBlock>()
        var totalChanges = 0

        // Fetch Google Calendar & all enabled .ics feeds in parallel for fast, low-battery background execution
        val activeLinks = settings.effectiveCalendarLinks().filter { it.enabled }
        val (googleRemoteEvents, icsLinkResults) = coroutineScope {
            val googleDeferred = async(Dispatchers.IO) {
                if (!settings.googleCalendarSyncEnabled) return@async null
                val silentToken = GoogleCalendarAuthHelper.tryGetSilentAccessToken(appContext)
                if (silentToken.isNullOrBlank()) return@async null
                runCatching {
                    googleApi.fetchPrimaryEvents(
                        accessToken = silentToken,
                        startDateIst = windowStart,
                        endDateIst = windowEndGoogle,
                        assignedSourceId = settings.googleCalendarSourceId
                    )
                }.onFailure { err ->
                    Log.w(TAG, "Background Google Calendar fetch failed", err)
                }.getOrNull()
            }

            val icsDeferreds = activeLinks.map { link ->
                async(Dispatchers.IO) {
                    link to runCatching {
                        icsService.fetchAndParseIcsUrl(
                            icsUrl = link.url,
                            windowStartIst = windowStart,
                            windowEndIst = windowEndIcs,
                            linkId = link.id,
                            assignedSourceId = link.sourceId
                        )
                    }.onFailure { err ->
                        Log.w(TAG, "Background iCal fetch failed for ${link.label}", err)
                    }.getOrNull()
                }
            }

            googleDeferred.await() to icsDeferreds.map { it.await() }
        }

        // Reconcile Google Calendar results
        if (googleRemoteEvents != null) {
            runCatching {
                val summary = repository.reconcileSyncedEvents(
                    userId = userId,
                    origin = SyncOrigin.GOOGLE_CALENDAR,
                    incomingEvents = googleRemoteEvents,
                    windowStartIst = windowStart,
                    windowEndIst = windowEndGoogle,
                    defaultSourceId = settings.googleCalendarSourceId
                ).getOrNull()
                if (summary != null) {
                    totalChanges += summary.addedCount + summary.updatedCount + summary.removedCount
                    newlyDiscoveredBlocks.addAll(summary.addedBlocks)
                }
            }
        }

        // Re-check latest enabled links before reconciling so links deleted mid-fetch are never restored
        val latestSettings = repository.fetchWorkspaceSnapshot(userId).getOrNull()?.first ?: settings
        val latestActiveLinkIds = latestSettings.effectiveCalendarLinks()
            .filter { it.enabled }
            .map { it.id }
            .toSet()

        // Reconcile each still-enabled .ics link feed using exact owner matching
        for ((link, parsed) in icsLinkResults) {
            if (parsed == null || link.id !in latestActiveLinkIds) continue
            runCatching {
                val summary = repository.reconcileSyncedEvents(
                    userId = userId,
                    origin = SyncOrigin.ICS_LINK,
                    incomingEvents = parsed,
                    windowStartIst = windowStart,
                    windowEndIst = windowEndIcs,
                    defaultSourceId = link.sourceId,
                    icsLinkIdFilter = link.id
                ).getOrNull()
                if (summary != null) {
                    totalChanges += summary.addedCount + summary.updatedCount + summary.removedCount
                    newlyDiscoveredBlocks.addAll(summary.addedBlocks)
                }
            }
        }

        // Remove any orphaned ICS blocks from links that were removed or disabled
        val orphanCleanupCount = repository.removeOrphanedIcsBlocks(
            userId = userId,
            activeLinkIds = latestActiveLinkIds
        ).getOrDefault(0)
        totalChanges += orphanCleanupCount

        if (totalChanges > 0) {
            repository.updateCalendarSyncMetadata(
                userId = userId,
                lastCalendarSyncAt = System.currentTimeMillis()
            )
        }

        // Re-read fresh workspace blocks only if changes happened, then schedule exact on-time reminders
        val freshSnapshot = if (totalChanges > 0) {
            repository.fetchWorkspaceSnapshot(userId).getOrNull() ?: initialSnapshot
        } else {
            initialSnapshot
        }
        val (freshSettings, freshSources, freshBlocks) = freshSnapshot
        val freshSourcesById = freshSources.associateBy { it.id }

        ReminderScheduler.scheduleUpcomingReminders(
            context = appContext,
            settings = freshSettings,
            blocks = freshBlocks,
            sourcesById = freshSourcesById
        )
        FirstClassAlarmManager.scheduleNextFirstClassAlarm(
            context = appContext,
            settings = freshSettings,
            blocks = freshBlocks,
            sourcesById = freshSourcesById
        )

        // Alert tutor immediately if brand-new upcoming sessions were assigned while app was closed
        val upcomingNew = newlyDiscoveredBlocks.filter { blk ->
            val d = blk.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            d == null || !d.isBefore(todayIst)
        }
        if (upcomingNew.isNotEmpty()) {
            ReminderScheduler.notifyBackgroundNewSessions(
                context = appContext,
                settings = freshSettings,
                newBlocks = upcomingNew,
                sourcesById = freshSourcesById
            )
        }
    }

    private companion object {
        const val TAG = "BgCalendarSyncService"
    }
}
