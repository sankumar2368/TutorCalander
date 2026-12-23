package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarViewWeek
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.TutorCalendarRepository
import com.example.domain.TimeZoneCatalog
import com.example.model.AppReleaseInfo
import com.example.model.AppThemeId
import com.example.notifications.FirstClassAlarmManager
import com.example.notifications.NotificationLogStore
import com.example.notifications.ReminderScheduler
import com.example.sync.CalendarAuthOutcome
import com.example.sync.CalendarBackgroundSyncScheduler
import com.example.sync.GoogleCalendarAuthHelper
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.blocks.BlockEditorDialog
import com.example.ui.blocks.CancelBlockDialog
import com.example.ui.blocks.RescheduleBlockDialog
import com.example.ui.components.NotificationLogDialog
import com.example.ui.components.UpdateDetailsDialog
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.month.MonthCalendarScreen
import com.example.ui.search.SearchScheduleScreen
import com.example.ui.settings.CompanyTagPickerDialog
import com.example.ui.settings.SettingsScreen
import com.example.ui.share.ShareAvailabilityScreen
import com.example.ui.stats.StatsScreen
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.TutorCalendarTheme
import com.example.ui.tutorial.OnboardingTutorialDialog
import com.example.ui.week.WeekCalendarGridScreen
import com.example.update.AppUpdateManager
import com.example.update.RemoteReleaseInfo
import com.example.update.UpdateCheckResult
import com.example.viewmodel.AppTab
import com.example.viewmodel.TutorCalendarViewModel
import com.example.viewmodel.TutorUiState
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TutorCalendarRoot()
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun TutorCalendarRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        TutorCalendarTheme(themeId = AppThemeId.DAYLIGHT_STUDIO) {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            AuthenticatedTutorApp(
                currentUserId = user.uid,
                userEmail = user.email,
                userDisplayName = user.displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedTutorApp(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val appDb = remember(context) {
        val databaseId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(databaseId)
    }

    val viewModel: TutorCalendarViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TutorCalendarViewModel(
                    repository = TutorCalendarRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val showShareAvailability by viewModel.showShareAvailability.collectAsStateWithLifecycle()
    val showSearch by viewModel.showSearch.collectAsStateWithLifecycle()
    val showTutorialOverlay by viewModel.showTutorialOverlay.collectAsStateWithLifecycle()
    val editorState by viewModel.blockEditor.collectAsStateWithLifecycle()
    val rescheduleDialogState by viewModel.rescheduleDialog.collectAsStateWithLifecycle()
    val cancelDialogState by viewModel.cancelDialog.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isSyncingCalendar by viewModel.isSyncingCalendar.collectAsStateWithLifecycle()
    val isPullRefreshing by viewModel.isPullRefreshing.collectAsStateWithLifecycle()
    val isGoogleCalendarAuthorized by viewModel.isGoogleCalendarAuthorized.collectAsStateWithLifecycle()
    val nowInstant by viewModel.currentInstant.collectAsStateWithLifecycle()

    // Company Tag prompt state whenever connecting Google Calendar
    var showGoogleConnectTagPicker by remember { mutableStateOf(false) }
    var pendingGoogleTagId by remember { mutableStateOf<String?>(null) }
    var askedNotificationPermissionOnce by rememberSaveable(currentUserId) { mutableStateOf(false) }
    var showNotificationsLog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var lastUpdateStatus by remember { mutableStateOf<String?>(null) }
    var availableRemoteUpdate by remember { mutableStateOf<RemoteReleaseInfo?>(null) }
    var activeUpdateDialog by remember { mutableStateOf<Pair<RemoteReleaseInfo, Boolean>?>(null) }
    var checkedWhatsNewForSession by rememberSaveable(currentUserId) { mutableStateOf(false) }
    val notificationLogEntries by NotificationLogStore.entries.collectAsStateWithLifecycle()
    val unreadNotificationCount = remember(notificationLogEntries) {
        notificationLogEntries.count { !it.isRead }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val data = (uiState as? TutorUiState.Ready)?.data
            if (data != null) {
                ReminderScheduler.scheduleUpcomingReminders(
                    context = context,
                    settings = data.settings,
                    blocks = data.blocks,
                    sourcesById = data.sources.associateBy { it.id }
                )
                FirstClassAlarmManager.scheduleNextFirstClassAlarm(
                    context = context,
                    settings = data.settings,
                    blocks = data.blocks,
                    sourcesById = data.sources.associateBy { it.id }
                )
            }
            viewModel.notifyMessage("Push reminders enabled!")
        }
    }

    val activeThemeId = (uiState as? TutorUiState.Ready)?.data?.settings?.themeId ?: AppThemeId.DAYLIGHT_STUDIO

    val calendarConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val chosenTag = pendingGoogleTagId
        pendingGoogleTagId = null
        if (activityResult.resultCode == Activity.RESULT_OK && activityResult.data != null) {
            GoogleCalendarAuthHelper.extractTokenFromResolutionIntent(context, activityResult.data)
                .onSuccess { token ->
                    viewModel.onGoogleCalendarTokenReady(
                        accessToken = token,
                        assignedSourceId = chosenTag,
                        triggerSync = true
                    )
                }
                .onFailure { err ->
                    viewModel.notifyMessage(
                        err.localizedMessage ?: "Google Calendar authorization failed."
                    )
                }
        } else {
            viewModel.notifyMessage("Google Calendar permission was cancelled.")
        }
    }

    val startGoogleCalendarAuthorization: (String?) -> Unit = { chosenTagId ->
        val activity = context.findActivity()
        if (activity == null) {
            viewModel.notifyMessage("Unable to start Google Calendar authorization right now.")
        } else {
            pendingGoogleTagId = chosenTagId
            scope.launch {
                when (val outcome = GoogleCalendarAuthHelper.requestCalendarAuthorization(activity)) {
                    is CalendarAuthOutcome.Authorized -> {
                        pendingGoogleTagId = null
                        viewModel.onGoogleCalendarTokenReady(
                            accessToken = outcome.accessToken,
                            assignedSourceId = chosenTagId,
                            triggerSync = true
                        )
                    }
                    is CalendarAuthOutcome.NeedsResolution -> {
                        calendarConsentLauncher.launch(
                            IntentSenderRequest.Builder(outcome.intentSender).build()
                        )
                    }
                    is CalendarAuthOutcome.Failed -> {
                        pendingGoogleTagId = null
                        viewModel.notifyMessage(outcome.message)
                    }
                }
            }
        }
    }

    // Prompts for company tag when connecting Google Calendar for the first time (or reconnecting)
    val requestGoogleCalendarConnectWithTag: () -> Unit = {
        if (isGoogleCalendarAuthorized) {
            viewModel.syncAllCalendars(silent = false)
        } else {
            showGoogleConnectTagPicker = true
        }
    }

    val readyData = (uiState as? TutorUiState.Ready)?.data
    val googleSyncEnabled = readyData?.settings?.googleCalendarSyncEnabled == true
    val autoRefreshEnabled = readyData?.settings?.autoRefreshEnabled == true
    val reminderEnabled = readyData?.settings?.reminderEnabled == true
    val hasActiveLinks = readyData?.settings?.effectiveCalendarLinks()?.any { it.enabled } == true

    // Automatically request POST_NOTIFICATIONS once on Android 13+ so push reminders work out of the box
    LaunchedEffect(currentUserId, reminderEnabled) {
        if (reminderEnabled &&
            !askedNotificationPermissionOnce &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderScheduler.hasNotificationPermission(context)
        ) {
            askedNotificationPermissionOnce = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Ensure periodic 15-minute background sync & notification log store are initialized
    LaunchedEffect(currentUserId) {
        CalendarBackgroundSyncScheduler.schedulePeriodicSync(context)
        NotificationLogStore.ensureLoaded(context)
    }

    val autoUpdateEnabled = readyData?.settings?.autoUpdateEnabled ?: true
    val runUpdateCheck: (Boolean) -> Unit = { showSnackbar ->
        if (!isCheckingUpdate) {
            scope.launch {
                isCheckingUpdate = true
                val checkedAt = Instant.now()
                    .atZone(TimeZoneCatalog.IST_ZONE)
                    .format(DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.US))
                val remoteOutcome = AppUpdateManager.checkRemoteRelease(appDb)
                viewModel.syncAllCalendars(silent = true)
                when (remoteOutcome) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        availableRemoteUpdate = remoteOutcome.remote
                        lastUpdateStatus = "Update available: ${remoteOutcome.remote.versionLabel} (Checked $checkedAt IST)"
                        if (showSnackbar) {
                            activeUpdateDialog = remoteOutcome.remote to true
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        availableRemoteUpdate = null
                        lastUpdateStatus = "Up to date · ${AppReleaseInfo.currentVersionLabel} (Checked $checkedAt IST)"
                        if (showSnackbar) {
                            activeUpdateDialog = AppUpdateManager.currentInstalledReleaseInfo() to false
                        }
                    }
                    is UpdateCheckResult.CheckFailed -> {
                        lastUpdateStatus = "Installed: ${AppReleaseInfo.currentVersionLabel} · Update check offline ($checkedAt IST)"
                        if (showSnackbar) {
                            viewModel.notifyMessage("Installed ${AppReleaseInfo.currentVersionLabel}. Check again when online.")
                        }
                    }
                }
                isCheckingUpdate = false
            }
        }
    }

    // Show full release details once when an installed app upgrades to a new version (e.g. v2.2.0 Build 3)
    LaunchedEffect(
        currentUserId,
        readyData?.settings?.seededDefaults,
        readyData?.settings?.tutorialCompleted,
        autoUpdateEnabled
    ) {
        val settings = readyData?.settings ?: return@LaunchedEffect
        val tutorialActive = showTutorialOverlay || (settings.seededDefaults && !settings.tutorialCompleted)
        if (!tutorialActive && !checkedWhatsNewForSession) {
            checkedWhatsNewForSession = true
            if (AppUpdateManager.hasPendingWhatsNew(context, AppReleaseInfo.currentVersionCode)) {
                if (autoUpdateEnabled) {
                    activeUpdateDialog = AppUpdateManager.currentInstalledReleaseInfo() to false
                } else {
                    lastUpdateStatus = "Updated to ${AppReleaseInfo.currentVersionLabel} — tap Check for Update for details."
                }
            }
        }
        if (autoUpdateEnabled && lastUpdateStatus == null) {
            runUpdateCheck(false)
        }
    }

    val triggerPullToRefresh: () -> Unit = {
        scope.launch {
            val silentToken = if (googleSyncEnabled && !isGoogleCalendarAuthorized) {
                GoogleCalendarAuthHelper.tryGetSilentAccessToken(context)
            } else {
                null
            }
            viewModel.pullToRefresh(silentGoogleToken = silentToken)
        }
    }

    // Refresh clocks, linked calendars, and exact reminders on resume; keep background sync armed on stop
    DisposableEffect(lifecycleOwner, currentUserId, googleSyncEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.refreshNowInstant()
                    scope.launch {
                        val silentToken = if (googleSyncEnabled) {
                            GoogleCalendarAuthHelper.tryGetSilentAccessToken(context)
                        } else {
                            null
                        }
                        viewModel.refreshOnAppResume(silentGoogleToken = silentToken)
                        val snapshot = (viewModel.uiState.value as? TutorUiState.Ready)?.data
                        if (snapshot != null) {
                            ReminderScheduler.scheduleUpcomingReminders(
                                context = context,
                                settings = snapshot.settings,
                                blocks = snapshot.blocks,
                                sourcesById = snapshot.sources.associateBy { it.id }
                            )
                            FirstClassAlarmManager.scheduleNextFirstClassAlarm(
                                context = context,
                                settings = snapshot.settings,
                                blocks = snapshot.blocks,
                                sourcesById = snapshot.sources.associateBy { it.id }
                            )
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    CalendarBackgroundSyncScheduler.schedulePeriodicSync(context)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Attempt silent Google token refresh on launch if previously linked
    LaunchedEffect(currentUserId, googleSyncEnabled) {
        if (googleSyncEnabled && !isGoogleCalendarAuthorized) {
            val silentToken = GoogleCalendarAuthHelper.tryGetSilentAccessToken(context)
            if (!silentToken.isNullOrBlank()) {
                viewModel.onGoogleCalendarTokenReady(silentToken, triggerSync = true)
            }
        }
    }

    // Fast, completely silent real-time foreground refresh (every 10s while resumed, zero popup flashes)
    LaunchedEffect(
        lifecycleOwner,
        currentUserId,
        autoRefreshEnabled,
        isGoogleCalendarAuthorized,
        hasActiveLinks
    ) {
        if (autoRefreshEnabled && (isGoogleCalendarAuthorized || hasActiveLinks)) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(10_000L)
                    viewModel.syncAllCalendars(silent = true)
                }
            }
        }
    }

    // Keep exact heads-up reminders & automatic first-class alarm synced whenever schedule or settings change
    LaunchedEffect(
        readyData?.settings?.reminderEnabled,
        readyData?.settings?.reminderMinutesBefore,
        readyData?.settings?.reminderToneUri,
        readyData?.settings?.alarmEnabled,
        readyData?.settings?.alarmMinutesBefore,
        readyData?.settings?.alarmToneUri,
        readyData?.blocks,
        readyData?.sources
    ) {
        if (readyData != null) {
            val sourcesMap = readyData.sources.associateBy { it.id }
            ReminderScheduler.scheduleUpcomingReminders(
                context = context,
                settings = readyData.settings,
                blocks = readyData.blocks,
                sourcesById = sourcesMap
            )
            FirstClassAlarmManager.scheduleNextFirstClassAlarm(
                context = context,
                settings = readyData.settings,
                blocks = readyData.blocks,
                sourcesById = sourcesMap
            )
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    TutorCalendarTheme(themeId = activeThemeId) {
        val palette = LocalTutorPalette.current

        when (val state = uiState) {
            is TutorUiState.Loading -> {
                Scaffold(containerColor = palette.background) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = palette.accent)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Syncing your personal schedule…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.inkSecondary
                            )
                        }
                    }
                }
            }

            is TutorUiState.Error -> {
                Scaffold(containerColor = palette.background) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Unable to sync schedule",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.ink
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.inkSecondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { signOutUser(credentialManager, scope) }
                            ) {
                                Text("Sign Out & Retry")
                            }
                        }
                    }
                }
            }

            is TutorUiState.Ready -> {
                val workspace = state.data
                val todayIst = remember(nowInstant) {
                    nowInstant.atZone(TimeZoneCatalog.IST_ZONE).toLocalDate()
                }

                if (showShareAvailability) {
                    ShareAvailabilityScreen(
                        selectedDateIst = workspace.selectedDateIst,
                        settings = workspace.settings,
                        blocks = workspace.blocks,
                        snackbarHostState = snackbarHostState,
                        onBack = viewModel::closeShareAvailability,
                        onCopiedMessage = viewModel::notifyMessage
                    )
                } else if (showSearch) {
                    SearchScheduleScreen(
                        settings = workspace.settings,
                        sources = workspace.sources,
                        blocks = workspace.blocks,
                        todayIst = todayIst,
                        onBack = viewModel::closeSearch,
                        onEditBlock = viewModel::openEditBlockEditor,
                        onJumpToDate = viewModel::jumpToDateInDayView
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useNavigationRail = maxWidth >= 600.dp

                        val tabContent: @Composable () -> Unit = {
                            when (activeTab) {
                                AppTab.DAY -> {
                                    DashboardScreen(
                                        data = workspace,
                                        nowInstant = nowInstant,
                                        isSyncingCalendar = isSyncingCalendar,
                                        isPullRefreshing = isPullRefreshing,
                                        isGoogleCalendarAuthorized = isGoogleCalendarAuthorized,
                                        snackbarHostState = snackbarHostState,
                                        onSelectDate = viewModel::selectDate,
                                        onShiftWeek = viewModel::shiftWeek,
                                        onJumpToToday = viewModel::jumpToToday,
                                        onViewModeChange = viewModel::setViewMode,
                                        onFilterChange = viewModel::setFilter,
                                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                        onOpenSearch = viewModel::openSearch,
                                        onOpenShareAvailability = viewModel::openShareAvailability,
                                        unreadNotificationCount = unreadNotificationCount,
                                        onOpenNotificationsLog = { showNotificationsLog = true },
                                        onConnectOrSyncGoogleCalendar = requestGoogleCalendarConnectWithTag,
                                        onSyncAllCalendars = { viewModel.syncAllCalendars(silent = false) },
                                        onPullToRefresh = triggerPullToRefresh,
                                        onAddBlock = { viewModel.openNewBlockEditor(dateIst = workspace.selectedDateIst) },
                                        onTapAvailableSlot = { startMin, endMin ->
                                            val suggestedEnd = (startMin + 60).coerceAtMost(endMin)
                                            viewModel.openNewBlockEditor(
                                                dateIst = workspace.selectedDateIst,
                                                startMinuteIst = startMin,
                                                endMinuteIst = suggestedEnd
                                            )
                                        },
                                        onTapBlock = viewModel::openEditBlockEditor,
                                        onRescheduleBlock = viewModel::openRescheduleDialog,
                                        onCancelBlock = viewModel::openCancelDialog
                                    )
                                }

                                AppTab.WEEK_GRID -> {
                                    WeekCalendarGridScreen(
                                        data = workspace,
                                        nowInstant = nowInstant,
                                        isPullRefreshing = isPullRefreshing,
                                        snackbarHostState = snackbarHostState,
                                        onSelectDate = viewModel::selectDate,
                                        onShiftWeek = viewModel::shiftWeek,
                                        onJumpToToday = viewModel::jumpToToday,
                                        onSwitchToMonth = { viewModel.selectTab(AppTab.MONTH) },
                                        onOpenSearch = viewModel::openSearch,
                                        onOpenShareAvailability = viewModel::openShareAvailability,
                                        unreadNotificationCount = unreadNotificationCount,
                                        onOpenNotificationsLog = { showNotificationsLog = true },
                                        onPullToRefresh = triggerPullToRefresh,
                                        onAddBlock = { viewModel.openNewBlockEditor(dateIst = workspace.selectedDateIst) },
                                        onTapEmptySlot = { date, startMin, endMin ->
                                            viewModel.openNewBlockEditor(
                                                dateIst = date,
                                                startMinuteIst = startMin,
                                                endMinuteIst = endMin
                                            )
                                        },
                                        onTapBlock = viewModel::openEditBlockEditor,
                                        onRescheduleBlock = viewModel::openRescheduleDialog,
                                        onCancelBlock = viewModel::openCancelDialog
                                    )
                                }

                                AppTab.MONTH -> {
                                    MonthCalendarScreen(
                                        data = workspace,
                                        nowInstant = nowInstant,
                                        isPullRefreshing = isPullRefreshing,
                                        snackbarHostState = snackbarHostState,
                                        onSelectDate = viewModel::selectDate,
                                        onShiftMonth = viewModel::shiftMonth,
                                        onJumpToToday = viewModel::jumpToToday,
                                        onOpenDayViewForSelectedDate = { viewModel.selectTab(AppTab.DAY) },
                                        onOpenSearch = viewModel::openSearch,
                                        onOpenShareAvailability = viewModel::openShareAvailability,
                                        unreadNotificationCount = unreadNotificationCount,
                                        onOpenNotificationsLog = { showNotificationsLog = true },
                                        onPullToRefresh = triggerPullToRefresh,
                                        onAddBlock = { viewModel.openNewBlockEditor(dateIst = workspace.selectedDateIst) },
                                        onTapBlock = viewModel::openEditBlockEditor,
                                        onRescheduleBlock = viewModel::openRescheduleDialog,
                                        onCancelBlock = viewModel::openCancelDialog
                                    )
                                }

                                AppTab.STATS -> {
                                    StatsScreen(
                                        settings = workspace.settings,
                                        sources = workspace.sources,
                                        blocks = workspace.blocks,
                                        todayIst = todayIst,
                                        onOpenSearch = viewModel::openSearch,
                                        onOpenShare = viewModel::openShareAvailability,
                                        unreadNotificationCount = unreadNotificationCount,
                                        onOpenNotificationsLog = { showNotificationsLog = true }
                                    )
                                }

                                AppTab.SETTINGS -> {
                                    SettingsScreen(
                                        settings = workspace.settings,
                                        sources = workspace.sources,
                                        blocks = workspace.blocks,
                                        nowInstant = nowInstant,
                                        userEmail = userEmail,
                                        userDisplayName = userDisplayName,
                                        isSaving = isSaving,
                                        isSyncingCalendar = isSyncingCalendar,
                                        isGoogleCalendarAuthorized = isGoogleCalendarAuthorized,
                                        snackbarHostState = snackbarHostState,
                                        onSaveSettings = { updated -> viewModel.saveSettings(updated) },
                                        onSelectTheme = viewModel::selectTheme,
                                        onUpdateReminderSettings = viewModel::updateReminderSettings,
                                        onUpdateAlarmSettings = viewModel::updateAlarmSettings,
                                        onToggleAutoRefresh = viewModel::setAutoRefreshEnabled,
                                        onSetWeekStartDay = viewModel::setWeekStartDay,
                                        onToggleAutoUpdate = viewModel::setAutoUpdateEnabled,
                                        onManualUpdateCheck = { runUpdateCheck(true) },
                                        isCheckingUpdate = isCheckingUpdate,
                                        lastUpdateStatus = lastUpdateStatus,
                                        availableRemoteUpdate = availableRemoteUpdate,
                                        onViewRemoteUpdateDetails = {
                                            availableRemoteUpdate?.let { remote ->
                                                activeUpdateDialog = remote to true
                                            }
                                        },
                                        unreadNotificationCount = unreadNotificationCount,
                                        onOpenNotificationsLog = { showNotificationsLog = true },
                                        onConnectOrSyncGoogleCalendar = requestGoogleCalendarConnectWithTag,
                                        onDisconnectGoogleCalendar = viewModel::disconnectGoogleCalendar,
                                        onChangeGoogleSourceTag = { tagId ->
                                            viewModel.updateGoogleCalendarSourceTag(tagId, triggerResync = true)
                                        },
                                        onAddCalendarLink = viewModel::addCalendarLinkAndSync,
                                        onRemoveCalendarLink = viewModel::removeCalendarLink,
                                        onToggleCalendarLink = viewModel::toggleCalendarLink,
                                        onChangeLinkSourceTag = viewModel::updateCalendarLinkSourceTag,
                                        onSyncAllCalendars = { viewModel.syncAllCalendars(silent = false) },
                                        onAddSource = { name, hex, order -> viewModel.addSource(name, hex, order) },
                                        onUpdateSource = viewModel::updateSource,
                                        onDeleteSource = viewModel::deleteSource,
                                        onOpenTutorial = viewModel::openTutorial,
                                        onNotify = viewModel::notifyMessage,
                                        onSignOut = {
                                            CalendarBackgroundSyncScheduler.cancelBackgroundSync(context)
                                            ReminderScheduler.cancelAllScheduledReminders(context)
                                            FirstClassAlarmManager.cancelFirstClassAlarm(context)
                                            FirstClassAlarmManager.stopAlarmSound()
                                            signOutUser(credentialManager, scope)
                                        }
                                    )
                                }
                            }
                        }

                        if (useNavigationRail) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                val railColors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = palette.accentDark,
                                    selectedTextColor = palette.accentDark,
                                    indicatorColor = palette.accentSoft,
                                    unselectedIconColor = palette.inkMuted,
                                    unselectedTextColor = palette.inkMuted
                                )
                                NavigationRail(
                                    containerColor = palette.surface,
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .statusBarsPadding()
                                ) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    NavigationRailItem(
                                        selected = activeTab == AppTab.DAY,
                                        onClick = { viewModel.selectTab(AppTab.DAY) },
                                        icon = { Icon(Icons.Rounded.Today, contentDescription = stringResource(R.string.tab_day)) },
                                        label = { Text(stringResource(R.string.tab_day)) },
                                        colors = railColors,
                                        modifier = Modifier.testTag("nav_tab_day")
                                    )
                                    NavigationRailItem(
                                        selected = activeTab == AppTab.WEEK_GRID,
                                        onClick = { viewModel.selectTab(AppTab.WEEK_GRID) },
                                        icon = { Icon(Icons.Rounded.CalendarViewWeek, contentDescription = stringResource(R.string.tab_week)) },
                                        label = { Text(stringResource(R.string.tab_week)) },
                                        colors = railColors,
                                        modifier = Modifier.testTag("nav_tab_week")
                                    )
                                    NavigationRailItem(
                                        selected = activeTab == AppTab.MONTH,
                                        onClick = { viewModel.selectTab(AppTab.MONTH) },
                                        icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = stringResource(R.string.tab_month)) },
                                        label = { Text(stringResource(R.string.tab_month)) },
                                        colors = railColors,
                                        modifier = Modifier.testTag("nav_tab_month")
                                    )
                                    NavigationRailItem(
                                        selected = activeTab == AppTab.STATS,
                                        onClick = { viewModel.selectTab(AppTab.STATS) },
                                        icon = { Icon(Icons.Rounded.BarChart, contentDescription = stringResource(R.string.tab_stats)) },
                                        label = { Text(stringResource(R.string.tab_stats)) },
                                        colors = railColors,
                                        modifier = Modifier.testTag("nav_tab_stats")
                                    )
                                    NavigationRailItem(
                                        selected = activeTab == AppTab.SETTINGS,
                                        onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                                        icon = { Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.tab_settings)) },
                                        label = { Text(stringResource(R.string.tab_settings)) },
                                        colors = railColors,
                                        modifier = Modifier.testTag("nav_tab_settings")
                                    )
                                }
                                VerticalDivider(color = palette.border)
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    tabContent()
                                }
                            }
                        } else {
                            Scaffold(
                                containerColor = palette.background,
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                bottomBar = {
                                    Column {
                                        HorizontalDivider(color = palette.border)
                                        NavigationBar(
                                            containerColor = palette.surface,
                                            tonalElevation = 0.dp,
                                            windowInsets = WindowInsets.navigationBars
                                        ) {
                                            val navColors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = palette.accentDark,
                                                selectedTextColor = palette.accentDark,
                                                indicatorColor = palette.accentSoft,
                                                unselectedIconColor = palette.inkMuted,
                                                unselectedTextColor = palette.inkMuted
                                            )
                                            NavigationBarItem(
                                                selected = activeTab == AppTab.DAY,
                                                onClick = { viewModel.selectTab(AppTab.DAY) },
                                                icon = { Icon(Icons.Rounded.Today, contentDescription = stringResource(R.string.tab_day)) },
                                                label = { Text(stringResource(R.string.tab_day)) },
                                                colors = navColors,
                                                modifier = Modifier.testTag("nav_tab_day")
                                            )
                                            NavigationBarItem(
                                                selected = activeTab == AppTab.WEEK_GRID,
                                                onClick = { viewModel.selectTab(AppTab.WEEK_GRID) },
                                                icon = { Icon(Icons.Rounded.CalendarViewWeek, contentDescription = stringResource(R.string.tab_week)) },
                                                label = { Text(stringResource(R.string.tab_week)) },
                                                colors = navColors,
                                                modifier = Modifier.testTag("nav_tab_week")
                                            )
                                            NavigationBarItem(
                                                selected = activeTab == AppTab.MONTH,
                                                onClick = { viewModel.selectTab(AppTab.MONTH) },
                                                icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = stringResource(R.string.tab_month)) },
                                                label = { Text(stringResource(R.string.tab_month)) },
                                                colors = navColors,
                                                modifier = Modifier.testTag("nav_tab_month")
                                            )
                                            NavigationBarItem(
                                                selected = activeTab == AppTab.STATS,
                                                onClick = { viewModel.selectTab(AppTab.STATS) },
                                                icon = { Icon(Icons.Rounded.BarChart, contentDescription = stringResource(R.string.tab_stats)) },
                                                label = { Text(stringResource(R.string.tab_stats)) },
                                                colors = navColors,
                                                modifier = Modifier.testTag("nav_tab_stats")
                                            )
                                            NavigationBarItem(
                                                selected = activeTab == AppTab.SETTINGS,
                                                onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                                                icon = { Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.tab_settings)) },
                                                label = { Text(stringResource(R.string.tab_settings)) },
                                                colors = navColors,
                                                modifier = Modifier.testTag("nav_tab_settings")
                                            )
                                        }
                                    }
                                }
                            ) { outerPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(outerPadding)
                                ) {
                                    tabContent()
                                }
                            }
                        }
                    }
                }

                // Company Tag prompt before connecting Google Calendar
                if (showGoogleConnectTagPicker) {
                    CompanyTagPickerDialog(
                        title = "Tag for Google Calendar Events",
                        subtitle = "Which company tag should be assigned to events synced from your logged-in Google account?",
                        sources = workspace.sources,
                        currentSourceId = workspace.settings.googleCalendarSourceId,
                        confirmLabel = "Continue to Google",
                        onDismiss = { showGoogleConnectTagPicker = false },
                        onConfirm = { chosenTagId ->
                            showGoogleConnectTagPicker = false
                            startGoogleCalendarAuthorization(chosenTagId)
                        }
                    )
                }

                // Add / Edit Blocked Session Dialog with Clash Guard & Student Time Zone
                val currentEditor = editorState
                if (currentEditor != null) {
                    BlockEditorDialog(
                        editorState = currentEditor,
                        settings = workspace.settings,
                        sources = workspace.sources,
                        existingBlocks = workspace.blocks,
                        isSaving = isSaving,
                        isTwoWayGoogleSyncActive = isGoogleCalendarAuthorized &&
                            (workspace.settings.googleCalendarSyncEnabled || currentEditor.existingBlock?.isGoogleCalendarBacked == true),
                        onDismiss = viewModel::closeBlockEditor,
                        onSave = viewModel::saveBlock,
                        onDelete = viewModel::deleteBlock,
                        onQuickAddSource = { name, hex, order, onCreated ->
                            viewModel.addSource(name, hex, order, onCreated)
                        },
                        onRequestReschedule = viewModel::openRescheduleDialog,
                        onRequestCancel = viewModel::openCancelDialog
                    )
                }

                // Reschedule Dialog (Manual blocks only — single occurrence or whole upcoming series)
                val activeReschedule = rescheduleDialogState
                if (activeReschedule != null) {
                    RescheduleBlockDialog(
                        state = activeReschedule,
                        existingBlocks = workspace.blocks,
                        sources = workspace.sources,
                        isSaving = isSaving,
                        onDismiss = viewModel::closeRescheduleDialog,
                        onConfirm = { scopeChoice, newDate, newDays, newStart, newEnd ->
                            viewModel.confirmReschedule(
                                originalBlock = activeReschedule.block,
                                occurrenceDateIst = activeReschedule.occurrenceDateIst,
                                scope = scopeChoice,
                                newDateIst = newDate,
                                newDaysOfWeek = newDays,
                                newStartMinuteIst = newStart,
                                newEndMinuteIst = newEnd
                            )
                        }
                    )
                }

                // Cancel Dialog (Manual blocks only — single occurrence or whole upcoming series)
                val activeCancel = cancelDialogState
                if (activeCancel != null) {
                    CancelBlockDialog(
                        state = activeCancel,
                        isSaving = isSaving,
                        onDismiss = viewModel::closeCancelDialog,
                        onConfirm = { scopeChoice ->
                            viewModel.confirmCancel(
                                block = activeCancel.block,
                                occurrenceDateIst = activeCancel.occurrenceDateIst,
                                scope = scopeChoice
                            )
                        }
                    )
                }

                // Notification Log Dialog (Bell Icon in top right)
                if (showNotificationsLog) {
                    NotificationLogDialog(
                        entries = notificationLogEntries,
                        onDismiss = { showNotificationsLog = false },
                        onMarkAllRead = { NotificationLogStore.markAllRead(context) },
                        onClearAll = { NotificationLogStore.clearAll(context) }
                    )
                }

                // First-install Interactive Tutorial (auto-shown once when !tutorialCompleted, or replayed from Settings)
                val shouldShowTutorial = showTutorialOverlay ||
                    (workspace.settings.seededDefaults && !workspace.settings.tutorialCompleted)
                if (shouldShowTutorial) {
                    OnboardingTutorialDialog(
                        onFinish = { viewModel.dismissTutorial(markCompleted = true) }
                    )
                }

                // Update Details / What's New dialog (shown automatically after upgrade or on remote update tap)
                val shownUpdate = activeUpdateDialog
                if (shownUpdate != null && !shouldShowTutorial) {
                    val (releaseInfo, isRemoteUpdate) = shownUpdate
                    UpdateDetailsDialog(
                        release = releaseInfo,
                        isRemoteAvailableUpdate = isRemoteUpdate,
                        onDismiss = {
                            if (!isRemoteUpdate) {
                                AppUpdateManager.markVersionSeen(context, AppReleaseInfo.currentVersionCode)
                            }
                            activeUpdateDialog = null
                        }
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
