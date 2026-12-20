package com.example.ui.blocks

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.CancelDialogState
import com.example.viewmodel.RescheduleDialogState
import com.example.viewmodel.SeriesActionScope
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun RescheduleBlockDialog(
    state: RescheduleDialogState,
    existingBlocks: List<ScheduleBlock>,
    sources: List<ScheduleSource>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        scope: SeriesActionScope,
        newDateIst: LocalDate,
        newDaysOfWeek: List<DayOfWeek>,
        newStartMinuteIst: Int,
        newEndMinuteIst: Int
    ) -> Unit
) {
    val palette = LocalTutorPalette.current
    val block = state.block
    val isWeekly = block.recurrenceType == RecurrenceType.WEEKLY
    val sourcesById = remember(sources) { sources.associateBy { it.id } }

    var scope by remember(state) { mutableStateOf(SeriesActionScope.ONLY_THIS_CLASS) }
    var newDateIst by remember(state) { mutableStateOf(state.occurrenceDateIst) }
    var selectedDays by remember(state) {
        mutableStateOf(
            block.daysOfWeek.toSet().ifEmpty { setOf(state.occurrenceDateIst.dayOfWeek) }
        )
    }
    var startMinuteIst by remember(state) { mutableIntStateOf(block.startMinuteIst) }
    var endMinuteIst by remember(state) { mutableIntStateOf(block.endMinuteIst) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var showClashConfirm by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val candidateForClash = remember(block, isWeekly, scope, newDateIst, selectedDays, startMinuteIst, endMinuteIst) {
        if (!isWeekly || scope == SeriesActionScope.ONLY_THIS_CLASS) {
            ScheduleBlock(
                id = if (isWeekly) "" else block.id,
                title = block.title,
                sourceId = block.sourceId,
                blockKind = BlockKind.COMPANY_BLOCK,
                recurrenceType = RecurrenceType.SINGLE,
                dateIso = newDateIst.toString(),
                startMinuteIst = startMinuteIst,
                endMinuteIst = endMinuteIst,
                syncOrigin = SyncOrigin.MANUAL
            )
        } else {
            block.copy(
                daysOfWeek = selectedDays.sortedBy { it.value },
                startDateIso = newDateIst.toString(),
                startMinuteIst = startMinuteIst,
                endMinuteIst = endMinuteIst,
                excludedDatesIso = emptyList()
            )
        }
    }

    // Exclude original block on the occurrence date being moved so moving same-day doesn't self-clash
    val otherBlocksForClash = remember(existingBlocks, block, state.occurrenceDateIst, isWeekly, scope) {
        existingBlocks.mapNotNull { b ->
            if (b.id != block.id) {
                b
            } else if (isWeekly && scope == SeriesActionScope.ONLY_THIS_CLASS) {
                b.copy(excludedDatesIso = b.excludedDatesIso + state.occurrenceDateIst.toString())
            } else {
                null
            }
        }
    }

    val conflicts = remember(candidateForClash, otherBlocksForClash, startMinuteIst, endMinuteIst) {
        if (endMinuteIst > startMinuteIst) {
            AvailabilityEngine.detectConflicts(candidateForClash, otherBlocksForClash)
        } else {
            emptyList()
        }
    }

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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Reschedule Class",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.ink
                            )
                            Text(
                                text = block.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = palette.inkSecondary
                        )
                    }
                }
                HorizontalDivider(color = palette.border)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isWeekly) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "What would you like to reschedule?",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.ink
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ScopeChoiceCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("reschedule_scope_single"),
                                    selected = scope == SeriesActionScope.ONLY_THIS_CLASS,
                                    title = "Only This Class",
                                    subtitle = TimeZoneCatalog.formatShortDate(state.occurrenceDateIst),
                                    onClick = { scope = SeriesActionScope.ONLY_THIS_CLASS }
                                )
                                ScopeChoiceCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("reschedule_scope_series"),
                                    selected = scope == SeriesActionScope.WHOLE_UPCOMING_SERIES,
                                    title = "Upcoming Series",
                                    subtitle = "All future classes",
                                    onClick = { scope = SeriesActionScope.WHOLE_UPCOMING_SERIES }
                                )
                            }
                        }
                    }

                    DateStepperRow(
                        label = if (isWeekly && scope == SeriesActionScope.WHOLE_UPCOMING_SERIES) {
                            "New Series Effective From (IST)"
                        } else {
                            "New Date (IST)"
                        },
                        date = newDateIst,
                        onChange = { newDateIst = it }
                    )

                    if (isWeekly && scope == SeriesActionScope.WHOLE_UPCOMING_SERIES) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "New Weekly Days",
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
                        }
                    }

                    // Start & End Time (IST)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "New Time (Asia/Kolkata · IST)",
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
                                onClick = { showStartPicker = true }
                            )
                            TimePickerTile(
                                modifier = Modifier.weight(1f),
                                label = "End (IST)",
                                minuteOfDay = endMinuteIst,
                                onClick = { showEndPicker = true }
                            )
                        }

                        // Student Time Zone live preview if attached to this session
                        val studentTz = block.studentTimeZoneId?.takeIf {
                            it.isNotBlank() && it != TimeZoneCatalog.IST_ZONE.id
                        }
                        if (studentTz != null && endMinuteIst > startMinuteIst) {
                            val converted = TimeZoneCatalog.convertIstIntervalToZone(
                                istDate = newDateIst,
                                startMinuteIst = startMinuteIst,
                                endMinuteIst = endMinuteIst,
                                targetZoneIdStr = studentTz
                            )
                            val shift = if (converted.dayShiftLabel.isNotEmpty()) " (${converted.dayShiftLabel})" else ""
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.accentSoft,
                                border = BorderStroke(1.dp, palette.accentBorder)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "STUDENT TIME PREVIEW",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accentDark
                                    )
                                    Text(
                                        text = "${converted.shortCode}: ${converted.rangeWithAbbrev}$shift",
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.accentDark
                                    )
                                }
                            }
                        }
                    }

                    if (conflicts.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.conflictSoft,
                            border = BorderStroke(1.dp, palette.conflictBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = "Schedule clash",
                                    tint = palette.conflict,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Timing Clash with ${conflicts.size} session${if (conflicts.size > 1) "s" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.conflict
                                    )
                                    conflicts.take(3).forEach { c ->
                                        val srcName = sourcesById[c.sourceId]?.name?.let { " [$it]" } ?: ""
                                        Text(
                                            text = "• ${c.title}$srcName (${TimeZoneCatalog.formatMinutesOfDay(c.startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(c.endMinuteIst)} IST)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.ink
                                        )
                                    }
                                }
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = onDismiss, enabled = !isSaving) {
                        Text("Close")
                    }
                    Button(
                        onClick = {
                            when {
                                endMinuteIst <= startMinuteIst -> validationError = "End time must be after start time."
                                isWeekly && scope == SeriesActionScope.WHOLE_UPCOMING_SERIES && selectedDays.isEmpty() ->
                                    validationError = "Choose at least one weekday."
                                conflicts.isNotEmpty() -> {
                                    validationError = null
                                    showClashConfirm = true
                                }
                                else -> {
                                    validationError = null
                                    onConfirm(
                                        scope,
                                        newDateIst,
                                        selectedDays.sortedBy { it.value },
                                        startMinuteIst,
                                        endMinuteIst
                                    )
                                }
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (conflicts.isNotEmpty()) palette.conflict else palette.accent,
                            contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                        ),
                        modifier = Modifier.testTag("confirm_reschedule_button")
                    ) {
                        Text(
                            when {
                                isSaving -> "Saving…"
                                conflicts.isNotEmpty() -> "Review Clash…"
                                else -> "Save New Time"
                            }
                        )
                    }
                }
            }
        }
    }

    if (showClashConfirm && conflicts.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showClashConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Timing clash",
                    tint = palette.conflict,
                    modifier = Modifier.size(26.dp)
                )
            },
            title = { Text("Allow Overlapping Reschedule?") },
            text = {
                Text(
                    "The new time (${TimeZoneCatalog.formatMinutesOfDay(startMinuteIst)}–${TimeZoneCatalog.formatMinutesOfDay(endMinuteIst)} IST) overlaps with ${conflicts.first().title}. Confirm to proceed anyway."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClashConfirm = false
                        onConfirm(
                            scope,
                            newDateIst,
                            selectedDays.sortedBy { it.value },
                            startMinuteIst,
                            endMinuteIst
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.conflict,
                        contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                    )
                ) {
                    Text("Yes, Reschedule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClashConfirm = false }) { Text("Change Time") }
            }
        )
    }

    if (showStartPicker) {
        ClockTimePickerDialog(
            title = "New Start Time (IST)",
            currentMinute = startMinuteIst,
            allowMidnightEnd = false,
            helperNote = "End time auto-sets to 1 hour after start (you can adjust End separately).",
            onDismiss = { showStartPicker = false },
            onSelect = { picked ->
                startMinuteIst = picked.coerceIn(0, 1439)
                endMinuteIst = (picked + 60).coerceAtMost(1440)
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        ClockTimePickerDialog(
            title = "New End Time (IST)",
            currentMinute = endMinuteIst,
            allowMidnightEnd = true,
            onDismiss = { showEndPicker = false },
            onSelect = { picked ->
                endMinuteIst = picked.coerceIn(1, 1440)
                showEndPicker = false
            }
        )
    }
}

@Composable
fun CancelBlockDialog(
    state: CancelDialogState,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (SeriesActionScope) -> Unit
) {
    val palette = LocalTutorPalette.current
    val block = state.block
    val isWeekly = block.recurrenceType == RecurrenceType.WEEKLY
    val dateText = TimeZoneCatalog.formatShortDate(state.occurrenceDateIst)
    val timeText = "${TimeZoneCatalog.formatMinutesOfDay(block.startMinuteIst)} – ${TimeZoneCatalog.formatMinutesOfDay(block.endMinuteIst)} IST"

    if (!isWeekly) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Cancel,
                    contentDescription = "Cancel class",
                    tint = palette.danger,
                    modifier = Modifier.size(26.dp)
                )
            },
            title = { Text("Cancel \"${block.title}\"?") },
            text = {
                Text("This cancels the manually blocked class on $dateText ($timeText) and immediately reopens that slot in your availability.")
            },
            confirmButton = {
                Button(
                    onClick = { onConfirm(SeriesActionScope.ONLY_THIS_CLASS) },
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_cancel_block_button")
                ) {
                    Text(if (isSaving) "Cancelling…" else "Cancel Class")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss, enabled = !isSaving) {
                    Text("Keep Class")
                }
            }
        )
    } else {
        var selectedScope by remember(state) { mutableStateOf(SeriesActionScope.ONLY_THIS_CLASS) }

        AlertDialog(
            onDismissRequest = onDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Cancel,
                    contentDescription = "Cancel recurring class",
                    tint = palette.danger,
                    modifier = Modifier.size(26.dp)
                )
            },
            title = { Text("Cancel Weekly Class") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${block.title} · $timeText",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.ink
                    )
                    Surface(
                        onClick = { selectedScope = SeriesActionScope.ONLY_THIS_CLASS },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedScope == SeriesActionScope.ONLY_THIS_CLASS) palette.accentSoft else palette.background,
                        border = BorderStroke(
                            1.dp,
                            if (selectedScope == SeriesActionScope.ONLY_THIS_CLASS) palette.accent else palette.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cancel_scope_single")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedScope == SeriesActionScope.ONLY_THIS_CLASS,
                                onClick = { selectedScope = SeriesActionScope.ONLY_THIS_CLASS }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Column {
                                Text(
                                    text = "Only this class ($dateText)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.ink
                                )
                                Text(
                                    text = "Future weekly sessions stay scheduled.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = { selectedScope = SeriesActionScope.WHOLE_UPCOMING_SERIES },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedScope == SeriesActionScope.WHOLE_UPCOMING_SERIES) palette.danger.copy(alpha = 0.08f) else palette.background,
                        border = BorderStroke(
                            1.dp,
                            if (selectedScope == SeriesActionScope.WHOLE_UPCOMING_SERIES) palette.danger else palette.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cancel_scope_series")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedScope == SeriesActionScope.WHOLE_UPCOMING_SERIES,
                                onClick = { selectedScope = SeriesActionScope.WHOLE_UPCOMING_SERIES }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Column {
                                Text(
                                    text = "Whole upcoming series",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.ink
                                )
                                Text(
                                    text = "Cancels $dateText and all future occurrences (past stats preserved).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.inkSecondary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onConfirm(selectedScope) },
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.danger,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_cancel_block_button")
                ) {
                    Text(if (isSaving) "Cancelling…" else "Confirm Cancel")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss, enabled = !isSaving) {
                    Text("Keep Class")
                }
            }
        )
    }
}

@Composable
private fun ScopeChoiceCard(
    modifier: Modifier = Modifier,
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalTutorPalette.current
    Surface(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.accentSoft else palette.background,
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) palette.accentDark else palette.ink
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary
            )
        }
    }
}
