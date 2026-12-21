package com.example.ui.theme

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import com.example.data.model.AppTheme
import com.example.data.model.AppThemePreset

data class StudioColorPalette(
    val isLight: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val primaryLight: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val secondaryLight: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val tertiaryLight: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val outline: Color,
    val outlineVariant: Color,
    val success: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val authCanvasBg: Color,
    val authGlowLeft: Color,
    val authGlowRight: Color,
    val authCardBg: Color,
    val authCardBorder: Color,
    val authPrimaryBtnBg: Color,
    val authPrimaryBtnBorder: Color,
    val authSecondaryBtnBg: Color,
    val authSecondaryBtnBorder: Color,
    val authPillBg: Color,
    val authPillBorder: Color,
    val authEmblemStart: Color,
    val authEmblemMid: Color,
    val authEmblemEnd: Color,
    val authTextPrimary: Color,
    val authTextSecondary: Color,
    val authTextMuted: Color,
    val authPillText: Color
)

/**
 * Colorful, welcoming, family-friendly Light Mode palette:
 * Clean pure-white backgrounds, bright sky blue & playful purple accents,
 * soft pastel containers, and crisp high-contrast ink for kids & adults.
 */
val BrightSkyFamilyPalette = StudioColorPalette(
    isLight = true,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFF7F9FF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFF2F5FF),
    surfaceHighest = Color(0xFFE6ECFF),
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    primaryLight = Color(0xFF1D4ED8),
    secondary = Color(0xFF7C3AED),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDE9FE),
    secondaryLight = Color(0xFF5B21B6),
    tertiary = Color(0xFFEC4899),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFCE7F3),
    tertiaryLight = Color(0xFF9D174D),
    inkPrimary = Color(0xFF141B34),
    inkSecondary = Color(0xFF515E80),
    outline = Color(0xFF93C5FD),
    outlineVariant = Color(0xFFE2E8F8),
    success = Color(0xFF16A34A),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
    authCanvasBg = Color(0xFFF7F9FF),
    authGlowLeft = Color(0xFFBFDBFE),
    authGlowRight = Color(0xFFDDD6FE),
    authCardBg = Color(0xFFFFFFFF),
    authCardBorder = Color(0xFFDCE6FF),
    authPrimaryBtnBg = Color(0xFF2563EB),
    authPrimaryBtnBorder = Color(0xFF60A5FA),
    authSecondaryBtnBg = Color(0xFFF5F3FF),
    authSecondaryBtnBorder = Color(0xFFDDD6FE),
    authPillBg = Color(0xFFFFFFFF),
    authPillBorder = Color(0xFFDCE6FF),
    authEmblemStart = Color(0xFF38BDF8),
    authEmblemMid = Color(0xFF3B82F6),
    authEmblemEnd = Color(0xFF8B5CF6),
    authTextPrimary = Color(0xFF141B34),
    authTextSecondary = Color(0xFF475577),
    authTextMuted = Color(0xFF687699),
    authPillText = Color(0xFF1E3A8A)
)

// Playful pastel card tokens for Home, Explore & Create feature tiles
val PastelSkyBg = Color(0xFFEFF6FF)
val PastelSkyBorder = Color(0xFFBFDBFE)
val PastelSkyAccent = Color(0xFF2563EB)

val PastelPurpleBg = Color(0xFFF5F3FF)
val PastelPurpleBorder = Color(0xFFDDD6FE)
val PastelPurpleAccent = Color(0xFF7C3AED)

val PastelMintBg = Color(0xFFECFDF5)
val PastelMintBorder = Color(0xFFA7F3D0)
val PastelMintAccent = Color(0xFF059669)

val PastelPeachBg = Color(0xFFFFF7ED)
val PastelPeachBorder = Color(0xFFFED7AA)
val PastelPeachAccent = Color(0xFFEA580C)

val PastelPinkBg = Color(0xFFFDF2F8)
val PastelPinkBorder = Color(0xFFFBCFE8)
val PastelPinkAccent = Color(0xFFDB2777)

/**
 * Clean, airy, fresh botanical green & pure-white Family-Friendly light theme
 * with soft mint accents, rounded card depth, and crisp dark-forest typography.
 */
