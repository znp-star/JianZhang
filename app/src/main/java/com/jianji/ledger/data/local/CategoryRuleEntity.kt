package com.jianji.ledger.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "category_rules",
    indices = [
        Index(value = ["matchType", "matchKey"], unique = true),
    ],
)
data class CategoryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val matchType: String,
    val matchKey: String,
    val action: String,
    val categoryId: Long? = null,
    val updatedAt: Long,
)
