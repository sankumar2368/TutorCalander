package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TutorCalendarRepository
import com.example.domain.AvailabilityEngine
import com.example.domain.DayScheduleResult
import com.example.domain.TimeZoneCatalog
import com.example.model.AppThemeId
import com.example.model.BlockKind
import com.example.model.CalendarLinkConfig
import com.example.model.GOOGLE_CALENDAR_SOURCE_ID
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.SyncOrigin
import com.example.model.TutorSettings
import com.example.security.SecurityValidator
import com.example.sync.CalendarApiException
import com.example.sync.GoogleCalendarApiService
import com.example.sync.IcsCalendarSyncService
import com.google.firebase.firestore.FirebaseFirestoreException
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab {
    DAY,
    WEEK_GRID,
    MONTH,
    STATS,
    SETTINGS
}

enum class DashboardViewMode {
    TIMELINE,
    MULTI_ZONE_COLUMNS
}

sealed interface ScheduleFilter {
    data object All : ScheduleFilter
    data object AvailableOnly : ScheduleFilter
    data object BlockedOnly : ScheduleFilter
    data object ClashesOnly : ScheduleFilter
    data class BySource(val sourceId: String) : ScheduleFilter
}

enum class SeriesActionScope {
    ONLY_THIS_CLASS,
    WHOLE_UPCOMING_SERIES
}

data class RescheduleDialogState(
    val block: ScheduleBlock,
    val occurrenceDateIst: LocalDate
)

data class CancelDialogState(
    val block: ScheduleBlock,
    val occurrenceDateIst: LocalDate
)

data class BlockEditorState(
    val existingBlock: ScheduleBlock? = null,
    val initialDateIst: LocalDate,
    val initialStartMinuteIst: Int,
    val initialEndMinuteIst: Int
)

data class TutorWorkspaceData(
    val settings: TutorSettings,
    val sources: List<ScheduleSource>,
    val blocks: List<ScheduleBlock>,
    val selectedDateIst: LocalDate,
    val visibleMonth: YearMonth,
    val daySchedule: DayScheduleResult,
    val viewMode: DashboardViewMode,
    val filter: ScheduleFilter
)

sealed interface TutorUiState {
    data object Loading : TutorUiState
    data class Ready(val data: TutorWorkspaceData) : TutorUiState
    data class Error(val message: String) : TutorUiState
}

