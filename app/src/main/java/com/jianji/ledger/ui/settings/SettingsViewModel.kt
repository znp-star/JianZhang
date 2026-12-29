package com.jianji.ledger.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.backup.BackupService
import com.jianji.ledger.data.backup.RestoreResult
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 设置页状态持有者：暴露设置与分类数量，转发主题/开关写入，
 * 并把 CSV 导出、JSON 备份与恢复委托给 Task 12 的核心实现。
 */
class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    categoryRepository: CategoryRepository,
    private val backupService: BackupService,
    private val csvExporter: suspend () -> String,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val categoryCount: StateFlow<Int> = categoryRepository.observeAll()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** 常用分类数量选项：固定 3..9；分类总数超过 9 时追加总数，避免选不到“全部”。 */
    fun commonCategoryOptions(categoryCount: Int): List<Int> {
        val options = (3..9).toMutableList()
        if (categoryCount > 9) options.add(categoryCount)
        return options
    }

    fun setThemeSetting(v: ThemeSetting) {
        viewModelScope.launch { settingsRepository.setThemeSetting(v) }
    }

    fun setThemePreset(v: ThemePreset) {
        viewModelScope.launch { settingsRepository.setThemePreset(v) }
    }

    fun setFontSize(v: FontSizeSetting) {
        viewModelScope.launch { settingsRepository.setFontSize(v) }
    }

    fun setCommonCategoryCount(n: Int) {
        viewModelScope.launch { settingsRepository.setCommonCategoryCount(n) }
    }

    fun setSearchEnabled(v: Boolean) {
        viewModelScope.launch { settingsRepository.setSearchEnabled(v) }
    }

    fun setDirectVoiceSave(v: Boolean) {
        viewModelScope.launch { settingsRepository.setDirectVoiceSave(v) }
    }

    fun setAutoCheckUpdate(v: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoCheckUpdate(v) }
    }

    suspend fun buildCsv(): String = csvExporter()

    suspend fun buildBackup(appVersionName: String): String = backupService.exportJson(appVersionName)

    suspend fun restoreBackup(raw: String): RestoreResult = backupService.restoreJson(raw)
}
