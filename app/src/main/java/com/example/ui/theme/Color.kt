package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.AppThemeId

// Crisp Daylight Studio — Default Editorial Porcelain & Cobalt Palette tokens
val StudioPorcelain = Color(0xFFF8FAFC)
val StudioWhite = Color(0xFFFFFFFF)
val StudioSurfaceMuted = Color(0xFFF1F5F9)
val StudioBorder = Color(0xFFE2E8F0)
val StudioBorderStrong = Color(0xFFCBD5E1)

val SlateInk = Color(0xFF0F172A)
val SlateSecondary = Color(0xFF475569)
val SlateMuted = Color(0xFF64748B)

val EditorialCobalt = Color(0xFF2563EB)
val EditorialCobaltDark = Color(0xFF1D4ED8)
val EditorialCobaltSoft = Color(0xFFEFF6FF)
val EditorialCobaltBorder = Color(0xFFBFDBFE)

val AvailableEmerald = Color(0xFF059669)
val AvailableEmeraldDark = Color(0xFF047857)
val AvailableEmeraldSoft = Color(0xFFECFDF5)
val AvailableEmeraldBorder = Color(0xFFA7F3D0)

val ConflictAmber = Color(0xFFD97706)
val ConflictAmberSoft = Color(0xFFFFFBEB)
val ConflictAmberBorder = Color(0xFFFDE68A)

val DangerRose = Color(0xFFDC2626)
val DangerRoseSoft = Color(0xFFFEF2F2)
val DangerRoseBorder = Color(0xFFFECACA)

/**
 * Semantic theme palette powering Daylight Studio, Jaipur Mandana, Royal Indigo, and Midnight Slate.
 * Supports subtle Mandana & stamp accent tints across light and dark modes.
 */
@Immutable
data class TutorPalette(
    val themeId: AppThemeId,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val border: Color,
    val borderStrong: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentDark: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val available: Color,
    val availableDark: Color,
    val availableSoft: Color,
    val availableBorder: Color,
    val conflict: Color,
    val conflictSoft: Color,
    val conflictBorder: Color,
    val danger: Color,
    val dangerSoft: Color,
    val mandanaPattern: Color,
    val mandanaGold: Color
)

val DaylightStudioPalette = TutorPalette(
    themeId = AppThemeId.DAYLIGHT_STUDIO,
    isDark = false,
    background = StudioPorcelain,
    surface = StudioWhite,
    surfaceMuted = StudioSurfaceMuted,
    border = StudioBorder,
    borderStrong = StudioBorderStrong,
    ink = SlateInk,
    inkSecondary = SlateSecondary,
    inkMuted = SlateMuted,
    accent = EditorialCobalt,
    accentDark = EditorialCobaltDark,
    accentSoft = EditorialCobaltSoft,
    accentBorder = EditorialCobaltBorder,
    available = AvailableEmerald,
    availableDark = AvailableEmeraldDark,
    availableSoft = AvailableEmeraldSoft,
    availableBorder = AvailableEmeraldBorder,
    conflict = ConflictAmber,
    conflictSoft = ConflictAmberSoft,
    conflictBorder = ConflictAmberBorder,
    danger = DangerRose,
    dangerSoft = DangerRoseSoft,
    mandanaPattern = Color(0xFF2563EB).copy(alpha = 0.14f),
    mandanaGold = Color(0xFFD97706)
)

val JaipurTerracottaPalette = TutorPalette(
    themeId = AppThemeId.JAIPUR_TERRACOTTA,
    isDark = false,
    background = Color(0xFFFBF7F2),
    surface = Color(0xFFFFFDF9),
    surfaceMuted = Color(0xFFF5EDE3),
    border = Color(0xFFE7D8C9),
    borderStrong = Color(0xFFD6C0AA),
    ink = Color(0xFF271811),
    inkSecondary = Color(0xFF5D4437),
    inkMuted = Color(0xFF83685A),
    accent = Color(0xFFC2410C),
    accentDark = Color(0xFF9A3412),
    accentSoft = Color(0xFFFFF4ED),
    accentBorder = Color(0xFFFED7AA),
    available = Color(0xFF0F766E),
    availableDark = Color(0xFF115E59),
    availableSoft = Color(0xFFF0FDFA),
    availableBorder = Color(0xFF99F6E4),
    conflict = Color(0xFFB45309),
    conflictSoft = Color(0xFFFFFBEB),
    conflictBorder = Color(0xFFFDE68A),
    danger = Color(0xFFB91C1C),
    dangerSoft = Color(0xFFFEF2F2),
    mandanaPattern = Color(0xFFC2410C).copy(alpha = 0.16f),
    mandanaGold = Color(0xFFB45309)
)

