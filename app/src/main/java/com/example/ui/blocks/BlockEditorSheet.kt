package com.example.ui.blocks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.AvailabilityEngine
import com.example.domain.TimeZoneCatalog
import com.example.model.BlockKind
import com.example.model.RecurrenceType
import com.example.model.ScheduleBlock
import com.example.model.ScheduleSource
import com.example.model.SyncOrigin
import com.example.model.TutorSettings
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SourceSwatchPalette
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.BlockEditorState
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun BlockEditorDialog(
    editorState: BlockEditorState,
    settings: TutorSettings,
    sources: List<ScheduleSource>,
    existingBlocks: List<ScheduleBlock>,
    isSaving: Boolean,
    isTwoWayGoogleSyncActive: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (ScheduleBlock) -> Unit,
    onDelete: (String) -> Unit,
    onQuickAddSource: (name: String, colorHex: String, sortOrder: Int, onCreated: (String) -> Unit) -> Unit
) {
    val palette = LocalTutorPalette.current
    val existing = editorState.existingBlock
    val isEditing = existing != null
    val sourcesById = remember(sources) { sources.associateBy { it.id } }

    var title by remember(editorState) { mutableStateOf(existing?.title ?: "") }
    var selectedSourceId by remember(editorState, sources) {
        mutableStateOf(
            existing?.sourceId?.takeIf { id -> sources.any { it.id == id } }
                ?: sources.firstOrNull()?.id
                ?: ""
        )
    }
    var recurrenceType by remember(editorState) {
        mutableStateOf(existing?.recurrenceType ?: RecurrenceType.SINGLE)
    }
    var singleDate by remember(editorState) {
        mutableStateOf(
            existing?.dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: editorState.initialDateIst
        )
    }
    var weeklyStartDate by remember(editorState) {
        mutableStateOf(
            existing?.startDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?: editorState.initialDateIst
        )
    }
    var selectedDays by remember(editorState) {
        mutableStateOf(
            existing?.daysOfWeek?.toSet()?.takeIf { it.isNotEmpty() }
                ?: setOf(editorState.initialDateIst.dayOfWeek)
        )
    }
    var startMinuteIst by remember(editorState) {
        mutableIntStateOf(editorState.initialStartMinuteIst)
    }
    var endMinuteIst by remember(editorState) {
        mutableIntStateOf(editorState.initialEndMinuteIst)
    }
    var notes by remember(editorState) { mutableStateOf(existing?.notes ?: "") }

    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var showQuickSourceDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showClashConfirmDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // All new manual sessions and synced events count under Blocked (BlockKind.COMPANY_BLOCK)
    val candidateBlock = remember(
        existing, title, selectedSourceId, recurrenceType,
        singleDate, weeklyStartDate, selectedDays, startMinuteIst, endMinuteIst, notes
    ) {
        ScheduleBlock(
            id = existing?.id ?: "",
            title = title.trim().ifBlank { "New Blocked Session" },
            sourceId = selectedSourceId,
            blockKind = BlockKind.COMPANY_BLOCK,
            recurrenceType = recurrenceType,
            dateIso = if (recurrenceType == RecurrenceType.SINGLE) singleDate.toString() else null,
            daysOfWeek = if (recurrenceType == RecurrenceType.WEEKLY) selectedDays.sortedBy { it.value } else emptyList(),
            startDateIso = if (recurrenceType == RecurrenceType.WEEKLY) weeklyStartDate.toString() else null,
            endDateIso = existing?.endDateIso,
            startMinuteIst = startMinuteIst,
            endMinuteIst = endMinuteIst,
            notes = notes.trim(),
            externalEventId = existing?.externalEventId,
            syncOrigin = existing?.syncOrigin ?: SyncOrigin.MANUAL
        )
    }

    val conflicts = remember(candidateBlock, existingBlocks) {
        if (endMinuteIst > startMinuteIst) {
            AvailabilityEngine.detectConflicts(candidateBlock, existingBlocks)
        } else {
            emptyList()
        }
    }

    val previewDate = if (recurrenceType == RecurrenceType.SINGLE) singleDate else weeklyStartDate
    val activeZones = remember(settings) { settings.activeDashboardZoneIds() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(22.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isEditing) "Edit Blocked Session" else "Add Blocked Session",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.ink
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = palette.inkSecondary
                        )
                    }
                }
                HorizontalDivider(color = palette.border)

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Unified Blocked notice pill
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.accentSoft,
                        border = BorderStroke(1.dp, palette.accentBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventBusy,
                                contentDescription = null,
                                tint = palette.accentDark,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Counts under Blocked · Automatically removed from open teaching availability.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accentDark
                            )
                        }
                    }

                    // Session Title / Student Name
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            if (it.length <= 120) {
                                title = it
                                validationError = null
                            }
                        },
                        label = { Text("Session / Student / Block Title") },
                        placeholder = { Text("e.g. Maya — AP Physics or Turito Hold") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("block_title_input")
                    )

                    // Company / Schedule Source Selector
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Company / Schedule Tag",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            TextButton(
                                onClick = { showQuickSourceDialog = true },
                                modifier = Modifier.testTag("quick_add_source_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New Tag")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sources.forEach { src ->
                                val srcColor = parseHexColor(src.colorHex, palette.accent)
                                FilterChip(
                                    selected = selectedSourceId == src.id,
                                    onClick = {
                                        selectedSourceId = src.id
                                        validationError = null
                                    },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(srcColor)
                                        )
                                    },
                                    label = { Text(src.name) }
                                )
                            }
                        }
                    }

                    // Recurrence Toggle: One-Time vs Weekly
                    Column {
                        Text(
                            text = "Schedule Frequency",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.ink
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RecurrenceType.entries.forEach { type ->
                                val selected = recurrenceType == type
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    onClick = { recurrenceType = type },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) palette.ink else palette.background,
                                    border = BorderStroke(1.dp, if (selected) palette.ink else palette.border)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = type.displayLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) {
                                                if (palette.isDark) Color(0xFF0B1120) else Color.White
                                            } else {
                                                palette.inkSecondary
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Date or Weekday Selector
                    if (recurrenceType == RecurrenceType.SINGLE) {
                        DateStepperRow(
                            label = "Date (IST)",
                            date = singleDate,
                            onChange = { singleDate = it }
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Repeats Every",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DayOfWeek.entries.forEach { day ->
                                    val chosen = day in selectedDays
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            selectedDays = if (chosen && selectedDays.size > 1) {
                                                selectedDays - day
                                            } else {
                                                selectedDays + day
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (chosen) palette.accent else palette.background,
                                        border = BorderStroke(
                                            1.dp,
                                            if (chosen) palette.accent else palette.border
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 9.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = day.name.take(2),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (chosen) {
                                                    if (palette.isDark) Color(0xFF0B1120) else Color.White
                                                } else {
                                                    palette.inkSecondary
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            DateStepperRow(
                                label = "Starting From (IST)",
                                date = weeklyStartDate,
                                onChange = { weeklyStartDate = it }
                            )
                        }
                    }

                    // Start & End Time (IST)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Time Window (Asia/Kolkata · IST)",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.ink
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TimePickerTile(
                                modifier = Modifier.weight(1f),
                                label = "Start (IST)",
                                minuteOfDay = startMinuteIst,
                                onClick = { showStartTimePicker = true }
                            )
                            TimePickerTile(
                                modifier = Modifier.weight(1f),
                                label = "End (IST)",
                                minuteOfDay = endMinuteIst,
                                onClick = { showEndTimePicker = true }
                            )
                        }

                        // Live Multi-Timezone Conversion Preview
                        if (endMinuteIst > startMinuteIst && activeZones.size > 1) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.background,
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "CONVERTED FOR ${TimeZoneCatalog.formatShortDate(previewDate).uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.inkMuted
                                    )
                                    activeZones.drop(1).forEach { tzId ->
                                        val converted = TimeZoneCatalog.convertIstIntervalToZone(
                                            istDate = previewDate,
                                            startMinuteIst = startMinuteIst,
                                            endMinuteIst = endMinuteIst,
                                            targetZoneIdStr = tzId
                                        )
                                        val shift = if (converted.dayShiftLabel.isNotEmpty()) {
                                            " (${converted.dayShiftLabel})"
                                        } else {
                                            ""
                                        }
                                        Text(
                                            text = "${converted.shortCode}: ${converted.rangeWithAbbrev}$shift",
                                            fontFamily = MonoFontFamily,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.inkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Notes
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { if (it.length <= 500) notes = it },
                        label = { Text("Notes (Optional)") },
                        placeholder = { Text("Curriculum topic, parent timezone note, meeting link ref…") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Live Overlap / Clash Banner
                    if (conflicts.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.conflictSoft,
                            border = BorderStroke(1.dp, palette.conflictBorder),
                            modifier = Modifier.testTag("block_clash_warning_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Schedule clash warning",
                                    tint = palette.conflict,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Timing Clash with ${conflicts.size} session${if (conflicts.size > 1) "s" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.conflict
                                    )
                                    conflicts.take(3).forEach { c ->
                                        val srcLabel = sourcesById[c.sourceId]?.name?.let { " [$it]" } ?: ""
                                        Text(
                                            text = "• ${c.title}$srcLabel (${TimeZoneCatalog.formatMinutesOfDay(c.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(c.endMinuteIst)} IST)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.ink
                                        )
                                    }
                                    Text(
                                        text = "You will be asked to confirm before allowing this overlap.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.inkSecondary
                                    )
                                }
                            }
                        }
                    }

                    if (isTwoWayGoogleSyncActive && existing?.syncOrigin != SyncOrigin.ICS_LINK) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.availableSoft,
                            border = BorderStroke(1.dp, palette.availableBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Google Calendar two-way sync",
                                    tint = palette.availableDark,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isEditing) {
                                        "Edits & deletions automatically sync back to your Google Calendar."
                                    } else {
                                        "This blocked session will also be added to your logged-in Google Calendar."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.availableDark
                                )
                            }
                        }
                    }

                    if (validationError != null) {
                        Text(
                            text = validationError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger
                        )
                    }
                }

                HorizontalDivider(color = palette.border)

                // Footer Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isEditing) {
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            enabled = !isSaving,
                            colors = ButtonDefaults.textButtonColors(contentColor = palette.danger),
                            modifier = Modifier.testTag("delete_block_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete block",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete")
                        }
                    } else {
                        OutlinedButton(onClick = onDismiss, enabled = !isSaving) {
                            Text("Cancel")
                        }
                    }

                    Button(
                        onClick = {
                            val trimmedTitle = title.trim()
                            when {
                                trimmedTitle.isEmpty() -> validationError = "Please enter a session or student title."
                                selectedSourceId.isBlank() -> validationError = "Please choose a company tag."
                                endMinuteIst <= startMinuteIst -> validationError = "End time must be after start time."
                                recurrenceType == RecurrenceType.WEEKLY && selectedDays.isEmpty() ->
                                    validationError = "Choose at least one weekday."
                                conflicts.isNotEmpty() -> {
                                    validationError = null
                                    showClashConfirmDialog = true
                                }
                                else -> {
                                    validationError = null
                                    onSave(candidateBlock.copy(title = trimmedTitle))
                                }
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (conflicts.isNotEmpty()) palette.conflict else palette.accent,
                            contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                        ),
                        modifier = Modifier.testTag("save_block_button")
                    ) {
                        Text(
                            when {
                                isSaving -> "Saving…"
                                conflicts.isNotEmpty() -> "Review Clash…"
                                isEditing -> "Save Changes"
                                else -> "Save Blocked"
                            }
                        )
                    }
                }
            }
        }
    }

    // Explicit Clash Confirmation Dialog — overlap only saved if tutor explicitly confirms
    if (showClashConfirmDialog && conflicts.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showClashConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Timing clash detected",
                    tint = palette.conflict,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = { Text("Timing Clash Detected") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This session (${TimeZoneCatalog.formatMinutesOfDay(startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(endMinuteIst)} IST) overlaps with:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.ink
                    )
                    conflicts.take(4).forEach { c ->
                        val srcLabel = sourcesById[c.sourceId]?.name ?: "Blocked"
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.conflictSoft,
                            border = BorderStroke(1.dp, palette.conflictBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "${c.title} · $srcLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.ink
                                )
                                Text(
                                    text = "${TimeZoneCatalog.formatMinutesOfDay(c.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(c.endMinuteIst)} IST",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.conflict
                                )
                            }
                        }
                    }
                    Text(
                        text = "Are you sure you want to allow both overlapping sessions?",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClashConfirmDialog = false
                        onSave(candidateBlock.copy(title = title.trim()))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.conflict,
                        contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                    ),
                    modifier = Modifier.testTag("confirm_overlap_save_button")
                ) {
                    Text("Yes, Allow Overlap")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClashConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_overlap_button")
                ) {
                    Text("Change Time")
                }
            }
        )
    }

    if (showStartTimePicker) {
        MinuteOfDayPickerDialog(
            title = "Start Time (IST)",
            currentMinute = startMinuteIst,
            allowMidnightEnd = false,
            onDismiss = { showStartTimePicker = false },
            onSelect = { picked ->
                startMinuteIst = picked
                if (endMinuteIst <= picked) {
                    endMinuteIst = (picked + 60).coerceAtMost(1440)
                }
                showStartTimePicker = false
            }
        )
    }

    if (showEndTimePicker) {
        MinuteOfDayPickerDialog(
            title = "End Time (IST)",
            currentMinute = endMinuteIst,
            allowMidnightEnd = true,
            onDismiss = { showEndTimePicker = false },
            onSelect = { picked ->
                endMinuteIst = picked
                showEndTimePicker = false
            }
        )
    }

    if (showQuickSourceDialog) {
        QuickCreateSourceDialog(
            onDismiss = { showQuickSourceDialog = false },
            onCreate = { name, hex ->
                onQuickAddSource(name, hex, sources.size) { newId ->
                    selectedSourceId = newId
                }
                showQuickSourceDialog = false
            }
        )
    }

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove Blocked Session?") },
            text = { Text("This will delete \"${existing.title}\" and immediately reopen that time in your availability engine.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existing.id)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.danger)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DateStepperRow(
    label: String,
    date: LocalDate,
    onChange: (LocalDate) -> Unit
) {
    val palette = LocalTutorPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.background,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { onChange(date.minusDays(1)) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous day",
                    tint = palette.ink
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.inkMuted
                )
                Text(
                    text = TimeZoneCatalog.formatDateHeading(date),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.ink
                )
            }
            IconButton(onClick = { onChange(date.plusDays(1)) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next day",
                    tint = palette.ink
                )
            }
        }
    }
}

