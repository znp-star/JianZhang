package com.jianji.ledger.data

import androidx.sqlite.db.SupportSQLiteDatabase

data class BuiltinCategory(
    val builtinKey: String,
    val name: String,
    val color: String,
    val sortOrder: Int,
)

object BuiltinCategories {
    val ALL: List<BuiltinCategory> = listOf(
        BuiltinCategory("food", "餐饮", "#FF8A4C", 0),
        BuiltinCategory("transport", "交通", "#3B9EF6", 1),
        BuiltinCategory("shopping", "购物", "#A78BFA", 2),
        BuiltinCategory("daily", "日用", "#2BC7D6", 3),
        BuiltinCategory("housing", "居住", "#6774FF", 4),
        BuiltinCategory("entertainment", "娱乐", "#F472B6", 5),
        BuiltinCategory("medical", "医疗", "#F43F5E", 6),
        BuiltinCategory("social", "人情", "#F4B63F", 7),
        BuiltinCategory("other", "其他", "#94A3B8", 8),
    )

    fun seed(db: SupportSQLiteDatabase, now: Long = System.currentTimeMillis()) {
        ALL.forEach { category ->
            db.execSQL(
                "INSERT OR IGNORE INTO categories (builtinKey, name, color, sortOrder, createdAt) VALUES (?, ?, ?, ?, ?)",
                arrayOf<Any>(category.builtinKey, category.name, category.color, category.sortOrder, now),
            )
        }
    }
}
