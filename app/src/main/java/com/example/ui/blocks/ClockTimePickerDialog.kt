package com.example.ui.blocks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.domain.TimeZoneCatalog
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily

/**
 * Material 3 12-hour analog clock dial picker with explicit AM / PM selector
 * and an optional keyboard input mode toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockTimePickerDialog(
    title: String,
    currentMinute: Int,
    allowMidnightEnd: Boolean = false,
    helperNote: String? = null,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val palette = LocalTutorPalette.current
    val safeMinute = if (currentMinute >= 1440) 0 else currentMinute.coerceIn(0, 1439)
    val initialHour = safeMinute / 60
    val initialMin = safeMinute % 60

    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMin,
        is24Hour = false
    )
    var useKeyboardInput by remember { mutableStateOf(false) }

    val selectedMinuteOfDay = (pickerState.hour * 60 + pickerState.minute).coerceIn(0, 1439)
    val formattedPreview = TimeZoneCatalog.formatMinutesOfDay(selectedMinuteOfDay)

    val pickerColors = TimePickerDefaults.colors(
        clockDialColor = palette.background,
        clockDialSelectedContentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White,
        clockDialUnselectedContentColor = palette.ink,
        selectorColor = palette.accent,
        containerColor = palette.surface,
        periodSelectorBorderColor = palette.border,
        periodSelectorSelectedContainerColor = palette.accent,
        periodSelectorSelectedContentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White,
        periodSelectorUnselectedContainerColor = palette.background,
        periodSelectorUnselectedContentColor = palette.inkSecondary,
        timeSelectorSelectedContainerColor = palette.accentSoft,
        timeSelectorSelectedContentColor = palette.accentDark,
        timeSelectorUnselectedContainerColor = palette.background,
        timeSelectorUnselectedContentColor = palette.ink
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink
                        )
                        Text(
                            text = "$formattedPreview IST",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accentDark
                        )
                    }
                    IconButton(
                        onClick = { useKeyboardInput = !useKeyboardInput },
                        modifier = Modifier.testTag("toggle_clock_input_mode")
                    ) {
                        Icon(
                            imageVector = if (useKeyboardInput) Icons.Rounded.Schedule else Icons.Rounded.Keyboard,
                            contentDescription = if (useKeyboardInput) "Switch to clock dial" else "Switch to keyboard input",
                            tint = palette.inkSecondary
                        )
                    }
                }

                if (!helperNote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = palette.accentSoft,
                        border = BorderStroke(1.dp, palette.accentBorder)
                    ) {
                        Text(
                            text = helperNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.accentDark,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (useKeyboardInput) {
                    TimeInput(
                        state = pickerState,
                        colors = pickerColors,
                        modifier = Modifier.testTag("clock_time_input")
                    )
                } else {
                    TimePicker(
                        state = pickerState,
                        colors = pickerColors,
                        modifier = Modifier.testTag("clock_time_picker_dial")
                    )
                }

                if (allowMidnightEnd) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { onSelect(1440) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clock_midnight_end_button")
                    ) {
                        Text("Use 12:00 AM (End of day)")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("clock_picker_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val result = if (allowMidnightEnd && selectedMinuteOfDay == 0) {
                                1440
                            } else {
                                selectedMinuteOfDay
                            }
                            onSelect(result)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                        ),
                        modifier = Modifier.testTag("clock_picker_confirm_button")
                    ) {
                        Text("Set Time")
                    }
                }
            }
        }
    }
}
