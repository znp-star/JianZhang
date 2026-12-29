package com.jianji.ledger.ui.stats

import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.domain.TrendPeriod
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsUiStateTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 25)
    private val foodId = 1L
    private val transportId = 2L
    private val cats = listOf(
        Category(foodId, "food", "餐饮", "#C07A4E", 0, 1),
        Category(transportId, "transport", "交通", "#4E80BE", 1, 1),
    )

    private fun exp(
        id: Long,
        amountCents: Int,
        categoryId: Long?,
        occurredAt: String,
        note: String? = null,
        source: ExpenseSource = ExpenseSource.MANUAL,
        refundedCents: Int = 0,
    ) = Expense(
        id = id,
        amountCents = amountCents,
        refundedCents = refundedCents,
        merchant = null,
        categoryId = categoryId,
        occurredAt = OffsetDateTime.parse(occurredAt).toInstant().toEpochMilli(),
        note = note,
        source = source,
        createdAt = 0L,
    )

    @Test
    fun buildsCalendarDaysAndSelectedDayNewestFirst() {
        val expenses = listOf(
            exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"),
            exp(2, 500, transportId, "2026-12-25T09:00+08:00", null),
            exp(3, 700, foodId, "2026-12-24T12:00+08:00", "午饭"),
        )
        val s = buildStatsUiState(
            expenses = expenses,
            categories = cats,
            month = YearMonth.of(2026, 12),
            selectedDate = LocalDate.of(2026, 12, 25),
            period = TrendPeriod.MONTH,
            today = today,
            zone = zone,
        )
        assertEquals(31, s.calendarDays.size)
        assertEquals(LocalDate.of(2026, 12, 1), s.calendarDays.first().date)
        assertEquals(LocalDate.of(2026, 12, 31), s.calendarDays.last().date)
        // 2500 + 500 + 700 = 3700（计划示例中的 3000/3200 与所列金额之和不符，这里按实际数据断言）
        assertEquals(3700, s.monthTotalCents)
        assertEquals(3700, s.summary.totalCents)
        assertEquals(2, s.activeDays)
        assertTrue(s.calendarDays.first { it.date.dayOfMonth == 25 }.isToday)
        assertTrue(s.calendarDays.first { it.date.dayOfMonth == 25 }.hasRecords)
        assertEquals(3000, s.calendarDays.first { it.date.dayOfMonth == 25 }.totalCents)
        assertTrue(s.calendarDays.first { it.date.dayOfMonth == 24 }.hasRecords)
        assertEquals(700, s.calendarDays.first { it.date.dayOfMonth == 24 }.totalCents)
        assertFalse(s.calendarDays.first { it.date.dayOfMonth == 23 }.hasRecords)
        assertFalse(s.calendarDays.first { it.date.dayOfMonth == 23 }.isToday)
        assertEquals(LocalDate.of(2026, 12, 25), s.selectedDate)
        assertEquals(listOf(2L, 1L), s.selectedViews.map { it.expense.id })
        assertEquals(listOf("交通", "餐饮"), s.selectedViews.map { it.categoryName })
        assertEquals(listOf("未填写备注", "早餐"), s.selectedViews.map { it.title })
        assertEquals(6, s.trend.points.size)
        assertEquals(listOf("7月", "8月", "9月", "10月", "11月", "12月"), s.trend.points.map { it.label })
        assertEquals(3700, s.trend.points.last().amountCents)
    }

    @Test
    fun selectedDateOutsideMonthFallsBackToTodayOrLatestRecordDay() {
        val e = listOf(exp(1, 2500, foodId, "2026-11-10T08:00+08:00", "a"))
        val a = buildStatsUiState(
            expenses = e,
            categories = cats,
            month = YearMonth.of(2026, 11),
            selectedDate = LocalDate.of(2026, 12, 25),
            period = TrendPeriod.MONTH,
            today = today,
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 11, 10), a.selectedDate) // 非当前月：回退到该月最后一条有记录日期
        assertEquals(listOf(1L), a.selectedViews.map { it.expense.id })

        val b = buildStatsUiState(
            expenses = emptyList(),
            categories = cats,
            month = YearMonth.of(2026, 12),
            selectedDate = LocalDate.of(2026, 11, 30),
            period = TrendPeriod.MONTH,
            today = today,
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 12, 25), b.selectedDate) // 当前月：回退到今天
        assertTrue(b.selectedViews.isEmpty())

        val c = buildStatsUiState(
            expenses = emptyList(),
            categories = cats,
            month = YearMonth.of(2026, 10),
            selectedDate = LocalDate.of(2026, 12, 25),
            period = TrendPeriod.MONTH,
            today = today,
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 10, 1), c.selectedDate) // 非当前月且无记录：当月 1 号
        assertTrue(c.selectedViews.isEmpty())
        assertTrue(c.summary.spends.isEmpty())
        assertEquals(0, c.monthTotalCents)
        assertEquals(0, c.activeDays)
    }

    @Test
    fun nonCurrentMonthFallbackPicksLatestRecordedDateNotLastInserted() {
        val expenses = listOf(
            exp(1, 1000, foodId, "2026-11-18T10:00+08:00", "较晚"),
            exp(2, 500, foodId, "2026-11-05T10:00+08:00", "较早"),
            exp(3, 900, foodId, "2026-12-02T10:00+08:00", "当月"),
        )
        val s = buildStatsUiState(
            expenses = expenses,
            categories = cats,
            month = YearMonth.of(2026, 11),
            selectedDate = LocalDate.of(2026, 12, 25),
            period = TrendPeriod.MONTH,
            today = today,
            zone = zone,
        )
        assertEquals(LocalDate.of(2026, 11, 18), s.selectedDate)
        assertEquals(listOf(1L), s.selectedViews.map { it.expense.id })
        assertEquals(1500, s.monthTotalCents)
        assertEquals(2, s.activeDays)
    }

    @Test
    fun activeDaysCountOnlyPositiveNetAndZeroNetDayStillHasRecords() {
        val expenses = listOf(
            exp(1, 500, foodId, "2026-12-10T10:00+08:00", "全退", refundedCents = 500),
            exp(2, 800, foodId, "2026-12-11T10:00+08:00", "部分退", refundedCents = 300),
        )
        val s = buildStatsUiState(
            expenses = expenses,
            categories = cats,
            month = YearMonth.of(2026, 12),
            selectedDate = LocalDate.of(2026, 12, 11),
            period = TrendPeriod.MONTH,
            today = today,
            zone = zone,
        )
        assertEquals(1, s.activeDays)
        assertEquals(500, s.monthTotalCents)
        val d10 = s.calendarDays.first { it.date.dayOfMonth == 10 }
        assertTrue(d10.hasRecords)
        assertEquals(0, d10.totalCents)
        val d11 = s.calendarDays.first { it.date.dayOfMonth == 11 }
        assertEquals(500, d11.totalCents)
        assertEquals(listOf(2L), s.selectedViews.map { it.expense.id })
        assertEquals(500, s.summary.totalCents)
    }

    @Test
    fun monthAndYearTrendUseAllExpensesNotOnlyViewedMonth() {
        val expenses = listOf(
            exp(1, 1500, foodId, "2026-08-10T10:00+08:00", "八月"),
            exp(2, 2500, foodId, "2026-12-25T08:12+08:00", "今天"),
            exp(3, 900, transportId, "2025-06-01T10:00+08:00", "去年"),
        )
        val monthState = buildStatsUiState(
            expenses = expenses,
            categories = cats,
            month = YearMonth.of(2026, 12),
            selectedDate = LocalDate.of(2026, 12, 1),
            period = TrendPeriod.MONTH,
            today = today,
            zone = zone,
        )
        assertEquals(2500, monthState.monthTotalCents) // 当月统计只含 12 月记录
        assertEquals(listOf("7月", "8月", "9月", "10月", "11月", "12月"), monthState.trend.points.map { it.label })
        assertEquals(listOf(0, 1500, 0, 0, 0, 2500), monthState.trend.points.map { it.amountCents })

        val yearState = buildStatsUiState(
            expenses = expenses,
            categories = cats,
            month = YearMonth.of(2026, 12),
            selectedDate = LocalDate.of(2026, 12, 1),
            period = TrendPeriod.YEAR,
            today = today,
            zone = zone,
        )
        assertEquals(listOf("2024", "2025", "2026"), yearState.trend.points.map { it.label })
        assertEquals(listOf(0, 900, 4000), yearState.trend.points.map { it.amountCents })
    }

    @Test
    fun formatsCalendarShortAmountsAndTrendMoney() {
        // 整数元原样；非整数保留 1 位小数；≥100 元取整；≥1000 元取整并千分位
        assertEquals("25", formatCalendarAmount(2500))
        assertEquals("25.5", formatCalendarAmount(2550))
        assertEquals("99.9", formatCalendarAmount(9990))
        assertEquals("123", formatCalendarAmount(12345))
        assertEquals("124", formatCalendarAmount(12399))
        assertEquals("1,000", formatCalendarAmount(100000))
        assertEquals("1,235", formatCalendarAmount(123456))

        assertEquals("¥0", formatTrendMoney(0))
        assertEquals("¥25", formatTrendMoney(2500))
        assertEquals("¥1k", formatTrendMoney(100000))
        assertEquals("¥1.5k", formatTrendMoney(150000))
        assertEquals("¥2万", formatTrendMoney(2_000_000))
    }
}
