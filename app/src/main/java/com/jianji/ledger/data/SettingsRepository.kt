package com.jianji.ledger.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : RestorableSettingsStore {

    val settings: Flow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> decodeSettings(prefs) }

    suspend fun setThemeSetting(v: ThemeSetting) {
        dataStore.edit { prefs -> prefs[KEY_THEME_SETTING] = v.name }
    }

    suspend fun setThemePreset(v: ThemePreset) {
        dataStore.edit { prefs -> prefs[KEY_THEME_PRESET] = v.storageValue }
    }

    suspend fun setFontSize(v: FontSizeSetting) {
        dataStore.edit { prefs -> prefs[KEY_FONT_SIZE] = v.storageValue }
    }

    suspend fun setCommonCategoryCount(n: Int) {
        require(n in COMMON_CATEGORY_COUNT_RANGE) { "常用分类数量需在 3 到 99 之间" }
        dataStore.edit { prefs -> prefs[KEY_COMMON_CATEGORY_COUNT] = n }
    }

    suspend fun setSearchEnabled(v: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_SEARCH_ENABLED] = v }
    }

    suspend fun setDirectVoiceSave(v: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_DIRECT_VOICE_SAVE] = v }
    }

    suspend fun setAutoCheckUpdate(v: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_AUTO_CHECK_UPDATE] = v }
    }

    suspend fun setOnboardingCompleted(v: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_ONBOARDING_COMPLETED] = v }
    }

    suspend fun rememberCommonNote(text: String) {
        dataStore.edit { prefs ->
            val current = decodeNotes(prefs[KEY_COMMON_NOTES])
            prefs[KEY_COMMON_NOTES] = encodeNotes(CommonNotes.add(current, text))
        }
    }

    suspend fun deleteCommonNote(index: Int) {
        dataStore.edit { prefs ->
            val current = decodeNotes(prefs[KEY_COMMON_NOTES])
            prefs[KEY_COMMON_NOTES] = encodeNotes(CommonNotes.removeAt(current, index))
        }
    }

    override suspend fun currentSettings(): AppSettings = settings.first()

    override suspend fun replaceSettingsForRestore(settings: AppSettings) {
        require(settings.commonCategoryCount in COMMON_CATEGORY_COUNT_RANGE) {
            "常用分类数量需在 3 到 99 之间"
        }
        dataStore.edit { prefs ->
            prefs[KEY_THEME_SETTING] = settings.themeSetting.name
            prefs[KEY_THEME_PRESET] = settings.themePreset.storageValue
            prefs[KEY_FONT_SIZE] = settings.fontSize.storageValue
            prefs[KEY_COMMON_CATEGORY_COUNT] = settings.commonCategoryCount
            prefs[KEY_COMMON_NOTES] = encodeNotes(settings.commonNotes.take(CommonNotes.MAX))
            prefs[KEY_SEARCH_ENABLED] = settings.searchEnabled
            prefs[KEY_DIRECT_VOICE_SAVE] = settings.directVoiceSave
            prefs[KEY_AUTO_CHECK_UPDATE] = settings.autoCheckUpdate
            prefs[KEY_ONBOARDING_COMPLETED] = settings.onboardingCompleted
        }
    }

    private fun decodeSettings(prefs: Preferences): AppSettings {
        val defaults = AppSettings()
        val themeSetting = runCatching {
            prefs[KEY_THEME_SETTING]?.let { raw -> ThemeSetting.entries.firstOrNull { it.name == raw } }
        }.getOrNull() ?: defaults.themeSetting
        val themePreset = runCatching {
            prefs[KEY_THEME_PRESET]?.let { raw ->
                ThemePreset.entries.firstOrNull { it.storageValue == raw || it.name == raw }
            }
        }.getOrNull() ?: defaults.themePreset
        val fontSize = runCatching {
            prefs[KEY_FONT_SIZE]?.let { raw ->
                FontSizeSetting.entries.firstOrNull { it.storageValue == raw || it.name == raw }
            }
        }.getOrNull() ?: defaults.fontSize
        val commonCategoryCount = runCatching {
            prefs[KEY_COMMON_CATEGORY_COUNT]
        }.getOrNull()?.takeIf { it in COMMON_CATEGORY_COUNT_RANGE } ?: defaults.commonCategoryCount
        val commonNotes = runCatching {
            decodeNotes(prefs[KEY_COMMON_NOTES])
        }.getOrDefault(defaults.commonNotes)
        val searchEnabled = runCatching {
            prefs[KEY_SEARCH_ENABLED]
        }.getOrNull() ?: defaults.searchEnabled
        val directVoiceSave = runCatching {
            prefs[KEY_DIRECT_VOICE_SAVE]
        }.getOrNull() ?: defaults.directVoiceSave
        val autoCheckUpdate = runCatching {
            prefs[KEY_AUTO_CHECK_UPDATE]
        }.getOrNull() ?: defaults.autoCheckUpdate
        val onboardingCompleted = runCatching {
            prefs[KEY_ONBOARDING_COMPLETED]
        }.getOrNull() ?: defaults.onboardingCompleted
        return AppSettings(
            themeSetting = themeSetting,
            themePreset = themePreset,
            fontSize = fontSize,
            commonCategoryCount = commonCategoryCount,
            commonNotes = commonNotes,
            searchEnabled = searchEnabled,
            directVoiceSave = directVoiceSave,
            autoCheckUpdate = autoCheckUpdate,
            onboardingCompleted = onboardingCompleted,
        )
    }

    private fun decodeNotes(raw: String?): List<String> {
        if (raw.isNullOrEmpty()) return emptyList()
        return runCatching {
            Json.decodeFromString<List<String>>(raw)
        }.getOrNull()?.take(CommonNotes.MAX) ?: emptyList()
    }

    private fun encodeNotes(notes: List<String>): String =
        Json.encodeToString<List<String>>(notes.take(CommonNotes.MAX))

    companion object {
        const val PREFERENCES_NAME = "settings"

        private val COMMON_CATEGORY_COUNT_RANGE = 3..99

        private val KEY_THEME_SETTING = stringPreferencesKey("theme_setting")
        private val KEY_THEME_PRESET = stringPreferencesKey("theme_preset")
        private val KEY_FONT_SIZE = stringPreferencesKey("font_size")
        private val KEY_COMMON_CATEGORY_COUNT = intPreferencesKey("common_category_count")
        private val KEY_COMMON_NOTES = stringPreferencesKey("common_notes")
        private val KEY_SEARCH_ENABLED = booleanPreferencesKey("search_enabled")
        private val KEY_DIRECT_VOICE_SAVE = booleanPreferencesKey("direct_voice_save")
        private val KEY_AUTO_CHECK_UPDATE = booleanPreferencesKey("auto_check_update")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        fun create(context: Context): SettingsRepository {
            val appContext = context.applicationContext
            val dataStore = PreferenceDataStoreFactory.create(
                produceFile = { appContext.preferencesDataStoreFile(PREFERENCES_NAME) },
            )
            return SettingsRepository(dataStore)
        }
    }
}
