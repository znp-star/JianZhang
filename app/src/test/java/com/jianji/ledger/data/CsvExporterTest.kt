package com.jianji.ledger.data

import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import java.time.OffsetDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvExporterTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun categoriesForTest(): List<Category> =
        BuiltinCategories.ALL.mapIndexed { index, item ->
            Category(
                id = index + 1L,
                builtinKey = item.builtinKey,
                name = item.name,
                colorHex = item.color,
                sortOrder = item.sortOrder,
                createdAt = 1_700_000_000_000L,
            )
        }

    private fun exp(
        id: Long,
        amountCents: Int,
        categoryId: Long?,
        occurredAt: String,
        note: String?,
        source: ExpenseSource,
        refundedCents: Int = 0,
    ): Expense {
        val millis = OffsetDateTime.parse(occurredAt).toInstant().toEpochMilli()
        return Expense(
            id = id,
            amountCents = amountCents,
            refundedCents = refundedCents,
            categoryId = categoryId,
            occurredAt = millis,
            note = note,
            source = source,
            createdAt = millis,
        )
    }

    @Test fun csvStartsWithBomAndFollowsV1ColumnsWithEscaping() {
        val c = categoriesForTest() // food id=1 餐饮
        val csv = CsvExporter.export(
            listOf(exp(2, 1234, 1L, "2026-12-25T08:12+08:00", "\"咖啡\",大杯", ExpenseSource.MANUAL)),
            c,
            zone,
        )
        assertEquals(
            "\uFEFF日期,时间,金额,备注,分类,来源\n2026-12-25,08:12,12.34,\"\"\"咖啡\"\",大杯\",餐饮,手动\n",
            csv,
        )
        assertEquals(
            "\uFEFF日期,时间,金额,备注,分类,来源\n2026-12-25,08:12,8.00,未写,待分类,语音\n",
            CsvExporter.export(
                listOf(exp(1, 800, null, "2026-12-25T08:12+08:00", "未写", ExpenseSource.VOICE)),
                c,
                zone,
            ),
        )
    }

    @Test fun headerConstantMatchesSpec() {
        assertEquals("日期,时间,金额,备注,分类,来源", CsvExporter.HEADER)
        assertEquals("\uFEFF${CsvExporter.HEADER}\n", CsvExporter.export(emptyList(), emptyList(), zone))
    }

    @Test fun sortsByOccurredAtDescThenIdDesc() {
        val csv = CsvExporter.export(
            listOf(
                exp(1, 100, 1L, "2026-12-24T23:05+08:00", "最早", ExpenseSource.MANUAL),
                exp(2, 200, 1L, "2026-12-25T08:12+08:00", "同刻小id", ExpenseSource.MANUAL),
                exp(3, 300, 1L, "2026-12-25T08:12+08:00", "同刻大id", ExpenseSource.MANUAL),
            ),
            categoriesForTest(),
            zone,
        )
        assertEquals(
            listOf("2026-12-25,08:12,3.00,同刻大id,餐饮,手动", "2026-12-25,08:12,2.00,同刻小id,餐饮,手动", "2026-12-24,23:05,1.00,最早,餐饮,手动"),
            csv.removePrefix("\uFEFF").trimEnd('\n').split("\n").drop(1),
        )
    }

    @Test fun amountsUseNetValueWithoutCurrencyOrGrouping() {
        val expenses = listOf(
            exp(1, 123_456, 1L, "2026-12-25T08:12+08:00", "大额", ExpenseSource.MANUAL, refundedCents = 2_000),
            exp(2, 100, 1L, "2026-12-25T08:13+08:00", "全额退", ExpenseSource.MANUAL, refundedCents = 100),
            exp(3, 100, 1L, "2026-12-25T08:14+08:00", "超额退款", ExpenseSource.MANUAL, refundedCents = 500),
            exp(4, 5, 1L, "2026-12-25T08:15+08:00", null, ExpenseSource.VOICE),
        )
        val lines = CsvExporter.export(expenses, categoriesForTest(), zone)
            .removePrefix("\uFEFF").trimEnd('\n').split("\n").drop(1)
        assertEquals(
            listOf(
                "2026-12-25,08:15,0.05,,餐饮,语音",
                "2026-12-25,08:14,0.00,超额退款,餐饮,手动",
                "2026-12-25,08:13,0.00,全额退,餐饮,手动",
                "2026-12-25,08:12,1214.56,大额,餐饮,手动",
            ),
            lines,
        )
    }

    @Test fun escapesCommaQuoteNewlineAndCrAndResolvesUnknownCategoryToPending() {
        val categories = categoriesForTest() + Category(
            id = 100L,
            builtinKey = null,
            name = "咖啡,茶",
            colorHex = "#1F55D6",
            sortOrder = -1,
            createdAt = 1L,
        )
        val expenses = listOf(
            exp(1, 500, 999L, "2026-12-25T10:00+08:00", "多行\n备注\r回车", ExpenseSource.MANUAL),
            exp(2, 600, 100L, "2026-12-25T09:00+08:00", "带,逗号", ExpenseSource.VOICE),
            exp(3, 700, 100L, "2026-12-25T08:00+08:00", "他说\"好\"", ExpenseSource.MANUAL),
        )
        assertEquals(
            "\uFEFF日期,时间,金额,备注,分类,来源\n" +
                "2026-12-25,10:00,5.00,\"多行\n备注\r回车\",待分类,手动\n" +
                "2026-12-25,09:00,6.00,\"带,逗号\",\"咖啡,茶\",语音\n" +
                "2026-12-25,08:00,7.00,\"他说\"\"好\"\"\",\"咖啡,茶\",手动\n",
            CsvExporter.export(expenses, categories, zone),
        )
    }
}