val FreshMintFamilyPalette = StudioColorPalette(
    isLight = true,
    background = Color(0xFFF3FAF6),
    surface = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFECF8F1),
    surfaceHighest = Color(0xFFD9F2E4),
    primary = Color(0xFF16A34A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCFCE7),
    primaryLight = Color(0xFF0A5C2E),
    secondary = Color(0xFF0D9488),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    secondaryLight = Color(0xFF115E59),
    tertiary = Color(0xFF10B981),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD1FAE5),
    tertiaryLight = Color(0xFF065F46),
    inkPrimary = Color(0xFF0F2419),
    inkSecondary = Color(0xFF4A6859),
    outline = Color(0xFF6EE7B7),
    outlineVariant = Color(0xFFD4ECDE),
    success = Color(0xFF16A34A),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
    authCanvasBg = Color(0xFFF3FAF6),
    authGlowLeft = Color(0xFFA7F3D0),
    authGlowRight = Color(0xFFBBF7D0),
    authCardBg = Color(0xFFFFFFFF),
    authCardBorder = Color(0xFFC8EBD7),
    authPrimaryBtnBg = Color(0xFF16A34A),
    authPrimaryBtnBorder = Color(0xFF22C55E),
    authSecondaryBtnBg = Color(0xFFF0FBF4),
    authSecondaryBtnBorder = Color(0xFFBBE5CC),
    authPillBg = Color(0xFFFFFFFF),
    authPillBorder = Color(0xFFCDEBD9),
    authEmblemStart = Color(0xFF4ADE80),
    authEmblemMid = Color(0xFF16A34A),
    authEmblemEnd = Color(0xFF0D9488),
    authTextPrimary = Color(0xFF0F2419),
    authTextSecondary = Color(0xFF3E5B4C),
    authTextMuted = Color(0xFF5D7A6B),
    authPillText = Color(0xFF14532D)
)

val EmeraldAmoledPalette = StudioColorPalette(
    isLight = false,
    background = Color(0xFF000000),
    surface = Color(0xFF050806),
    surfaceLow = Color(0xFF060A07),
    surfaceContainer = Color(0xFF0B120D),
    surfaceHigh = Color(0xFF101B14),
    surfaceHighest = Color(0xFF17261C),
    primary = Color(0xFF35E06C),
    onPrimary = Color(0xFF021A0A),
    primaryContainer = Color(0xFF0B4621),
    primaryLight = Color(0xFFA7F7C0),
    secondary = Color(0xFF18C964),
    onSecondary = Color(0xFF021A0A),
    secondaryContainer = Color(0xFF09391C),
    secondaryLight = Color(0xFF86EFAC),
    tertiary = Color(0xFF6EF2A0),
    onTertiary = Color(0xFF03210E),
    tertiaryContainer = Color(0xFF0E4023),
    tertiaryLight = Color(0xFFC6FCE0),
    inkPrimary = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFA6BCAD),
    outline = Color(0xFF2CE06B),
    outlineVariant = Color(0xFF1D5E34),
    success = Color(0xFF35E06C),
    error = Color(0xFFFF5C72),
    onError = Color(0xFF470010),
    errorContainer = Color(0xFF5A0D1E),
    onErrorContainer = Color(0xFFFFD9DE),
    authCanvasBg = Color(0xFF000000),
    authGlowLeft = Color(0xFF105C2B),
    authGlowRight = Color(0xFF0A401E),
    authCardBg = Color(0xFF070D09),
    authCardBorder = Color(0xFF2CE06B),
    authPrimaryBtnBg = Color(0xFF35E06C),
    authPrimaryBtnBorder = Color(0xFF7CF7A9),
    authSecondaryBtnBg = Color(0xFF0A140D),
    authSecondaryBtnBorder = Color(0xFF249E4E),
    authPillBg = Color(0xFF09120C),
    authPillBorder = Color(0xFF228B46),
    authEmblemStart = Color(0xFF7CF7A9),
    authEmblemMid = Color(0xFF35E06C),
    authEmblemEnd = Color(0xFF12B75B),
    authTextPrimary = Color(0xFFFFFFFF),
    authTextSecondary = Color(0xFFB3C9BA),
    authTextMuted = Color(0xFF7C9986),
    authPillText = Color(0xFFD6FCE2)
)

