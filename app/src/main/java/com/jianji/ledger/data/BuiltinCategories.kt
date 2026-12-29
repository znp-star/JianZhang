package com.jianji.ledger.data

import androidx.sqlite.db.SupportSQLiteDatabase

data class BuiltinCategory(
    val builtinKey: String,
    val name: String,
    val color: String,
    val sortOrder: Int,
)

object BuiltinCategories {
    /** 原型 v0.4 低饱和分类色，只用于占比图 / 图例等数据可视化。 */
    val ALL: List<BuiltinCategory> = listOf(
        BuiltinCategory("food", "餐饮", "#C07A4E", 0),
        BuiltinCategory("transport", "交通", "#4E80BE", 1),
        BuiltinCategory("shopping", "购物", "#8578BE", 2),
        BuiltinCategory("daily", "日用", "#4B9A99", 3),
        BuiltinCategory("housing", "居住", "#1F55D6", 4),
        BuiltinCategory("entertainment", "娱乐", "#B76D8C", 5),
        BuiltinCategory("medical", "医疗", "#BE6161", 6),
        BuiltinCategory("social", "人情", "#C29A3E", 7),
        BuiltinCategory("other", "其他", "#8B97A9", 8),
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
