package com.fsauth.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.fsauth.app.domain.model.AppThemeMode

@Immutable
data class FSAuthColors(
    val isDark: Boolean,
    val primary: Color,
    val primaryHover: Color,
    val primarySoft: Color,
    val primarySoftBorder: Color,
    val onPrimary: Color,
    val brandGradStart: Color,
    val brandGradMid: Color,
    val brandGradEnd: Color,
    val wordmarkGradStart: Color,
    val wordmarkGradMid: Color,
    val wordmarkGradEnd: Color,

    val bgPage: Color,
    val bgSurface: Color,
    val bgSurfaceElevated: Color,
    val bgSurfaceMuted: Color,
    val bgInput: Color,
    val bgChip: Color,
    val bgChipActive: Color,
    val heroCardStart: Color,
    val heroCardEnd: Color,

    val borderHairline: Color,
    val borderStrong: Color,

    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,

    val pwLetter: Color,
    val pwDigit: Color,
    val pwSymbol: Color,
    val pwBg: Color,

    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,

    val tintIndigoBg: Color,
    val tintIndigoFg: Color,
    val tintVioletBg: Color,
    val tintVioletFg: Color,
    val tintSkyBg: Color,
    val tintSkyFg: Color,
    val tintEmeraldBg: Color,
    val tintEmeraldFg: Color,
    val tintAmberBg: Color,
    val tintAmberFg: Color,
    val tintRoseBg: Color,
    val tintRoseFg: Color,
    val tintSlateBg: Color,
    val tintSlateFg: Color,

    val navBg: Color,
    val scrim: Color,
    val snackbarBg: Color,
    val snackbarText: Color
)

val LightFSAuthColors = FSAuthColors(
    isDark = false,
    primary = Color(0xFF4F46E5),
    primaryHover = Color(0xFF4338CA),
    primarySoft = Color(0x174F46E5),
    primarySoftBorder = Color(0x384F46E5),
    onPrimary = Color(0xFFFFFFFF),
    brandGradStart = Color(0xFF4F46E5),
    brandGradMid = Color(0xFF6366F1),
    brandGradEnd = Color(0xFF0EA5E9),
    wordmarkGradStart = Color(0xFF4338CA),
    wordmarkGradMid = Color(0xFF6366F1),
    wordmarkGradEnd = Color(0xFF0284C7),

    bgPage = Color(0xFFF3F4F8),
    bgSurface = Color(0xFFFFFFFF),
    bgSurfaceElevated = Color(0xFFFFFFFF),
    bgSurfaceMuted = Color(0xFFECEEF4),
    bgInput = Color(0xFFEAEDF4),
    bgChip = Color(0xFFFFFFFF),
    bgChipActive = Color(0x1A4F46E5),
    heroCardStart = Color(0xFFFFFFFF),
    heroCardEnd = Color(0xFFF5F6FF),

    borderHairline = Color(0x140F172A),
    borderStrong = Color(0x240F172A),

    textPrimary = Color(0xFF111318),
    textSecondary = Color(0xFF5A6273),
    textTertiary = Color(0xFF8B93A4),

    pwLetter = Color(0xFF111318),
    pwDigit = Color(0xFF4F46E5),
    pwSymbol = Color(0xFFD97706),
    pwBg = Color(0xFFF6F7FB),

    success = Color(0xFF059669),
    successSoft = Color(0x1A059669),
    warning = Color(0xFFD97706),
    warningSoft = Color(0x1CD97706),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0x1ADC2626),

    tintIndigoBg = Color(0x1C4F46E5),
    tintIndigoFg = Color(0xFF4F46E5),
    tintVioletBg = Color(0x1C7C3AED),
    tintVioletFg = Color(0xFF7C3AED),
    tintSkyBg = Color(0x1C0284C7),
    tintSkyFg = Color(0xFF0284C7),
    tintEmeraldBg = Color(0x1C059669),
    tintEmeraldFg = Color(0xFF059669),
    tintAmberBg = Color(0x1FD97706),
    tintAmberFg = Color(0xFFD97706),
    tintRoseBg = Color(0x1AE11D48),
    tintRoseFg = Color(0xFFE11D48),
    tintSlateBg = Color(0x1C475569),
    tintSlateFg = Color(0xFF475569),

    navBg = Color(0xEBFFFFFF),
    scrim = Color(0x470F172A),
    snackbarBg = Color(0xFF181A22),
    snackbarText = Color(0xFFF9FAFB)
)

