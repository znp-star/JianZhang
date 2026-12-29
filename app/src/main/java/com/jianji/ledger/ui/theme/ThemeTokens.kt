package com.jianji.ledger.ui.theme

import com.jianji.ledger.domain.ThemePreset

/**
 * 单套浅色或深色调色板的颜色 token，口径同步自 prototype/style.css v0.4（雾面玻璃版）。
 * 背景统一雾蓝，仅强调色随主题预设变化；8 位十六进制值为 AARRGGBB（用于半透明玻璃/柔底色）。
 */
data class ThemePalette(
    val backgroundHex: String,
    val surfaceHex: String,
    val surfaceVariantHex: String,
    val surfaceContainerHex: String,
    val surfaceContainerHighHex: String,
    val onSurfaceHex: String,
    val onSurfaceVariantHex: String,
    val inkSecondaryHex: String,
    val outlineHex: String,
    val outlineVariantHex: String,
    val primaryContainerHex: String,
    val onPrimaryContainerHex: String,
    val onPrimaryHex: String,
    val primaryDeepHex: String,
    val amberHex: String,
    val amberSoftHex: String,
    val amberInkHex: String,
    val dangerHex: String,
    val dangerSoftHex: String,
    val glassHex: String,
    val glassStrongHex: String,
    val glassLineHex: String,
    val backgroundGradientStartHex: String,
    val backgroundGradientMidHex: String,
    val backgroundGradientEndHex: String,
    val tabBackgroundHex: String,
    val donutHoleHex: String,
    val sheetBackgroundHex: String,
    val iconNeutralBackgroundHex: String,
    val iconNeutralTintHex: String,
    val rowBackgroundHex: String,
    val rowBorderHex: String,
    val chipBackgroundHex: String,
    val chipBorderHex: String,
)

/** 一套主题预设：浅色/深色主色不同，背景与公共 token 一致，仅强调色不同。 */
data class PresetColors(
    val lightPrimaryHex: String,
    val darkPrimaryHex: String,
    val light: ThemePalette,
    val dark: ThemePalette,
)

object ThemeTokens {
    private val lightBase = ThemePalette(
        backgroundHex = "#E9EFF8",
        surfaceHex = "#9EFFFFFF",
        surfaceVariantHex = "#1A788CAA",
        surfaceContainerHex = "#F4F8FD",
        surfaceContainerHighHex = "#F4F8FD",
        onSurfaceHex = "#0F172A",
        onSurfaceVariantHex = "#6C7B91",
        inkSecondaryHex = "#34425C",
        outlineHex = "#240F172A",
        outlineVariantHex = "#120F172A",
        primaryContainerHex = "#141F55D6",
        onPrimaryContainerHex = "#1845B5",
        onPrimaryHex = "#FFFFFF",
        primaryDeepHex = "#1845B5",
        amberHex = "#E3A21A",
        amberSoftHex = "#1FE3A21A",
        amberInkHex = "#8A5A06",
        dangerHex = "#D14343",
        dangerSoftHex = "#1AD14343",
        glassHex = "#99FFFFFF",
        glassStrongHex = "#D1FFFFFF",
        glassLineHex = "#DBFFFFFF",
        backgroundGradientStartHex = "#F3F7FD",
        backgroundGradientMidHex = "#E7EEF9",
        backgroundGradientEndHex = "#D8E3F3",
        tabBackgroundHex = "#A8FFFFFF",
        donutHoleHex = "#F6F9FD",
        sheetBackgroundHex = "#F4F8FD",
        iconNeutralBackgroundHex = "#216E82A5",
        iconNeutralTintHex = "#4C5C78",
        rowBackgroundHex = "#85FFFFFF",
        rowBorderHex = "#B8FFFFFF",
        chipBackgroundHex = "#75FFFFFF",
        chipBorderHex = "#B8FFFFFF",
    )

