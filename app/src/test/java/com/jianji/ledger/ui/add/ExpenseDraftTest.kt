package com.jianji.ledger.ui.add

import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseDraftTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-12-25T08:34:00Z") // 北京时间 16:34

    @Test
    fun validationMessagesAndNormalization() {
        val base = ExpenseDraft(amountText = "", categoryId = null, date = LocalDate.of(2026, 12, 25))
        assertEquals(DraftValidation.Invalid("请输入正确的金额"), validateDraft(base, now, null, zone))
        assertEquals(DraftValidation.Invalid("请输入正确的金额"), validateDraft(base.copy(amountText = "0"), now, null, zone))
        assertEquals(DraftValidation.Invalid("请选择一个分类"), validateDraft(base.copy(amountText = "25"), now, null, zone))
        val ok = validateDraft(
            base.copy(amountText = "25.5", categoryId = 7L, note = "  午饭  "),
            now,
            null,
            zone,
        ) as DraftValidation.Valid
        assertEquals(
            DraftInput(2550, 7L, DateTimeUtils.newRecordOccurredAt(LocalDate.of(2026, 12, 25), now, zone), "午饭"),
            ok.input,
        )
    }

    @Test
    fun editingKeepsOriginalTimeAndConvertsBackToDraft() {
        val original = Expense(
            id = 3,
            amountCents = 2550,
            categoryId = 7L,
            occurredAt = LocalDateTime.of(2026, 12, 25, 8, 12).atZone(zone).toInstant().toEpochMilli(),
            note = "午饭",
            source = ExpenseSource.MANUAL,
            createdAt = 1L,
        )
        val draft = expenseToDraft(original, zone)
        assertEquals("25.50", draft.amountText)
        assertEquals(LocalDate.of(2026, 12, 25), draft.date)
        assertEquals(3L, draft.editingId)
        assertEquals(7L, draft.categoryId)
        assertEquals("午饭", draft.note)
        assertEquals(ExpenseSource.MANUAL, draft.source)
        val input = (
            validateDraft(draft.copy(date = LocalDate.of(2027, 1, 2), note = "  "), now, original, zone)
                as DraftValidation.Valid
            ).input
        assertEquals(LocalDateTime.of(2027, 1, 2, 8, 12), Instant.ofEpochMilli(input.occurredAt).atZone(zone).toLocalDateTime())
        assertNull(input.note)
    }

    @Test
    fun rejectsAllInvalidAmountBoundaries() {
        val base = ExpenseDraft(categoryId = 1L, date = LocalDate.of(2026, 12, 25))
        val invalidAmounts = listOf("", "   ", "0", "0.00", "-1", "12.345", ".", "1e3", "abc", "99999999999", "１２.５")
        invalidAmounts.forEach { raw ->
            assertEquals(
                "应判定为非法金额: $raw",
                DraftValidation.Invalid("请输入正确的金额"),
                validateDraft(base.copy(amountText = raw), now, null, zone),
            )
        }
    }

    @Test
    fun newRecordUsesSelectedDateAndCurrentClock() {
        val draft = ExpenseDraft(
            amountText = "25",
            categoryId = 1L,
            note = "   ",
            date = LocalDate.of(2026, 11, 28),
        )
        val input = (validateDraft(draft, now, null, zone) as DraftValidation.Valid).input
        assertEquals(LocalDate.of(2026, 11, 28), DateTimeUtils.localDateOf(input.occurredAt, zone))
        assertEquals(LocalTime.of(16, 34), Instant.ofEpochMilli(input.occurredAt).atZone(zone).toLocalTime())
        assertNull(input.note)
    }

    @Test
    fun expenseToDraftStripsThousandsSeparatorsAndKeepsSourceAndPendingCategory() {
        val occurredAt = LocalDateTime.of(2026, 12, 31, 23, 5).atZone(zone).toInstant().toEpochMilli()
        val expense = Expense(
            id = 9,
            amountCents = 123456,
            categoryId = null,
            occurredAt = occurredAt,
            note = null,
            source = ExpenseSource.VOICE,
            createdAt = 1L,
        )
        val draft = expenseToDraft(expense, zone)
        assertEquals("1234.56", draft.amountText)
        assertEquals(LocalDate.of(2026, 12, 31), draft.date)
        assertNull(draft.categoryId)
        assertEquals("", draft.note)
        assertEquals(ExpenseSource.VOICE, draft.source)
        assertEquals(9L, draft.editingId)
    }

    @Test
    fun editingAcrossYearKeepsOriginalTimeOfDay() {
        val original = Expense(
            id = 4,
            amountCents = 500,
            categoryId = 2L,
            occurredAt = LocalDateTime.of(2026, 12, 31, 23, 58).atZone(zone).toInstant().toEpochMilli(),
            note = "跨年",
            source = ExpenseSource.MANUAL,
            createdAt = 1L,
        )
        val draft = expenseToDraft(original, zone).copy(date = LocalDate.of(2026, 1, 1))
        val input = (validateDraft(draft, now, original, zone) as DraftValidation.Valid).input
        assertEquals(LocalDateTime.of(2026, 1, 1, 23, 58), Instant.ofEpochMilli(input.occurredAt).atZone(zone).toLocalDateTime())
    }

    @Test
    fun editingWithoutOriginalIsRejectedInsteadOfCrashing() {
        val draft = ExpenseDraft(
            amountText = "10",
            categoryId = 1L,
            date = LocalDate.of(2026, 12, 25),
            editingId = 99L,
        )
        assertTrue(validateDraft(draft, now, null, zone) is DraftValidation.Invalid)
    }

    @Test
    fun sanitizeAmountInputAllowsDigitsOneDotAndTwoDecimals() {
        assertEquals("", sanitizeAmountInput(""))
        assertEquals("12.34", sanitizeAmountInput("12.345"))
        assertEquals("12.34", sanitizeAmountInput("1a2.3.4b"))
        assertEquals("0.5", sanitizeAmountInput(".5"))
        assertEquals("1", sanitizeAmountInput("-1"))
        assertEquals("13", sanitizeAmountInput("1e3"))
        assertEquals("", sanitizeAmountInput("１２"))
        assertEquals("25.", sanitizeAmountInput("25."))
    }
}