val ClassicCyanPalette = StudioColorPalette(
    isLight = false,
    background = Color(0xFF000000),
    surface = Color(0xFF05080D),
    surfaceLow = Color(0xFF070B12),
    surfaceContainer = Color(0xFF0C121D),
    surfaceHigh = Color(0xFF121C2B),
    surfaceHighest = Color(0xFF1A283C),
    primary = Color(0xFF28D7F4),
    onPrimary = Color(0xFF02161E),
    primaryContainer = Color(0xFF093B4A),
    primaryLight = Color(0xFFAEEFFF),
    secondary = Color(0xFF6B8CFF),
    onSecondary = Color(0xFF06112E),
    secondaryContainer = Color(0xFF152757),
    secondaryLight = Color(0xFFC2D1FF),
    tertiary = Color(0xFF62E7FF),
    onTertiary = Color(0xFF021A22),
    tertiaryContainer = Color(0xFF0D4050),
    tertiaryLight = Color(0xFFC8F7FF),
    inkPrimary = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFA8B9CE),
    outline = Color(0xFF28D7F4),
    outlineVariant = Color(0xFF1E4C63),
    success = Color(0xFF35E06C),
    error = Color(0xFFFF5C72),
    onError = Color(0xFF470010),
    errorContainer = Color(0xFF5A0D1E),
    onErrorContainer = Color(0xFFFFD9DE),
    authCanvasBg = Color(0xFF000000),
    authGlowLeft = Color(0xFF0E4964),
    authGlowRight = Color(0xFF1B2B63),
    authCardBg = Color(0xFF070C14),
    authCardBorder = Color(0xFF28D7F4),
    authPrimaryBtnBg = Color(0xFF28D7F4),
    authPrimaryBtnBorder = Color(0xFF8BEFFF),
    authSecondaryBtnBg = Color(0xFF0A1320),
    authSecondaryBtnBorder = Color(0xFF228EA8),
    authPillBg = Color(0xFF09121E),
    authPillBorder = Color(0xFF1D748D),
    authEmblemStart = Color(0xFF8BEFFF),
    authEmblemMid = Color(0xFF28D7F4),
    authEmblemEnd = Color(0xFF5C82FF),
    authTextPrimary = Color(0xFFFFFFFF),
    authTextSecondary = Color(0xFFB3C7DC),
    authTextMuted = Color(0xFF7B93AC),
    authPillText = Color(0xFFD9F8FF)
)

val RoyalGoldAmoledPalette = StudioColorPalette(
    isLight = false,
    background = Color(0xFF000000),
    surface = Color(0xFF090704),
    surfaceLow = Color(0xFF0D0A05),
    surfaceContainer = Color(0xFF161108),
    surfaceHigh = Color(0xFF21190B),
    surfaceHighest = Color(0xFF2E2310),
    primary = Color(0xFFF5B942),
    onPrimary = Color(0xFF1E1300),
    primaryContainer = Color(0xFF4D3506),
    primaryLight = Color(0xFFFFE4A3),
    secondary = Color(0xFFE09724),
    onSecondary = Color(0xFF1E1200),
    secondaryContainer = Color(0xFF422B05),
    secondaryLight = Color(0xFFFFD88A),
    tertiary = Color(0xFFFFD166),
    onTertiary = Color(0xFF211500),
    tertiaryContainer = Color(0xFF4A3408),
    tertiaryLight = Color(0xFFFFEDC0),
    inkPrimary = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFC9BEA8),
    outline = Color(0xFFF5B942),
    outlineVariant = Color(0xFF694B14),
    success = Color(0xFF35E06C),
    error = Color(0xFFFF5C72),
    onError = Color(0xFF470010),
    errorContainer = Color(0xFF5A0D1E),
    onErrorContainer = Color(0xFFFFD9DE),
    authCanvasBg = Color(0xFF000000),
    authGlowLeft = Color(0xFF5E4108),
    authGlowRight = Color(0xFF452D05),
    authCardBg = Color(0xFF0D0A05),
    authCardBorder = Color(0xFFF5B942),
    authPrimaryBtnBg = Color(0xFFF5B942),
    authPrimaryBtnBorder = Color(0xFFFFDF8F),
    authSecondaryBtnBg = Color(0xFF140F06),
    authSecondaryBtnBorder = Color(0xFFA6781E),
    authPillBg = Color(0xFF130E06),
    authPillBorder = Color(0xFF8C6418),
    authEmblemStart = Color(0xFFFFE59E),
    authEmblemMid = Color(0xFFF5B942),
    authEmblemEnd = Color(0xFFD68917),
    authTextPrimary = Color(0xFFFFFFFF),
    authTextSecondary = Color(0xFFD4C7AE),
    authTextMuted = Color(0xFF9C8D71),
    authPillText = Color(0xFFFFF0C8)
)

