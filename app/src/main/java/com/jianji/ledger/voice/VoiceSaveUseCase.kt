package com.jianji.ledger.voice

import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.PendingNotifier
import com.jianji.ledger.domain.DateTimeUtils
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** 语音直接入账的结果，供 Snackbar 展示与撤销使用。 */
data class VoiceSaveOutcome(
    val expenseId: Long,
    val amountCents: Int,
    val categoryId: Long?,
    val note: String?,
    val categoryName: String?,
)

/**
 * 语音直接入账与撤销：分类按解析出的内置分类 key 匹配，未命中时保存为待分类并发送通知；
 * 撤销时删除记录，并取消对应的待分类通知。不写入任何分类记忆规则。
 */
class VoiceSaveUseCase(
    private val expenses: ExpenseRepository,
    private val categories: CategoryRepository,
    private val notifier: PendingNotifier,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    suspend fun saveDirect(result: VoiceParseResult, now: Instant = Instant.now()): VoiceSaveOutcome {
        val builtinKey = result.categoryBuiltinKey
        val category = if (builtinKey == null) {
            null
        } else {
            categories.observeAll().first().firstOrNull { it.builtinKey == builtinKey }
        }
        val occurredAt = DateTimeUtils.newRecordOccurredAt(
            DateTimeUtils.localDateOf(now.toEpochMilli(), zone),
            now,
            zone,
        )
        val expenseId = expenses.addVoice(
            amountCents = result.amountCents,
            categoryId = category?.id,
            occurredAt = occurredAt,
            note = result.note,
        )
        if (category == null) {
            notifier.notifyPending(expenseId, result.amountCents, result.note)
        }
        return VoiceSaveOutcome(
            expenseId = expenseId,
            amountCents = result.amountCents,
            categoryId = category?.id,
            note = result.note,
            categoryName = category?.name ?: PENDING_CATEGORY_NAME,
        )
    }

    suspend fun undo(outcome: VoiceSaveOutcome) {
        expenses.delete(outcome.expenseId)
        if (outcome.categoryId == null) {
            notifier.cancelPending(outcome.expenseId)
        }
    }

    companion object {
        const val PENDING_CATEGORY_NAME = "待分类"
    }
}
