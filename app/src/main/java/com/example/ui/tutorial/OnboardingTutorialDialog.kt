package com.example.ui.tutorial

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.MandanaCornerBackdrop
import com.example.ui.theme.LocalTutorPalette

private data class TutorialStep(
    val badge: String,
    val title: String,
    val subtitle: String,
    val highlights: List<String>,
    val icon: ImageVector
)

private val TUTORIAL_STEPS = listOf(
    TutorialStep(
        badge = "WELCOME TO TUTOR CALENDAR",
        title = "Your Personal Teaching Command Centre",
        subtitle = "Track every company commitment, class, and open teaching slot in one calm workspace.",
        highlights = listOf(
            "Day tab shows your day-wise blocked events, clash warnings, and live DST clocks.",
            "Month tab gives a bird's-eye calendar of blocked days and open dates.",
            "Share Availability and + Add Block stay in the exact same spots on both Day and Month screens."
        ),
        icon = Icons.Rounded.CalendarMonth
    ),
    TutorialStep(
        badge = "SPLIT HOURS & BLOCKED LOGIC",
        title = "Multi-Part Working Hours & Clash Guard",
        subtitle = "Set your real daily teaching shifts and avoid double-booking across companies.",
        highlights = listOf(
            "Add split shifts per day (e.g., 4:00–11:00 AM & 5:00–8:00 PM IST) and tap 'Copy to All Days' in Settings.",
            "Every synced calendar event and every manual session counts under Blocked automatically.",
            "If two sessions overlap, Tutor Calendar alerts you and asks for confirmation before allowing the clash."
        ),
        icon = Icons.Rounded.Schedule
    ),
    TutorialStep(
        badge = "MULTI-CALENDAR & COMPANY TAGS",
        title = "Google Calendar + Multiple Links Sync",
        subtitle = "Keep all external schedules consolidated with clear company color tags.",
        highlights = listOf(
            "Connect your logged-in Google Calendar for two-way sync and pick its company tag.",
            "Add multiple secure HTTPS (.ics) calendar links—each tagged to its own teaching company.",
            "Foreground auto-refresh updates calendars every 30 seconds while open, with zero background battery drain."
        ),
        icon = Icons.Rounded.Sync
    ),
    TutorialStep(
        badge = "ALERTS, TIME ZONES & THEMES",
        title = "Heads-Up Reminders & Parent Sharing",
        subtitle = "Never miss a class and reply to parents across US & international time zones in seconds.",
        highlights = listOf(
            "Enable WhatsApp-style top push reminders (5 min or custom) with suggested or custom tones.",
            "Selected time zones float to the top in Settings and automatically adjust for EST/EDT, CST/CDT, PST/PDT.",
            "Switch between 4 Mandana-inspired themes (including OLED Midnight Slate) anytime in Settings."
        ),
        icon = Icons.Rounded.NotificationsActive
    )
)

@Composable
fun OnboardingTutorialDialog(
    onFinish: () -> Unit
) {
    val palette = LocalTutorPalette.current
    var pageIndex by remember { mutableIntStateOf(0) }
    val step = TUTORIAL_STEPS[pageIndex]
    val isLast = pageIndex == TUTORIAL_STEPS.lastIndex

    Dialog(
        onDismissRequest = onFinish,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
                .testTag("onboarding_tutorial_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Mandana-accented Hero Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .background(palette.accentSoft)
                ) {
                    MandanaCornerBackdrop(
                        modifier = Modifier.matchParentSize()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surface,
                                border = BorderStroke(1.dp, palette.accentBorder)
                            ) {
                                Text(
                                    text = "${pageIndex + 1} / ${TUTORIAL_STEPS.size} · ${step.badge}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accentDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            TextButton(
                                onClick = onFinish,
                                modifier = Modifier.testTag("tutorial_skip_button")
                            ) {
                                Text("Skip", color = palette.inkSecondary)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.accent,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = step.icon,
                                        contentDescription = null,
                                        tint = if (palette.isDark) Color(0xFF0B1120) else Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.ink,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = step.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.inkSecondary
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        step.highlights.forEach { bullet ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.background,
                                border = BorderStroke(1.dp, palette.border)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = bullet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.ink
                                    )
                                }
                            }
                        }
                    }

                    // Step indicator dots
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TUTORIAL_STEPS.indices.forEach { idx ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .height(7.dp)
                                    .width(if (idx == pageIndex) 22.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(if (idx == pageIndex) palette.accent else palette.borderStrong)
                            )
                        }
                    }

                    // Footer buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (pageIndex > 0) {
                            OutlinedButton(
                                onClick = { pageIndex-- },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("tutorial_back_button")
                            ) {
                                Text("Back")
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        Button(
                            onClick = {
                                if (isLast) onFinish() else pageIndex++
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = if (palette.isDark) Color(0xFF0B1120) else Color.White
                            ),
                            modifier = Modifier.testTag("tutorial_next_button")
                        ) {
                            Text(if (isLast) "Get Started" else "Next")
                        }
                    }
                }
            }
        }
    }
}
