package com.jianji.ledger.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface CategoryRuleDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CategoryRuleEntity): Long

    @Query("DELETE FROM category_rules WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)

    @Query("DELETE FROM category_rules")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM category_rules")
    suspend fun count(): Int
}
