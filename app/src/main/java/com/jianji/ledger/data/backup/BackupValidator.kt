package com.jianji.ledger.data.backup

import com.jianji.ledger.AppInfo
import com.jianji.ledger.data.BuiltinCategories
import com.jianji.ledger.data.CategoryRules
import com.jianji.ledger.data.CommonNotes
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * 校验备份 JSON：结构、版本、内置分类、记录约束与设置取值。
 * 任一项不合法即返回 [ValidationResult.Invalid]，不修改任何数据。
 */
class BackupValidator(
    private val json: Json = Json {
        ignoreUnknownKeys = false
        isLenient = false
        encodeDefaults = true
    },
) {
    fun validate(
        raw: String,
        currentSchemaVersion: Int = AppInfo.BACKUP_SCHEMA_VERSION,
    ): ValidationResult {
        val backup = try {
            json.decodeFromString(BackupFile.serializer(), raw)
        } catch (_: SerializationException) {
            return ValidationResult.Invalid("备份文件格式不正确")
        } catch (_: IllegalArgumentException) {
            return ValidationResult.Invalid("备份文件格式不正确")
        }

        if (backup.schemaVersion != AppInfo.BACKUP_SCHEMA_VERSION || backup.schemaVersion != currentSchemaVersion) {
            return ValidationResult.Invalid("不支持的备份版本：${backup.schemaVersion}")
        }

        val categories = backup.payload.categories
        val expenses = backup.payload.expenses
        if (backup.counts.categories != categories.size || backup.counts.expenses != expenses.size) {
            return ValidationResult.Invalid("备份数据数量与统计不一致")
        }

        val categoryIds = mutableSetOf<Long>()
        val categoryNames = mutableSetOf<String>()
        val builtinKeys = mutableSetOf<String>()
        for (category in categories) {
            if (category.id <= 0L || !categoryIds.add(category.id)) {
                return ValidationResult.Invalid("分类编号重复或不合法")
            }
            val name = category.name.trim()
            if (name.isEmpty()) {
                return ValidationResult.Invalid("分类名称不能为空")
            }
            if (name.length > CategoryRules.MAX_NAME_LENGTH) {
                return ValidationResult.Invalid("分类名称最多 ${CategoryRules.MAX_NAME_LENGTH} 个字")
            }
            if (name == CategoryRules.RESERVED_PENDING_NAME) {
                return ValidationResult.Invalid("“${CategoryRules.RESERVED_PENDING_NAME}”是系统项，不能用作分类名")
            }
            if (!categoryNames.add(name)) {
                return ValidationResult.Invalid("分类名称重复：$name")
            }
            val key = category.builtinKey
            if (key != null) {
                if (key !in REQUIRED_BUILTIN_KEYS) {
                    return ValidationResult.Invalid("内置分类标识不合法：$key")
                }
                if (!builtinKeys.add(key)) {
                    return ValidationResult.Invalid("内置分类重复：$key")
                }
            }
            if (!COLOR_REGEX.matches(category.color)) {
                return ValidationResult.Invalid("分类颜色不合法：${category.color}")
            }
        }
        val missingBuiltinKeys = REQUIRED_BUILTIN_KEYS.filter { it !in builtinKeys }
        if (missingBuiltinKeys.isNotEmpty()) {
            return ValidationResult.Invalid("缺少内置分类：${missingBuiltinKeys.joinToString("、")}")
        }

        val expenseIds = mutableSetOf<Long>()
        for (expense in expenses) {
            if (expense.id <= 0L || !expenseIds.add(expense.id)) {
                return ValidationResult.Invalid("记录编号重复或不合法")
            }
            if (expense.amountCents <= 0) {
                return ValidationResult.Invalid("金额不合法")
            }
            if (expense.refundedCents < 0 || expense.refundedCents > expense.amountCents) {
                return ValidationResult.Invalid("退款金额不合法")
            }
            if (expense.categoryId != null && expense.categoryId !in categoryIds) {
                return ValidationResult.Invalid("分类引用不存在")
            }
            if (expense.source != "MANUAL" && expense.source != "VOICE") {
                return ValidationResult.Invalid("记录来源不合法")
            }
            if (expense.txnType != "PAYMENT") {
                return ValidationResult.Invalid("交易类型不合法")
            }
            if (expense.merchant != null) {
                return ValidationResult.Invalid("记录商户信息不合法")
            }
            if (expense.app != null) {
                return ValidationResult.Invalid("记录应用信息不合法")
            }
            if (expense.orderNo != null) {
                return ValidationResult.Invalid("记录单号不合法")
            }
        }

        val settings = backup.payload.settings
        if (settings.themeSetting !in THEME_SETTINGS) {
            return ValidationResult.Invalid("主题设置不合法：${settings.themeSetting}")
        }
        if (settings.themePreset !in THEME_PRESETS) {
            return ValidationResult.Invalid("主题配色不合法：${settings.themePreset}")
        }
        if (settings.fontSize !in FONT_SIZES) {
            return ValidationResult.Invalid("字号设置不合法：${settings.fontSize}")
        }
        // SettingsRepository 允许的常用分类数量上限为 99，这里同步收紧，避免校验通过后写设置失败。
        val maxCommonCategoryCount = maxOf(BuiltinCategories.ALL.size, categories.size).coerceAtMost(99)
        if (settings.commonCategoryCount !in 3..maxCommonCategoryCount) {
            return ValidationResult.Invalid("常用分类数量不合法：${settings.commonCategoryCount}")
        }
        if (settings.commonNotes.size > CommonNotes.MAX) {
            return ValidationResult.Invalid("常用备注数量超过上限")
        }

        return ValidationResult.Valid(backup)
    }

    private companion object {
        val REQUIRED_BUILTIN_KEYS: List<String> = BuiltinCategories.ALL.map { it.builtinKey }
        val THEME_SETTINGS: Set<String> = ThemeSetting.entries.map { it.name }.toSet()
        val THEME_PRESETS: Set<String> = ThemePreset.entries.map { it.storageValue }.toSet()
        val FONT_SIZES: Set<String> = FontSizeSetting.entries.map { it.storageValue }.toSet()
        val COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
    }
}