val CrimsonAmoledPalette = StudioColorPalette(
    isLight = false,
    background = Color(0xFF000000),
    surface = Color(0xFF0A0506),
    surfaceLow = Color(0xFF0F0709),
    surfaceContainer = Color(0xFF190B0E),
    surfaceHigh = Color(0xFF251015),
    surfaceHighest = Color(0xFF33161D),
    primary = Color(0xFFFF4D6D),
    onPrimary = Color(0xFF260008),
    primaryContainer = Color(0xFF590D1E),
    primaryLight = Color(0xFFFFB8C6),
    secondary = Color(0xFFE63956),
    onSecondary = Color(0xFF240007),
    secondaryContainer = Color(0xFF4D0A18),
    secondaryLight = Color(0xFFFF9EB0),
    tertiary = Color(0xFFFF758F),
    onTertiary = Color(0xFF29000A),
    tertiaryContainer = Color(0xFF541020),
    tertiaryLight = Color(0xFFFFCCD6),
    inkPrimary = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFCBB0B6),
    outline = Color(0xFFFF4D6D),
    outlineVariant = Color(0xFF6E1E30),
    success = Color(0xFF35E06C),
    error = Color(0xFFFF5C72),
    onError = Color(0xFF470010),
    errorContainer = Color(0xFF5A0D1E),
    onErrorContainer = Color(0xFFFFD9DE),
    authCanvasBg = Color(0xFF000000),
    authGlowLeft = Color(0xFF641124),
    authGlowRight = Color(0xFF470B19),
    authCardBg = Color(0xFF0E0709),
    authCardBorder = Color(0xFFFF4D6D),
    authPrimaryBtnBg = Color(0xFFFF4D6D),
    authPrimaryBtnBorder = Color(0xFFFF9EB0),
    authSecondaryBtnBg = Color(0xFF160A0D),
    authSecondaryBtnBorder = Color(0xFFB32E49),
    authPillBg = Color(0xFF14090C),
    authPillBorder = Color(0xFF96243B),
    authEmblemStart = Color(0xFFFFA8B9),
    authEmblemMid = Color(0xFFFF4D6D),
    authEmblemEnd = Color(0xFFD9264A),
    authTextPrimary = Color(0xFFFFFFFF),
    authTextSecondary = Color(0xFFD6BAC0),
    authTextMuted = Color(0xFF9E7B83),
    authPillText = Color(0xFFFFDCE3)
)

/**
 * Sleek Midnight Blue & Purple Dark Mode counterpart to BrightSkyFamilyPalette,
 * keeping the app's bright blue & purple brand identity when Dark or System Dark is active.
 */
val MidnightSkyDarkPalette = StudioColorPalette(
    isLight = false,
    background = Color(0xFF090E1A),
    surface = Color(0xFF0F1629),
    surfaceLow = Color(0xFF121A30),
    surfaceContainer = Color(0xFF17213B),
    surfaceHigh = Color(0xFF1E2B4A),
    surfaceHighest = Color(0xFF27375D),
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF061A3A),
    primaryContainer = Color(0xFF1A3668),
    primaryLight = Color(0xFFDBEAFE),
    secondary = Color(0xFFA78BFA),
    onSecondary = Color(0xFF1F0E47),
    secondaryContainer = Color(0xFF35216B),
    secondaryLight = Color(0xFFEDE9FE),
    tertiary = Color(0xFFF472B6),
    onTertiary = Color(0xFF3D0722),
    tertiaryContainer = Color(0xFF5D183B),
    tertiaryLight = Color(0xFFFCE7F3),
    inkPrimary = Color(0xFFF8FAFC),
    inkSecondary = Color(0xFFA9B7D4),
    outline = Color(0xFF60A5FA),
    outlineVariant = Color(0xFF28385E),
    success = Color(0xFF34D399),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF470010),
    errorContainer = Color(0xFF5A0D1E),
    onErrorContainer = Color(0xFFFFD9DE),
    authCanvasBg = Color(0xFF090E1A),
    authGlowLeft = Color(0xFF1D4ED8),
    authGlowRight = Color(0xFF6D28D9),
    authCardBg = Color(0xFF121A30),
    authCardBorder = Color(0xFF3B82F6),
    authPrimaryBtnBg = Color(0xFF3B82F6),
    authPrimaryBtnBorder = Color(0xFF93C5FD),
    authSecondaryBtnBg = Color(0xFF1B1F3B),
    authSecondaryBtnBorder = Color(0xFF7C3AED),
    authPillBg = Color(0xFF162038),
    authPillBorder = Color(0xFF2E4370),
    authEmblemStart = Color(0xFF38BDF8),
    authEmblemMid = Color(0xFF60A5FA),
    authEmblemEnd = Color(0xFFA78BFA),
    authTextPrimary = Color(0xFFF8FAFC),
    authTextSecondary = Color(0xFFC2CEE6),
    authTextMuted = Color(0xFF8C9EC2),
    authPillText = Color(0xFFDBEAFE)
)

