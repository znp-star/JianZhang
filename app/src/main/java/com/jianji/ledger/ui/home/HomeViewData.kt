package com.jianji.ledger.ui.home

import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.MonthSummary
import com.jianji.ledger.domain.summarizeMonth
import com.jianji.ledger.ui.components.ExpenseView
import com.jianji.ledger.ui.components.HomeFilter
import com.jianji.ledger.ui.components.toExpenseView
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class ExpenseDayGroup(
    val date: LocalDate,
    val subtotalCents: Int,
    val items: List<ExpenseView>,
)

data class HomeViewData(
    val month: YearMonth,
    val summary: MonthSummary,
    val pending: List<Expense>,
    val groups: List<ExpenseDayGroup>,
    val totalCount: Int,
    val activeDays: Int,
    val filter: HomeFilter,
)

private val NEWEST_FIRST: Comparator<Expense> =
    compareByDescending<Expense> { it.occurredAt }.thenByDescending { it.id }

private fun netCents(expense: Expense): Int =
    (expense.amountCents - expense.refundedCents).coerceAtLeast(0)

/**
 * 构建月度首页展示数据。
 * - summary 始终按整月记录统计，不受 filter 影响；
 * - filter 只过滤 groups：All 不过滤、Pending 仅待分类、Category(id) 仅该分类；
 * - groups 按本地日期倒序，组内按 occurredAt 倒序，天小计为净额；
 * - pending 为整月待分类记录按时间倒序；totalCount 为整月记录数；activeDays 为整月有净支出的天数。
 */
fun buildHomeViewData(
    expenses: List<Expense>,
    categories: List<Category>,
    month: YearMonth,
    filter: HomeFilter = HomeFilter.All,
    zone: ZoneId = ZoneId.systemDefault(),
): HomeViewData {
    val monthExpenses = expenses.filter { DateTimeUtils.yearMonthOf(it.occurredAt, zone) == month }
    val summary = summarizeMonth(monthExpenses, categories)
    val pending = monthExpenses.filter { it.categoryId == null }.sortedWith(NEWEST_FIRST)
    // 有支出天数：整月（不受筛选影响）净额大于 0 的不同本地日期数，与原型 v0.4 Hero 指标一致。
    val activeDays = monthExpenses
        .filter { netCents(it) > 0 }
        .map { DateTimeUtils.localDateOf(it.occurredAt, zone) }
        .distinct()
        .size

    val filtered = when (filter) {
        HomeFilter.All -> monthExpenses
        HomeFilter.Pending -> monthExpenses.filter { it.categoryId == null }
        is HomeFilter.Category -> monthExpenses.filter { it.categoryId == filter.categoryId }
    }

    val categoryById = categories.associateBy { it.id }
    val groups = filtered
        .groupBy { DateTimeUtils.localDateOf(it.occurredAt, zone) }
        .entries
        .sortedByDescending { it.key }
        .map { (date, dayExpenses) ->
            val sorted = dayExpenses.sortedWith(NEWEST_FIRST)
            ExpenseDayGroup(
                date = date,
                subtotalCents = sorted.sumOf(::netCents),
                items = sorted.map { toExpenseView(it, categoryById) },
            )
        }

    return HomeViewData(
        month = month,
        summary = summary,
        pending = pending,
        groups = groups,
        totalCount = monthExpenses.size,
        activeDays = activeDays,
        filter = filter,
    )
}

/**
 * 可浏览的月份范围：上限为 today，下限为最早记录月份与 today 的较小值；
 * 无记录时为 today..today。
 */
fun monthBounds(
    expenses: List<Expense>,
    today: YearMonth,
    zone: ZoneId = ZoneId.systemDefault(),
): ClosedRange<YearMonth> {
    val earliest = expenses.minOfOrNull { DateTimeUtils.yearMonthOf(it.occurredAt, zone) } ?: today
    val start = minOf(earliest, today)
    return start..today
}
