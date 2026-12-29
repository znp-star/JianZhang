package com.jianji.ledger.domain

import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsCalculatorTest {
    private val zone = ZoneId.of("Asia/Shanghai")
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

    @Test fun monthSummaryIncludesPendingAndSortsByAmountDesc() {
        val s = summarizeMonth(
            listOf(
                exp(1, 2500, foodId, "2026-12-02T10:00+08:00"),
                exp(2, 1000, null, "2026-12-03T10:00+08:00"),
                exp(3, 500, foodId, "2026-12-04T10:00+08:00"),
            ),
            cats,
        )
        assertEquals(4000, s.totalCents)
        assertEquals(1000, s.pendingCents)
        assertEquals(1, s.pendingCount)
        assertEquals(listOf("餐饮" to 3000, "待分类" to 1000), s.spends.map { it.name to it.amountCents })
        assertEquals("#D08A1E", s.spends.first { it.categoryId == null }.colorHex)
    }

    @Test fun monthSummaryCountsRecordsPerCategoryAndUsesCategoryColor() {
        val s = summarizeMonth(
            listOf(
                exp(1, 2500, foodId, "2026-12-02T10:00+08:00"),
                exp(2, 1000, null, "2026-12-03T10:00+08:00"),
                exp(3, 500, foodId, "2026-12-04T10:00+08:00"),
            ),
            cats,
        )
        assertEquals(2, s.spends[0].count)
        assertEquals("#C07A4E", s.spends[0].colorHex)
        assertEquals(foodId, s.spends[0].categoryId)
        assertEquals(1, s.spends[1].count)
        assertEquals(null, s.spends[1].categoryId)
    }

    @Test fun monthSummarySortsEqualAmountsByName() {
        val s = summarizeMonth(
            listOf(
                exp(1, 500, transportId, "2026-12-02T10:00+08:00"),
                exp(2, 500, foodId, "2026-12-03T10:00+08:00"),
                exp(3, 200, null, "2026-12-04T10:00+08:00"),
            ),
            cats,
        )
        assertEquals(listOf("交通", "餐饮", "待分类"), s.spends.map { it.name })
    }

    @Test fun monthSummaryUsesNetAmountAndDropsZeroNetCategories() {
        val s = summarizeMonth(
            listOf(
                exp(1, 1000, foodId, "2026-12-02T10:00+08:00", refundedCents = 400),
                exp(2, 300, transportId, "2026-12-03T10:00+08:00", refundedCents = 300),
                exp(3, 800, null, "2026-12-04T10:00+08:00", refundedCents = 300),
            ),
            cats,
        )
        assertEquals(1100, s.totalCents)
        assertEquals(500, s.pendingCents)
        assertEquals(1, s.pendingCount)
        assertEquals(listOf("餐饮" to 600, "待分类" to 500), s.spends.map { it.name to it.amountCents })
    }

    @Test fun monthSummaryOfEmptyListIsZero() {
        val s = summarizeMonth(emptyList(), cats)
        assertEquals(0, s.totalCents)
        assertEquals(0, s.pendingCents)
        assertEquals(0, s.pendingCount)
        assertTrue(s.spends.isEmpty())
    }

    @Test fun weekTrendHas8NaturalWeeksEndingThisWeek() {
        val series = trendSeries(
            TrendPeriod.WEEK,
            LocalDate.of(2026, 12, 25),
            YearMonth.of(2026, 12),
            listOf(
                exp(1, 700, foodId, "2026-12-24T10:00+08:00"),
                exp(2, 400, foodId, "2026-12-20T10:00+08:00"),
            ),
            zone,
        )
        assertEquals(8, series.points.size)
        assertEquals("11/2", series.points.first().label)
        assertEquals("12/21", series.points.last().label)
        assertEquals(700, series.points.last().amountCents)
        assertEquals(400, series.points[6].amountCents)
    }

    @Test fun weekTrendUsesLocalZoneAndFormatsNames() {
        val series = trendSeries(
            TrendPeriod.WEEK,
            LocalDate.of(2026, 12, 25),
            YearMonth.of(2026, 12),
            listOf(
                // UTC-5 的 12/20 23:30 在上海已是 12/21 12:30，属于 12/21 当周
                exp(1, 500, foodId, "2026-12-20T23:30-05:00"),
                exp(2, 300, foodId, "2026-12-20T10:00+08:00"),
            ),
            zone,
        )
        assertEquals(TrendPeriod.WEEK, series.period)
        assertEquals("最近 8 周", series.subtitle)
        assertEquals("11月2日当周", series.points.first().name)
        assertEquals("12月21日当周", series.points.last().name)
        assertEquals(500, series.points.last().amountCents)
        assertEquals(300, series.points[6].amountCents)
    }

    @Test fun weekTrendOnMondayStartsCurrentWeek() {
        val series = trendSeries(TrendPeriod.WEEK, LocalDate.of(2026, 12, 21), YearMonth.of(2026, 12), emptyList(), zone)
        assertEquals("12/21", series.points.last().label)
        assertEquals("11/2", series.points.first().label)
    }

    @Test fun monthTrendEndsAtViewedMonthAndYearTrendUsesCurrentYear() {
        val m = trendSeries(TrendPeriod.MONTH, LocalDate.of(2026, 12, 25), YearMonth.of(2026, 3), emptyList(), zone)
        assertEquals(listOf("10月", "11月", "12月", "1月", "2月", "3月"), m.points.map { it.label })
        val y = trendSeries(TrendPeriod.YEAR, LocalDate.of(2026, 3, 1), YearMonth.of(2025, 1), emptyList(), zone)
        assertEquals(listOf("2024", "2025", "2026"), y.points.map { it.label })
    }

    @Test fun monthTrendAggregatesNetByLocalMonthAndIgnoresOutOfRange() {
        val series = trendSeries(
            TrendPeriod.MONTH,
            LocalDate.of(2026, 12, 25),
            YearMonth.of(2026, 3),
            listOf(
                exp(1, 1000, foodId, "2025-10-15T10:00+08:00", refundedCents = 250),
                exp(2, 300, foodId, "2026-01-01T00:30+08:00"),
                exp(3, 999, foodId, "2026-04-01T10:00+08:00"),
            ),
            zone,
        )
        assertEquals(TrendPeriod.MONTH, series.period)
        assertEquals("最近 6 个月", series.subtitle)
        assertEquals("10月", series.points.first().label)
        assertEquals("2025年10月", series.points.first().name)
        assertEquals("2026年3月", series.points.last().name)
        assertEquals(listOf(750, 0, 0, 300, 0, 0), series.points.map { it.amountCents })
    }

    @Test fun yearTrendUsesNetAmountsAndNames() {
        val y = trendSeries(
            TrendPeriod.YEAR,
            LocalDate.of(2026, 3, 1),
            YearMonth.of(2025, 1),
            listOf(
                exp(1, 1200, foodId, "2024-06-01T10:00+08:00", refundedCents = 200),
                exp(2, 900, foodId, "2026-12-31T23:30+08:00"),
                exp(3, 700, foodId, "2023-12-31T10:00+08:00"),
            ),
            zone,
        )
        assertEquals(TrendPeriod.YEAR, y.period)
        assertEquals("最近 3 年", y.subtitle)
        assertEquals(listOf("2024年", "2025年", "2026年"), y.points.map { it.name })
        assertEquals(listOf(1000, 0, 900), y.points.map { it.amountCents })
    }
}