fun paletteForThemePreset(preset: AppThemePreset): StudioColorPalette = when (preset) {
    AppThemePreset.BRIGHT_SKY_FAMILY -> BrightSkyFamilyPalette
    AppThemePreset.FRESH_MINT_FAMILY -> FreshMintFamilyPalette
    AppThemePreset.EMERALD_AMOLED -> EmeraldAmoledPalette
    AppThemePreset.CLASSIC_CYAN -> ClassicCyanPalette
    AppThemePreset.ROYAL_GOLD_AMOLED -> RoyalGoldAmoledPalette
    AppThemePreset.CRIMSON_AMOLED -> CrimsonAmoledPalette
}

fun resolveStudioPalette(
    appTheme: AppTheme,
    themePreset: AppThemePreset,
    isSystemDark: Boolean
): StudioColorPalette {
    val presetPalette = paletteForThemePreset(themePreset)
    val useDark = when (appTheme) {
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
        AppTheme.SYSTEM -> isSystemDark
    }
    return if (useDark) {
        if (!presetPalette.isLight) presetPalette else MidnightSkyDarkPalette
    } else {
        if (presetPalette.isLight) presetPalette else BrightSkyFamilyPalette
    }
}

internal val ActiveStudioPaletteState = mutableStateOf(BrightSkyFamilyPalette)

val IsLightStudioTheme: Boolean get() = ActiveStudioPaletteState.value.isLight

// Dynamic snapshot-state-backed tokens so OTA theme updates recolor every screen immediately
val ObsidianBackground: Color get() = ActiveStudioPaletteState.value.background
val StudioSurface: Color get() = ActiveStudioPaletteState.value.surface
val StudioSurfaceLow: Color get() = ActiveStudioPaletteState.value.surfaceLow
val StudioSurfaceContainer: Color get() = ActiveStudioPaletteState.value.surfaceContainer
val StudioSurfaceHigh: Color get() = ActiveStudioPaletteState.value.surfaceHigh
val StudioSurfaceHighest: Color get() = ActiveStudioPaletteState.value.surfaceHighest

val EmeraldPrimary: Color get() = ActiveStudioPaletteState.value.primary
val EmeraldOnPrimary: Color get() = ActiveStudioPaletteState.value.onPrimary
val EmeraldContainer: Color get() = ActiveStudioPaletteState.value.primaryContainer
val EmeraldLight: Color get() = ActiveStudioPaletteState.value.primaryLight

val EmeraldJade: Color get() = ActiveStudioPaletteState.value.secondary
val EmeraldJadeDark: Color get() = ActiveStudioPaletteState.value.onSecondary
val EmeraldJadeContainer: Color get() = ActiveStudioPaletteState.value.secondaryContainer
val EmeraldJadeLight: Color get() = ActiveStudioPaletteState.value.secondaryLight

val EmeraldMint: Color get() = ActiveStudioPaletteState.value.tertiary
val EmeraldMintDark: Color get() = ActiveStudioPaletteState.value.onTertiary
val EmeraldMintContainer: Color get() = ActiveStudioPaletteState.value.tertiaryContainer
val EmeraldMintLight: Color get() = ActiveStudioPaletteState.value.tertiaryLight

