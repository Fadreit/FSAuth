package com.fsauth.app.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.fsauth.app.domain.model.AppThemeMode

val LocalFSAuthColors = staticCompositionLocalOf { LightFSAuthColors }

object FSAuthTheme {
    val colors: FSAuthColors
        @Composable get() = LocalFSAuthColors.current
}

@Composable
fun FSAuthTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val customColors = colorsForTheme(themeMode)

    val m3Scheme = if (customColors.isDark) {
        darkColorScheme(
            primary = customColors.primary,
            onPrimary = customColors.onPrimary,
            primaryContainer = customColors.primarySoft,
            onPrimaryContainer = customColors.primaryHover,
            background = customColors.bgPage,
            onBackground = customColors.textPrimary,
            surface = customColors.bgSurface,
            onSurface = customColors.textPrimary,
            surfaceVariant = customColors.bgSurfaceMuted,
            onSurfaceVariant = customColors.textSecondary,
            outline = customColors.borderStrong,
            outlineVariant = customColors.borderHairline,
            error = customColors.danger
        )
    } else {
        lightColorScheme(
            primary = customColors.primary,
            onPrimary = customColors.onPrimary,
            primaryContainer = customColors.primarySoft,
            onPrimaryContainer = customColors.primary,
            background = customColors.bgPage,
            onBackground = customColors.textPrimary,
            surface = customColors.bgSurface,
            onSurface = customColors.textPrimary,
            surfaceVariant = customColors.bgSurfaceMuted,
            onSurfaceVariant = customColors.textSecondary,
            outline = customColors.borderStrong,
            outlineVariant = customColors.borderHairline,
            error = customColors.danger
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !customColors.isDark
                controller.isAppearanceLightNavigationBars = !customColors.isDark
            }
        }
    }

    CompositionLocalProvider(LocalFSAuthColors provides customColors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = FSAuthTypography,
            content = content
        )
    }
}
