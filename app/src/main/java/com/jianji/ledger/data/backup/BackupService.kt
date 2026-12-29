package com.jianji.ledger.data.backup

import com.jianji.ledger.AppInfo
import com.jianji.ledger.data.RestorableSettingsStore
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.Json

/**
 * JSON 备份导出与恢复的编排：导出汇总账本数据与设置；
 * 恢复时先校验，再整库替换数据，最后写入设置，任一步失败都转为 [RestoreResult.Error]。
 */
class BackupService(
    private val store: BackupStore,
    private val settingsStore: RestorableSettingsStore,
    private val validator: BackupValidator = BackupValidator(),
    private val json: Json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        prettyPrint = true
    },
    private val clock: () -> Instant = { Instant.now() },
) {
    suspend fun exportJson(appVersionName: String): String {
        val (categories, expenses) = store.readAll()
        val settings = settingsStore.currentSettings()
        val backup = BackupFile(
            schemaVersion = AppInfo.BACKUP_SCHEMA_VERSION,
            appVersionName = appVersionName,
            exportedAt = clock().toString(),
            counts = BackupCounts(categories = categories.size, expenses = expenses.size),
            payload = BackupPayload(
                categories = categories.map { it.toBackupCategory() },
                expenses = expenses.map { it.toBackupExpense() },
                settings = settings.toBackupSettings(),
            ),
        )
        return json.encodeToString(BackupFile.serializer(), backup)
    }

    suspend fun restoreJson(raw: String): RestoreResult {
        val validated = when (val result = validator.validate(raw, AppInfo.BACKUP_SCHEMA_VERSION)) {
            is ValidationResult.Invalid -> return RestoreResult.Error(result.message)
            is ValidationResult.Valid -> result.backup
        }
        return try {
            // 备份不含 onboardingCompleted，先读取当前值以便恢复后保留；读取失败时不改动任何数据。
            val onboardingCompleted = settingsStore.currentSettings().onboardingCompleted
            val payload = validated.payload
            store.replaceAll(
                categories = payload.categories.map { it.toDomainCategory() },
                expenses = payload.expenses.map { it.toDomainExpense() },
            )
            settingsStore.replaceSettingsForRestore(payload.settings.toDomainSettings(onboardingCompleted))
            RestoreResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RestoreResult.Error("恢复失败：${e.message?.takeIf { it.isNotBlank() } ?: "数据写入异常"}")
        }
    }
}
