package com.jianji.ledger.ui.theme

import androidx.compose.ui.graphics.Color
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThemeTokensTest {
    @Test fun presetsUsePrototypeV04LightAndDarkPrimaryColors() {
        assertEquals("#1F55D6", ThemeTokens.primaryHex(ThemePreset.ROCK))
        assertEquals("#4A5568", ThemeTokens.primaryHex(ThemePreset.SLATE))
        assertEquals("#3E6B5E", ThemeTokens.primaryHex(ThemePreset.PINE))
        assertEquals("#2F3338", ThemeTokens.primaryHex(ThemePreset.MONO))
        assertEquals("#7AA2FF", ThemeTokens.primaryHex(ThemePreset.ROCK, dark = true))
        assertEquals("#A9B6CC", ThemeTokens.primaryHex(ThemePreset.SLATE, dark = true))
        assertEquals("#7FB8A8", ThemeTokens.primaryHex(ThemePreset.PINE, dark = true))
        assertEquals("#D0D5DD", ThemeTokens.primaryHex(ThemePreset.MONO, dark = true))
    }

    @Test fun presetDeepColorsAndContainersFollowSpec() {
        val expectedLightDeep = mapOf(
            ThemePreset.ROCK to "#1845B5",
            ThemePreset.SLATE to "#3A4455",
            ThemePreset.PINE to "#2F564B",
            ThemePreset.MONO to "#1F2226",
        )
        val expectedDarkDeep = mapOf(
            ThemePreset.ROCK to "#5B88F5",
            ThemePreset.SLATE to "#8D9BB3",
            ThemePreset.PINE to "#629E8D",
            ThemePreset.MONO to "#B4BBC6",
        )
        val expectedLightSoft = mapOf(
            ThemePreset.ROCK to "#141F55D6",
            ThemePreset.SLATE to "#174A5568",
            ThemePreset.PINE to "#1A3E6B5E",
            ThemePreset.MONO to "#142F3338",
        )
        val expectedDarkSoft = mapOf(
            ThemePreset.ROCK to "#1F7AA2FF",
            ThemePreset.SLATE to "#1FA9B6CC",
            ThemePreset.PINE to "#1F7FB8A8",
            ThemePreset.MONO to "#1FD0D5DD",
        )
        assertEquals(ThemePreset.entries.toSet(), ThemeTokens.presets.keys)
        assertEquals(ThemePreset.entries.toSet(), ThemeTokens.presetPrimaryHex.keys)
        assertEquals(ThemePreset.entries.toSet(), ThemeTokens.presetDarkPrimaryHex.keys)
        ThemePreset.entries.forEach { preset ->
            val colors = ThemeTokens.presets.getValue(preset)
            assertEquals(ThemeTokens.primaryHex(preset), colors.lightPrimaryHex)
            assertEquals(ThemeTokens.primaryHex(preset, dark = true), colors.darkPrimaryHex)
            assertEquals(expectedLightDeep.getValue(preset), colors.light.primaryDeepHex)
            assertEquals(expectedDarkDeep.getValue(preset), colors.dark.primaryDeepHex)
            assertEquals(expectedLightSoft.getValue(preset), colors.light.primaryContainerHex)
            assertEquals(expectedDarkSoft.getValue(preset), colors.dark.primaryContainerHex)
            assertEquals(colors.light.primaryDeepHex, colors.light.onPrimaryContainerHex)
            assertEquals(colors.dark.primaryDeepHex, colors.dark.onPrimaryContainerHex)
            assertEquals("#FFFFFF", colors.light.onPrimaryHex)
            assertEquals("#081226", colors.dark.onPrimaryHex)
        }
    }

    @Test fun fontSizeScaleMatchesPrototype() {
        assertEquals(0.92f, FontSizeSetting.SMALL.scale, 0.0001f)
        assertEquals(1.0f, FontSizeSetting.NORMAL.scale, 0.0001f)
        assertEquals(1.08f, FontSizeSetting.LARGE.scale, 0.0001f)
        assertEquals(listOf("小", "标准", "大"), FontSizeSetting.entries.map { it.label })
    }

    @Test fun backgroundIsUnifiedFogBlueForAllPresets() {
        ThemePreset.entries.forEach { preset ->
            val light = ThemeTokens.palette(preset, dark = false)
            val dark = ThemeTokens.palette(preset, dark = true)
            assertEquals("#E9EFF8", light.backgroundHex)
            assertEquals("#0A1120", dark.backgroundHex)
            assertEquals("#0F172A", light.onSurfaceHex)
            assertEquals("#F2F5FB", dark.onSurfaceHex)
            assertEquals("#6C7B91", light.onSurfaceVariantHex)
            assertEquals("#8D9BB2", dark.onSurfaceVariantHex)
            assertEquals("#E3A21A", light.amberHex)
            assertEquals("#F0B54A", dark.amberHex)
            assertEquals("#D14343", light.dangerHex)
            assertEquals("#F07373", dark.dangerHex)
            assertEquals("#F3F7FD", light.backgroundGradientStartHex)
            assertEquals("#E7EEF9", light.backgroundGradientMidHex)
            assertEquals("#D8E3F3", light.backgroundGradientEndHex)
            assertEquals("#0B1220", dark.backgroundGradientStartHex)
            assertEquals("#080D18", dark.backgroundGradientMidHex)
            assertEquals("#05080F", dark.backgroundGradientEndHex)
            assertEquals("#9EFFFFFF", light.surfaceHex)
            assertEquals("#0EFFFFFF", dark.surfaceHex)
            assertEquals("#99FFFFFF", light.glassHex)
            assertEquals("#0EFFFFFF", dark.glassHex)
            assertEquals("#DBFFFFFF", light.glassLineHex)
            assertEquals("#17FFFFFF", dark.glassLineHex)
            assertEquals("#120F172A", light.outlineVariantHex)
            assertEquals("#12FFFFFF", dark.outlineVariantHex)
            assertEquals("#A8FFFFFF", light.tabBackgroundHex)
            assertEquals("#B8121A2C", dark.tabBackgroundHex)
            assertEquals("#F6F9FD", light.donutHoleHex)
            assertEquals("#131D31", dark.donutHoleHex)
        }
        assertNotEquals(ThemeTokens.primaryHex(ThemePreset.ROCK), ThemeTokens.primaryHex(ThemePreset.PINE))
    }

    @Test fun inverseSurfaceOnSurfaceContrastsInBothModes() {
        // 趋势图金额气泡使用 inverseSurface 背景 + inverseOnSurface 文字，暗黑模式下不能是透明白字。
        assertEquals(Color(0xFFE9EFF8), buildColorScheme(ThemePreset.ROCK, darkTheme = false).inverseOnSurface)
        assertEquals(Color(0xFF0A1120), buildColorScheme(ThemePreset.ROCK, darkTheme = true).inverseOnSurface)
        assertEquals(Color(0xFFF2F5FB), buildColorScheme(ThemePreset.ROCK, darkTheme = true).inverseSurface)
    }
}
