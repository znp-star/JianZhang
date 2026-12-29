package com.jianji.ledger.data.backup

import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense

/**
 * 备份/恢复所需的账本数据读写抽象。
 */
interface BackupStore {
    suspend fun readAll(): Pair<List<Category>, List<Expense>>

    suspend fun replaceAll(categories: List<Category>, expenses: List<Expense>)
}
