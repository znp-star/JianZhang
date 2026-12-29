package com.jianji.ledger.data

import com.jianji.ledger.domain.AppSettings

/**
 * 备份恢复使用的设置存储抽象。
 */
interface RestorableSettingsStore {
    suspend fun currentSettings(): AppSettings

    suspend fun replaceSettingsForRestore(settings: AppSettings)
}
