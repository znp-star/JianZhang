package com.jianji.ledger.data

import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.data.local.ExpenseEntity
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.domain.TxnType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ExpenseRepository(
    private val db: AppDatabase,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    fun observeAll(): Flow<List<Expense>> =
        db.expenseDao().observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun getById(id: Long): Expense? = db.expenseDao().getById(id)?.toDomain()

    suspend fun addManual(amountCents: Int, categoryId: Long, occurredAt: Long, note: String?): Long {
        require(amountCents > 0) { "金额必须大于 0" }
        requireCategoryExists(categoryId)
        return insert(
            amountCents = amountCents,
            categoryId = categoryId,
            occurredAt = occurredAt,
            note = normalizeNote(note),
            source = ExpenseSource.MANUAL,
        )
    }

    suspend fun addVoice(amountCents: Int, categoryId: Long?, occurredAt: Long, note: String?): Long {
        require(amountCents > 0) { "金额必须大于 0" }
        if (categoryId != null) requireCategoryExists(categoryId)
        return insert(
            amountCents = amountCents,
            categoryId = categoryId,
            occurredAt = occurredAt,
            note = normalizeNote(note),
            source = ExpenseSource.VOICE,
        )
    }

    suspend fun update(id: Long, amountCents: Int, categoryId: Long, occurredAt: Long, note: String?) {
        require(amountCents > 0) { "金额必须大于 0" }
        val existing = db.expenseDao().getById(id) ?: throw IllegalArgumentException("记录不存在")
        requireCategoryExists(categoryId)
        db.expenseDao().update(
            existing.copy(
                amountCents = amountCents,
                categoryId = categoryId,
                occurredAt = occurredAt,
                note = normalizeNote(note),
            ),
        )
    }

    suspend fun assignCategory(id: Long, categoryId: Long) {
        requireCategoryExists(categoryId)
        db.expenseDao().assignCategory(id, categoryId)
    }

    suspend fun delete(id: Long) {
        db.expenseDao().deleteById(id)
    }

    private suspend fun requireCategoryExists(categoryId: Long) {
        requireNotNull(db.categoryDao().getById(categoryId)) { "分类不存在" }
    }

    private suspend fun insert(
        amountCents: Int,
        categoryId: Long?,
        occurredAt: Long,
        note: String?,
        source: ExpenseSource,
    ): Long = db.expenseDao().insert(
        ExpenseEntity(
            amountCents = amountCents,
            refundedCents = 0,
            merchant = null,
            categoryId = categoryId,
            occurredAt = occurredAt,
            note = note,
            source = source.storageValue,
            txnType = TxnType.PAYMENT.storageValue,
            app = null,
            orderNo = null,
            createdAt = now(),
        ),
    )

    private fun normalizeNote(note: String?): String? = note?.trim()?.takeIf { it.isNotEmpty() }
}

private fun ExpenseEntity.toDomain(): Expense = Expense(
    id = id,
    amountCents = amountCents,
    refundedCents = refundedCents,
    merchant = merchant,
    categoryId = categoryId,
    occurredAt = occurredAt,
    note = note,
    source = ExpenseSource.entries.firstOrNull { it.storageValue == source } ?: ExpenseSource.MANUAL,
    txnType = TxnType.entries.firstOrNull { it.storageValue == txnType } ?: TxnType.PAYMENT,
    app = app,
    orderNo = orderNo,
    createdAt = createdAt,
)