    private val darkBase = ThemePalette(
        backgroundHex = "#0A1120",
        surfaceHex = "#0EFFFFFF",
        surfaceVariantHex = "#0BFFFFFF",
        surfaceContainerHex = "#101828",
        surfaceContainerHighHex = "#141D30",
        onSurfaceHex = "#F2F5FB",
        onSurfaceVariantHex = "#8D9BB2",
        inkSecondaryHex = "#C6D0E0",
        outlineHex = "#26FFFFFF",
        outlineVariantHex = "#12FFFFFF",
        primaryContainerHex = "#1F7AA2FF",
        onPrimaryContainerHex = "#5B88F5",
        onPrimaryHex = "#081226",
        primaryDeepHex = "#5B88F5",
        amberHex = "#F0B54A",
        amberSoftHex = "#1FF0B54A",
        amberInkHex = "#F3C878",
        dangerHex = "#F07373",
        dangerSoftHex = "#1FF07373",
        glassHex = "#0EFFFFFF",
        glassStrongHex = "#16FFFFFF",
        glassLineHex = "#17FFFFFF",
        backgroundGradientStartHex = "#0B1220",
        backgroundGradientMidHex = "#080D18",
        backgroundGradientEndHex = "#05080F",
        tabBackgroundHex = "#B8121A2C",
        donutHoleHex = "#131D31",
        sheetBackgroundHex = "#101828",
        iconNeutralBackgroundHex = "#12FFFFFF",
        iconNeutralTintHex = "#B7C4DA",
        rowBackgroundHex = "#0AFFFFFF",
        rowBorderHex = "#0FFFFFFF",
        chipBackgroundHex = "#0BFFFFFF",
        chipBorderHex = "#12FFFFFF",
    )

    private data class PrimarySpec(
        val lightPrimaryHex: String,
        val lightDeepHex: String,
        val lightSoftHex: String,
        val darkPrimaryHex: String,
        val darkDeepHex: String,
        val darkSoftHex: String,
    )

    private val primarySpecs: Map<ThemePreset, PrimarySpec> = linkedMapOf(
        ThemePreset.ROCK to PrimarySpec(
            lightPrimaryHex = "#1F55D6",
            lightDeepHex = "#1845B5",
            lightSoftHex = "#141F55D6",
            darkPrimaryHex = "#7AA2FF",
            darkDeepHex = "#5B88F5",
            darkSoftHex = "#1F7AA2FF",
        ),
        ThemePreset.SLATE to PrimarySpec(
            lightPrimaryHex = "#4A5568",
            lightDeepHex = "#3A4455",
            lightSoftHex = "#174A5568",
            darkPrimaryHex = "#A9B6CC",
            darkDeepHex = "#8D9BB3",
            darkSoftHex = "#1FA9B6CC",
        ),
        ThemePreset.PINE to PrimarySpec(
            lightPrimaryHex = "#3E6B5E",
            lightDeepHex = "#2F564B",
            lightSoftHex = "#1A3E6B5E",
            darkPrimaryHex = "#7FB8A8",
            darkDeepHex = "#629E8D",
            darkSoftHex = "#1F7FB8A8",
        ),
        ThemePreset.MONO to PrimarySpec(
            lightPrimaryHex = "#2F3338",
            lightDeepHex = "#1F2226",
            lightSoftHex = "#142F3338",
            darkPrimaryHex = "#D0D5DD",
            darkDeepHex = "#B4BBC6",
            darkSoftHex = "#1FD0D5DD",
        ),
    )

    val presets: Map<ThemePreset, PresetColors> = linkedMapOf<ThemePreset, PresetColors>().apply {
        ThemePreset.entries.forEach { preset ->
            val spec = primarySpecs.getValue(preset)
            put(
                preset,
                PresetColors(
                    lightPrimaryHex = spec.lightPrimaryHex,
                    darkPrimaryHex = spec.darkPrimaryHex,
                    light = lightBase.copy(
                        primaryContainerHex = spec.lightSoftHex,
                        onPrimaryContainerHex = spec.lightDeepHex,
                        primaryDeepHex = spec.lightDeepHex,
                    ),
                    dark = darkBase.copy(
                        primaryContainerHex = spec.darkSoftHex,
                        onPrimaryContainerHex = spec.darkDeepHex,
                        primaryDeepHex = spec.darkDeepHex,
                    ),
                ),
            )
        }
    }

    /** 浅色主色（兼容旧调用：设置页未区分深浅时的默认值）。 */
    val presetPrimaryHex: Map<ThemePreset, String> =
        presets.mapValues { it.value.lightPrimaryHex }

    val presetDarkPrimaryHex: Map<ThemePreset, String> =
        presets.mapValues { it.value.darkPrimaryHex }

    fun primaryHex(preset: ThemePreset, dark: Boolean = false): String {
        val colors = presets.getValue(preset)
        return if (dark) colors.darkPrimaryHex else colors.lightPrimaryHex
    }

    fun palette(preset: ThemePreset, dark: Boolean = false): ThemePalette {
        val colors = presets.getValue(preset)
        return if (dark) colors.dark else colors.light
    }
}
