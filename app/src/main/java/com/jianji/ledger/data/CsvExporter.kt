package com.jianji.ledger.data

import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

/**
 * 账单 CSV 导出（v1 固定列）。仅导出消费记录，不包含采集日志或原始文本。
 */
object CsvExporter {
    const val HEADER = "日期,时间,金额,备注,分类,来源"

    private const val PENDING_CATEGORY_NAME = "待分类"
    private const val BOM = '\uFEFF'
    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    fun export(
        expenses: List<Expense>,
        categories: List<Category>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val categoryNames = categories.associate { it.id to it.name }
        val sorted = expenses.sortedWith(
            compareByDescending<Expense> { it.occurredAt }.thenByDescending { it.id },
        )
        val sb = StringBuilder()
        sb.append(BOM).append(HEADER).append('\n')
        sorted.forEach { expense ->
            val localTime = Instant.ofEpochMilli(expense.occurredAt).atZone(zone)
            val netCents = max(0, expense.amountCents - expense.refundedCents)
            val categoryName = expense.categoryId?.let { categoryNames[it] } ?: PENDING_CATEGORY_NAME
            sb.append(escape(DATE_FORMATTER.format(localTime))).append(',')
                .append(escape(TIME_FORMATTER.format(localTime))).append(',')
                .append(escape(formatPlainYuan(netCents))).append(',')
                .append(escape(expense.note ?: "")).append(',')
                .append(escape(categoryName)).append(',')
                .append(escape(expense.source.label)).append('\n')
        }
        return sb.toString()
    }

    /** 净额格式化为不带货币符号、不带千分位的两位小数，如 12.34。 */
    private fun formatPlainYuan(cents: Int): String =
        String.format(Locale.US, "%d.%02d", cents / 100, cents % 100)

    private fun escape(field: String): String {
        val needsQuoting = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuoting) return field
        return "\"" + field.replace("\"", "\"\"") + "\""
    }
}
