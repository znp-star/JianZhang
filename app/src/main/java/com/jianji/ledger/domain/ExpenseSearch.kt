package com.jianji.ledger.domain

import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val NUMERIC_QUERY_REGEX = Regex("^\\d+(\\.\\d+)?$")
private val NEWEST_FIRST = compareByDescending<Expense> { it.occurredAt }.thenByDescending { it.id }

/**
 * 在全部账单中搜索。
 * - 查询 trim 后为空返回空列表；
 * - 数值查询（去掉 ¥、￥、元、中英文逗号和空白后只剩数字与小数点）：匹配净额或原始金额
 *   格式化后（同样去掉千分位逗号）的子串；
 * - 非数值查询忽略大小写，匹配备注、分类名（待分类为“待分类”）、来源名称、
 *   yyyy-MM-dd 与 M月d日（均按 zone 时区的本地日期）；
 * - 结果按 occurredAt 降序、同时间按 id 降序。
 */
fun searchExpenses(
    expenses: List<Expense>,
    categories: List<Category>,
    rawQuery: String,
    zone: ZoneId = ZoneId.systemDefault(),
): List<Expense> {
    val query = rawQuery.trim()
    if (query.isEmpty()) return emptyList()

    val normalizedNumeric = query.filterNot { it.isAmountSeparator() }
    if (NUMERIC_QUERY_REGEX.matches(normalizedNumeric)) {
        return expenses
            .filter { expense ->
                val netText = MoneyFormat.formatCents(expense.netCents()).filterNot { it == ',' }
                val amountText = MoneyFormat.formatCents(expense.amountCents).filterNot { it == ',' }
                netText.contains(normalizedNumeric) || amountText.contains(normalizedNumeric)
            }
            .sortedWith(NEWEST_FIRST)
    }

    val needle = query.lowercase(Locale.ROOT)
    val categoryNameById = categories.associate { it.id to it.name }
    return expenses
        .filter { expense ->
            val date = DateTimeUtils.localDateOf(expense.occurredAt, zone)
            val categoryName = if (expense.categoryId == null) {
                PENDING_CATEGORY_NAME
            } else {
                categoryNameById[expense.categoryId].orEmpty()
            }
            expense.note?.lowercase(Locale.ROOT)?.contains(needle) == true ||
                categoryName.lowercase(Locale.ROOT).contains(needle) ||
                expense.source.label.lowercase(Locale.ROOT).contains(needle) ||
                formatIsoDate(date).contains(needle) ||
                "${date.monthValue}月${date.dayOfMonth}日".contains(needle)
        }
        .sortedWith(NEWEST_FIRST)
}

private fun Char.isAmountSeparator(): Boolean =
    this == '¥' || this == '￥' || this == '元' || this == ',' || this == '，' || isWhitespace()

private fun formatIsoDate(date: LocalDate): String =
    "${date.year.toString().padStart(4, '0')}-" +
        "${date.monthValue.toString().padStart(2, '0')}-" +
        date.dayOfMonth.toString().padStart(2, '0')
