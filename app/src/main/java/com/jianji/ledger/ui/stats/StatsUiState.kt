package com.jianji.ledger.ui.stats

import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.MonthSummary
import com.jianji.ledger.domain.TrendPeriod
import com.jianji.ledger.domain.TrendSeries
import com.jianji.ledger.domain.summarizeMonth
import com.jianji.ledger.domain.trendSeries
import com.jianji.ledger.ui.components.ExpenseView
import com.jianji.ledger.ui.components.toExpenseView
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class CalendarDay(
    val date: LocalDate,
    val totalCents: Int,
    val hasRecords: Boolean,
    val isToday: Boolean,
)

data class StatsUiState(
    val month: YearMonth,
    val monthTotalCents: Int,
    val activeDays: Int,
    val calendarDays: List<CalendarDay>,
    val selectedDate: LocalDate,
    val selectedViews: List<ExpenseView>,
    val summary: MonthSummary,
    val trend: TrendSeries,
)

private val NEWEST_FIRST: Comparator<Expense> =
    compareByDescending<Expense> { it.occurredAt }.thenByDescending { it.id }

private fun netCents(expense: Expense): Int =
    (expense.amountCents - expense.refundedCents).coerceAtLeast(0)

/**
 * 构建统计页 / 日期视图的展示状态。
 * - calendarDays 覆盖当月 1 号到月末，前导空白由 UI 处理；
 * - monthTotalCents 取整月净额合计，activeDays 统计当日净额合计 > 0 的天数；
 * - selectedDate 不在 month 时：当前月回退今天，非当前月回退该月最后一条有记录日期，无记录则当月 1 号；
 * - selectedViews 为所选日期当天记录，按 occurredAt 降序（同时间按 id 降序）；
 * - trend 传入全部 expenses：MONTH 需要查看月之前数月的记录，YEAR 需要往年记录。
 */
fun buildStatsUiState(
    expenses: List<Expense>,
    categories: List<Category>,
    month: YearMonth,
    selectedDate: LocalDate,
    period: TrendPeriod,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): StatsUiState {
    val monthExpenses = expenses.filter { DateTimeUtils.yearMonthOf(it.occurredAt, zone) == month }
    val summary = summarizeMonth(monthExpenses, categories)

    val byDay = monthExpenses.groupBy { DateTimeUtils.localDateOf(it.occurredAt, zone) }
    val dayTotals = byDay.mapValues { (_, list) -> list.sumOf(::netCents) }

    val calendarDays = (1..month.lengthOfMonth()).map { dayOfMonth ->
        val date = month.atDay(dayOfMonth)
        CalendarDay(
            date = date,
            totalCents = dayTotals[date] ?: 0,
            hasRecords = byDay.containsKey(date),
            isToday = date == today,
        )
    }
    val activeDays = calendarDays.count { it.totalCents > 0 }

    val resolvedSelectedDate = when {
        YearMonth.from(selectedDate) == month -> selectedDate
        month == YearMonth.from(today) -> today
        else -> byDay.keys.maxOrNull() ?: month.atDay(1)
    }

    val categoryById = categories.associateBy { it.id }
    val selectedViews = byDay[resolvedSelectedDate]
        .orEmpty()
        .sortedWith(NEWEST_FIRST)
        .map { toExpenseView(it, categoryById) }

    val trend = trendSeries(period, today, month, expenses, zone)

    return StatsUiState(
        month = month,
        monthTotalCents = summary.totalCents,
        activeDays = activeDays,
        calendarDays = calendarDays,
        selectedDate = resolvedSelectedDate,
        selectedViews = selectedViews,
        summary = summary,
        trend = trend,
    )
}

/**
 * 日历单元格短金额（入参为分），对应原型 shortAmount：
 * ≥1000 元取整并加千分位；≥100 元取整；整数元原样；其余保留 1 位小数。
 */
fun formatCalendarAmount(cents: Int): String {
    val yuan = cents / 100.0
    return when {
        yuan >= 1000 -> String.format(Locale.US, "%,d", yuan.roundToInt())
        yuan >= 100 -> yuan.roundToInt().toString()
        cents % 100 == 0 -> (cents / 100).toString()
        else -> String.format(Locale.US, "%.1f", yuan)
    }
}

/**
 * 趋势图坐标轴与最高/最低标注用的紧凑金额（入参为分），对应原型 shortMoney：
 * ≥1 万元用“万”，≥1000 元用“k”，否则取整到元。
 */
fun formatTrendMoney(cents: Long): String {
    val yuan = cents / 100.0
    return when {
        yuan >= 10_000 -> "¥" + compactNumber(yuan / 10_000) + "万"
        yuan >= 1_000 -> "¥" + compactNumber(yuan / 1_000) + "k"
        else -> "¥" + yuan.roundToInt()
    }
}

private fun compactNumber(value: Double): String {
    val rounded = value.roundToInt()
    return if (abs(value - rounded) < 0.05) rounded.toString() else String.format(Locale.US, "%.1f", value)
}
