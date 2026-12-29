package com.jianji.ledger.domain

import java.time.OffsetDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ExpenseSearchTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val foodId = 1L
    private val cats = listOf(Category(foodId, "food", "餐饮", "#C07A4E", 0, 1))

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

    @Test fun searchesAllSupportedFields() {
        val list = listOf(
            exp(1, 20000, null, "2026-12-24T12:00+08:00", note = "房东张 房租", source = ExpenseSource.VOICE),
            exp(2, 1990, foodId, "2026-12-25T08:12+08:00", note = "瑞幸咖啡"),
        )
        assertEquals(listOf(1L), searchExpenses(list, cats, "房东张", zone).map { it.id })
        assertEquals(listOf(1L), searchExpenses(list, cats, "待分类", zone).map { it.id })
        assertEquals(listOf(1L), searchExpenses(list, cats, "200", zone).map { it.id })
        assertEquals(listOf(1L), searchExpenses(list, cats, "12月24日", zone).map { it.id })
        assertEquals(listOf(1L), searchExpenses(list, cats, "语音", zone).map { it.id })
        assertEquals(listOf(2L), searchExpenses(list, cats, "餐饮", zone).map { it.id })
        assertEquals(emptyList<Long>(), searchExpenses(list, cats, "不存在", zone).map { it.id })
        assertEquals(emptyList<Long>(), searchExpenses(list, cats, "   ", zone).map { it.id })
    }

    @Test fun resultsAreNewestFirst() {
        val list = listOf(
            exp(1, 100, foodId, "2026-12-01T10:00+08:00", note = "a"),
            exp(2, 100, foodId, "2026-12-05T10:00+08:00", note = "a"),
        )
        assertEquals(listOf(2L, 1L), searchExpenses(list, cats, "a", zone).map { it.id })
    }

    @Test fun resultsWithSameTimeSortByIdDesc() {
        val list = listOf(
            exp(1, 100, foodId, "2026-12-05T10:00+08:00", note = "a"),
            exp(3, 100, foodId, "2026-12-05T10:00+08:00", note = "a"),
            exp(2, 100, foodId, "2026-12-04T10:00+08:00", note = "a"),
        )
        assertEquals(listOf(3L, 1L, 2L), searchExpenses(list, cats, "a", zone).map { it.id })
    }

    @Test fun isoDateQueryMatchesLocalDate() {
        val list = listOf(
            exp(1, 20000, null, "2026-12-24T12:00+08:00", note = "房东张 房租"),
            exp(2, 1990, foodId, "2026-12-25T08:12+08:00", note = "瑞幸咖啡"),
        )
        assertEquals(listOf(1L), searchExpenses(list, cats, "2026-12-24", zone).map { it.id })
        assertEquals(listOf(2L), searchExpenses(list, cats, "12月25日", zone).map { it.id })
        assertEquals(listOf(2L), searchExpenses(list, cats, " 2026-12-25 ", zone).map { it.id })
    }

    @Test fun numericQueryStripsCurrencySymbolsAndMatchesFormattedAmountSubstring() {
        val list = listOf(
            exp(1, 20000, null, "2026-12-24T12:00+08:00", note = "房东张 房租"),
            exp(2, 1990, foodId, "2026-12-25T08:12+08:00", note = "瑞幸咖啡"),
            exp(3, 123456, foodId, "2026-12-26T08:12+08:00", note = "25号聚餐"),
        )
        assertEquals(listOf(1L), searchExpenses(list, cats, "¥200", zone).map { it.id })
        assertEquals(listOf(1L), searchExpenses(list, cats, "￥200元", zone).map { it.id })
        assertEquals(listOf(2L), searchExpenses(list, cats, "19.90", zone).map { it.id })
        assertEquals(listOf(3L), searchExpenses(list, cats, "1,234.5", zone).map { it.id })
        assertEquals(listOf(3L), searchExpenses(list, cats, "1，234.56元", zone).map { it.id })
        // 数值查询只匹配金额，不匹配备注中的数字
        assertEquals(emptyList<Long>(), searchExpenses(list, cats, "25", zone).map { it.id })
    }

    @Test fun numericQueryMatchesNetOrOriginalAmount() {
        val list = listOf(
            exp(1, 10000, foodId, "2026-12-24T12:00+08:00", note = "退款商品", refundedCents = 2500),
        )
        assertEquals(listOf(1L), searchExpenses(list, cats, "75", zone).map { it.id })
        assertEquals(listOf(1L), searchExpenses(list, cats, "100", zone).map { it.id })
        assertEquals(emptyList<Long>(), searchExpenses(list, cats, "25", zone).map { it.id })
    }

    @Test fun textQueryIsCaseInsensitiveAndSkipsNullNote() {
        val list = listOf(
            exp(1, 2000, foodId, "2026-12-24T12:00+08:00", note = "Starbucks Coffee"),
            exp(2, 1000, null, "2026-12-25T08:12+08:00", note = null),
        )
        assertEquals(listOf(1L), searchExpenses(list, cats, "coffee", zone).map { it.id })
        assertEquals(listOf(1L), searchExpenses(list, cats, "STARBUCKS", zone).map { it.id })
        assertEquals(listOf(2L, 1L), searchExpenses(list, cats, "手动", zone).map { it.id })
        assertEquals(listOf(2L), searchExpenses(list, cats, "待分类", zone).map { it.id })
    }

    @Test fun searchUsesLocalDateInZone() {
        val list = listOf(
            // UTC-5 的 12/24 23:30 在上海已是 12/25 12:30
            exp(1, 2000, foodId, "2026-12-24T23:30-05:00", note = "跨时区"),
        )
        assertEquals(listOf(1L), searchExpenses(list, cats, "2026-12-25", zone).map { it.id })
        assertEquals(listOf(1L), searchExpenses(list, cats, "12月25日", zone).map { it.id })
        assertEquals(emptyList<Long>(), searchExpenses(list, cats, "2026-12-24", zone).map { it.id })
    }
}
