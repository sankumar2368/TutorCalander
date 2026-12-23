package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AppThemeId
import com.example.model.CalendarLinkConfig
import com.example.model.DayWorkingHours
import com.example.model.GOOGLE_CALENDAR_SOURCE_ID
import com.example.model.PRIMARY_TIME_ZONE_ID
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleBlockDto
import com.example.model.ScheduleSource
import com.example.model.SyncOrigin
import com.example.model.TutorSettings
import com.example.model.WorkingHourSegment
import com.example.security.SecurityValidator
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class CalendarSyncSummary(
    val addedCount: Int,
    val updatedCount: Int,
    val removedCount: Int,
    val totalFetched: Int,
    val addedBlocks: List<ScheduleBlock> = emptyList()
)

/**
 * Matches synced iCal (.ics) block IDs back to their owning [CalendarLinkConfig.id].
 * Handles both namespaced IDs ("ics:<linkId>:<uid>") and legacy single-link IDs ("ics:<uid>").
 */
object IcsLinkMatcher {
    private const val ICS_PREFIX = "ics:"
    const val LEGACY_LINK_ID = "legacy_ics"

    fun extractOwnerLinkId(externalEventId: String?): String? {
        val raw = externalEventId?.trim().orEmpty()
        if (!raw.startsWith(ICS_PREFIX, ignoreCase = true)) return null
        val remainder = raw.substring(ICS_PREFIX.length)
        if (remainder.isBlank()) return null
        val separatorIdx = remainder.indexOf(':')
        return when {
            separatorIdx > 0 -> remainder.substring(0, separatorIdx).trim().ifBlank { null }
            separatorIdx == 0 -> null
            else -> LEGACY_LINK_ID
        }
    }

    fun matchesLink(externalEventId: String?, linkId: String): Boolean {
        if (linkId.isBlank()) return false
        val owner = extractOwnerLinkId(externalEventId) ?: return false
        return owner.equals(linkId.trim(), ignoreCase = true)
    }

    fun isOrphanedIcsBlock(
        syncOrigin: String?,
        externalEventId: String?,
        activeLinkIds: Set<String>
    ): Boolean {
        val normalizedOrigin = syncOrigin?.trim().orEmpty()
        val rawExt = externalEventId?.trim().orEmpty()
        val isIcsBlock = normalizedOrigin.equals(SyncOrigin.ICS_LINK.name, ignoreCase = true) ||
            rawExt.startsWith(ICS_PREFIX, ignoreCase = true)
        if (!isIcsBlock) return false
        if (activeLinkIds.isEmpty()) return true
        val owner = extractOwnerLinkId(rawExt) ?: return true
        return activeLinkIds.none { it.equals(owner, ignoreCase = true) }
    }
}

class TutorCalendarRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    private fun settingsDocRef(userId: String) =
        db.collection("users").document(userId).collection("settings").document("profile")

    private fun sourcesColRef(userId: String) =
        db.collection("users").document(userId).collection("sources")

    private fun blocksColRef(userId: String) =
        db.collection("users").document(userId).collection("blocks")

    fun observeSettings(userId: String): Flow<TutorSettings> = flow {
        requireUserId(userId)
        val path = "users/$userId/settings/profile"
        emitAll(
            settingsDocRef(userId)
                .snapshots()
                .map { snapshot -> parseSettingsSnapshot(snapshot, userId) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeSources(userId: String): Flow<List<ScheduleSource>> = flow {
        requireUserId(userId)
        val path = "users/$userId/sources"
        emitAll(
            sourcesColRef(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScheduleSource::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<ScheduleSource> { it.sortOrder }.thenBy { it.name.lowercase() })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBlocks(userId: String): Flow<List<ScheduleBlock>> = flow {
        requireUserId(userId)
        val path = "users/$userId/blocks"
        emitAll(
            blocksColRef(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScheduleBlockDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureInitialSeed(userId: String): Result<Unit> {
        val settingsPath = "users/$userId/settings/profile"
        return try {
            val uid = requireUserId(userId)
            val existingSettings = settingsDocRef(uid).get().await()
            if (!existingSettings.exists()) {
                val defaultSettings = TutorSettings(userId = uid, seededDefaults = true)
                val existingSources = sourcesColRef(uid).get().await()
                val batch = db.batch()
                if (existingSources.isEmpty) {
                    ScheduleSource.DEFAULT_STARTER_SOURCES.forEach { starter ->
                        val srcRef = sourcesColRef(uid).document(starter.slug)
                        batch.set(
                            srcRef,
                            mapOf(
                                "userId" to uid,
                                "name" to starter.name,
                                "colorHex" to starter.colorHex,
                                "sortOrder" to starter.sortOrder,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.set(
                    settingsDocRef(uid),
                    buildSettingsCreateMap(uid, defaultSettings)
                )
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, settingsPath)
            Result.failure(e)
        }
    }

    suspend fun ensureSourceExistsOrDefault(userId: String, requestedSourceId: String): Result<String> {
        val path = "users/$userId/sources"
        return try {
            val uid = requireUserId(userId)
            val targetId = requestedSourceId.trim().ifBlank { GOOGLE_CALENDAR_SOURCE_ID }
            val requestedSnap = sourcesColRef(uid).document(targetId).get().await()
            if (requestedSnap.exists()) {
                return Result.success(targetId)
            }
            val fallbackRef = sourcesColRef(uid).document(GOOGLE_CALENDAR_SOURCE_ID)
            val fallbackSnap = fallbackRef.get().await()
            if (!fallbackSnap.exists()) {
                fallbackRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to "Google Calendar",
                        "colorHex" to "#16A34A",
                        "sortOrder" to 7,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(GOOGLE_CALENDAR_SOURCE_ID)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(userId: String, settings: TutorSettings): Result<Unit> {
        val path = "users/$userId/settings/profile"
        return try {
            val uid = requireUserId(userId)
            val cleanSelected = settings.selectedTimeZoneIds
                .filter { it.isNotBlank() && it != PRIMARY_TIME_ZONE_ID && it.length <= 64 }
                .distinct()
                .take(24)
            val cleanCustom = settings.customTimeZoneIds
                .filter { it.isNotBlank() && it != PRIMARY_TIME_ZONE_ID && it.length <= 64 }
                .distinct()
                .take(32)
            val whMap = buildWorkingHoursMap(settings.workingHours)
            val cleanIcsUrl = sanitizeHttpsOrEmpty(settings.calendarIcsUrl)
            val cleanLinks = buildCalendarLinksList(settings.calendarLinks)
            val cleanGoogleSourceId = settings.googleCalendarSourceId.trim().ifBlank { GOOGLE_CALENDAR_SOURCE_ID }.take(128)
            val cleanLeadMin = settings.reminderMinutesBefore.coerceIn(1, 180)
            val cleanToneUri = settings.reminderToneUri.trim().take(512)
            val cleanToneTitle = SecurityValidator.sanitizeSingleLineText(settings.reminderToneTitle, 80)
                .ifBlank { "Default Notification" }
            val cleanAlarmLeadMin = settings.alarmMinutesBefore.coerceIn(1, 180)
            val cleanAlarmToneUri = settings.alarmToneUri.trim().take(512)
            val cleanAlarmToneTitle = SecurityValidator.sanitizeSingleLineText(settings.alarmToneTitle, 80)
                .ifBlank { "Default Alarm" }

            val docRef = settingsDocRef(uid)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(
                    mapOf(
                        "selectedTimeZoneIds" to cleanSelected,
                        "customTimeZoneIds" to cleanCustom,
                        "workingHours" to whMap,
                        "googleCalendarSyncEnabled" to settings.googleCalendarSyncEnabled,
                        "googleCalendarSourceId" to cleanGoogleSourceId,
                        "calendarIcsUrl" to cleanIcsUrl,
                        "calendarLinks" to cleanLinks,
                        "lastCalendarSyncAt" to settings.lastCalendarSyncAt.coerceAtLeast(0L),
                        "themeId" to settings.themeId.name,
                        "reminderEnabled" to settings.reminderEnabled,
                        "reminderMinutesBefore" to cleanLeadMin,
                        "reminderToneUri" to cleanToneUri,
                        "reminderToneTitle" to cleanToneTitle,
                        "alarmEnabled" to settings.alarmEnabled,
                        "alarmMinutesBefore" to cleanAlarmLeadMin,
                        "alarmToneUri" to cleanAlarmToneUri,
                        "alarmToneTitle" to cleanAlarmToneTitle,
                        "autoRefreshEnabled" to settings.autoRefreshEnabled,
                        "autoUpdateEnabled" to settings.autoUpdateEnabled,
                        "weekStartDay" to settings.weekStartDay.name,
                        "tutorialCompleted" to settings.tutorialCompleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    buildSettingsCreateMap(
                        uid,
                        settings.copy(
                            userId = uid,
                            primaryTimeZoneId = PRIMARY_TIME_ZONE_ID,
                            selectedTimeZoneIds = cleanSelected,
                            customTimeZoneIds = cleanCustom,
                            googleCalendarSourceId = cleanGoogleSourceId,
                            calendarIcsUrl = cleanIcsUrl,
                            reminderMinutesBefore = cleanLeadMin,
                            reminderToneUri = cleanToneUri,
                            reminderToneTitle = cleanToneTitle,
                            alarmMinutesBefore = cleanAlarmLeadMin,
                            alarmToneUri = cleanAlarmToneUri,
                            alarmToneTitle = cleanAlarmToneTitle,
                            seededDefaults = true
                        )
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun patchSettings(userId: String, fields: Map<String, Any>): Result<Unit> {
        val path = "users/$userId/settings/profile"
        return try {
            val uid = requireUserId(userId)
            val docRef = settingsDocRef(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                ensureInitialSeed(uid).getOrThrow()
            }
            val payload = fields.toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCalendarSyncMetadata(
        userId: String,
        googleCalendarSyncEnabled: Boolean? = null,
        googleCalendarSourceId: String? = null,
        calendarIcsUrl: String? = null,
        calendarLinks: List<CalendarLinkConfig>? = null,
        lastCalendarSyncAt: Long? = null
    ): Result<Unit> {
        val updates = mutableMapOf<String, Any>()
        if (googleCalendarSyncEnabled != null) {
            updates["googleCalendarSyncEnabled"] = googleCalendarSyncEnabled
        }
        if (googleCalendarSourceId != null) {
            updates["googleCalendarSourceId"] = googleCalendarSourceId.trim()
                .ifBlank { GOOGLE_CALENDAR_SOURCE_ID }
                .take(128)
        }
        if (calendarIcsUrl != null) {
            updates["calendarIcsUrl"] = sanitizeHttpsOrEmpty(calendarIcsUrl)
        }
        if (calendarLinks != null) {
            updates["calendarLinks"] = buildCalendarLinksList(calendarLinks)
        }
        if (lastCalendarSyncAt != null) {
            updates["lastCalendarSyncAt"] = lastCalendarSyncAt.coerceAtLeast(0L)
        }
        return patchSettings(userId, updates)
    }

    /**
     * Reconciles externally fetched events (Google Calendar API or multi-link iCal .ics feeds) into Firestore.
     * Supports per-calendar company tagging ([defaultSourceId]), scoped link matching ([icsLinkIdFilter] /
     * [externalIdPrefixFilter]), and cancellation checks ([shouldAbort]) so stale syncs cannot restore deleted links.
     */
    suspend fun reconcileSyncedEvents(
        userId: String,
        origin: SyncOrigin,
        incomingEvents: List<ScheduleBlock>,
        windowStartIst: LocalDate,
        windowEndIst: LocalDate,
        defaultSourceId: String = GOOGLE_CALENDAR_SOURCE_ID,
        externalIdPrefixFilter: String? = null,
        icsLinkIdFilter: String? = null,
        updateExistingSourceTag: Boolean = false,
        shouldAbort: () -> Boolean = { false }
    ): Result<CalendarSyncSummary> {
        val path = "users/$userId/blocks"
        return try {
            val uid = requireUserId(userId)
            val verifiedDefaultSourceId = ensureSourceExistsOrDefault(uid, defaultSourceId).getOrThrow()

            // Verify any per-event sourceIds exist in user's sources collection
            val validSourceIds = sourcesColRef(uid).get().await().documents.map { it.id }.toSet()

            val existingSnap = blocksColRef(uid).get().await()
            val existingBlocks = existingSnap.toObjects(
                ScheduleBlockDto::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).map { it.toDomain() }

            val existingByExternalId = existingBlocks
                .mapNotNull { blk -> blk.externalEventId?.takeIf { it.isNotBlank() }?.let { it to blk } }
                .toMap()

            val seenExternalIds = mutableSetOf<String>()
            val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
            val addedBlocksList = mutableListOf<ScheduleBlock>()
            var added = 0
            var updated = 0
            var removed = 0

            for (incoming in incomingEvents) {
                val extId = incoming.externalEventId?.takeIf { it.isNotBlank() } ?: continue
                if (!seenExternalIds.add(extId)) continue

                val resolvedSource = incoming.sourceId.takeIf { it in validSourceIds }
                    ?: verifiedDefaultSourceId

                val existing = existingByExternalId[extId]
                if (existing != null) {
                    val mergedSource = if (updateExistingSourceTag) {
                        resolvedSource
                    } else {
                        existing.sourceId.takeIf { it in validSourceIds } ?: resolvedSource
                    }
                    val merged = incoming.copy(
                        id = existing.id,
                        sourceId = mergedSource,
                        blockKind = existing.blockKind,
                        syncOrigin = existing.syncOrigin,
                        studentTimeZoneId = existing.studentTimeZoneId,
                        excludedDatesIso = existing.excludedDatesIso
                    )
                    val changed = existing.title != merged.title ||
                        existing.sourceId != merged.sourceId ||
                        existing.dateIso != merged.dateIso ||
                        existing.startDateIso != merged.startDateIso ||
                        existing.endDateIso != merged.endDateIso ||
                        existing.daysOfWeek != merged.daysOfWeek ||
                        existing.startMinuteIst != merged.startMinuteIst ||
                        existing.endMinuteIst != merged.endMinuteIst ||
                        existing.notes != merged.notes
                    if (changed) {
                        val ref = blocksColRef(uid).document(existing.id)
                        val updateMap = buildBlockWriteMap(uid, merged, isCreate = false)
                        ops.add { batch -> batch.update(ref, updateMap) }
                        updated++
                    }
                } else {
                    val ref = blocksColRef(uid).document()
                    val createBlock = incoming.copy(
                        id = ref.id,
                        sourceId = resolvedSource,
                        syncOrigin = origin
                    )
                    val createMap = buildBlockWriteMap(uid, createBlock, isCreate = true)
                    ops.add { batch -> batch.set(ref, createMap) }
                    addedBlocksList.add(createBlock)
                    added++
                }
            }

            // Remove stale blocks from this same origin (and optional link owner) deleted remotely
            for (existing in existingBlocks) {
                if (existing.syncOrigin != origin) continue
                val extId = existing.externalEventId ?: continue
                if (icsLinkIdFilter != null && !IcsLinkMatcher.matchesLink(extId, icsLinkIdFilter)) continue
                if (icsLinkIdFilter == null && externalIdPrefixFilter != null && !extId.startsWith(externalIdPrefixFilter)) continue
                if (extId in seenExternalIds) continue

                val inSyncedWindow = when (existing.recurrenceType) {
                    RecurrenceType.SINGLE -> {
                        val d = existing.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        d != null && !d.isBefore(windowStartIst) && !d.isAfter(windowEndIst)
                    }
                    RecurrenceType.WEEKLY -> origin == SyncOrigin.ICS_LINK
                }
                if (inSyncedWindow) {
                    val ref = blocksColRef(uid).document(existing.id)
                    ops.add { batch -> batch.delete(ref) }
                    removed++
                }
            }

            if (shouldAbort()) {
                return Result.success(CalendarSyncSummary(0, 0, 0, totalFetched = 0))
            }

            ops.chunked(400).forEach { chunk ->
                if (shouldAbort()) {
                    return Result.success(CalendarSyncSummary(0, 0, 0, totalFetched = 0))
                }
                val batch = db.batch()
                chunk.forEach { applyOp -> applyOp(batch) }
                batch.commit().await()
            }

            Result.success(
                CalendarSyncSummary(
                    addedCount = added,
                    updatedCount = updated,
                    removedCount = removed,
                    totalFetched = incomingEvents.size,
                    addedBlocks = addedBlocksList
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * One-shot snapshot fetch of settings, sources, and blocks for background sync & reminder scheduling.
     */
    suspend fun fetchWorkspaceSnapshot(
        userId: String
    ): Result<Triple<TutorSettings, List<ScheduleSource>, List<ScheduleBlock>>> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val settingsSnap = settingsDocRef(uid).get().await()
            val settings = parseSettingsSnapshot(settingsSnap, uid)

            val sourcesSnap = sourcesColRef(uid).get().await()
            val sources = sourcesSnap.toObjects(
                ScheduleSource::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(compareBy<ScheduleSource> { it.sortOrder }.thenBy { it.name.lowercase() })

            val blocksSnap = blocksColRef(uid).get().await()
            val blocks = blocksSnap.toObjects(
                ScheduleBlockDto::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).map { it.toDomain() }

            Result.success(Triple(settings, sources, blocks))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun removeBlocksForIcsLink(userId: String, linkId: String): Result<Int> {
        val path = "users/$userId/blocks"
        return try {
            val uid = requireUserId(userId)
            val snap = blocksColRef(uid).get().await()
            val toDelete = snap.documents.filter { doc ->
                val ext = doc.getString("externalEventId")
                IcsLinkMatcher.matchesLink(ext, linkId)
            }
            toDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(toDelete.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Immediately removes every ICS_LINK block (across all dates, past & future) whose owning
     * link ID is not present in [activeLinkIds]. Never touches Google Calendar or manual blocks.
     */
    suspend fun removeOrphanedIcsBlocks(userId: String, activeLinkIds: Set<String>): Result<Int> {
        val path = "users/$userId/blocks"
        return try {
            val uid = requireUserId(userId)
            val snap = blocksColRef(uid).get().await()
            val toDelete = snap.documents.filter { doc ->
                val syncOrigin = doc.getString("syncOrigin")
                val ext = doc.getString("externalEventId")
                IcsLinkMatcher.isOrphanedIcsBlock(syncOrigin, ext, activeLinkIds)
            }
            toDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(toDelete.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addSource(
        userId: String,
        name: String,
        colorHex: String,
        sortOrder: Int
    ): Result<String> {
        var path = "users/$userId/sources"
        return try {
            val uid = requireUserId(userId)
            val trimmed = SecurityValidator.sanitizeSingleLineText(name, 60)
            require(trimmed.length in 1..60) { "Source name must be 1–60 characters." }
            val normalizedHex = normalizeHex(colorHex)
            val docRef = sourcesColRef(uid).document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to trimmed,
                    "colorHex" to normalizedHex,
                    "sortOrder" to sortOrder.coerceIn(0, 10000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSource(
        userId: String,
        sourceId: String,
        name: String,
        colorHex: String,
        sortOrder: Int
    ): Result<Unit> {
        val path = "users/$userId/sources/$sourceId"
        return try {
            val uid = requireUserId(userId)
            require(sourceId.isNotBlank()) { "Source ID is required." }
            val trimmed = SecurityValidator.sanitizeSingleLineText(name, 60)
            require(trimmed.length in 1..60) { "Source name must be 1–60 characters." }
            sourcesColRef(uid).document(sourceId).update(
                mapOf(
                    "name" to trimmed,
                    "colorHex" to normalizeHex(colorHex),
                    "sortOrder" to sortOrder.coerceIn(0, 10000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSource(userId: String, sourceId: String): Result<Unit> {
        val path = "users/$userId/sources/$sourceId"
        return try {
            val uid = requireUserId(userId)
            require(sourceId.isNotBlank()) { "Source ID is required." }
            sourcesColRef(uid).document(sourceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addBlock(userId: String, block: ScheduleBlock): Result<String> {
        var path = "users/$userId/blocks"
        return try {
            val uid = requireUserId(userId)
            validateBlockInputs(block)
            val docRef = blocksColRef(uid).document()
            path = docRef.path
            val payload = buildBlockWriteMap(uid, block, isCreate = true)
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBlock(userId: String, block: ScheduleBlock): Result<Unit> {
        val path = "users/$userId/blocks/${block.id}"
        return try {
            val uid = requireUserId(userId)
            require(block.id.isNotBlank()) { "Block ID is required for update." }
            validateBlockInputs(block)
            val payload = buildBlockWriteMap(uid, block, isCreate = false)
            blocksColRef(uid).document(block.id).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBlock(userId: String, blockId: String): Result<Unit> {
        val path = "users/$userId/blocks/$blockId"
        return try {
            val uid = requireUserId(userId)
            require(blockId.isNotBlank()) { "Block ID is required." }
            blocksColRef(uid).document(blockId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Cancels only a single occurrence of a manual recurring weekly block by recording
     * [occurrenceDateIst] in its [ScheduleBlock.excludedDatesIso] list.
     */
    suspend fun cancelSingleOccurrenceOfWeeklyBlock(
        userId: String,
        weeklyBlock: ScheduleBlock,
        occurrenceDateIst: LocalDate
    ): Result<Unit> {
        val path = "users/$userId/blocks/${weeklyBlock.id}"
        return try {
            val uid = requireUserId(userId)
            require(weeklyBlock.id.isNotBlank()) { "Block ID is required." }
            val updatedExcluded = (weeklyBlock.excludedDatesIso + occurrenceDateIst.toString())
                .distinct()
                .sorted()
                .takeLast(120)
            blocksColRef(uid).document(weeklyBlock.id).update(
                mapOf(
                    "excludedDatesIso" to updatedExcluded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Cancels a manual recurring weekly series from [fromDateIst] onward.
     * Preserves past classes before [fromDateIst] for accurate stats; deletes the series if no past classes remain.
     */
    suspend fun cancelUpcomingWeeklySeriesFromDate(
        userId: String,
        weeklyBlock: ScheduleBlock,
        fromDateIst: LocalDate
    ): Result<Unit> {
        val path = "users/$userId/blocks/${weeklyBlock.id}"
        return try {
            val uid = requireUserId(userId)
            require(weeklyBlock.id.isNotBlank()) { "Block ID is required." }
            val seriesStart = weeklyBlock.startDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (seriesStart != null && fromDateIst.isAfter(seriesStart)) {
                val cutoff = fromDateIst.minusDays(1).toString()
                blocksColRef(uid).document(weeklyBlock.id).update(
                    mapOf(
                        "endDateIso" to cutoff,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                blocksColRef(uid).document(weeklyBlock.id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically reschedules ONLY ONE class of a manual recurring weekly block:
     * excludes [occurrenceDateIst] from [originalWeekly] and creates [rescheduledSingle] in a single WriteBatch.
     */
    suspend fun rescheduleSingleOccurrenceOfWeeklyBlock(
        userId: String,
        originalWeekly: ScheduleBlock,
        occurrenceDateIst: LocalDate,
        rescheduledSingle: ScheduleBlock
    ): Result<String> {
        val path = "users/$userId/blocks/${originalWeekly.id}"
        return try {
            val uid = requireUserId(userId)
            require(originalWeekly.id.isNotBlank()) { "Original block ID is required." }
            val cleanSingle = rescheduledSingle.copy(
                id = "",
                recurrenceType = RecurrenceType.SINGLE,
                syncOrigin = SyncOrigin.MANUAL,
                externalEventId = null,
                excludedDatesIso = emptyList()
            )
            validateBlockInputs(cleanSingle)
            val updatedExcluded = (originalWeekly.excludedDatesIso + occurrenceDateIst.toString())
                .distinct()
                .sorted()
                .takeLast(120)

            val newDocRef = blocksColRef(uid).document()
            val batch = db.batch()
            batch.update(
                blocksColRef(uid).document(originalWeekly.id),
                mapOf(
                    "excludedDatesIso" to updatedExcluded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(newDocRef, buildBlockWriteMap(uid, cleanSingle, isCreate = true))
            batch.commit().await()
            Result.success(newDocRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically reschedules an entire upcoming manual weekly series starting from [fromDateIst].
     * If earlier classes already occurred before [fromDateIst], caps the old series at [fromDateIst] - 1 day
     * and creates the updated upcoming series; otherwise updates the existing series in place.
     */
    suspend fun rescheduleUpcomingWeeklySeries(
        userId: String,
        originalWeekly: ScheduleBlock,
        fromDateIst: LocalDate,
        updatedSeries: ScheduleBlock
    ): Result<Unit> {
        val path = "users/$userId/blocks/${originalWeekly.id}"
        return try {
            val uid = requireUserId(userId)
            require(originalWeekly.id.isNotBlank()) { "Original block ID is required." }
            val cleanSeries = updatedSeries.copy(
                recurrenceType = RecurrenceType.WEEKLY,
                syncOrigin = SyncOrigin.MANUAL
            )
            validateBlockInputs(cleanSeries)

            val seriesStart = originalWeekly.startDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (seriesStart != null && fromDateIst.isAfter(seriesStart)) {
                val cutoff = fromDateIst.minusDays(1).toString()
                val newSeries = cleanSeries.copy(
                    id = "",
                    startDateIso = cleanSeries.startDateIso ?: fromDateIst.toString(),
                    externalEventId = null,
                    excludedDatesIso = emptyList()
                )
                val newRef = blocksColRef(uid).document()
                val batch = db.batch()
                batch.update(
                    blocksColRef(uid).document(originalWeekly.id),
                    mapOf(
                        "endDateIso" to cutoff,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(newRef, buildBlockWriteMap(uid, newSeries, isCreate = true))
                batch.commit().await()
            } else {
                val payload = buildBlockWriteMap(uid, cleanSeries.copy(id = originalWeekly.id), isCreate = false)
                blocksColRef(uid).document(originalWeekly.id).update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun validateBlockInputs(block: ScheduleBlock) {
        val title = SecurityValidator.sanitizeSingleLineText(block.title, 120)
        require(title.length in 1..120) { "Title must be 1–120 characters." }
        require(block.sourceId.isNotBlank()) { "Please select a Schedule Source." }
        require(block.startMinuteIst in 0..1439) { "Invalid start time." }
        require(block.endMinuteIst in (block.startMinuteIst + 1)..1440) {
            "End time must be after start time."
        }
        require(block.notes.length <= 500) { "Notes must be 500 characters or fewer." }
        when (block.recurrenceType) {
            RecurrenceType.SINGLE -> {
                require(!block.dateIso.isNullOrBlank()) { "Date is required for a one-time block." }
            }
            RecurrenceType.WEEKLY -> {
                require(block.daysOfWeek.isNotEmpty()) { "Select at least one weekday for a recurring block." }
                require(!block.startDateIso.isNullOrBlank()) { "Start date is required for a recurring block." }
            }
        }
    }

    private fun buildBlockWriteMap(
        uid: String,
        block: ScheduleBlock,
        isCreate: Boolean
    ): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "title" to SecurityValidator.sanitizeSingleLineText(block.title, 120),
            "sourceId" to block.sourceId,
            "blockKind" to block.blockKind.name,
            "recurrenceType" to block.recurrenceType.name,
            "daysOfWeek" to if (block.recurrenceType == RecurrenceType.WEEKLY) {
                block.daysOfWeek.distinct().map { it.name }
            } else {
                emptyList<String>()
            },
            "startMinuteIst" to block.startMinuteIst,
            "endMinuteIst" to block.endMinuteIst,
            "notes" to SecurityValidator.sanitizeMultiLineText(block.notes, 500),
            "syncOrigin" to block.syncOrigin.name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!block.externalEventId.isNullOrBlank()) {
            raw["externalEventId"] = block.externalEventId.take(256)
        }
        val cleanStudentTz = block.studentTimeZoneId?.trim()?.takeIf { it.isNotBlank() && it != PRIMARY_TIME_ZONE_ID }?.take(64)
        if (cleanStudentTz != null) {
            raw["studentTimeZoneId"] = cleanStudentTz
        } else if (!isCreate) {
            raw["studentTimeZoneId"] = FieldValue.delete()
        }
        val cleanExcluded = block.excludedDatesIso
            .filter { it.length == 10 }
            .distinct()
            .sorted()
            .takeLast(120)
        if (cleanExcluded.isNotEmpty() || !isCreate) {
            raw["excludedDatesIso"] = cleanExcluded
        }
        if (isCreate) {
            raw["userId"] = uid
            raw["createdAt"] = FieldValue.serverTimestamp()
        }
        if (block.recurrenceType == RecurrenceType.SINGLE) {
            raw["dateIso"] = block.dateIso
            if (!isCreate) {
                raw["startDateIso"] = FieldValue.delete()
                raw["endDateIso"] = FieldValue.delete()
            }
        } else {
            raw["startDateIso"] = block.startDateIso
            if (!block.endDateIso.isNullOrBlank()) {
                raw["endDateIso"] = block.endDateIso
            } else if (!isCreate) {
                raw["endDateIso"] = FieldValue.delete()
            }
            if (!isCreate) {
                raw["dateIso"] = FieldValue.delete()
            }
        }
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    private fun buildSettingsCreateMap(uid: String, settings: TutorSettings): Map<String, Any> {
        return mapOf(
            "userId" to uid,
            "primaryTimeZoneId" to PRIMARY_TIME_ZONE_ID,
            "selectedTimeZoneIds" to settings.selectedTimeZoneIds,
            "customTimeZoneIds" to settings.customTimeZoneIds,
            "workingHours" to buildWorkingHoursMap(settings.workingHours),
            "seededDefaults" to settings.seededDefaults,
            "googleCalendarSyncEnabled" to settings.googleCalendarSyncEnabled,
            "googleCalendarSourceId" to settings.googleCalendarSourceId.ifBlank { GOOGLE_CALENDAR_SOURCE_ID },
            "calendarIcsUrl" to sanitizeHttpsOrEmpty(settings.calendarIcsUrl),
            "calendarLinks" to buildCalendarLinksList(settings.calendarLinks),
            "lastCalendarSyncAt" to settings.lastCalendarSyncAt.coerceAtLeast(0L),
            "themeId" to settings.themeId.name,
            "reminderEnabled" to settings.reminderEnabled,
            "reminderMinutesBefore" to settings.reminderMinutesBefore.coerceIn(1, 180),
            "reminderToneUri" to settings.reminderToneUri.take(512),
            "reminderToneTitle" to settings.reminderToneTitle.ifBlank { "Default Notification" }.take(80),
            "alarmEnabled" to settings.alarmEnabled,
            "alarmMinutesBefore" to settings.alarmMinutesBefore.coerceIn(1, 180),
            "alarmToneUri" to settings.alarmToneUri.take(512),
            "alarmToneTitle" to settings.alarmToneTitle.ifBlank { "Default Alarm" }.take(80),
            "autoRefreshEnabled" to settings.autoRefreshEnabled,
            "autoUpdateEnabled" to settings.autoUpdateEnabled,
            "weekStartDay" to settings.weekStartDay.name,
            "tutorialCompleted" to settings.tutorialCompleted,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun buildWorkingHoursMap(
        workingHours: Map<DayOfWeek, DayWorkingHours>
    ): Map<String, Map<String, Any>> {
        val defaults = TutorSettings.defaultWorkingHours()
        return DayOfWeek.entries.associate { day ->
            val normalized = (workingHours[day] ?: defaults.getValue(day)).normalized()
            val segMaps = normalized.segments.take(4).map { seg ->
                mapOf(
                    "startMinute" to seg.startMinute,
                    "endMinute" to seg.endMinute
                )
            }
            day.name to mapOf(
                "enabled" to normalized.enabled,
                "startMinute" to normalized.startMinute,
                "endMinute" to normalized.endMinute,
                "segments" to segMaps
            )
        }
    }

    private fun buildCalendarLinksList(links: List<CalendarLinkConfig>): List<Map<String, Any>> {
        return links
            .take(12)
            .mapNotNull { link ->
                val urlCheck = SecurityValidator.validateSecureCalendarUrl(link.url)
                if (!urlCheck.isValid) return@mapNotNull null
                val cleanId = link.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(64)
                    .ifBlank { "link_${System.currentTimeMillis()}" }
                val cleanLabel = SecurityValidator.sanitizeSingleLineText(link.label, 60)
                    .ifBlank { "Calendar Feed" }
                val cleanSource = link.sourceId.trim().ifBlank { GOOGLE_CALENDAR_SOURCE_ID }.take(128)
                mapOf(
                    "id" to cleanId,
                    "label" to cleanLabel,
                    "url" to urlCheck.normalizedUrl,
                    "sourceId" to cleanSource,
                    "enabled" to link.enabled
                )
            }
    }

    private fun sanitizeHttpsOrEmpty(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val check = SecurityValidator.validateSecureCalendarUrl(trimmed)
        return if (check.isValid) check.normalizedUrl else ""
    }

    private fun parseSettingsSnapshot(snapshot: DocumentSnapshot, userId: String): TutorSettings {
        if (!snapshot.exists()) {
            return TutorSettings(userId = userId)
        }
        val data = snapshot.data ?: return TutorSettings(userId = userId)
        val selected = (data["selectedTimeZoneIds"] as? List<*>)
            ?.mapNotNull { it as? String }
            ?: TutorSettings.DEFAULT_SELECTED_TIME_ZONES
        val custom = (data["customTimeZoneIds"] as? List<*>)
            ?.mapNotNull { it as? String }
            ?: emptyList()
        val defaults = TutorSettings.defaultWorkingHours()
        val rawWh = data["workingHours"] as? Map<*, *>
        val parsedWh = DayOfWeek.entries.associate { day ->
            val dayRaw = rawWh?.get(day.name) as? Map<*, *>
            val fallback = defaults.getValue(day)
            if (dayRaw == null) {
                day to fallback
            } else {
                val enabled = dayRaw["enabled"] as? Boolean ?: fallback.enabled
                val start = (dayRaw["startMinute"] as? Number)?.toInt()?.coerceIn(0, 1439)
                    ?: fallback.startMinute
                val end = (dayRaw["endMinute"] as? Number)?.toInt()?.coerceIn(start + 1, 1440)
                    ?: fallback.endMinute
                val rawSegs = (dayRaw["segments"] as? List<*>)
                    ?.mapNotNull { item ->
                        val segMap = item as? Map<*, *> ?: return@mapNotNull null
                        val s = (segMap["startMinute"] as? Number)?.toInt()?.coerceIn(0, 1439)
                            ?: return@mapNotNull null
                        val e = (segMap["endMinute"] as? Number)?.toInt()?.coerceIn(0, 1440)
                            ?: return@mapNotNull null
                        if (e > s) WorkingHourSegment(s, e) else null
                    }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOf(WorkingHourSegment(start, end))
                day to DayWorkingHours(
                    enabled = enabled,
                    startMinute = start,
                    endMinute = end,
                    segments = rawSegs
                ).normalized()
            }
        }
        val parsedLinks = (data["calendarLinks"] as? List<*>)
            ?.mapNotNull { raw ->
                val map = raw as? Map<*, *> ?: return@mapNotNull null
                val id = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val label = (map["label"] as? String)?.takeIf { it.isNotBlank() } ?: "Calendar Feed"
                val url = (map["url"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val sourceId = (map["sourceId"] as? String)?.takeIf { it.isNotBlank() } ?: GOOGLE_CALENDAR_SOURCE_ID
                val enabled = map["enabled"] as? Boolean ?: true
                CalendarLinkConfig(id = id, label = label, url = url, sourceId = sourceId, enabled = enabled)
            }
            ?: emptyList()

        return TutorSettings(
            userId = data["userId"] as? String ?: userId,
            primaryTimeZoneId = PRIMARY_TIME_ZONE_ID,
            selectedTimeZoneIds = selected,
            customTimeZoneIds = custom,
            workingHours = parsedWh,
            seededDefaults = data["seededDefaults"] as? Boolean ?: false,
            googleCalendarSyncEnabled = data["googleCalendarSyncEnabled"] as? Boolean ?: false,
            googleCalendarSourceId = (data["googleCalendarSourceId"] as? String)
                ?.takeIf { it.isNotBlank() } ?: GOOGLE_CALENDAR_SOURCE_ID,
            calendarIcsUrl = data["calendarIcsUrl"] as? String ?: "",
            calendarLinks = parsedLinks,
            lastCalendarSyncAt = (data["lastCalendarSyncAt"] as? Number)?.toLong() ?: 0L,
            themeId = AppThemeId.fromRaw(data["themeId"] as? String),
            reminderEnabled = data["reminderEnabled"] as? Boolean ?: true,
            reminderMinutesBefore = (data["reminderMinutesBefore"] as? Number)?.toInt()?.coerceIn(1, 180) ?: 5,
            reminderToneUri = data["reminderToneUri"] as? String ?: "",
            reminderToneTitle = (data["reminderToneTitle"] as? String)?.takeIf { it.isNotBlank() } ?: "Default Notification",
            alarmEnabled = data["alarmEnabled"] as? Boolean ?: false,
            alarmMinutesBefore = (data["alarmMinutesBefore"] as? Number)?.toInt()?.coerceIn(1, 180) ?: 15,
            alarmToneUri = data["alarmToneUri"] as? String ?: "",
            alarmToneTitle = (data["alarmToneTitle"] as? String)?.takeIf { it.isNotBlank() } ?: "Default Alarm",
            autoRefreshEnabled = data["autoRefreshEnabled"] as? Boolean ?: true,
            autoUpdateEnabled = data["autoUpdateEnabled"] as? Boolean ?: true,
            weekStartDay = (data["weekStartDay"] as? String)
                ?.let { raw -> DayOfWeek.entries.firstOrNull { it.name == raw } }
                ?: DayOfWeek.MONDAY,
            tutorialCompleted = data["tutorialCompleted"] as? Boolean ?: false,
            createdAt = snapshot.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = snapshot.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun normalizeHex(hex: String): String {
        val cleaned = hex.trim()
        val valid = Regex("^#[0-9A-Fa-f]{6}$").matches(cleaned)
        return if (valid) cleaned.uppercase() else "#2563EB"
    }
}
