package com.jianji.ledger.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

internal const val PENDING_CATEGORY_NAME = "待分类"
internal const val PENDING_CATEGORY_COLOR = "#F97316"

/** 净额：扣除退款，最低为 0。 */
internal fun Expense.netCents(): Int = (amountCents - refundedCents).coerceAtLeast(0)

data class CategorySpend(
    val categoryId: Long?,
    val name: String,
    val colorHex: String,
    val amountCents: Int,
    val count: Int,
)

data class MonthSummary(
    val totalCents: Int,
    val pendingCents: Int,
    val pendingCount: Int,
    val spends: List<CategorySpend>,
)

enum class TrendPeriod { WEEK, MONTH, YEAR }

data class TrendPoint(val label: String, val name: String, val amountCents: Int)

data class TrendSeries(val period: TrendPeriod, val subtitle: String, val points: List<TrendPoint>)

/**
 * 汇总调用方传入的某月记录。
 * - 总支出与分类金额均按净额 `max(0, amountCents - refundedCents)` 计算；
 * - 待分类（categoryId = null）单列为“待分类”；
 * - spends 只保留净额 > 0 的分类，按金额降序、同额按名称升序。
 */
fun summarizeMonth(expenses: List<Expense>, categories: List<Category>): MonthSummary {
    val categoryById = categories.associateBy { it.id }
    val amountByCategory = HashMap<Long?, Int>()
    val countByCategory = HashMap<Long?, Int>()
    var totalCents = 0
    var pendingCents = 0
    var pendingCount = 0

    for (expense in expenses) {
        val net = expense.netCents()
        totalCents += net
        if (expense.categoryId == null) {
            pendingCents += net
            pendingCount += 1
        }
        amountByCategory[expense.categoryId] = (amountByCategory[expense.categoryId] ?: 0) + net
        countByCategory[expense.categoryId] = (countByCategory[expense.categoryId] ?: 0) + 1
    }

    val spends = amountByCategory
        .filterValues { it > 0 }
        .map { (categoryId, amount) ->
            val category = categoryId?.let { categoryById[it] }
            CategorySpend(
                categoryId = categoryId,
                name = if (categoryId == null) PENDING_CATEGORY_NAME else category?.name ?: "未知分类",
                colorHex = if (categoryId == null) PENDING_CATEGORY_COLOR else category?.colorHex ?: "#94A3B8",
                amountCents = amount,
                count = countByCategory[categoryId] ?: 0,
            )
        }
        .sortedWith(compareByDescending<CategorySpend> { it.amountCents }.thenBy { it.name })

    return MonthSummary(
        totalCents = totalCents,
        pendingCents = pendingCents,
        pendingCount = pendingCount,
        spends = spends,
    )
}

/**
 * 生成消费趋势。
 * - WEEK：以 today 所在周的周一为最后一周，向前共 8 个自然周；
 * - MONTH：以 viewedMonth 为最后一个月，向前共 6 个自然月；
 * - YEAR：today.year - 2 .. today.year，共 3 个自然年。
 * 聚合时把 occurredAt 转为 zone 时区的本地日期，再按周/月/年归桶，金额取净额。
 */
fun trendSeries(
    period: TrendPeriod,
    today: LocalDate,
    viewedMonth: YearMonth,
    expenses: List<Expense>,
    zone: ZoneId = ZoneId.systemDefault(),
): TrendSeries = when (period) {
    TrendPeriod.WEEK -> weekTrend(today, expenses, zone)
    TrendPeriod.MONTH -> monthTrend(viewedMonth, expenses, zone)
    TrendPeriod.YEAR -> yearTrend(today, expenses, zone)
}

private fun weekTrend(today: LocalDate, expenses: List<Expense>, zone: ZoneId): TrendSeries {
    val lastWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weekStarts = (WEEK_COUNT - 1 downTo 0).map { lastWeekStart.minusWeeks(it.toLong()) }
    val firstWeekStart = weekStarts.first()
    val endExclusive = weekStarts.last().plusDays(7)
    val sums = IntArray(WEEK_COUNT)

    for (expense in expenses) {
        val date = DateTimeUtils.localDateOf(expense.occurredAt, zone)
        if (date.isBefore(firstWeekStart) || !date.isBefore(endExclusive)) continue
        val index = (ChronoUnit.DAYS.between(firstWeekStart, date) / 7).toInt()
        sums[index] += expense.netCents()
    }

    val points = weekStarts.mapIndexed { index, start ->
        val label = "${start.monthValue}/${start.dayOfMonth}"
        val name = "${start.monthValue}月${start.dayOfMonth}日当周"
        TrendPoint(label, name, sums[index])
    }
    return TrendSeries(TrendPeriod.WEEK, "最近 8 周", points)
}

private fun monthTrend(viewedMonth: YearMonth, expenses: List<Expense>, zone: ZoneId): TrendSeries {
    val months = (MONTH_COUNT - 1 downTo 0).map { viewedMonth.minusMonths(it.toLong()) }
    val firstMonth = months.first()
    val sums = IntArray(MONTH_COUNT)

    for (expense in expenses) {
        val ym = DateTimeUtils.yearMonthOf(expense.occurredAt, zone)
        val index = (ym.year - firstMonth.year) * 12 + (ym.monthValue - firstMonth.monthValue)
        if (index in 0 until MONTH_COUNT) sums[index] += expense.netCents()
    }

    val points = months.mapIndexed { index, ym ->
        val label = "${ym.monthValue}月"
        val name = "${ym.year}年${ym.monthValue}月"
        TrendPoint(label, name, sums[index])
    }
    return TrendSeries(TrendPeriod.MONTH, "最近 6 个月", points)
}

private fun yearTrend(today: LocalDate, expenses: List<Expense>, zone: ZoneId): TrendSeries {
    val firstYear = today.year - (YEAR_COUNT - 1)
    val sums = IntArray(YEAR_COUNT)

    for (expense in expenses) {
        val year = DateTimeUtils.localDateOf(expense.occurredAt, zone).year
        val index = year - firstYear
        if (index in 0 until YEAR_COUNT) sums[index] += expense.netCents()
    }

    val points = (0 until YEAR_COUNT).map { index ->
        val year = firstYear + index
        TrendPoint(label = year.toString(), name = "${year}年", amountCents = sums[index])
    }
    return TrendSeries(TrendPeriod.YEAR, "最近 3 年", points)
}

private const val WEEK_COUNT = 8
private const val MONTH_COUNT = 6
private const val YEAR_COUNT = 3