val WarmFSAuthColors = FSAuthColors(
    isDark = false,
    primary = Color(0xFF0F766E),
    primaryHover = Color(0xFF0D655E),
    primarySoft = Color(0x170F766E),
    primarySoftBorder = Color(0x3D0F766E),
    onPrimary = Color(0xFFFFFFFF),
    brandGradStart = Color(0xFF0F766E),
    brandGradMid = Color(0xFF0D9488),
    brandGradEnd = Color(0xFF0284C7),
    wordmarkGradStart = Color(0xFF0F766E),
    wordmarkGradMid = Color(0xFF0D9488),
    wordmarkGradEnd = Color(0xFF0284C7),

    bgPage = Color(0xFFF6F3EC),
    bgSurface = Color(0xFFFFFDF9),
    bgSurfaceElevated = Color(0xFFFFFDF9),
    bgSurfaceMuted = Color(0xFFEFEAE0),
    bgInput = Color(0xFFECE7DC),
    bgChip = Color(0xFFFFFDF9),
    bgChipActive = Color(0x1A0F766E),
    heroCardStart = Color(0xFFFFFDF9),
    heroCardEnd = Color(0xFFF2F7F5),

    borderHairline = Color(0x16292524),
    borderStrong = Color(0x26292524),

    textPrimary = Color(0xFF1C1917),
    textSecondary = Color(0xFF57534E),
    textTertiary = Color(0xFF8A847C),

    pwLetter = Color(0xFF1C1917),
    pwDigit = Color(0xFF0F766E),
    pwSymbol = Color(0xFFC2410C),
    pwBg = Color(0xFFF4F0E6),

    success = Color(0xFF059669),
    successSoft = Color(0x1C059669),
    warning = Color(0xFFB45309),
    warningSoft = Color(0x1CB45309),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0x1ADC2626),

    tintIndigoBg = Color(0x1C0F766E),
    tintIndigoFg = Color(0xFF0F766E),
    tintVioletBg = Color(0x1A6D28D9),
    tintVioletFg = Color(0xFF6D28D9),
    tintSkyBg = Color(0x1A0369A1),
    tintSkyFg = Color(0xFF0369A1),
    tintEmeraldBg = Color(0x1C059669),
    tintEmeraldFg = Color(0xFF059669),
    tintAmberBg = Color(0x1CB45309),
    tintAmberFg = Color(0xFFB45309),
    tintRoseBg = Color(0x1ABE123C),
    tintRoseFg = Color(0xFFBE123C),
    tintSlateBg = Color(0x1C57534E),
    tintSlateFg = Color(0xFF57534E),

    navBg = Color(0xEBFFFDF9),
    scrim = Color(0x471C1917),
    snackbarBg = Color(0xFF1C1917),
    snackbarText = Color(0xFFFAFAF9)
)

val DarkFSAuthColors = FSAuthColors(
    isDark = true,
    primary = Color(0xFF6366F1),
    primaryHover = Color(0xFF818CF8),
    primarySoft = Color(0x266366F1),
    primarySoftBorder = Color(0x4D818CF8),
    onPrimary = Color(0xFFFFFFFF),
    brandGradStart = Color(0xFF4F46E5),
    brandGradMid = Color(0xFF6366F1),
    brandGradEnd = Color(0xFF0EA5E9),
    wordmarkGradStart = Color(0xFFA5B4FC),
    wordmarkGradMid = Color(0xFF818CF8),
    wordmarkGradEnd = Color(0xFF38BDF8),

    bgPage = Color(0xFF0D0F14),
    bgSurface = Color(0xFF151821),
    bgSurfaceElevated = Color(0xFF1D212D),
    bgSurfaceMuted = Color(0xFF1A1E29),
    bgInput = Color(0xFF171B25),
    bgChip = Color(0xFF161A24),
    bgChipActive = Color(0x2E6366F1),
    heroCardStart = Color(0xFF171B26),
    heroCardEnd = Color(0xFF1B1E30),

    borderHairline = Color(0x14FFFFFF),
    borderStrong = Color(0x24FFFFFF),

    textPrimary = Color(0xFFF3F4F6),
    textSecondary = Color(0xFF9CA3B5),
    textTertiary = Color(0xFF697286),

    pwLetter = Color(0xFFF3F4F6),
    pwDigit = Color(0xFF818CF8),
    pwSymbol = Color(0xFFFBBF24),
    pwBg = Color(0xFF10131B),

    success = Color(0xFF34D399),
    successSoft = Color(0x2410B981),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0x24F59E0B),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0x26EF4444),

    tintIndigoBg = Color(0x296366F1),
    tintIndigoFg = Color(0xFF818CF8),
    tintVioletBg = Color(0x26A78BFA),
    tintVioletFg = Color(0xFFA78BFA),
    tintSkyBg = Color(0x2638BDF8),
    tintSkyFg = Color(0xFF38BDF8),
    tintEmeraldBg = Color(0x2434D399),
    tintEmeraldFg = Color(0xFF34D399),
    tintAmberBg = Color(0x24FBBF24),
    tintAmberFg = Color(0xFFFBBF24),
    tintRoseBg = Color(0x26FB7185),
    tintRoseFg = Color(0xFFFB7185),
    tintSlateBg = Color(0x2694A3B8),
    tintSlateFg = Color(0xFFCBD5E1),

    navBg = Color(0xEB11141C),
    scrim = Color(0x8F04060C),
    snackbarBg = Color(0xFF1F2432),
    snackbarText = Color(0xFFF9FAFB)
)