// Semantic Aliases mapped directly to active palette across all screens
val ElectricCyan: Color get() = ActiveStudioPaletteState.value.primary
val ElectricCyanDark: Color get() = ActiveStudioPaletteState.value.onPrimary
val ElectricCyanContainer: Color get() = ActiveStudioPaletteState.value.primaryContainer
val ElectricCyanLight: Color get() = ActiveStudioPaletteState.value.primaryLight

val StudioViolet: Color get() = ActiveStudioPaletteState.value.secondary
val StudioVioletDark: Color get() = ActiveStudioPaletteState.value.onSecondary
val StudioVioletContainer: Color get() = ActiveStudioPaletteState.value.secondaryContainer
val StudioVioletLight: Color get() = ActiveStudioPaletteState.value.secondaryLight

val KineticMagenta: Color get() = ActiveStudioPaletteState.value.tertiary
val KineticMagentaDark: Color get() = ActiveStudioPaletteState.value.onTertiary
val KineticMagentaContainer: Color get() = ActiveStudioPaletteState.value.tertiaryContainer
val KineticMagentaLight: Color get() = ActiveStudioPaletteState.value.tertiaryLight

// High-Contrast Ink & Outlines
val StudioInkPrimary: Color get() = ActiveStudioPaletteState.value.inkPrimary
val StudioInkSecondary: Color get() = ActiveStudioPaletteState.value.inkSecondary
val StudioOutline: Color get() = ActiveStudioPaletteState.value.outline
val StudioOutlineVariant: Color get() = ActiveStudioPaletteState.value.outlineVariant

// Semantic Status Colors (automatically adapted for light & dark themes)
val StudioError: Color get() = ActiveStudioPaletteState.value.error
val StudioOnError: Color get() = ActiveStudioPaletteState.value.onError
val StudioErrorContainer: Color get() = ActiveStudioPaletteState.value.errorContainer
val StudioOnErrorContainer: Color get() = ActiveStudioPaletteState.value.onErrorContainer

val StudioSuccess: Color get() = ActiveStudioPaletteState.value.success
val StudioAmber = Color(0xFFF59E0B)

// Auth & Splash Palette
val AuthCanvasBg: Color get() = ActiveStudioPaletteState.value.authCanvasBg
val AuthGlowLeftViolet: Color get() = ActiveStudioPaletteState.value.authGlowLeft
val AuthGlowRightRose: Color get() = ActiveStudioPaletteState.value.authGlowRight
val AuthCardBg: Color get() = ActiveStudioPaletteState.value.authCardBg
val AuthCardBorder: Color get() = ActiveStudioPaletteState.value.authCardBorder
val AuthPrimaryBtnBg: Color get() = ActiveStudioPaletteState.value.authPrimaryBtnBg
val AuthPrimaryBtnBorder: Color get() = ActiveStudioPaletteState.value.authPrimaryBtnBorder
val AuthSecondaryBtnBg: Color get() = ActiveStudioPaletteState.value.authSecondaryBtnBg
val AuthSecondaryBtnBorder: Color get() = ActiveStudioPaletteState.value.authSecondaryBtnBorder
val AuthPillBg: Color get() = ActiveStudioPaletteState.value.authPillBg
val AuthPillBorder: Color get() = ActiveStudioPaletteState.value.authPillBorder
val AuthEmblemStart: Color get() = ActiveStudioPaletteState.value.authEmblemStart
val AuthEmblemMid: Color get() = ActiveStudioPaletteState.value.authEmblemMid
val AuthEmblemEnd: Color get() = ActiveStudioPaletteState.value.authEmblemEnd
val AuthTextPrimary: Color get() = ActiveStudioPaletteState.value.authTextPrimary
val AuthTextSecondary: Color get() = ActiveStudioPaletteState.value.authTextSecondary
val AuthTextMuted: Color get() = ActiveStudioPaletteState.value.authTextMuted
val AuthPillText: Color get() = ActiveStudioPaletteState.value.authPillText

// Official Google Multicolor G Brand Palette
val GoogleBrandBlue = Color(0xFF4285F4)
val GoogleBrandRed = Color(0xFFEA4335)
val GoogleBrandYellow = Color(0xFFFBBC05)
val GoogleBrandGreen = Color(0xFF34A853)
