package com.jianji.ledger

import android.content.Context
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.backup.BackupService
import com.jianji.ledger.data.backup.BackupValidator
import com.jianji.ledger.data.backup.RoomBackupStore
import com.jianji.ledger.data.local.AppDatabase

class AppContainer internal constructor(
    val database: AppDatabase,
    val settingsRepository: SettingsRepository,
) {
    val categoryRepository: CategoryRepository = CategoryRepository(database)
    val expenseRepository: ExpenseRepository = ExpenseRepository(database)
    val roomBackupStore: RoomBackupStore = RoomBackupStore(database)
    val backupService: BackupService = BackupService(
        store = roomBackupStore,
        settingsStore = settingsRepository,
        validator = BackupValidator(),
    )

    constructor(context: Context) : this(
        database = AppDatabase.create(context.applicationContext),
        settingsRepository = SettingsRepository.create(context.applicationContext),
    )
}
