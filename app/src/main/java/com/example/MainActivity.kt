package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.TutorCalendarRepository
import com.example.model.AppThemeId
import com.example.notifications.ReminderScheduler
import com.example.sync.CalendarAuthOutcome
import com.example.sync.GoogleCalendarAuthHelper
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.blocks.BlockEditorDialog
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.month.MonthCalendarScreen
import com.example.ui.settings.CompanyTagPickerDialog
import com.example.ui.settings.SettingsScreen
import com.example.ui.share.ShareAvailabilityScreen
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.TutorCalendarTheme
import com.example.ui.tutorial.OnboardingTutorialDialog
import com.example.viewmodel.AppTab
import com.example.viewmodel.TutorCalendarViewModel
import com.example.viewmodel.TutorUiState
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
    val showTutorialOverlay by viewModel.showTutorialOverlay.collectAsStateWithLifecycle()
    val editorState by viewModel.blockEditor.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isSyncingCalendar by viewModel.isSyncingCalendar.collectAsStateWithLifecycle()
    val isGoogleCalendarAuthorized by viewModel.isGoogleCalendarAuthorized.collectAsStateWithLifecycle()
    val nowInstant by viewModel.currentInstant.collectAsStateWithLifecycle()

    // Company Tag prompt state whenever connecting Google Calendar
    var showGoogleConnectTagPicker by remember { mutableStateOf(false) }
    var pendingGoogleTagId by remember { mutableStateOf<String?>(null) }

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
    val hasActiveLinks = readyData?.settings?.effectiveCalendarLinks()?.any { it.enabled } == true

    // Attempt silent Google token refresh on launch if previously linked
    LaunchedEffect(currentUserId, googleSyncEnabled) {
        if (googleSyncEnabled && !isGoogleCalendarAuthorized) {
            val silentToken = GoogleCalendarAuthHelper.tryGetSilentAccessToken(context)
            if (!silentToken.isNullOrBlank()) {
                viewModel.onGoogleCalendarTokenReady(silentToken, triggerSync = true)
            }
        }
    }

    // Battery-conscious 30-second foreground-only auto-refresh (0% background drain)
    LaunchedEffect(
        lifecycleOwner,
        currentUserId,
        autoRefreshEnabled,
        isGoogleCalendarAuthorized,
        hasActiveLinks
    ) {
        if (autoRefreshEnabled && (isGoogleCalendarAuthorized || hasActiveLinks)) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(30_000L)
                    viewModel.syncAllCalendars(silent = true)
                }
            }
        }
    }

    // Keep lightweight 24-hour heads-up reminders synced whenever schedule or reminder settings change
    LaunchedEffect(
        readyData?.settings?.reminderEnabled,
        readyData?.settings?.reminderMinutesBefore,
        readyData?.settings?.reminderToneUri,
        readyData?.blocks,
        readyData?.sources
    ) {
        if (readyData != null) {
            ReminderScheduler.scheduleUpcomingReminders(
                context = context,
                settings = readyData.settings,
                blocks = readyData.blocks,
                sourcesById = readyData.sources.associateBy { it.id }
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

                if (showShareAvailability) {
                    ShareAvailabilityScreen(
                        selectedDateIst = workspace.selectedDateIst,
                        settings = workspace.settings,
                        blocks = workspace.blocks,
                        snackbarHostState = snackbarHostState,
                        onBack = viewModel::closeShareAvailability,
                        onCopiedMessage = viewModel::notifyMessage
                    )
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
                                    NavigationBarItem(
                                        selected = activeTab == AppTab.DAY,
                                        onClick = { viewModel.selectTab(AppTab.DAY) },
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Today,
                                                contentDescription = stringResource(R.string.tab_day)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_day)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = palette.accentDark,
                                            selectedTextColor = palette.accentDark,
                                            indicatorColor = palette.accentSoft,
                                            unselectedIconColor = palette.inkMuted,
                                            unselectedTextColor = palette.inkMuted
                                        ),
                                        modifier = Modifier.testTag("nav_tab_day")
                                    )
                                    NavigationBarItem(
                                        selected = activeTab == AppTab.MONTH,
                                        onClick = { viewModel.selectTab(AppTab.MONTH) },
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Rounded.CalendarMonth,
                                                contentDescription = stringResource(R.string.tab_month)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_month)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = palette.accentDark,
                                            selectedTextColor = palette.accentDark,
                                            indicatorColor = palette.accentSoft,
                                            unselectedIconColor = palette.inkMuted,
                                            unselectedTextColor = palette.inkMuted
                                        ),
                                        modifier = Modifier.testTag("nav_tab_month")
                                    )
                                    NavigationBarItem(
                                        selected = activeTab == AppTab.SETTINGS,
                                        onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Settings,
                                                contentDescription = stringResource(R.string.tab_settings)
                                            )
                                        },
                                        label = { Text(stringResource(R.string.tab_settings)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = palette.accentDark,
                                            selectedTextColor = palette.accentDark,
                                            indicatorColor = palette.accentSoft,
                                            unselectedIconColor = palette.inkMuted,
                                            unselectedTextColor = palette.inkMuted
                                        ),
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
                            when (activeTab) {
                                AppTab.DAY -> {
                                    DashboardScreen(
                                        data = workspace,
                                        nowInstant = nowInstant,
                                        isSyncingCalendar = isSyncingCalendar,
                                        isGoogleCalendarAuthorized = isGoogleCalendarAuthorized,
                                        snackbarHostState = snackbarHostState,
                                        onSelectDate = viewModel::selectDate,
                                        onShiftWeek = viewModel::shiftWeek,
                                        onJumpToToday = viewModel::jumpToToday,
                                        onViewModeChange = viewModel::setViewMode,
                                        onFilterChange = viewModel::setFilter,
                                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                                        onOpenShareAvailability = viewModel::openShareAvailability,
                                        onConnectOrSyncGoogleCalendar = requestGoogleCalendarConnectWithTag,
                                        onSyncAllCalendars = { viewModel.syncAllCalendars(silent = false) },
                                        onAddBlock = { viewModel.openNewBlockEditor(dateIst = workspace.selectedDateIst) },
                                        onTapAvailableSlot = { startMin, endMin ->
                                            val suggestedEnd = (startMin + 60).coerceAtMost(endMin)
                                            viewModel.openNewBlockEditor(
                                                dateIst = workspace.selectedDateIst,
                                                startMinuteIst = startMin,
                                                endMinuteIst = suggestedEnd
                                            )
                                        },
                                        onTapBlock = viewModel::openEditBlockEditor
                                    )
                                }

                                AppTab.MONTH -> {
                                    MonthCalendarScreen(
                                        data = workspace,
                                        snackbarHostState = snackbarHostState,
                                        onSelectDate = viewModel::selectDate,
                                        onShiftMonth = viewModel::shiftMonth,
                                        onJumpToToday = viewModel::jumpToToday,
                                        onOpenDayViewForSelectedDate = { viewModel.selectTab(AppTab.DAY) },
                                        onOpenShareAvailability = viewModel::openShareAvailability,
                                        onAddBlock = { viewModel.openNewBlockEditor(dateIst = workspace.selectedDateIst) },
                                        onTapBlock = viewModel::openEditBlockEditor
                                    )
                                }

                                AppTab.SETTINGS -> {
                                    SettingsScreen(
                                        settings = workspace.settings,
                                        sources = workspace.sources,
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
                                        onToggleAutoRefresh = viewModel::setAutoRefreshEnabled,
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
                                        onSignOut = { signOutUser(credentialManager, scope) }
                                    )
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

                // Add / Edit Blocked Session Dialog with Clash Guard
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
                        }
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
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
