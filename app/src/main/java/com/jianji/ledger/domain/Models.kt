package com.jianji.ledger.domain

enum class ExpenseSource(val storageValue: String, val label: String) {
    MANUAL("MANUAL", "手动"),
    VOICE("VOICE", "语音"),
    AUTO_ACCESSIBILITY("AUTO_ACCESSIBILITY", "无障碍"),
    AUTO_NOTIFICATION("AUTO_NOTIFICATION", "通知"),
}

enum class TxnType(val storageValue: String, val label: String) {
    PAYMENT("PAYMENT", "消费"),
    TRANSFER("TRANSFER", "转账"),
    GROUP_AA("GROUP_AA", "群收款"),
    RED_PACKET("RED_PACKET", "红包"),
}

enum class ThemeSetting { LIGHT, DARK, SYSTEM }

enum class ThemePreset(val storageValue: String, val label: String) {
    ROCK("rock", "岩蓝"),
    SLATE("slate", "石墨"),
    PINE("pine", "松雾"),
    MONO("mono", "黑白"),
}

enum class FontSizeSetting(val storageValue: String, val label: String, val scale: Float) {
    SMALL("small", "小", 0.92f),
    NORMAL("normal", "标准", 1.0f),
    LARGE("large", "大", 1.08f),
}

data class Category(
    val id: Long,
    val builtinKey: String?,
    val name: String,
    val colorHex: String,
    val sortOrder: Int,
    val createdAt: Long,
)

data class Expense(
    val id: Long,
    val amountCents: Int,
    val refundedCents: Int = 0,
    val merchant: String? = null,
    val categoryId: Long?,
    val occurredAt: Long,
    val note: String?,
    val source: ExpenseSource,
    val txnType: TxnType = TxnType.PAYMENT,
    val app: String? = null,
    val orderNo: String? = null,
    val createdAt: Long,
)

data class AppSettings(
    val themeSetting: ThemeSetting = ThemeSetting.LIGHT,
    val themePreset: ThemePreset = ThemePreset.ROCK,
    val fontSize: FontSizeSetting = FontSizeSetting.NORMAL,
    val commonCategoryCount: Int = 6,
    val commonNotes: List<String> = emptyList(),
    val searchEnabled: Boolean = true,
    val directVoiceSave: Boolean = false,
    val autoCheckUpdate: Boolean = true,
    val onboardingCompleted: Boolean = false,
)
