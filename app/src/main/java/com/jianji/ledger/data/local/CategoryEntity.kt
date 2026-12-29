package com.jianji.ledger.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["builtinKey"], unique = true),
        Index(value = ["name"], unique = true),
    ],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val builtinKey: String?,
    val name: String,
    val color: String,
    val sortOrder: Int,
    val createdAt: Long,
)