val OledFSAuthColors = FSAuthColors(
    isDark = true,
    primary = Color(0xFF6366F1),
    primaryHover = Color(0xFF818CF8),
    primarySoft = Color(0x296366F1),
    primarySoftBorder = Color(0x57818CF8),
    onPrimary = Color(0xFFFFFFFF),
    brandGradStart = Color(0xFF4F46E5),
    brandGradMid = Color(0xFF6366F1),
    brandGradEnd = Color(0xFF0EA5E9),
    wordmarkGradStart = Color(0xFFC7D2FE),
    wordmarkGradMid = Color(0xFF818CF8),
    wordmarkGradEnd = Color(0xFF38BDF8),

    bgPage = Color(0xFF000000),
    bgSurface = Color(0xFF0A0B0F),
    bgSurfaceElevated = Color(0xFF14161E),
    bgSurfaceMuted = Color(0xFF11131A),
    bgInput = Color(0xFF0E1016),
    bgChip = Color(0xFF0C0E14),
    bgChipActive = Color(0x336366F1),
    heroCardStart = Color(0xFF0D0F16),
    heroCardEnd = Color(0xFF111322),

    borderHairline = Color(0x18FFFFFF),
    borderStrong = Color(0x2BFFFFFF),

    textPrimary = Color(0xFFFAFAFA),
    textSecondary = Color(0xFFA1A7B5),
    textTertiary = Color(0xFF6B7280),

    pwLetter = Color(0xFFFAFAFA),
    pwDigit = Color(0xFF818CF8),
    pwSymbol = Color(0xFFFBBF24),
    pwBg = Color(0xFF08090D),

    success = Color(0xFF34D399),
    successSoft = Color(0x2610B981),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0x26F59E0B),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0x29EF4444),

    tintIndigoBg = Color(0x2E6366F1),
    tintIndigoFg = Color(0xFF818CF8),
    tintVioletBg = Color(0x29A78BFA),
    tintVioletFg = Color(0xFFA78BFA),
    tintSkyBg = Color(0x2938BDF8),
    tintSkyFg = Color(0xFF38BDF8),
    tintEmeraldBg = Color(0x2634D399),
    tintEmeraldFg = Color(0xFF34D399),
    tintAmberBg = Color(0x26FBBF24),
    tintAmberFg = Color(0xFFFBBF24),
    tintRoseBg = Color(0x29FB7185),
    tintRoseFg = Color(0xFFFB7185),
    tintSlateBg = Color(0x2994A3B8),
    tintSlateFg = Color(0xFFCBD5E1),

    navBg = Color(0xF006070A),
    scrim = Color(0xAD000000),
    snackbarBg = Color(0xFF171922),
    snackbarText = Color(0xFFFAFAFA)
)

fun colorsForTheme(mode: AppThemeMode): FSAuthColors = when (mode) {
    AppThemeMode.LIGHT -> LightFSAuthColors
    AppThemeMode.WARM -> WarmFSAuthColors
    AppThemeMode.DARK -> DarkFSAuthColors
    AppThemeMode.OLED -> OledFSAuthColors
}
