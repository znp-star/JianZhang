package com.jianji.ledger.ui.components

import androidx.compose.ui.graphics.Color
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense

const val UNTITLED_EXPENSE_TITLE = "未填写备注"
const val PENDING_DISPLAY_NAME = "待分类"
const val PENDING_DISPLAY_COLOR = "#D08A1E"
const val UNKNOWN_CATEGORY_NAME = "未知分类"
const val UNKNOWN_CATEGORY_COLOR = "#8B97A9"

/** 首页与搜索共用的记录展示模型。 */
data class ExpenseView(
    val expense: Expense,
    val categoryName: String,
    val categoryColorHex: String,
    val title: String,
)

/** 首页明细筛选：全部 / 仅待分类 / 仅某个分类。 */
sealed interface HomeFilter {
    data object All : HomeFilter
    data object Pending : HomeFilter
    data class Category(val categoryId: Long) : HomeFilter
}

fun toExpenseView(expense: Expense, categories: List<Category>): ExpenseView =
    toExpenseView(expense, categories.associateBy { it.id })

fun toExpenseView(expense: Expense, categoryById: Map<Long, Category>): ExpenseView {
    val category = expense.categoryId?.let { categoryById[it] }
    val categoryName: String
    val categoryColorHex: String
    when {
        expense.categoryId == null -> {
            categoryName = PENDING_DISPLAY_NAME
            categoryColorHex = PENDING_DISPLAY_COLOR
        }
        category != null -> {
            categoryName = category.name
            categoryColorHex = category.colorHex
        }
        else -> {
            categoryName = UNKNOWN_CATEGORY_NAME
            categoryColorHex = UNKNOWN_CATEGORY_COLOR
        }
    }
    val title = expense.note?.takeIf { it.isNotBlank() } ?: UNTITLED_EXPENSE_TITLE
    return ExpenseView(
        expense = expense,
        categoryName = categoryName,
        categoryColorHex = categoryColorHex,
        title = title,
    )
}

/** 把 `#RRGGBB` / `#AARRGGBB` 颜色字符串转换为 Compose Color，非法值回退为灰色。 */
fun colorFromHex(hex: String): Color {
    val raw = hex.removePrefix("#")
    return runCatching {
        when (raw.length) {
            6 -> Color(("FF$raw").toLong(16))
            8 -> Color(raw.toLong(16))
            else -> Color(0xFF8B97A9)
        }
    }.getOrDefault(Color(0xFF8B97A9))
}