class TutorCalendarViewModel(
    private val repository: TutorCalendarRepository,
    private val currentUserId: String,
    private val googleCalendarApi: GoogleCalendarApiService = GoogleCalendarApiService(),
    private val icsSyncService: IcsCalendarSyncService = IcsCalendarSyncService()
) : ViewModel() {

    private val _selectedDateIst = MutableStateFlow(LocalDate.now(TimeZoneCatalog.IST_ZONE))
    val selectedDateIst: StateFlow<LocalDate> = _selectedDateIst.asStateFlow()

    private val _visibleMonth = MutableStateFlow(YearMonth.from(_selectedDateIst.value))
    val visibleMonth: StateFlow<YearMonth> = _visibleMonth.asStateFlow()

    private val _viewMode = MutableStateFlow(DashboardViewMode.TIMELINE)
    val viewMode: StateFlow<DashboardViewMode> = _viewMode.asStateFlow()

    private val _filter = MutableStateFlow<ScheduleFilter>(ScheduleFilter.All)
    val filter: StateFlow<ScheduleFilter> = _filter.asStateFlow()

    private val _activeTab = MutableStateFlow(AppTab.DAY)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _showShareAvailability = MutableStateFlow(false)
    val showShareAvailability: StateFlow<Boolean> = _showShareAvailability.asStateFlow()

    private val _showSearch = MutableStateFlow(false)
    val showSearch: StateFlow<Boolean> = _showSearch.asStateFlow()

    private val _showTutorialOverlay = MutableStateFlow(false)
    val showTutorialOverlay: StateFlow<Boolean> = _showTutorialOverlay.asStateFlow()

    private val _blockEditor = MutableStateFlow<BlockEditorState?>(null)
    val blockEditor: StateFlow<BlockEditorState?> = _blockEditor.asStateFlow()

    private val _rescheduleDialog = MutableStateFlow<RescheduleDialogState?>(null)
    val rescheduleDialog: StateFlow<RescheduleDialogState?> = _rescheduleDialog.asStateFlow()

    private val _cancelDialog = MutableStateFlow<CancelDialogState?>(null)
    val cancelDialog: StateFlow<CancelDialogState?> = _cancelDialog.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isSyncingCalendar = MutableStateFlow(false)
    val isSyncingCalendar: StateFlow<Boolean> = _isSyncingCalendar.asStateFlow()

    private val _isPullRefreshing = MutableStateFlow(false)
    val isPullRefreshing: StateFlow<Boolean> = _isPullRefreshing.asStateFlow()

    private val syncInFlight = AtomicBoolean(false)
    private val linkMutationVersion = AtomicLong(0L)
    private var lastResumeSyncEpochMs: Long = 0L

    // Access token kept strictly in memory (never logged or persisted to disk)
    private val _googleCalendarToken = MutableStateFlow<String?>(null)
    val isGoogleCalendarAuthorized: StateFlow<Boolean> = _googleCalendarToken
        .let { tokenFlow ->
            combine(tokenFlow) { tokens -> !tokens[0].isNullOrBlank() }
                .stateIn(viewModelScope, SharingStarted.Eagerly, false)
        }

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _manualRefreshPulse = MutableStateFlow(0L)

    // Battery-conscious live clock ticking every 30s while subscribed, plus immediate updates on app open/resume
    val currentInstant: StateFlow<Instant> = combine(
        flow {
            while (true) {
                emit(Instant.now())
                delay(30_000L)
            }
        },
        _manualRefreshPulse
    ) { _, _ ->
        Instant.now()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = Instant.now()
    )

    private val remoteDataFlow = combine(
        repository.observeSettings(currentUserId),
        repository.observeSources(currentUserId),
        repository.observeBlocks(currentUserId)
    ) { settings, sources, blocks ->
        Triple(settings, sources, blocks)
    }

    private val viewSelectionFlow = combine(
        _selectedDateIst,
        _visibleMonth,
        _viewMode,
        _filter
    ) { dateIst, month, mode, activeFilter ->
        ViewSelection(dateIst, month, mode, activeFilter)
    }

    val uiState: StateFlow<TutorUiState> = combine(
        remoteDataFlow,
        viewSelectionFlow
    ) { (settings, sources, blocks), sel ->
        val sourcesById = sources.associateBy { it.id }
        val daySchedule = AvailabilityEngine.computeDaySchedule(
            dateIst = sel.dateIst,
            settings = settings,
            blocks = blocks,
            sourcesById = sourcesById
        )
        TutorUiState.Ready(
            TutorWorkspaceData(
                settings = settings,
                sources = sources,
                blocks = blocks,
                selectedDateIst = sel.dateIst,
                visibleMonth = sel.month,
                daySchedule = daySchedule,
                viewMode = sel.mode,
                filter = sel.filter
            )
        ) as TutorUiState
    }
        .flowOn(Dispatchers.Default)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing tutor workspace", rootError)
            emit(TutorUiState.Error(rootError.message ?: "Unable to sync your schedule right now."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = TutorUiState.Loading
        )

    private data class ViewSelection(
        val dateIst: LocalDate,
        val month: YearMonth,
        val mode: DashboardViewMode,
        val filter: ScheduleFilter
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialSeed(currentUserId).onFailure { err ->
                Log.w(TAG, "Initial seed failed", err)
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Could not initialize defaults")
            }
        }
    }

    fun selectDate(date: LocalDate) {
        _selectedDateIst.value = date
        _visibleMonth.value = YearMonth.from(date)
    }

    fun shiftWeek(weeks: Long) {
        val next = _selectedDateIst.value.plusWeeks(weeks)
        _selectedDateIst.value = next
        _visibleMonth.value = YearMonth.from(next)
    }

    fun shiftMonth(months: Long) {
        _visibleMonth.value = _visibleMonth.value.plusMonths(months)
    }

    fun jumpToToday() {
        val today = LocalDate.now(TimeZoneCatalog.IST_ZONE)
        _selectedDateIst.value = today
        _visibleMonth.value = YearMonth.from(today)
    }

    fun setViewMode(mode: DashboardViewMode) {
        _viewMode.value = mode
    }

    fun setFilter(filter: ScheduleFilter) {
        _filter.value = filter
    }

    fun selectTab(tab: AppTab) {
        _showShareAvailability.value = false
        _showSearch.value = false
        _activeTab.value = tab
    }

    fun openShareAvailability() {
        _showSearch.value = false
        _showShareAvailability.value = true
    }

    fun closeShareAvailability() {
        _showShareAvailability.value = false
    }

    fun openSearch() {
        _showShareAvailability.value = false
        _showSearch.value = true
    }

    fun closeSearch() {
        _showSearch.value = false
    }

    fun jumpToDateInDayView(date: LocalDate) {
        _selectedDateIst.value = date
        _visibleMonth.value = YearMonth.from(date)
        _showSearch.value = false
        _showShareAvailability.value = false
        _activeTab.value = AppTab.DAY
    }

    /** Immediately refreshes live clocks whenever the app opens or resumes. */
    fun refreshNowInstant() {
        _manualRefreshPulse.value = System.currentTimeMillis()
    }

    /**
     * Triggered when the app comes to the foreground (open/resume).
     * Refreshes clocks immediately and silently syncs linked calendars (debounced 2s).
     */
    fun refreshOnAppResume(silentGoogleToken: String? = null) {
        refreshNowInstant()
        if (!silentGoogleToken.isNullOrBlank()) {
            _googleCalendarToken.value = silentGoogleToken
        }
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastResumeSyncEpochMs < 2_000L) return
        lastResumeSyncEpochMs = nowMs
        syncAllCalendars(silent = true)
    }

    /**
     * Pull-to-refresh gesture on Day / Month screens.
     * Refreshes immediately and silently syncs all connected calendars without popup flashes.
     */
    fun pullToRefresh(silentGoogleToken: String? = null) {
        refreshNowInstant()
        if (!silentGoogleToken.isNullOrBlank()) {
            _googleCalendarToken.value = silentGoogleToken
        }
        syncAllCalendars(silent = true, isPullToRefresh = true)
    }

    fun openTutorial() {
        _showTutorialOverlay.value = true
    }

    fun dismissTutorial(markCompleted: Boolean = true) {
        _showTutorialOverlay.value = false
        if (markCompleted) {
            viewModelScope.launch {
                repository.patchSettings(currentUserId, mapOf("tutorialCompleted" to true))
            }
        }
    }

    fun openNewBlockEditor(
        dateIst: LocalDate = _selectedDateIst.value,
        startMinuteIst: Int = 1080,
        endMinuteIst: Int = 1140
    ) {
        val safeStart = startMinuteIst.coerceIn(0, 1380)
        val safeEnd = endMinuteIst.coerceIn(safeStart + 15, 1440)
        _blockEditor.value = BlockEditorState(
            existingBlock = null,
            initialDateIst = dateIst,
            initialStartMinuteIst = safeStart,
            initialEndMinuteIst = safeEnd
        )
    }

    fun openEditBlockEditor(block: ScheduleBlock) {
        _blockEditor.value = BlockEditorState(
            existingBlock = block,
            initialDateIst = _selectedDateIst.value,
            initialStartMinuteIst = block.startMinuteIst,
            initialEndMinuteIst = block.endMinuteIst
        )
    }

    fun closeBlockEditor() {
        _blockEditor.value = null
    }

    /** Opens Reschedule dialog strictly for manually blocked sessions (never synced calendar links). */
    fun openRescheduleDialog(block: ScheduleBlock, occurrenceDateIst: LocalDate = _selectedDateIst.value) {
        if (!block.isManualBlock) return
        _blockEditor.value = null
        _rescheduleDialog.value = RescheduleDialogState(block = block, occurrenceDateIst = occurrenceDateIst)
    }

    fun closeRescheduleDialog() {
        _rescheduleDialog.value = null
    }

    /** Opens Cancel dialog strictly for manually blocked sessions (never synced calendar links). */
    fun openCancelDialog(block: ScheduleBlock, occurrenceDateIst: LocalDate = _selectedDateIst.value) {
        if (!block.isManualBlock) return
        _blockEditor.value = null
        _cancelDialog.value = CancelDialogState(block = block, occurrenceDateIst = occurrenceDateIst)
    }

    fun closeCancelDialog() {
        _cancelDialog.value = null
    }

    fun confirmReschedule(
        originalBlock: ScheduleBlock,
        occurrenceDateIst: LocalDate,
        scope: SeriesActionScope,
        newDateIst: LocalDate,
        newDaysOfWeek: List<DayOfWeek>,
        newStartMinuteIst: Int,
        newEndMinuteIst: Int
    ) {
        if (!originalBlock.isManualBlock) return
        viewModelScope.launch {
            _isSaving.value = true
            val workspace = (uiState.value as? TutorUiState.Ready)?.data
            val sourceName = workspace?.sources?.firstOrNull { it.id == originalBlock.sourceId }?.name
            val token = _googleCalendarToken.value

            val result: Result<Unit> = when {
                originalBlock.recurrenceType == RecurrenceType.SINGLE -> {
                    val updated = originalBlock.copy(
                        dateIso = newDateIst.toString(),
                        startMinuteIst = newStartMinuteIst,
                        endMinuteIst = newEndMinuteIst
                    )
                    val googleEventId = updated.externalEventId?.takeIf { it.isNotBlank() }
                    if (updated.isGoogleCalendarBacked && googleEventId != null && !token.isNullOrBlank()) {
                        runCatching {
                            googleCalendarApi.updateEvent(
                                accessToken = token,
                                googleEventId = googleEventId,
                                block = updated,
                                sourceName = sourceName
                            )
                        }
                    }
                    repository.updateBlock(currentUserId, updated)
                }

                scope == SeriesActionScope.ONLY_THIS_CLASS -> {
                    val rescheduledSingle = ScheduleBlock(
                        id = "",
                        title = originalBlock.title,
                        sourceId = originalBlock.sourceId,
                        blockKind = BlockKind.COMPANY_BLOCK,
                        recurrenceType = RecurrenceType.SINGLE,
                        dateIso = newDateIst.toString(),
                        daysOfWeek = emptyList(),
                        startDateIso = null,
                        endDateIso = null,
                        startMinuteIst = newStartMinuteIst,
                        endMinuteIst = newEndMinuteIst,
                        notes = originalBlock.notes,
                        externalEventId = null,
                        syncOrigin = SyncOrigin.MANUAL,
                        studentTimeZoneId = originalBlock.studentTimeZoneId,
                        excludedDatesIso = emptyList()
                    )
                    repository.rescheduleSingleOccurrenceOfWeeklyBlock(
                        userId = currentUserId,
                        originalWeekly = originalBlock,
                        occurrenceDateIst = occurrenceDateIst,
                        rescheduledSingle = rescheduledSingle
                    ).map { Unit }
                }

                else -> {
                    val safeDays = newDaysOfWeek.ifEmpty { listOf(newDateIst.dayOfWeek) }.distinct()
                    val updatedSeries = originalBlock.copy(
                        daysOfWeek = safeDays,
                        startDateIso = newDateIst.toString(),
                        startMinuteIst = newStartMinuteIst,
                        endMinuteIst = newEndMinuteIst,
                        excludedDatesIso = emptyList()
                    )
                    repository.rescheduleUpcomingWeeklySeries(
                        userId = currentUserId,
                        originalWeekly = originalBlock,
                        fromDateIst = occurrenceDateIst,
                        updatedSeries = updatedSeries
                    )
                }
            }

            _isSaving.value = false
            result.onSuccess {
                _rescheduleDialog.value = null
                val label = when {
                    originalBlock.recurrenceType == RecurrenceType.SINGLE -> "Class rescheduled"
                    scope == SeriesActionScope.ONLY_THIS_CLASS -> "This class rescheduled"
                    else -> "Upcoming series rescheduled"
                }
                _snackbarMessage.tryEmit(label)
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to reschedule class")
            }
        }
    }

    fun confirmCancel(
        block: ScheduleBlock,
        occurrenceDateIst: LocalDate,
        scope: SeriesActionScope
    ) {
        if (!block.isManualBlock) return
        if (block.recurrenceType == RecurrenceType.SINGLE) {
            _cancelDialog.value = null
            deleteBlock(block.id)
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val result = when (scope) {
                SeriesActionScope.ONLY_THIS_CLASS -> repository.cancelSingleOccurrenceOfWeeklyBlock(
                    userId = currentUserId,
                    weeklyBlock = block,
                    occurrenceDateIst = occurrenceDateIst
                )
                SeriesActionScope.WHOLE_UPCOMING_SERIES -> repository.cancelUpcomingWeeklySeriesFromDate(
                    userId = currentUserId,
                    weeklyBlock = block,
                    fromDateIst = occurrenceDateIst
                )
            }
            _isSaving.value = false
            result.onSuccess {
                _cancelDialog.value = null
                val msg = if (scope == SeriesActionScope.ONLY_THIS_CLASS) {
                    "Class cancelled for ${occurrenceDateIst.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${occurrenceDateIst.dayOfMonth}"
                } else {
                    "Upcoming series cancelled"
                }
                _snackbarMessage.tryEmit(msg)
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to cancel class")
            }
        }
    }

    fun selectTheme(themeId: AppThemeId) {
        viewModelScope.launch {
            repository.patchSettings(currentUserId, mapOf("themeId" to themeId.name))
                .onSuccess { _snackbarMessage.tryEmit("Theme changed to ${themeId.displayName}") }
                .onFailure { _snackbarMessage.tryEmit(it.localizedMessage ?: "Could not update theme") }
        }
    }

    fun updateReminderSettings(
        enabled: Boolean,
        minutesBefore: Int,
        toneUri: String,
        toneTitle: String
    ) {
        viewModelScope.launch {
            val safeMinutes = minutesBefore.coerceIn(1, 180)
            val safeTitle = SecurityValidator.sanitizeSingleLineText(toneTitle, 80)
                .ifBlank { "Default Notification" }
            repository.patchSettings(
                currentUserId,
                mapOf(
                    "reminderEnabled" to enabled,
                    "reminderMinutesBefore" to safeMinutes,
                    "reminderToneUri" to toneUri.take(512),
                    "reminderToneTitle" to safeTitle
                )
            ).onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "Failed to save reminder preference")
            }
        }
    }

    fun updateAlarmSettings(
        enabled: Boolean,
        minutesBefore: Int,
        toneUri: String,
        toneTitle: String
    ) {
        viewModelScope.launch {
            val safeMinutes = minutesBefore.coerceIn(1, 180)
            val safeTitle = SecurityValidator.sanitizeSingleLineText(toneTitle, 80)
                .ifBlank { "Default Alarm" }
            repository.patchSettings(
                currentUserId,
                mapOf(
                    "alarmEnabled" to enabled,
                    "alarmMinutesBefore" to safeMinutes,
                    "alarmToneUri" to toneUri.take(512),
                    "alarmToneTitle" to safeTitle
                )
            ).onFailure {
                _snackbarMessage.tryEmit(it.localizedMessage ?: "Failed to save alarm preference")
            }
        }
    }

    fun setAutoRefreshEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.patchSettings(currentUserId, mapOf("autoRefreshEnabled" to enabled))
                .onSuccess {
                    _snackbarMessage.tryEmit(
                        if (enabled) "Real-time silent refresh enabled"
                        else "Auto-refresh paused to save extra battery"
                    )
                }
        }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.patchSettings(currentUserId, mapOf("autoUpdateEnabled" to enabled))
                .onSuccess {
                    _snackbarMessage.tryEmit(
                        if (enabled) "Auto-update checks enabled"
                        else "Auto-update checks disabled (manual only)"
                    )
                }
                .onFailure {
                    _snackbarMessage.tryEmit(it.localizedMessage ?: "Failed to update preference")
                }
        }
    }

    fun setWeekStartDay(day: java.time.DayOfWeek) {
        viewModelScope.launch {
            repository.patchSettings(currentUserId, mapOf("weekStartDay" to day.name))
                .onSuccess {
                    val label = day.name.lowercase().replaceFirstChar { it.uppercase() }
                    _snackbarMessage.tryEmit("Week now starts on $label")
                }
                .onFailure {
                    _snackbarMessage.tryEmit(it.localizedMessage ?: "Failed to update week start day")
                }
        }
    }

    fun updateGoogleCalendarSourceTag(sourceId: String, triggerResync: Boolean = true) {
        viewModelScope.launch {
            repository.updateCalendarSyncMetadata(
                userId = currentUserId,
                googleCalendarSourceId = sourceId
            ).onSuccess {
                if (triggerResync && !_googleCalendarToken.value.isNullOrBlank()) {
                    syncGoogleCalendar(
                        explicitToken = _googleCalendarToken.value,
                        assignedSourceIdOverride = sourceId,
                        updateExistingSourceTag = true
                    )
                }
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Could not update company tag")
            }
        }
    }

    fun onGoogleCalendarTokenReady(
        accessToken: String,
        assignedSourceId: String? = null,
        triggerSync: Boolean = true
    ) {
        _googleCalendarToken.value = accessToken
        viewModelScope.launch {
            if (!assignedSourceId.isNullOrBlank()) {
                repository.updateCalendarSyncMetadata(
                    userId = currentUserId,
                    googleCalendarSyncEnabled = true,
                    googleCalendarSourceId = assignedSourceId
                )
            }
            if (triggerSync) {
                syncGoogleCalendar(
                    explicitToken = accessToken,
                    assignedSourceIdOverride = assignedSourceId,
                    updateExistingSourceTag = !assignedSourceId.isNullOrBlank()
                )
            }
        }
    }

    fun disconnectGoogleCalendar() {
        viewModelScope.launch {
            _googleCalendarToken.value = null
            repository.updateCalendarSyncMetadata(
                userId = currentUserId,
                googleCalendarSyncEnabled = false
            ).onSuccess {
                _snackbarMessage.tryEmit("Disconnected Google Calendar two-way sync")
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to update sync setting")
            }
        }
    }

    fun syncGoogleCalendar(
        explicitToken: String? = null,
        assignedSourceIdOverride: String? = null,
        updateExistingSourceTag: Boolean = false,
        silent: Boolean = false
    ) {
        val token = explicitToken ?: _googleCalendarToken.value
        if (token.isNullOrBlank()) {
            if (!silent) {
                _snackbarMessage.tryEmit("Connect Google Calendar to sync your logged-in account.")
            }
            return
        }
        if (!syncInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            if (!silent) _isSyncingCalendar.value = true
            try {
                val settings = (uiState.value as? TutorUiState.Ready)?.data?.settings
                val sourceId = assignedSourceIdOverride
                    ?: settings?.googleCalendarSourceId
                    ?: GOOGLE_CALENDAR_SOURCE_ID
                val anchor = _selectedDateIst.value
                val windowStart = anchor.minusDays(7)
                val windowEnd = anchor.plusDays(60)
                val remoteEvents = googleCalendarApi.fetchPrimaryEvents(
                    accessToken = token,
                    startDateIst = windowStart,
                    endDateIst = windowEnd,
                    assignedSourceId = sourceId
                )
                val summary = repository.reconcileSyncedEvents(
                    userId = currentUserId,
                    origin = SyncOrigin.GOOGLE_CALENDAR,
                    incomingEvents = remoteEvents,
                    windowStartIst = windowStart,
                    windowEndIst = windowEnd,
                    defaultSourceId = sourceId,
                    updateExistingSourceTag = updateExistingSourceTag
                ).getOrThrow()

                val anyChanges = summary.addedCount > 0 || summary.updatedCount > 0 || summary.removedCount > 0
                if (anyChanges || settings?.googleCalendarSyncEnabled != true || settings.googleCalendarSourceId != sourceId) {
                    repository.updateCalendarSyncMetadata(
                        userId = currentUserId,
                        googleCalendarSyncEnabled = true,
                        googleCalendarSourceId = sourceId,
                        lastCalendarSyncAt = System.currentTimeMillis()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: CalendarApiException) {
                Log.w(TAG, "Google Calendar sync API error (${e.httpCode})", e)
                if (e.httpCode == 401) {
                    _googleCalendarToken.value = null
                    if (!silent) _snackbarMessage.tryEmit("Google Calendar session expired — tap Sync to reconnect.")
                } else if (!silent) {
                    _snackbarMessage.tryEmit(e.message)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Google Calendar sync failed", e)
                if (!silent) _snackbarMessage.tryEmit(e.localizedMessage ?: "Failed to sync Google Calendar")
            } finally {
                _isSyncingCalendar.value = false
                syncInFlight.set(false)
            }
        }
    }

    /**
     * Adds a new HTTPS iCal (.ics) calendar link tagged with a chosen company [sourceId]
     * and immediately syncs its events.
     */
    fun addCalendarLinkAndSync(label: String, rawUrl: String, sourceId: String) {
        val urlCheck = SecurityValidator.validateSecureCalendarUrl(rawUrl)
        if (!urlCheck.isValid) {
            _snackbarMessage.tryEmit(urlCheck.errorMessage ?: "Invalid HTTPS calendar link.")
            return
        }
        val cleanLabel = SecurityValidator.sanitizeSingleLineText(label, 60)
            .ifBlank { "Calendar Feed" }
        val workspace = (uiState.value as? TutorUiState.Ready)?.data ?: return
        val existingLinks = workspace.settings.effectiveCalendarLinks()
        if (existingLinks.size >= 12) {
            _snackbarMessage.tryEmit("Maximum 12 calendar links supported.")
            return
        }
        if (existingLinks.any { it.url.equals(urlCheck.normalizedUrl, ignoreCase = true) }) {
            _snackbarMessage.tryEmit("This calendar link is already connected.")
            return
        }

        val newLink = CalendarLinkConfig(
            id = "lnk_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            label = cleanLabel,
            url = urlCheck.normalizedUrl,
            sourceId = sourceId.ifBlank { GOOGLE_CALENDAR_SOURCE_ID },
            enabled = true
        )
        val updatedLinks = existingLinks + newLink

        viewModelScope.launch {
            _isSyncingCalendar.value = true
            val mutationEpoch = linkMutationVersion.incrementAndGet()
            try {
                val anchor = _selectedDateIst.value
                val windowStart = anchor.minusDays(7)
                val windowEnd = anchor.plusDays(90)

                // Immediately clear any stale/orphaned blocks from previously removed or disabled links
                val previousEnabledIds = existingLinks.filter { it.enabled }.map { it.id }.toSet()
                repository.removeOrphanedIcsBlocks(currentUserId, previousEnabledIds).getOrThrow()

                val parsedEvents = icsSyncService.fetchAndParseIcsUrl(
                    icsUrl = newLink.url,
                    windowStartIst = windowStart,
                    windowEndIst = windowEnd,
                    linkId = newLink.id,
                    assignedSourceId = newLink.sourceId
                )
                repository.updateCalendarSyncMetadata(
                    userId = currentUserId,
                    calendarLinks = updatedLinks,
                    calendarIcsUrl = updatedLinks.firstOrNull()?.url ?: "",
                    lastCalendarSyncAt = System.currentTimeMillis()
                ).getOrThrow()

                val summary = repository.reconcileSyncedEvents(
                    userId = currentUserId,
                    origin = SyncOrigin.ICS_LINK,
                    incomingEvents = parsedEvents,
                    windowStartIst = windowStart,
                    windowEndIst = windowEnd,
                    defaultSourceId = newLink.sourceId,
                    icsLinkIdFilter = newLink.id,
                    updateExistingSourceTag = true,
                    shouldAbort = { linkMutationVersion.get() != mutationEpoch }
                ).getOrThrow()

                // Guarantee no orphaned blocks remain after link list update
                val updatedEnabledIds = updatedLinks.filter { it.enabled }.map { it.id }.toSet()
                repository.removeOrphanedIcsBlocks(currentUserId, updatedEnabledIds)

                _snackbarMessage.tryEmit(
                    "Linked \"${newLink.label}\": ${summary.totalFetched} event${if (summary.totalFetched == 1) "" else "s"} synced"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Add calendar link sync failed", e)
                _snackbarMessage.tryEmit(e.localizedMessage ?: "Failed to fetch calendar from link")
            } finally {
                _isSyncingCalendar.value = false
            }
        }
    }

    fun removeCalendarLink(linkId: String) {
        val workspace = (uiState.value as? TutorUiState.Ready)?.data ?: return
        val remaining = workspace.settings.effectiveCalendarLinks().filterNot { it.id == linkId }
        val enabledRemainingIds = remaining.filter { it.enabled }.map { it.id }.toSet()
        viewModelScope.launch {
            _isSyncingCalendar.value = true
            // Bump epoch first so any in-flight foreground sync cannot resurrect removed blocks
            linkMutationVersion.incrementAndGet()
            try {
                repository.updateCalendarSyncMetadata(
                    userId = currentUserId,
                    calendarLinks = remaining,
                    calendarIcsUrl = remaining.firstOrNull()?.url ?: ""
                ).getOrThrow()
                val removedCount = repository.removeOrphanedIcsBlocks(
                    userId = currentUserId,
                    activeLinkIds = enabledRemainingIds
                ).getOrThrow()
                val msg = if (removedCount > 0) {
                    "Calendar link removed · $removedCount blocked event${if (removedCount == 1) "" else "s"} cleared"
                } else {
                    "Calendar link removed"
                }
                _snackbarMessage.tryEmit(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessage.tryEmit(e.localizedMessage ?: "Could not remove calendar link")
            } finally {
                _isSyncingCalendar.value = false
            }
        }
    }

    fun toggleCalendarLink(linkId: String, enabled: Boolean) {
        val workspace = (uiState.value as? TutorUiState.Ready)?.data ?: return
        val updated = workspace.settings.effectiveCalendarLinks().map {
            if (it.id == linkId) it.copy(enabled = enabled) else it
        }
        val activeIds = updated.filter { it.enabled }.map { it.id }.toSet()
        viewModelScope.launch {
            _isSyncingCalendar.value = true
            linkMutationVersion.incrementAndGet()
            try {
                repository.updateCalendarSyncMetadata(
                    userId = currentUserId,
                    calendarLinks = updated
                ).getOrThrow()
                val removedCount = repository.removeOrphanedIcsBlocks(
                    userId = currentUserId,
                    activeLinkIds = activeIds
                ).getOrThrow()
                if (!enabled) {
                    val msg = if (removedCount > 0) {
                        "Link paused · $removedCount blocked event${if (removedCount == 1) "" else "s"} cleared"
                    } else {
                        "Calendar link paused"
                    }
                    _snackbarMessage.tryEmit(msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarMessage.tryEmit(e.localizedMessage ?: "Could not update calendar link")
            } finally {
                _isSyncingCalendar.value = false
            }
            if (enabled) {
                syncAllCalendars(silent = false)
            }
        }
    }

    fun updateCalendarLinkSourceTag(linkId: String, newSourceId: String) {
        val workspace = (uiState.value as? TutorUiState.Ready)?.data ?: return
        val updated = workspace.settings.effectiveCalendarLinks().map {
            if (it.id == linkId) it.copy(sourceId = newSourceId) else it
        }
        viewModelScope.launch {
            linkMutationVersion.incrementAndGet()
            repository.updateCalendarSyncMetadata(
                userId = currentUserId,
                calendarLinks = updated
            ).onSuccess {
                syncAllCalendars(silent = false, forceUpdateSourceTags = true)
            }
        }
    }

    /**
     * Syncs Google Calendar (if authorized) and every enabled iCal (.ics) link in parallel.
     * Completely silent on success (no popup flash like "3 updated, 5 removed"); updates Firestore
     * metadata only when actual changes occur so the screen never flickers.
     */
    fun syncAllCalendars(
        silent: Boolean = true,
        forceUpdateSourceTags: Boolean = false,
        isPullToRefresh: Boolean = false
    ) {
        val workspace = (uiState.value as? TutorUiState.Ready)?.data ?: return
        val settings = workspace.settings
        val token = _googleCalendarToken.value
        val activeLinks = settings.effectiveCalendarLinks().filter { it.enabled }
        val activeLinkIds = activeLinks.map { it.id }.toSet()
        val hasGoogle = settings.googleCalendarSyncEnabled && !token.isNullOrBlank()
        val hasOrphanIcsBlocks = workspace.blocks.any { block ->
            com.example.data.IcsLinkMatcher.isOrphanedIcsBlock(
                syncOrigin = block.syncOrigin.name,
                externalEventId = block.externalEventId,
                activeLinkIds = activeLinkIds
            )
        }

        if (!hasGoogle && activeLinks.isEmpty() && !hasOrphanIcsBlocks) {
            if (!silent && !isPullToRefresh) {
                _snackbarMessage.tryEmit("Connect Google Calendar or add a calendar link first.")
            }
            return
        }
        if (!syncInFlight.compareAndSet(false, true)) return

        val syncEpoch = linkMutationVersion.get()

        viewModelScope.launch {
            if (isPullToRefresh) {
                _isPullRefreshing.value = true
            } else if (!silent) {
                _isSyncingCalendar.value = true
            }
            try {
                // Purge any orphaned ICS blocks from previously removed or disabled links first
                val orphansRemoved = if (linkMutationVersion.get() == syncEpoch) {
                    repository.removeOrphanedIcsBlocks(currentUserId, activeLinkIds).getOrDefault(0)
                } else {
                    0
                }

                val anchor = _selectedDateIst.value
                val windowStart = anchor.minusDays(7)
                val windowEndGoogle = anchor.plusDays(60)
                val windowEndIcs = anchor.plusDays(90)

                data class FeedOutcome(
                    val fetched: Int = 0,
                    val added: Int = 0,
                    val updated: Int = 0,
                    val removed: Int = 0,
                    val error: String? = null
                )

                val outcomes = coroutineScope {
                    val jobs = mutableListOf<kotlinx.coroutines.Deferred<FeedOutcome>>()

                    if (hasGoogle && token != null) {
                        jobs.add(
                            async(Dispatchers.IO) {
                                try {
                                    val remoteEvents = googleCalendarApi.fetchPrimaryEvents(
                                        accessToken = token,
                                        startDateIst = windowStart,
                                        endDateIst = windowEndGoogle,
                                        assignedSourceId = settings.googleCalendarSourceId
                                    )
                                    val summary = repository.reconcileSyncedEvents(
                                        userId = currentUserId,
                                        origin = SyncOrigin.GOOGLE_CALENDAR,
                                        incomingEvents = remoteEvents,
                                        windowStartIst = windowStart,
                                        windowEndIst = windowEndGoogle,
                                        defaultSourceId = settings.googleCalendarSourceId,
                                        updateExistingSourceTag = forceUpdateSourceTags,
                                        shouldAbort = { linkMutationVersion.get() != syncEpoch }
                                    ).getOrThrow()
                                    FeedOutcome(
                                        fetched = summary.totalFetched,
                                        added = summary.addedCount,
                                        updated = summary.updatedCount,
                                        removed = summary.removedCount
                                    )
                                } catch (e: CalendarApiException) {
                                    if (e.httpCode == 401) _googleCalendarToken.value = null
                                    FeedOutcome(error = e.message)
                                } catch (e: Exception) {
                                    FeedOutcome(error = e.localizedMessage)
                                }
                            }
                        )
                    }

                    for (link in activeLinks) {
                        jobs.add(
                            async(Dispatchers.IO) {
                                try {
                                    val parsed = icsSyncService.fetchAndParseIcsUrl(
                                        icsUrl = link.url,
                                        windowStartIst = windowStart,
                                        windowEndIst = windowEndIcs,
                                        linkId = link.id,
                                        assignedSourceId = link.sourceId
                                    )
                                    if (linkMutationVersion.get() != syncEpoch) {
                                        return@async FeedOutcome()
                                    }
                                    val summary = repository.reconcileSyncedEvents(
                                        userId = currentUserId,
                                        origin = SyncOrigin.ICS_LINK,
                                        incomingEvents = parsed,
                                        windowStartIst = windowStart,
                                        windowEndIst = windowEndIcs,
                                        defaultSourceId = link.sourceId,
                                        icsLinkIdFilter = link.id,
                                        updateExistingSourceTag = forceUpdateSourceTags,
                                        shouldAbort = { linkMutationVersion.get() != syncEpoch }
                                    ).getOrThrow()
                                    FeedOutcome(
                                        fetched = summary.totalFetched,
                                        added = summary.addedCount,
                                        updated = summary.updatedCount,
                                        removed = summary.removedCount
                                    )
                                } catch (e: Exception) {
                                    Log.w(TAG, "Link sync failed for ${link.label}", e)
                                    FeedOutcome(error = "${link.label}: ${e.localizedMessage ?: "sync failed"}")
                                }
                            }
                        )
                    }
                    jobs.awaitAll()
                }

                val totalFetched = outcomes.sumOf { it.fetched }
                val totalChanges = orphansRemoved + outcomes.sumOf { it.added + it.updated + it.removed }
                val firstError = outcomes.firstNotNullOfOrNull { it.error }

                // Only write sync timestamp when events actually changed — avoids screen recomposition flicker!
                if (totalChanges > 0 && linkMutationVersion.get() == syncEpoch) {
                    repository.updateCalendarSyncMetadata(
                        userId = currentUserId,
                        lastCalendarSyncAt = System.currentTimeMillis()
                    )
                }

                // Never pop up "3 updated, 5 removed" banners; only report an error on explicit user action
                if (!silent && firstError != null && totalFetched == 0) {
                    _snackbarMessage.tryEmit(firstError)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isSyncingCalendar.value = false
                _isPullRefreshing.value = false
                syncInFlight.set(false)
            }
        }
    }

    /**
     * Saves a blocked session to Firestore AND writes changes back to Google Calendar when two-way sync is active.
     */
    fun saveBlock(block: ScheduleBlock) {
        viewModelScope.launch {
            _isSaving.value = true
            val workspace = (uiState.value as? TutorUiState.Ready)?.data
            val sourceName = workspace?.sources?.firstOrNull { it.id == block.sourceId }?.name
            val token = _googleCalendarToken.value
            val shouldWriteToGoogle = !token.isNullOrBlank() &&
                (workspace?.settings?.googleCalendarSyncEnabled == true || block.isGoogleCalendarBacked)

            // All manual and synced events count under Blocked
            var blockToSave = block.copy(blockKind = BlockKind.COMPANY_BLOCK)
            var calendarWriteNote: String? = null

            if (shouldWriteToGoogle && token != null) {
                try {
                    val existingGoogleId = blockToSave.externalEventId?.takeIf { it.isNotBlank() }
                    if (blockToSave.isGoogleCalendarBacked && existingGoogleId != null) {
                        googleCalendarApi.updateEvent(
                            accessToken = token,
                            googleEventId = existingGoogleId,
                            block = blockToSave,
                            sourceName = sourceName
                        )
                        calendarWriteNote = " & synced to Google Calendar"
                    } else if (blockToSave.externalEventId == null) {
                        val createdGoogleId = googleCalendarApi.createEvent(
                            accessToken = token,
                            block = blockToSave,
                            sourceName = sourceName
                        )
                        blockToSave = blockToSave.copy(externalEventId = createdGoogleId)
                        calendarWriteNote = " & added to Google Calendar"
                    }
                } catch (e: CalendarApiException) {
                    Log.w(TAG, "Google Calendar write-back failed (${e.httpCode})", e)
                    if (e.httpCode == 401) _googleCalendarToken.value = null
                    calendarWriteNote = " (saved in app; Google Calendar write failed)"
                } catch (e: Exception) {
                    Log.w(TAG, "Google Calendar write-back failed", e)
                    calendarWriteNote = " (saved in app; Google Calendar offline)"
                }
            }

            val result = if (blockToSave.id.isBlank()) {
                repository.addBlock(currentUserId, blockToSave).map { Unit }
            } else {
                repository.updateBlock(currentUserId, blockToSave)
            }
            _isSaving.value = false
            result.onSuccess {
                _blockEditor.value = null
                val suffix = if (blockToSave.recurrenceType == RecurrenceType.WEEKLY) " (weekly)" else ""
                _snackbarMessage.tryEmit("Blocked session saved$suffix${calendarWriteNote ?: ""}")
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to save blocked session")
            }
        }
    }

    fun deleteBlock(blockId: String) {
        viewModelScope.launch {
            _isSaving.value = true
            val workspace = (uiState.value as? TutorUiState.Ready)?.data
            val targetBlock = workspace?.blocks?.firstOrNull { it.id == blockId }
            val token = _googleCalendarToken.value
            var calendarDeleteNote = ""

            val deleteGoogleId = targetBlock?.externalEventId?.takeIf { it.isNotBlank() }
            if (targetBlock != null && targetBlock.isGoogleCalendarBacked && deleteGoogleId != null && !token.isNullOrBlank()) {
                try {
                    googleCalendarApi.deleteEvent(token, deleteGoogleId)
                    calendarDeleteNote = " & removed from Google Calendar"
                } catch (e: CalendarApiException) {
                    Log.w(TAG, "Google Calendar delete failed (${e.httpCode})", e)
                    if (e.httpCode == 401) _googleCalendarToken.value = null
                    calendarDeleteNote = " (removed in app; Google Calendar delete failed)"
                } catch (e: Exception) {
                    Log.w(TAG, "Google Calendar delete failed", e)
                }
            }

            val result = repository.deleteBlock(currentUserId, blockId)
            _isSaving.value = false
            result.onSuccess {
                _blockEditor.value = null
                _snackbarMessage.tryEmit("Blocked session removed$calendarDeleteNote")
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to delete block")
            }
        }
    }

    fun saveSettings(updatedSettings: TutorSettings, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveSettings(currentUserId, updatedSettings)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessage.tryEmit("Settings saved")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to save settings")
            }
        }
    }

    fun addSource(name: String, colorHex: String, sortOrder: Int, onAdded: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addSource(currentUserId, name, colorHex, sortOrder)
            _isSaving.value = false
            result.onSuccess { newId ->
                _snackbarMessage.tryEmit("Added company tag \"$name\"")
                onAdded(newId)
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to add company tag")
            }
        }
    }

    fun updateSource(sourceId: String, name: String, colorHex: String, sortOrder: Int) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateSource(currentUserId, sourceId, name, colorHex, sortOrder)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessage.tryEmit("Updated company tag \"$name\"")
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to update company tag")
            }
        }
    }

    fun deleteSource(sourceId: String, sourceName: String) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteSource(currentUserId, sourceId)
            _isSaving.value = false
            result.onSuccess {
                if ((_filter.value as? ScheduleFilter.BySource)?.sourceId == sourceId) {
                    _filter.value = ScheduleFilter.All
                }
                _snackbarMessage.tryEmit("Removed company tag \"$sourceName\"")
            }.onFailure { err ->
                _snackbarMessage.tryEmit(err.localizedMessage ?: "Failed to delete company tag")
            }
        }
    }

    fun notifyMessage(message: String) {
        _snackbarMessage.tryEmit(message)
    }

    private companion object {
        const val TAG = "TutorCalendarVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
