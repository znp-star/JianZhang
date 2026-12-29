package com.jianji.ledger.data.backup

import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting
import com.jianji.ledger.domain.TxnType
import kotlinx.serialization.Serializable

sealed interface RestoreResult {
    data object Success : RestoreResult

    data class Error(val message: String) : RestoreResult
}

sealed interface ValidationResult {
    data class Valid(val backup: BackupFile) : ValidationResult

    data class Invalid(val message: String) : ValidationResult
}

@Serializable
data class BackupFile(
    val schemaVersion: Int,
    val appVersionName: String,
    val exportedAt: String,
    val counts: BackupCounts,
    val payload: BackupPayload,
)

@Serializable
data class BackupCounts(
    val categories: Int,
    val expenses: Int,
)

@Serializable
data class BackupPayload(
    val categories: List<BackupCategory>,
    val expenses: List<BackupExpense>,
    val settings: BackupSettings,
)

@Serializable
data class BackupCategory(
    val id: Long,
    val builtinKey: String?,
    val name: String,
    val color: String,
    val sortOrder: Int,
    val createdAt: Long,
)

@Serializable
data class BackupExpense(
    val id: Long,
    val amountCents: Int,
    val refundedCents: Int,
    val merchant: String?,
    val categoryId: Long?,
    val occurredAt: Long,
    val note: String?,
    val source: String,
    val txnType: String,
    val app: String?,
    val orderNo: String?,
    val createdAt: Long,
)

@Serializable
data class BackupSettings(
    val themeSetting: String,
    val themePreset: String,
    val fontSize: String = FontSizeSetting.NORMAL.storageValue,
    val commonCategoryCount: Int,
    val commonNotes: List<String>,
    val searchEnabled: Boolean,
    val directVoiceSave: Boolean,
    val autoCheckUpdate: Boolean,
)

// ---- 领域模型 ↔ 备份 DTO 映射 ----

internal fun Category.toBackupCategory(): BackupCategory = BackupCategory(
    id = id,
    builtinKey = builtinKey,
    name = name,
    color = colorHex,
    sortOrder = sortOrder,
    createdAt = createdAt,
)

internal fun BackupCategory.toDomainCategory(): Category = Category(
    id = id,
    builtinKey = builtinKey,
    name = name.trim(),
    colorHex = color,
    sortOrder = sortOrder,
    createdAt = createdAt,
)

internal fun Expense.toBackupExpense(): BackupExpense = BackupExpense(
    id = id,
    amountCents = amountCents,
    refundedCents = refundedCents,
    merchant = merchant,
    categoryId = categoryId,
    occurredAt = occurredAt,
    note = note,
    source = source.storageValue,
    txnType = txnType.storageValue,
    app = app,
    orderNo = orderNo,
    createdAt = createdAt,
)

internal fun BackupExpense.toDomainExpense(): Expense = Expense(
    id = id,
    amountCents = amountCents,
    refundedCents = refundedCents,
    merchant = merchant,
    categoryId = categoryId,
    occurredAt = occurredAt,
    note = note,
    source = ExpenseSource.entries.first { it.storageValue == source },
    txnType = TxnType.PAYMENT,
    app = app,
    orderNo = orderNo,
    createdAt = createdAt,
)

internal fun AppSettings.toBackupSettings(): BackupSettings = BackupSettings(
    themeSetting = themeSetting.name,
    themePreset = themePreset.storageValue,
    fontSize = fontSize.storageValue,
    commonCategoryCount = commonCategoryCount,
    commonNotes = commonNotes,
    searchEnabled = searchEnabled,
    directVoiceSave = directVoiceSave,
    autoCheckUpdate = autoCheckUpdate,
)

/**
 * 备份 DTO 不包含 onboardingCompleted，恢复时保留当前已有的值，避免恢复后重新触发引导。
 */
internal fun BackupSettings.toDomainSettings(onboardingCompleted: Boolean): AppSettings = AppSettings(
    themeSetting = ThemeSetting.valueOf(themeSetting),
    themePreset = ThemePreset.entries.first { it.storageValue == themePreset },
    fontSize = FontSizeSetting.entries.firstOrNull { it.storageValue == fontSize }
        ?: FontSizeSetting.NORMAL,
    commonCategoryCount = commonCategoryCount,
    commonNotes = commonNotes,
    searchEnabled = searchEnabled,
    directVoiceSave = directVoiceSave,
    autoCheckUpdate = autoCheckUpdate,
    onboardingCompleted = onboardingCompleted,
)