@Composable
fun TimePickerTile(
    modifier: Modifier,
    label: String,
    minuteOfDay: Int,
    onClick: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Surface(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = palette.background,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = palette.inkMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = TimeZoneCatalog.formatMinutesOfDay(minuteOfDay),
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
                color = palette.ink
            )
        }
    }
}

@Composable
fun MinuteOfDayPickerDialog(
    title: String,
    currentMinute: Int,
    allowMidnightEnd: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val palette = LocalTutorPalette.current
    val options = remember(allowMidnightEnd) {
        val maxMin = if (allowMidnightEnd) 1440 else 1425
        (0..maxMin step 15).toList()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                options.forEach { minute ->
                    val selected = minute == currentMinute
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelect(minute) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) palette.accentSoft else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, palette.accent) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (minute == 1440) "12:00 AM (End of day)" else TimeZoneCatalog.formatMinutesOfDay(minute),
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) palette.accentDark else palette.ink
                            )
                            Text(
                                text = "IST",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkMuted
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun QuickCreateSourceDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, colorHex: String) -> Unit
) {
    val palette = LocalTutorPalette.current
    var name by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf(SourceSwatchPalette.first().first) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Company / Source Tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Company / Source Name") },
                    placeholder = { Text("e.g. Varsity Tutors, SAT Batch") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Calendar Accent Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.inkSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SourceSwatchPalette.forEach { (hex, _) ->
                        val color = parseHexColor(hex, palette.accent)
                        val isChosen = selectedHex == hex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { selectedHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isChosen) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onCreate(trimmed, selectedHex)
                },
                enabled = name.trim().isNotEmpty()
            ) {
                Text("Add Tag")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
