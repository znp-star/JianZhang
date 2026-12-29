package com.jianji.ledger.ui.home

import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.ui.components.HomeFilter
import com.jianji.ledger.ui.components.toExpenseView
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeViewDataTest {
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

    @Test
    fun groupsByDayNewestFirstAndKeepsWholeMonthSummaryWhenFiltering() {
        val expenses = listOf(
            exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"),
            exp(2, 500, transportId, "2026-12-24T09:00+08:00", null),
            exp(3, 1000, null, "2026-12-24T12:00+08:00", "红包"),
        )
        val data = buildHomeViewData(expenses, cats, YearMonth.of(2026, 12), HomeFilter.All, zone)
        assertEquals(listOf("2026-12-25", "2026-12-24"), data.groups.map { it.date.toString() })
        // 2500 + 500 + 1000 = 4000（计划示例中的 3500 与所列金额之和不符）
        assertEquals(4000, data.summary.totalCents)
        assertEquals(1, data.pending.size)
        assertEquals(3, data.totalCount)
        assertEquals(2, data.activeDays)
        assertEquals("未填写备注", data.groups[1].items.first { it.expense.id == 2L }.title)
        assertEquals("待分类", data.groups[1].items.first { it.expense.id == 3L }.categoryName)
        assertEquals("#D08A1E", data.groups[1].items.first { it.expense.id == 3L }.categoryColorHex)

        // 有支出天数按整月口径，不随筛选变化。
        val filtered = buildHomeViewData(
            listOf(
                exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"),
                exp(3, 1000, null, "2026-12-24T12:00+08:00", "红包"),
            ),
            cats,
            YearMonth.of(2026, 12),
            HomeFilter.Category(foodId),
            zone,
        )
        assertEquals(1, filtered.groups.size)
        // 过滤只作用于 groups，summary 仍按整月统计：2500 + 1000 = 3500
        assertEquals(3500, filtered.summary.totalCents)
        assertEquals(2500, filtered.groups.single().subtotalCents)
        assertEquals(2, filtered.totalCount)

        val pending = buildHomeViewData(
            listOf(
                exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"),
                exp(3, 1000, null, "2026-12-24T12:00+08:00", "红包"),
            ),
            cats,
            YearMonth.of(2026, 12),
            HomeFilter.Pending,
            zone,
        )
        assertEquals(listOf(3L), pending.groups.flatMap { it.items }.map { it.expense.id })
        assertEquals(3500, pending.summary.totalCents)
        assertEquals(2, pending.totalCount)
    }

    @Test
    fun monthBoundsStopAtCurrentMonthAndEarliestExpense() {
        val b = monthBounds(
            listOf(exp(1, 100, foodId, "2026-10-02T10:00+08:00", "a")),
            YearMonth.of(2026, 12),
            zone,
        )
        assertEquals(YearMonth.of(2026, 10), b.start)
        assertEquals(YearMonth.of(2026, 12), b.endInclusive)
    }

    @Test
    fun monthBoundsWithoutRecordsOrWithFutureRecordsStayAtCurrentMonth() {
        val today = YearMonth.of(2026, 12)
        val empty = monthBounds(emptyList(), today, zone)
        assertEquals(today, empty.start)
        assertEquals(today, empty.endInclusive)

        val futureOnly = monthBounds(
            listOf(exp(1, 100, foodId, "2027-01-05T10:00+08:00", "未来")),
            today,
            zone,
        )
        assertEquals(today, futureOnly.start)
        assertEquals(today, futureOnly.endInclusive)
    }

    @Test
    fun sortsWithinDayByTimeDescAndComputesNetDaySubtotal() {
        val expenses = listOf(
            exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"),
            exp(2, 300, foodId, "2026-12-24T09:00+08:00", null),
            exp(4, 1000, foodId, "2026-12-24T18:00+08:00", "晚餐", refundedCents = 300),
            exp(5, 500, transportId, "2026-12-24T12:00+08:00", "打车"),
            exp(6, 200, transportId, "2026-12-23T12:00+08:00", "全额退", refundedCents = 200),
            // UTC 11/30 16:30 已是上海 12/1 00:30，应归入 12 月
            exp(7, 700, transportId, "2026-11-30T16:30+00:00", "跨月"),
            // 上海 11/30 23:30 仍属于 11 月，不应出现在 12 月首页
            exp(8, 900, foodId, "2026-11-30T23:30+08:00", "十一月"),
        )
        val data = buildHomeViewData(expenses, cats, YearMonth.of(2026, 12), HomeFilter.All, zone)

        assertEquals(6, data.totalCount)
        assertEquals(listOf("2026-12-25", "2026-12-24", "2026-12-23", "2026-12-01"), data.groups.map { it.date.toString() })
        assertEquals(listOf(4L, 5L, 2L), data.groups.first { it.date.toString() == "2026-12-24" }.items.map { it.expense.id })
        val dec24 = data.groups.first { it.date.toString() == "2026-12-24" }
        assertEquals(700 + 500 + 300, dec24.subtotalCents)
        assertEquals(0, data.groups.first { it.date.toString() == "2026-12-23" }.subtotalCents)
        assertEquals(listOf(7L), data.groups.first { it.date.toString() == "2026-12-01" }.items.map { it.expense.id })

        // summary 含全额退款记录（净额 0），只按整月净额汇总
        assertEquals(2500 + 700 + 500 + 300 + 0 + 700, data.summary.totalCents)
    }

    @Test
    fun pendingIsWholeMonthNewestFirstEvenWhenFiltered() {
        val expenses = listOf(
            exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"),
            exp(2, 800, null, "2026-12-10T09:00+08:00", "红包"),
            exp(3, 600, null, "2026-12-20T12:00+08:00", "转账"),
            exp(4, 400, null, "2026-11-20T12:00+08:00", "上月待分类"),
        )
        val foodFiltered = buildHomeViewData(expenses, cats, YearMonth.of(2026, 12), HomeFilter.Category(foodId), zone)
        assertEquals(listOf(3L, 2L), foodFiltered.pending.map { it.id })
        assertEquals(1400, foodFiltered.summary.pendingCents)
        assertEquals(2, foodFiltered.summary.pendingCount)
        assertEquals(3, foodFiltered.totalCount)
        assertEquals(3900, foodFiltered.summary.totalCents)

        val pendingFiltered = buildHomeViewData(expenses, cats, YearMonth.of(2026, 12), HomeFilter.Pending, zone)
        assertEquals(listOf(3L, 2L), pendingFiltered.pending.map { it.id })
        assertEquals(listOf(3L, 2L), pendingFiltered.groups.flatMap { it.items }.map { it.expense.id })
        assertEquals(listOf("2026-12-20", "2026-12-10"), pendingFiltered.groups.map { it.date.toString() })
    }

    @Test
    fun activeDaysCountsOnlyDaysWithPositiveNetExpense() {
        val expenses = listOf(
            exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"),
            exp(2, 500, transportId, "2026-12-24T09:00+08:00", "打车", refundedCents = 500),
            exp(3, 800, foodId, "2026-12-24T12:00+08:00", "午饭"),
        )
        val data = buildHomeViewData(expenses, cats, YearMonth.of(2026, 12), HomeFilter.All, zone)
        assertEquals(3, data.totalCount)
        assertEquals(2, data.activeDays)
    }

    @Test
    fun toExpenseViewMapsPendingAndNotes() {
        val pending = exp(1, 100, null, "2026-12-25T08:12+08:00", null)
        val pendingView = toExpenseView(pending, cats)
        assertEquals("待分类", pendingView.categoryName)
        assertEquals("#D08A1E", pendingView.categoryColorHex)
        assertEquals("未填写备注", pendingView.title)

        val transport = exp(2, 200, transportId, "2026-12-25T08:12+08:00", "打车")
        val withNote = toExpenseView(transport, cats)
        assertEquals("交通", withNote.categoryName)
        assertEquals("#4E80BE", withNote.categoryColorHex)
        assertEquals("打车", withNote.title)
        assertEquals(2L, withNote.expense.id)
    }
}
