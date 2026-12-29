package com.jianji.ledger.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newTmpFile(): File = File(tempFolder.newFolder(), "settings.preferences_pb")

    @Test fun defaultsAndCommonNotesLimit() = runTest {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { newTmpFile() }))
        val s = repo.settings.first()
        assertEquals(AppSettings(), s)
        (1..12).forEach { repo.rememberCommonNote("备注$it") }
        repo.rememberCommonNote("备注12")
        val notes = repo.settings.first().commonNotes
        assertEquals(10, notes.size)
        assertEquals("备注12", notes.first())
        assertEquals("备注3", notes.last())
        assertEquals(listOf("b", "c"), CommonNotes.removeAt(listOf("a", "b", "c"), 0))
    }

    @Test fun settingsPersistValues() = runTest {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { newTmpFile() }))
        repo.setThemePreset(ThemePreset.PINE)
        repo.setFontSize(FontSizeSetting.LARGE)
        repo.setCommonCategoryCount(9)
        repo.setSearchEnabled(false)
        repo.setDirectVoiceSave(true)
        repo.setAutoCheckUpdate(false)
        val s = repo.settings.first()
        assertEquals(ThemePreset.PINE, s.themePreset)
        assertEquals(FontSizeSetting.LARGE, s.fontSize)
        assertEquals(9, s.commonCategoryCount)
        assertFalse(s.searchEnabled)
        assertTrue(s.directVoiceSave)
        assertFalse(s.autoCheckUpdate)
    }

    @Test fun themeSettingOnboardingAndNotesPersist() = runTest {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { newTmpFile() }))
        repo.setThemeSetting(ThemeSetting.DARK)
        repo.setOnboardingCompleted(true)
        repo.rememberCommonNote("  午饭  ")
        repo.rememberCommonNote("   ")
        repo.rememberCommonNote("午饭")
        repo.rememberCommonNote("打车")
        repo.deleteCommonNote(0)
        val s = repo.settings.first()
        assertEquals(ThemeSetting.DARK, s.themeSetting)
        assertTrue(s.onboardingCompleted)
        assertEquals(listOf("午饭"), s.commonNotes)
    }

    @Test fun commonCategoryCountRequiresRange3To99() = runTest {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { newTmpFile() }))
        listOf(2, 0, -1, 100).forEach { bad ->
            val result = runCatching { repo.setCommonCategoryCount(bad) }
            assertTrue("应拒绝 $bad", result.isFailure && result.exceptionOrNull() is IllegalArgumentException)
        }
        repo.setCommonCategoryCount(3)
        repo.setCommonCategoryCount(99)
        assertEquals(99, repo.settings.first().commonCategoryCount)
    }

    @Test fun malformedCommonNotesAreOrderedAndEncodedSafely() = runTest {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { newTmpFile() }))
        val notes = listOf("带\"引号\"", "换行\n备注", "逗号,备注", "中文")
        notes.reversed().forEach { repo.rememberCommonNote(it) }
        assertEquals(notes, repo.settings.first().commonNotes)
        assertEquals(listOf("a", "b"), CommonNotes.removeAt(listOf("a", "b"), 5))
        assertEquals(listOf("a"), CommonNotes.add(listOf("a"), "   "))
        assertEquals(listOf("b", "a"), CommonNotes.add(listOf("a", "b"), "b"))
    }

    @Test fun corruptedOrUnknownValuesFallBackToDefaults() = runTest {
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { newTmpFile() })
        ds.edit { prefs ->
            prefs[stringPreferencesKey("theme_setting")] = "BOGUS"
            prefs[stringPreferencesKey("theme_preset")] = "bogus"
            prefs[stringPreferencesKey("font_size")] = "huge"
            prefs[intPreferencesKey("common_category_count")] = 500
            prefs[stringPreferencesKey("common_notes")] = "{not json"
            prefs[stringPreferencesKey("search_enabled")] = "not-a-bool"
            prefs[intPreferencesKey("direct_voice_save")] = 1
            prefs[booleanPreferencesKey("auto_check_update")] = false
        }
        val s = SettingsRepository(ds).settings.first()
        assertEquals(AppSettings(autoCheckUpdate = false), s)
    }

    @Test fun replaceSettingsForRestoreWritesAllKeysAndCapsNotes() = runTest {
        val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { newTmpFile() }))
        val restored = AppSettings(
            themeSetting = ThemeSetting.SYSTEM,
            themePreset = ThemePreset.MONO,
            fontSize = FontSizeSetting.SMALL,
            commonCategoryCount = 11,
            commonNotes = (1..12).map { "n$it" },
            searchEnabled = false,
            directVoiceSave = true,
            autoCheckUpdate = false,
            onboardingCompleted = true,
        )
        repo.replaceSettingsForRestore(restored)
        assertEquals(restored.copy(commonNotes = (1..10).map { "n$it" }), repo.settings.first())

        val badCount = restored.copy(commonCategoryCount = 2)
        val result = runCatching { repo.replaceSettingsForRestore(badCount) }
        assertTrue(result.isFailure)
        assertEquals(restored.copy(commonNotes = (1..10).map { "n$it" }), repo.settings.first())
    }

    @Test fun restorableSettingsStoreCurrentAndReplaceWork() = runTest {
        val tmp = newTmpFile()
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { tmp })
        val store: RestorableSettingsStore = SettingsRepository(ds)
        assertEquals(AppSettings(), store.currentSettings())
        val target = AppSettings(themePreset = ThemePreset.SLATE, fontSize = FontSizeSetting.LARGE, commonNotes = listOf("备份"))
        store.replaceSettingsForRestore(target)
        assertEquals(target, store.currentSettings())
    }
}
