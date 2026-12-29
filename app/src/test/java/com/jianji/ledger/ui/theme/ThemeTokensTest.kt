package com.jianji.ledger.ui.theme

import com.jianji.ledger.domain.ThemePreset
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeTokensTest {
    @Test fun presetsUseSpecColors() {
        assertEquals("#6774FF", ThemeTokens.primaryHex(ThemePreset.INDIGO))
        assertEquals("#7C5CFF", ThemeTokens.primaryHex(ThemePreset.VIOLET))
        assertEquals("#F0644B", ThemeTokens.primaryHex(ThemePreset.CORAL))
        assertEquals("#D9B767", ThemeTokens.primaryHex(ThemePreset.GOLD))
    }

    @Test fun presetMapsCoverAllPresetsConsistently() {
        assertEquals(ThemePreset.entries.toSet(), ThemeTokens.presets.keys)
        assertEquals(ThemePreset.entries.toSet(), ThemeTokens.presetPrimaryHex.keys)
        ThemePreset.entries.forEach { preset ->
            assertEquals(ThemeTokens.primaryHex(preset), ThemeTokens.presets.getValue(preset).primaryHex)
            assertEquals(ThemeTokens.primaryHex(preset), ThemeTokens.presetPrimaryHex.getValue(preset))
        }
    }
}
