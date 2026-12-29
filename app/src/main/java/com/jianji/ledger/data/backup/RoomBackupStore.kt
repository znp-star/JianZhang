package com.jianji.ledger.data.backup

import androidx.room.withTransaction
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.data.local.CategoryEntity
import com.jianji.ledger.data.local.ExpenseEntity
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.domain.TxnType

/**
 * 基于 Room 的备份存储实现。[replaceAll] 在单个事务内完成清空与写入，
 * 任何约束/外键错误都会抛出并整体回滚。
 */
class RoomBackupStore(
    private val db: AppDatabase,
) : BackupStore {

    override suspend fun readAll(): Pair<List<Category>, List<Expense>> {
        val categories = db.categoryDao().getAll().map { it.toDomain() }
        val expenses = db.expenseDao().getAll().map { it.toDomain() }
        return categories to expenses
    }

    override suspend fun replaceAll(categories: List<Category>, expenses: List<Expense>) {
        db.withTransaction {
            // 按外键依赖顺序清空：先清记录与附属表，再清分类。
            db.expenseDao().deleteAll()
            db.categoryRuleDao().deleteAll()
            db.openHelper.writableDatabase.execSQL("DELETE FROM capture_logs")
            db.categoryDao().getAll().forEach { existing -> db.categoryDao().deleteById(existing.id) }

            // 保留原 id 插入分类，保证记录中的 categoryId 仍能正确关联。
            // 旧版备份里的高饱和分类色在恢复时也映射到 v0.4 低饱和色板，未知颜色原样保留。
            categories.forEach { category ->
                db.categoryDao().insert(
                    CategoryEntity(
                        id = category.id,
                        builtinKey = category.builtinKey,
                        name = category.name,
                        color = AppDatabase.LEGACY_CATEGORY_COLORS[category.colorHex] ?: category.colorHex,
                        sortOrder = category.sortOrder,
                        createdAt = category.createdAt,
                    ),
                )
            }
            expenses.forEach { expense ->
                db.expenseDao().insert(
                    ExpenseEntity(
                        id = expense.id,
                        amountCents = expense.amountCents,
                        refundedCents = expense.refundedCents,
                        merchant = expense.merchant,
                        categoryId = expense.categoryId,
                        occurredAt = expense.occurredAt,
                        note = expense.note,
                        source = expense.source.storageValue,
                        txnType = expense.txnType.storageValue,
                        app = expense.app,
                        orderNo = expense.orderNo,
                        createdAt = expense.createdAt,
                    ),
                )
            }
        }
    }
}

private fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    builtinKey = builtinKey,
    name = name,
    colorHex = color,
    sortOrder = sortOrder,
    createdAt = createdAt,
)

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
