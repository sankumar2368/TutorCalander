package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.AppThemeId

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun TutorCalendarTheme(
    themeId: AppThemeId = AppThemeId.DAYLIGHT_STUDIO,
    content: @Composable () -> Unit
) {
    val palette = paletteForTheme(themeId)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color(0xFF0B1120),
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accentDark,
            secondary = palette.available,
            onSecondary = Color(0xFF0B1120),
            secondaryContainer = palette.availableSoft,
            onSecondaryContainer = palette.availableDark,
            tertiary = palette.conflict,
            onTertiary = Color(0xFF0B1120),
            tertiaryContainer = palette.conflictSoft,
            onTertiaryContainer = palette.conflict,
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.border,
            outlineVariant = palette.borderStrong,
            error = palette.danger,
            onError = Color.White,
            errorContainer = palette.dangerSoft,
            onErrorContainer = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accentDark,
            secondary = palette.available,
            onSecondary = Color.White,
            secondaryContainer = palette.availableSoft,
            onSecondaryContainer = palette.availableDark,
            tertiary = palette.conflict,
            onTertiary = Color.White,
            tertiaryContainer = palette.conflictSoft,
            onTertiaryContainer = Color(0xFF92400E),
            background = palette.background,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.border,
            outlineVariant = palette.borderStrong,
            error = palette.danger,
            onError = Color.White,
            errorContainer = palette.dangerSoft,
            onErrorContainer = Color(0xFF991B1B)
        )
    }

    CompositionLocalProvider(LocalTutorPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = StudioShapes,
            content = content
        )
    }
}