val RoyalIndigoPalette = TutorPalette(
    themeId = AppThemeId.ROYAL_INDIGO,
    isDark = false,
    background = Color(0xFFF5F6FC),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFECEFFD),
    border = Color(0xFFDCE1F5),
    borderStrong = Color(0xFFC2CBEB),
    ink = Color(0xFF131630),
    inkSecondary = Color(0xFF424A6B),
    inkMuted = Color(0xFF677094),
    accent = Color(0xFF3730A3),
    accentDark = Color(0xFF312E81),
    accentSoft = Color(0xFFEEF2FF),
    accentBorder = Color(0xFFC7D2FE),
    available = Color(0xFF047857),
    availableDark = Color(0xFF065F46),
    availableSoft = Color(0xFFECFDF5),
    availableBorder = Color(0xFFA7F3D0),
    conflict = Color(0xFFB45309),
    conflictSoft = Color(0xFFFFFBEB),
    conflictBorder = Color(0xFFFDE68A),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEF2F2),
    mandanaPattern = Color(0xFF3730A3).copy(alpha = 0.15f),
    mandanaGold = Color(0xFFD97706)
)

val MidnightSlatePalette = TutorPalette(
    themeId = AppThemeId.MIDNIGHT_SLATE,
    isDark = true,
    background = Color(0xFF0B1120),
    surface = Color(0xFF131C31),
    surfaceMuted = Color(0xFF1B2742),
    border = Color(0xFF263554),
    borderStrong = Color(0xFF364970),
    ink = Color(0xFFF1F5F9),
    inkSecondary = Color(0xFFCBD5E1),
    inkMuted = Color(0xFF94A3B8),
    accent = Color(0xFF60A5FA),
    accentDark = Color(0xFF93C5FD),
    accentSoft = Color(0xFF172554),
    accentBorder = Color(0xFF1E40AF),
    available = Color(0xFF34D399),
    availableDark = Color(0xFF6EE7B7),
    availableSoft = Color(0xFF064E3B).copy(alpha = 0.45f),
    availableBorder = Color(0xFF059669).copy(alpha = 0.55f),
    conflict = Color(0xFFFBBF24),
    conflictSoft = Color(0xFF451A03).copy(alpha = 0.65f),
    conflictBorder = Color(0xFFB45309),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0xFF450A0A).copy(alpha = 0.6f),
    mandanaPattern = Color(0xFF60A5FA).copy(alpha = 0.16f),
    mandanaGold = Color(0xFFFBBF24)
)

val EmeraldGardenPalette = TutorPalette(
    themeId = AppThemeId.EMERALD_GARDEN,
    isDark = false,
    background = Color(0xFFF3F8F5),
    surface = Color(0xFFFCFFFD),
    surfaceMuted = Color(0xFFE7F2EC),
    border = Color(0xFFCDE2D6),
    borderStrong = Color(0xFFA6CBB6),
    ink = Color(0xFF10241B),
    inkSecondary = Color(0xFF355446),
    inkMuted = Color(0xFF5D7B6D),
    accent = Color(0xFF047857),
    accentDark = Color(0xFF065F46),
    accentSoft = Color(0xFFECFDF5),
    accentBorder = Color(0xFFA7F3D0),
    available = Color(0xFF0F766E),
    availableDark = Color(0xFF115E59),
    availableSoft = Color(0xFFF0FDFA),
    availableBorder = Color(0xFF99F6E4),
    conflict = Color(0xFFB45309),
    conflictSoft = Color(0xFFFFFBEB),
    conflictBorder = Color(0xFFFDE68A),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEF2F2),
    mandanaPattern = Color(0xFF047857).copy(alpha = 0.15f),
    mandanaGold = Color(0xFFC88A1E)
)

val SaffronLotusPalette = TutorPalette(
    themeId = AppThemeId.SAFFRON_LOTUS,
    isDark = false,
    background = Color(0xFFFFFAF3),
    surface = Color(0xFFFFFEFB),
    surfaceMuted = Color(0xFFFDF1DF),
    border = Color(0xFFF0D9BC),
    borderStrong = Color(0xFFE0BC92),
    ink = Color(0xFF2B170F),
    inkSecondary = Color(0xFF634031),
    inkMuted = Color(0xFF8C6655),
    accent = Color(0xFFB91C4A),
    accentDark = Color(0xFF911438),
    accentSoft = Color(0xFFFFF1F5),
    accentBorder = Color(0xFFFECDD9),
    available = Color(0xFF0F766E),
    availableDark = Color(0xFF115E59),
    availableSoft = Color(0xFFF0FDFA),
    availableBorder = Color(0xFF99F6E4),
    conflict = Color(0xFFD97706),
    conflictSoft = Color(0xFFFFFBEB),
    conflictBorder = Color(0xFFFDE68A),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEF2F2),
    mandanaPattern = Color(0xFFB91C4A).copy(alpha = 0.14f),
    mandanaGold = Color(0xFFD97706)
)

