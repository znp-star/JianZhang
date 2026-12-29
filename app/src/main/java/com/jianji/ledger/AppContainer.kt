package com.jianji.ledger

import android.content.Context
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.NoopPendingNotifier
import com.jianji.ledger.data.PendingNotificationManager
import com.jianji.ledger.data.PendingNotifier
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.backup.BackupService
import com.jianji.ledger.data.backup.BackupValidator
import com.jianji.ledger.data.backup.RoomBackupStore
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.voice.NoopSpeechRecognizer
import com.jianji.ledger.voice.OfflineVoiceEngine
import com.jianji.ledger.voice.SpeechRecognizer

class AppContainer internal constructor(
    val database: AppDatabase,
    val settingsRepository: SettingsRepository,
    val speechRecognizer: SpeechRecognizer = NoopSpeechRecognizer,
    val pendingNotifier: PendingNotifier = NoopPendingNotifier,
) {
    val categoryRepository: CategoryRepository = CategoryRepository(database)
    val expenseRepository: ExpenseRepository = ExpenseRepository(database)
    val roomBackupStore: RoomBackupStore = RoomBackupStore(database)
    val backupService: BackupService = BackupService(
        store = roomBackupStore,
        settingsStore = settingsRepository,
        validator = BackupValidator(),
    )

    /** 首次语音输入前加载离线模型；非 OfflineVoiceEngine（如测试 Noop）直接视为就绪。 */
    suspend fun ensureVoiceReady(): Boolean =
        (speechRecognizer as? OfflineVoiceEngine)?.ensureLoaded() ?: true

    constructor(context: Context) : this(
        database = AppDatabase.create(context.applicationContext),
        settingsRepository = SettingsRepository.create(context.applicationContext),
        // 构造轻量，模型加载由 OfflineVoiceEngine.ensureLoaded() 在首次语音输入时触发。
        speechRecognizer = OfflineVoiceEngine(context.applicationContext ?: context),
        pendingNotifier = PendingNotificationManager(context.applicationContext ?: context),
    )
}
