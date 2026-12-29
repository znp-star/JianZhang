package com.jianji.ledger.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.jianji.ledger.AppInfo
import com.jianji.ledger.data.BuiltinCategories

@Database(
    entities = [
        CategoryEntity::class,
        ExpenseEntity::class,
        CategoryRuleEntity::class,
        CaptureLogEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao

    abstract fun expenseDao(): ExpenseDao

    abstract fun categoryRuleDao(): CategoryRuleDao

    companion object {
        /** v1.0.0 内置分类与自建分类可选的高饱和旧色 → 原型 v0.4 低饱和分类色。 */
        internal val LEGACY_CATEGORY_COLORS: Map<String, String> = mapOf(
            "#FF8A4C" to "#C07A4E",
            "#3B9EF6" to "#4E80BE",
            "#A78BFA" to "#8578BE",
            "#2BC7D6" to "#4B9A99",
            "#6774FF" to "#1F55D6",
            "#F472B6" to "#B76D8C",
            "#F43F5E" to "#BE6161",
            "#F4B63F" to "#C29A3E",
            "#94A3B8" to "#8B97A9",
            "#8B5CF6" to "#8578BE",
        )

        /**
         * v1 → v2：更新 9 个内置分类颜色，并把自建分类仍在使用的旧色板颜色映射到新低饱和色板。
         * 只改颜色数据，不改表结构或分类名称 / 排序。
         */
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                BuiltinCategories.ALL.forEach { category ->
                    db.execSQL(
                        "UPDATE categories SET color = ? WHERE builtinKey = ?",
                        arrayOf<Any>(category.color, category.builtinKey),
                    )
                }
                LEGACY_CATEGORY_COLORS.forEach { (oldColor, newColor) ->
                    db.execSQL(
                        "UPDATE categories SET color = ? WHERE builtinKey IS NULL AND color = ?",
                        arrayOf<Any>(newColor, oldColor),
                    )
                }
            }
        }

        fun seedCallback(now: Long = System.currentTimeMillis()): RoomDatabase.Callback =
            object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    BuiltinCategories.seed(db, now)
                }
            }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                AppInfo.DATABASE_NAME,
            )
                .addCallback(seedCallback())
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
