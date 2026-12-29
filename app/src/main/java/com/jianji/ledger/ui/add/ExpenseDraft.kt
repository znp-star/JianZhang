package com.jianji.ledger.ui.add

import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.domain.MoneyFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 记一笔 / 编辑记录弹层的可编辑草稿。 */
data class ExpenseDraft(
    val amountText: String = "",
    val categoryId: Long? = null,
    val note: String = "",
    val date: LocalDate,
    val editingId: Long? = null,
    val source: ExpenseSource = ExpenseSource.MANUAL,
)

/** 通过校验、可直接写入仓库的字段。 */
data class DraftInput(
    val amountCents: Int,
    val categoryId: Long,
    val occurredAt: Long,
    val note: String?,
)

sealed interface DraftValidation {
    data class Valid(val input: DraftInput) : DraftValidation

    data class Invalid(val message: String) : DraftValidation
}

/**
 * 校验草稿并生成落库字段：
 * - 金额为空/非法 → Invalid("请输入正确的金额")
 * - 未选分类 → Invalid("请选择一个分类")
 * - 新增记录：日期取所选日期，时间部分取 [now]；编辑记录：只替换日期，保留原记录的时分秒
 * - 备注 trim 后为空转为 null
 */
fun validateDraft(
    draft: ExpenseDraft,
    now: Instant,
    original: Expense?,
    zone: ZoneId = ZoneId.systemDefault(),
): DraftValidation {
    val amountCents = MoneyFormat.parseYuanToCents(draft.amountText)
        ?: return DraftValidation.Invalid("请输入正确的金额")
    val categoryId = draft.categoryId
        ?: return DraftValidation.Invalid("请选择一个分类")
    val occurredAt = if (draft.editingId != null) {
        val base = original ?: return DraftValidation.Invalid("记录不存在")
        DateTimeUtils.replaceDateKeepingTime(base.occurredAt, draft.date, zone)
    } else {
        DateTimeUtils.newRecordOccurredAt(draft.date, now, zone)
    }
    val note = draft.note.trim().takeIf { it.isNotEmpty() }
    return DraftValidation.Valid(
        DraftInput(
            amountCents = amountCents,
            categoryId = categoryId,
            occurredAt = occurredAt,
            note = note,
        ),
    )
}

/** 已有记录转为编辑草稿：金额去掉千分位逗号，日期取记录所在本地日期，保留来源。 */
fun expenseToDraft(expense: Expense, zone: ZoneId = ZoneId.systemDefault()): ExpenseDraft =
    ExpenseDraft(
        amountText = MoneyFormat.formatCents(expense.amountCents).replace(",", ""),
        categoryId = expense.categoryId,
        note = expense.note.orEmpty(),
        date = DateTimeUtils.localDateOf(expense.occurredAt, zone),
        editingId = expense.id,
        source = expense.source,
    )

/**
 * 金额输入过滤：只保留 ASCII 数字与一个小数点，最多两位小数；以小数点开头时补 "0"。
 * 过滤后的文本仍可能因 "0" 等原因在 [validateDraft] 中判定为非法金额。
 */
fun sanitizeAmountInput(raw: String): String {
    val filtered = buildString {
        raw.forEach { ch ->
            if (ch in '0'..'9') {
                append(ch)
            } else if (ch == '.' && '.' !in this) {
                append(ch)
            }
        }
    }
    if (filtered.isEmpty()) return ""
    val dotIndex = filtered.indexOf('.')
    val normalized = if (dotIndex == 0) "0$filtered" else filtered
    val idx = normalized.indexOf('.')
    return if (idx >= 0 && normalized.length - idx - 1 > 2) {
        normalized.substring(0, idx + 3)
    } else {
        normalized
    }
}
