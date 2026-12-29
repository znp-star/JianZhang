package com.jianji.ledger.ui.theme

import com.jianji.ledger.domain.ThemePreset

/** 单套浅色或深色调色板的颜色 token，取自 prototype/style.css。 */
data class ThemePalette(
    val backgroundHex: String,
    val surfaceHex: String,
    val surfaceVariantHex: String,
    val surfaceContainerHex: String,
    val surfaceContainerHighHex: String,
    val onSurfaceHex: String,
    val onSurfaceVariantHex: String,
    val outlineHex: String,
    val outlineVariantHex: String,
    val primaryContainerHex: String,
    val onPrimaryContainerHex: String,
    val onPrimaryHex: String,
)

/** 一套预设主题：主色固定，浅色与深色各自携带调色板。 */
data class PresetColors(
    val primaryHex: String,
    val light: ThemePalette,
    val dark: ThemePalette,
)

object ThemeTokens {
    val presets: Map<ThemePreset, PresetColors> = linkedMapOf(
        ThemePreset.INDIGO to PresetColors(
            primaryHex = "#6774FF",
            light = ThemePalette(
                backgroundHex = "#F4F5FA",
                surfaceHex = "#FFFFFF",
                surfaceVariantHex = "#F5F6FC",
                surfaceContainerHex = "#F5F6FC",
                surfaceContainerHighHex = "#EDEFF9",
                onSurfaceHex = "#161A33",
                onSurfaceVariantHex = "#737A96",
                outlineHex = "#DFE2EE",
                outlineVariantHex = "#ECEEF6",
                primaryContainerHex = "#EEF0FF",
                onPrimaryContainerHex = "#5563F2",
                onPrimaryHex = "#FFFFFF",
            ),
            dark = ThemePalette(
                backgroundHex = "#0A0D1B",
                surfaceHex = "#12172B",
                surfaceVariantHex = "#191F38",
                surfaceContainerHex = "#191F38",
                surfaceContainerHighHex = "#1F2642",
                onSurfaceHex = "#F1F3FF",
                onSurfaceVariantHex = "#8C94B4",
                outlineHex = "#2E3654",
                outlineVariantHex = "#222943",
                primaryContainerHex = "#232B52",
                onPrimaryContainerHex = "#C7CCFF",
                onPrimaryHex = "#FFFFFF",
            ),
        ),
        ThemePreset.VIOLET to PresetColors(
            primaryHex = "#7C5CFF",
            light = ThemePalette(
                backgroundHex = "#F7F4FC",
                surfaceHex = "#FFFFFF",
                surfaceVariantHex = "#F6F2FC",
                surfaceContainerHex = "#F6F2FC",
                surfaceContainerHighHex = "#EEE9F8",
                onSurfaceHex = "#221A3A",
                onSurfaceVariantHex = "#7C7397",
                outlineHex = "#E3DEEE",
                outlineVariantHex = "#EEEAF6",
                primaryContainerHex = "#EDE8FF",
                onPrimaryContainerHex = "#6242E8",
                onPrimaryHex = "#FFFFFF",
            ),
            dark = ThemePalette(
                backgroundHex = "#100C1D",
                surfaceHex = "#191430",
                surfaceVariantHex = "#221B3B",
                surfaceContainerHex = "#221B3B",
                surfaceContainerHighHex = "#2A2247",
                onSurfaceHex = "#F2EEFF",
                onSurfaceVariantHex = "#9A90B8",
                outlineHex = "#37305A",
                outlineVariantHex = "#2B2449",
                primaryContainerHex = "#2A2350",
                onPrimaryContainerHex = "#D3C7FF",
                onPrimaryHex = "#FFFFFF",
            ),
        ),
        ThemePreset.CORAL to PresetColors(
            primaryHex = "#F0644B",
            light = ThemePalette(
                backgroundHex = "#FBF7F4",
                surfaceHex = "#FFFFFF",
                surfaceVariantHex = "#FCF5F1",
                surfaceContainerHex = "#FCF5F1",
                surfaceContainerHighHex = "#F8ECE6",
                onSurfaceHex = "#2B1B16",
                onSurfaceVariantHex = "#927B72",
                outlineHex = "#EDE0D9",
                outlineVariantHex = "#F4EAE4",
                primaryContainerHex = "#FFEBE4",
                onPrimaryContainerHex = "#D84C34",
                onPrimaryHex = "#FFFFFF",
            ),
            dark = ThemePalette(
                backgroundHex = "#170F0D",
                surfaceHex = "#241814",
                surfaceVariantHex = "#2D1F1A",
                surfaceContainerHex = "#2D1F1A",
                surfaceContainerHighHex = "#37251F",
                onSurfaceHex = "#FFF1EB",
                onSurfaceVariantHex = "#B0988E",
                outlineHex = "#48332C",
                outlineVariantHex = "#3A2923",
                primaryContainerHex = "#3B241E",
                onPrimaryContainerHex = "#FFC9BA",
                onPrimaryHex = "#FFFFFF",
            ),
        ),
        ThemePreset.GOLD to PresetColors(
            primaryHex = "#D9B767",
            light = ThemePalette(
                backgroundHex = "#F8F5EE",
                surfaceHex = "#FFFFFF",
                surfaceVariantHex = "#FAF7F0",
                surfaceContainerHex = "#FAF7F0",
                surfaceContainerHighHex = "#F2EDE2",
                onSurfaceHex = "#241E12",
                onSurfaceVariantHex = "#8B7E63",
                outlineHex = "#E5DCCB",
                outlineVariantHex = "#EFE9DD",
                primaryContainerHex = "#F6EEDB",
                onPrimaryContainerHex = "#8E6B25",
                onPrimaryHex = "#1B1508",
            ),
            dark = ThemePalette(
                backgroundHex = "#0E0C09",
                surfaceHex = "#191611",
                surfaceVariantHex = "#221E17",
                surfaceContainerHex = "#221E17",
                surfaceContainerHighHex = "#2B261D",
                onSurfaceHex = "#F7F1E6",
                onSurfaceVariantHex = "#A69A83",
                outlineHex = "#443C2C",
                outlineVariantHex = "#352F24",
                primaryContainerHex = "#322A19",
                onPrimaryContainerHex = "#F0DCA8",
                onPrimaryHex = "#1B1508",
            ),
        ),
    )

    val presetPrimaryHex: Map<ThemePreset, String> = linkedMapOf(
        ThemePreset.INDIGO to "#6774FF",
        ThemePreset.VIOLET to "#7C5CFF",
        ThemePreset.CORAL to "#F0644B",
        ThemePreset.GOLD to "#D9B767",
    )

    fun primaryHex(preset: ThemePreset): String = presetPrimaryHex.getValue(preset)
}
