package com.jianji.ledger.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao

    abstract fun expenseDao(): ExpenseDao

    abstract fun categoryRuleDao(): CategoryRuleDao

    companion object {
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
                .build()
    }
}
