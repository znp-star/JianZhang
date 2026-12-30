package com.jianji.ledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting

/** 当前生效的浅色/深色调色板（雾面玻璃 token），供背景渐变与卡片等组件读取。 */
val LocalThemePalette = staticCompositionLocalOf { ThemeTokens.palette(ThemePreset.ROCK, dark = false) }

@Composable
fun JianZhangTheme(
    settings: AppSettings,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (settings.themeSetting) {
        ThemeSetting.LIGHT -> false
        ThemeSetting.DARK -> true
        ThemeSetting.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = remember(settings.themePreset, darkTheme) {
        buildColorScheme(settings.themePreset, darkTheme)
    }
    val baseDensity = LocalDensity.current
    // 字号三档只缩放文字（sp），不改变 dp 尺寸；与原型 v0.4 的 --fs 0.92 / 1 / 1.08 一致。
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = baseDensity.fontScale * settings.fontSize.scale,
    )
    val palette = ThemeTokens.palette(settings.themePreset, darkTheme)
    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalThemePalette provides palette,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}

internal fun buildColorScheme(preset: ThemePreset, darkTheme: Boolean): ColorScheme {
    val palette = ThemeTokens.palette(preset, darkTheme)
    val primary = parseHexColor(ThemeTokens.primaryHex(preset, darkTheme))
    val onPrimary = parseHexColor(palette.onPrimaryHex)
    val primaryContainer = parseHexColor(palette.primaryContainerHex)
    val onPrimaryContainer = parseHexColor(palette.onPrimaryContainerHex)
    val background = parseHexColor(palette.backgroundHex)
    val surface = parseHexColor(palette.surfaceHex)
    val surfaceVariant = parseHexColor(palette.surfaceVariantHex)
    val surfaceContainer = parseHexColor(palette.surfaceContainerHex)
    val surfaceContainerHigh = parseHexColor(palette.surfaceContainerHighHex)
    val onSurface = parseHexColor(palette.onSurfaceHex)
    val onSurfaceVariant = parseHexColor(palette.onSurfaceVariantHex)
    val outline = parseHexColor(palette.outlineHex)
    val outlineVariant = parseHexColor(palette.outlineVariantHex)
    val error = parseHexColor(palette.dangerHex)
    val onError = parseHexColor(if (darkTheme) "#2A0A08" else "#FFFFFF")
    val errorContainer = parseHexColor(if (darkTheme) "#3D1F1D" else "#FDECEA")
    val onErrorContainer = parseHexColor(if (darkTheme) "#FFD7D3" else "#7A1A14")

    val base = if (darkTheme) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = primaryContainer,
            onSecondaryContainer = onPrimaryContainer,
            tertiary = primary,
            onTertiary = onPrimary,
            tertiaryContainer = primaryContainer,
            onTertiaryContainer = onPrimaryContainer,
            background = background,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            inverseSurface = onSurface,
            inverseOnSurface = background,
            inversePrimary = primaryContainer,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = outline,
            outlineVariant = outlineVariant,
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = primaryContainer,
            onSecondaryContainer = onPrimaryContainer,
            tertiary = primary,
            onTertiary = onPrimary,
            tertiaryContainer = primaryContainer,
            onTertiaryContainer = onPrimaryContainer,
            background = background,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            inverseSurface = onSurface,
            inverseOnSurface = background,
            inversePrimary = primaryContainer,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = outline,
            outlineVariant = outlineVariant,
            scrim = Color.Black,
        )
    }
    return base.copy(
        surfaceBright = if (darkTheme) surfaceContainerHigh else surface,
        surfaceDim = background,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHigh,
        surfaceContainerLow = surfaceVariant,
        surfaceContainerLowest = background,
    )
}

private fun parseHexColor(hex: String): Color {
    val raw = hex.removePrefix("#")
    require(raw.length == 6 || raw.length == 8) { "无效的颜色值: $hex" }
    val argb = if (raw.length == 6) {
        ("FF$raw").toLong(16)
    } else {
        raw.toLong(16)
    }
    return Color(argb)
}
