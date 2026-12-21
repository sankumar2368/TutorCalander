package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.SessionLiveStatus
import com.example.ui.theme.LocalTutorPalette
import com.example.ui.theme.MonoFontFamily
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SHORT_DAY_MONTH_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", Locale.US)

fun formatShortDayMonth(date: LocalDate): String = date.format(SHORT_DAY_MONTH_FORMATTER)

/**
 * Compact status pill rendered in small font on session blocks:
 * - LIVE: currently ongoing session
 * - UPCOMING: very next scheduled session
 */
@Composable
fun SessionStatusPill(
    status: SessionLiveStatus,
    compact: Boolean = false,
    onDarkBackground: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (status == SessionLiveStatus.NONE) return
    val palette = LocalTutorPalette.current
    val isLive = status == SessionLiveStatus.LIVE

    val bgColor = when {
        isLive -> palette.danger
        onDarkBackground -> Color.Black.copy(alpha = 0.55f)
        else -> palette.accentSoft
    }
    val fgColor = when {
        isLive -> Color.White
        onDarkBackground -> Color.White
        else -> palette.accentDark
    }
    val border = when {
        isLive -> null
        onDarkBackground -> BorderStroke(0.5.dp, Color.White.copy(alpha = 0.55f))
        else -> BorderStroke(0.75.dp, palette.accentBorder)
    }

    Surface(
        shape = RoundedCornerShape(5.dp),
        color = bgColor,
        border = border,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 4.dp else 6.dp,
                vertical = if (compact) 1.dp else 2.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLive) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 4.dp else 5.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = if (isLive) {
                    stringResource(R.string.label_live)
                } else {
                    stringResource(R.string.label_upcoming)
                },
                fontSize = if (compact) 7.5.sp else 9.sp,
                lineHeight = if (compact) 9.sp else 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

/**
 * Tiny date stamp (e.g., "22 Dec") shown on session cards across Day, Week, and Month views.
 */
@Composable
fun SessionDateStamp(
    date: LocalDate,
    modifier: Modifier = Modifier
) {
    val palette = LocalTutorPalette.current
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = palette.background,
        border = BorderStroke(0.75.dp, palette.border),
        modifier = modifier
    ) {
        Text(
            text = formatShortDayMonth(date),
            fontFamily = MonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.inkSecondary,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            maxLines = 1
        )
    }
}