val PeacockTealPalette = TutorPalette(
    themeId = AppThemeId.PEACOCK_TEAL,
    isDark = false,
    background = Color(0xFFF2F9FA),
    surface = Color(0xFFFDFFFF),
    surfaceMuted = Color(0xFFE3F2F5),
    border = Color(0xFFC5E1E6),
    borderStrong = Color(0xFF9DC7D0),
    ink = Color(0xFF0E232B),
    inkSecondary = Color(0xFF345460),
    inkMuted = Color(0xFF5A7985),
    accent = Color(0xFF0E7490),
    accentDark = Color(0xFF155E75),
    accentSoft = Color(0xFFECFEFF),
    accentBorder = Color(0xFFA5F3FC),
    available = Color(0xFF059669),
    availableDark = Color(0xFF047857),
    availableSoft = Color(0xFFECFDF5),
    availableBorder = Color(0xFFA7F3D0),
    conflict = Color(0xFFD97706),
    conflictSoft = Color(0xFFFFFBEB),
    conflictBorder = Color(0xFFFDE68A),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEF2F2),
    mandanaPattern = Color(0xFF0E7490).copy(alpha = 0.15f),
    mandanaGold = Color(0xFFD97706)
)

val ObsidianGoldPalette = TutorPalette(
    themeId = AppThemeId.OBSIDIAN_GOLD,
    isDark = true,
    background = Color(0xFF0E0C0A),
    surface = Color(0xFF181512),
    surfaceMuted = Color(0xFF241F1A),
    border = Color(0xFF362E25),
    borderStrong = Color(0xFF4D4134),
    ink = Color(0xFFF8F4EC),
    inkSecondary = Color(0xFFD6CCBE),
    inkMuted = Color(0xFFA39686),
    accent = Color(0xFFEAB308),
    accentDark = Color(0xFFFACC15),
    accentSoft = Color(0xFF332609),
    accentBorder = Color(0xFF713F12),
    available = Color(0xFF34D399),
    availableDark = Color(0xFF6EE7B7),
    availableSoft = Color(0xFF064E3B).copy(alpha = 0.45f),
    availableBorder = Color(0xFF059669).copy(alpha = 0.55f),
    conflict = Color(0xFFFB923C),
    conflictSoft = Color(0xFF431407).copy(alpha = 0.65f),
    conflictBorder = Color(0xFFC2410C),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0xFF450A0A).copy(alpha = 0.6f),
    mandanaPattern = Color(0xFFEAB308).copy(alpha = 0.16f),
    mandanaGold = Color(0xFFFACC15)
)

fun paletteForTheme(themeId: AppThemeId): TutorPalette = when (themeId) {
    AppThemeId.DAYLIGHT_STUDIO -> DaylightStudioPalette
    AppThemeId.JAIPUR_TERRACOTTA -> JaipurTerracottaPalette
    AppThemeId.ROYAL_INDIGO -> RoyalIndigoPalette
    AppThemeId.MIDNIGHT_SLATE -> MidnightSlatePalette
    AppThemeId.EMERALD_GARDEN -> EmeraldGardenPalette
    AppThemeId.SAFFRON_LOTUS -> SaffronLotusPalette
    AppThemeId.PEACOCK_TEAL -> PeacockTealPalette
    AppThemeId.OBSIDIAN_GOLD -> ObsidianGoldPalette
}

val LocalTutorPalette = staticCompositionLocalOf { DaylightStudioPalette }

// Curated editorial color swatches for Schedule Sources
val SourceSwatchPalette: List<Pair<String, String>> = listOf(
    "#2563EB" to "Cobalt",
    "#0D9488" to "Teal",
    "#D97706" to "Amber",
    "#7C3AED" to "Violet",
    "#E11D48" to "Rose",
    "#0284C7" to "Sky",
    "#475569" to "Slate",
    "#EA580C" to "Terracotta",
    "#4F46E5" to "Indigo",
    "#16A34A" to "Forest"
)

fun parseHexColor(hex: String, fallback: Color = EditorialCobalt): Color {
    return try {
        val cleaned = hex.removePrefix("#")
        if (cleaned.length == 6) {
            Color(("FF$cleaned").toLong(16))
        } else {
            fallback
        }
    } catch (_: Exception) {
        fallback
    }
}
