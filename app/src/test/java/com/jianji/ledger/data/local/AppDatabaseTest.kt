package com.jianji.ledger.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.BuiltinCategories
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {

    private fun openDatabase(now: Long = 1_700_000_000_000L): AppDatabase =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback(now))
            .allowMainThreadQueries()
            .build()

    private fun tableNames(db: AppDatabase): List<String> =
        db.openHelper.readableDatabase
            .query("SELECT name FROM sqlite_master WHERE type='table'")
            .use { c -> generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList() }

    private fun columnsOf(db: AppDatabase, table: String): List<String> =
        db.openHelper.readableDatabase.query("PRAGMA table_info($table)").use { c ->
            generateSequence {
                if (c.moveToNext()) c.getString(c.getColumnIndexOrThrow("name")) else null
            }.toList()
        }

    private fun expense(
        amountCents: Int,
        categoryId: Long?,
        occurredAt: Long,
        orderNo: String? = null,
        createdAt: Long = occurredAt,
    ) = ExpenseEntity(
        amountCents = amountCents,
        refundedCents = 0,
        merchant = null,
        categoryId = categoryId,
        occurredAt = occurredAt,
        note = null,
        source = "MANUAL",
        txnType = "PAYMENT",
        app = null,
        orderNo = orderNo,
        createdAt = createdAt,
    )

    @Test fun seedsNineBuiltinCategoriesInOrder() = runTest {
        val now = 1_700_000_000_000L
        val db = openDatabase(now)
        try {
            val cats = db.categoryDao().getAll()
            assertEquals(
                listOf("餐饮", "交通", "购物", "日用", "居住", "娱乐", "医疗", "人情", "其他"),
                cats.map { it.name },
            )
            assertEquals(
                listOf("food", "transport", "shopping", "daily", "housing", "entertainment", "medical", "social", "other"),
                cats.map { it.builtinKey },
            )
            assertEquals(
                listOf("#C07A4E", "#4E80BE", "#8578BE", "#4B9A99", "#1F55D6", "#B76D8C", "#BE6161", "#C29A3E", "#8B97A9"),
                cats.map { it.color },
            )
            assertEquals((0..8).toList(), cats.map { it.sortOrder })
            assertTrue(cats.all { it.createdAt == now })
            assertEquals("#1F55D6", cats.first { it.builtinKey == "housing" }.color)
            assertEquals("餐饮", db.categoryDao().getById(cats.first().id)!!.name)
        } finally {
            db.close()
        }
    }

    @Test fun migration1To2UpdatesBuiltinAndCustomCategoryColors() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "migration-1-2-test.db"
        context.deleteDatabase(name)
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "builtinKey TEXT, name TEXT NOT NULL, color TEXT NOT NULL, " +
                            "sortOrder INTEGER NOT NULL, createdAt INTEGER NOT NULL)",
                    )
                    db.execSQL("INSERT INTO categories (builtinKey, name, color, sortOrder, createdAt) VALUES ('food', '餐饮', '#FF8A4C', 0, 1)")
                    db.execSQL("INSERT INTO categories (builtinKey, name, color, sortOrder, createdAt) VALUES ('housing', '居住', '#6774FF', 4, 1)")
                    db.execSQL("INSERT INTO categories (builtinKey, name, color, sortOrder, createdAt) VALUES (NULL, '咖啡', '#8B5CF6', -1, 1)")
                    db.execSQL("INSERT INTO categories (builtinKey, name, color, sortOrder, createdAt) VALUES (NULL, '手工色', '#123456', -2, 1)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        try {
            val db = helper.writableDatabase
            AppDatabase.MIGRATION_1_2.migrate(db)
            val colors = db.query("SELECT name, color FROM categories ORDER BY id").use { c ->
                generateSequence { if (c.moveToNext()) c.getString(0) to c.getString(1) else null }.toList()
            }
            assertEquals(
                listOf(
                    "餐饮" to "#C07A4E",
                    "居住" to "#1F55D6",
                    "咖啡" to "#8578BE",
                    "手工色" to "#123456",
                ),
                colors,
            )
        } finally {
            helper.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun createsReservedEmptyTablesAndUniqueOrderNoIndex() = runTest {
        val db = openDatabase()
        try {
            val tables = tableNames(db)
            assertTrue(tables.containsAll(listOf("categories", "expenses", "category_rules", "capture_logs")))

            val raw = db.openHelper.readableDatabase
            assertEquals(0, raw.query("SELECT COUNT(*) FROM category_rules").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, raw.query("SELECT COUNT(*) FROM capture_logs").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, db.categoryRuleDao().count())

            assertEquals(
                listOf("id", "builtinKey", "name", "color", "sortOrder", "createdAt"),
                columnsOf(db, "categories"),
            )
            assertEquals(
                listOf(
                    "id", "amountCents", "refundedCents", "merchant", "categoryId", "occurredAt",
                    "note", "source", "txnType", "app", "orderNo", "createdAt",
                ),
                columnsOf(db, "expenses"),
            )
            assertEquals(
                listOf("id", "matchType", "matchKey", "action", "categoryId", "updatedAt"),
                columnsOf(db, "category_rules"),
            )
            assertEquals(
                listOf(
                    "id", "source", "packageName", "app", "pageTitle", "rawText",
                    "parsedAmountCents", "parsedMerchant", "orderNo", "direction", "outcome", "createdAt",
                ),
                columnsOf(db, "capture_logs"),
            )

            val first = db.categoryDao().getByBuiltinKey("food")!!
            assertEquals(1L, db.expenseDao().insert(expense(100, first.id, 1L)))
            assertEquals(2L, db.expenseDao().insert(expense(200, first.id, 2L)))
            assertEquals(2, db.expenseDao().observeAll().first().size)

            // 非空 orderNo 仍受唯一索引约束
            val third = db.expenseDao().insert(expense(300, first.id, 3L, orderNo = "ORDER-1"))
            try {
                db.expenseDao().insert(expense(400, first.id, 4L, orderNo = "ORDER-1"))
                fail("重复的非空 orderNo 应触发唯一约束")
            } catch (expected: SQLiteConstraintException) {
                assertNotNull(third)
            }
        } finally {
            db.close()
        }
    }

    @Test fun seedIsIdempotentAndBuiltinListMatchesSpec() = runTest {
        val db = openDatabase()
        try {
            BuiltinCategories.seed(db.openHelper.writableDatabase, now = 123L)
            val cats = db.categoryDao().getAll()
            assertEquals(9, cats.size)
            assertEquals(9, BuiltinCategories.ALL.size)
            assertEquals(BuiltinCategories.ALL.map { it.builtinKey }, cats.map { it.builtinKey })
        } finally {
            db.close()
        }
    }

    @Test fun categoryDaoCrudAndUniqueName() = runTest {
        val db = openDatabase()
        try {
            val dao = db.categoryDao()
            val customId = dao.insert(
                CategoryEntity(builtinKey = null, name = "咖啡", color = "#1F55D6", sortOrder = -1, createdAt = 10L),
            )
            val secondId = dao.insert(
                CategoryEntity(builtinKey = null, name = "奶茶", color = "#1F55D6", sortOrder = -2, createdAt = 11L),
            )
            assertEquals(listOf(secondId, customId), dao.getAll().take(2).map { it.id })

            val food = dao.getByBuiltinKey("food")!!
            dao.update(food.copy(name = "吃饭"))
            assertEquals("吃饭", dao.getById(food.id)!!.name)
            assertEquals("food", dao.getById(food.id)!!.builtinKey)

            dao.updateSortOrder(customId, 99)
            assertEquals(99, dao.getById(customId)!!.sortOrder)

            try {
                dao.insert(CategoryEntity(builtinKey = null, name = "咖啡", color = "#1F55D6", sortOrder = 0, createdAt = 12L))
                fail("重复分类名应触发唯一约束")
            } catch (expected: SQLiteConstraintException) {
            }

            dao.deleteById(secondId)
            assertNull(dao.getById(secondId))
            dao.delete(dao.getById(customId)!!)
            assertNull(dao.getById(customId))
            assertEquals(9, dao.getAll().size)
        } finally {
            db.close()
        }
    }

    @Test fun expenseDaoCrudAssignMoveDeleteAndForeignKey() = runTest {
        val db = openDatabase()
        try {
            val categoryDao = db.categoryDao()
            val expenseDao = db.expenseDao()
            val foodId = categoryDao.getByBuiltinKey("food")!!.id
            val transportId = categoryDao.getByBuiltinKey("transport")!!.id
            val customId = categoryDao.insert(
                CategoryEntity(builtinKey = null, name = "咖啡", color = "#1F55D6", sortOrder = -1, createdAt = 10L),
            )

            val id = expenseDao.insert(expense(2500, customId, 1_000L))
            val saved = expenseDao.getById(id)!!
            assertEquals(2500, saved.amountCents)
            assertEquals(0, saved.refundedCents)
            assertEquals("MANUAL", saved.source)
            assertEquals("PAYMENT", saved.txnType)
            assertNull(saved.merchant)
            assertNull(saved.app)
            assertNull(saved.orderNo)

            expenseDao.update(saved.copy(amountCents = 3000, note = "拿铁"))
            assertEquals("拿铁", expenseDao.getById(id)!!.note)

            expenseDao.assignCategory(id, transportId)
            assertEquals(transportId, expenseDao.getById(id)!!.categoryId)

            expenseDao.moveCategory(transportId, foodId)
            assertEquals(foodId, expenseDao.getById(id)!!.categoryId)

            categoryDao.deleteById(customId)
            assertEquals(foodId, expenseDao.getById(id)!!.categoryId)

            // 删除被记录引用的分类后外键 SET NULL，记录变为待分类
            val custom2 = categoryDao.insert(
                CategoryEntity(builtinKey = null, name = "咖啡2", color = "#1F55D6", sortOrder = -1, createdAt = 10L),
            )
            val id2 = expenseDao.insert(expense(500, custom2, 2_000L))
            categoryDao.deleteById(custom2)
            assertNull(expenseDao.getById(id2)!!.categoryId)

            expenseDao.deleteById(id)
            assertNull(expenseDao.getById(id))
            assertEquals(1, expenseDao.observeAll().first().size)
            expenseDao.deleteAll()
            assertEquals(emptyList<ExpenseEntity>(), expenseDao.observeAll().first())
        } finally {
            db.close()
        }
    }

    @Test fun categoryRuleDaoDeletesByCategoryAndAll() = runTest {
        val db = openDatabase()
        try {
            val dao = db.categoryRuleDao()
            val foodId = db.categoryDao().getByBuiltinKey("food")!!.id
            val transportId = db.categoryDao().getByBuiltinKey("transport")!!.id
            dao.insert(CategoryRuleEntity(matchType = "MERCHANT", matchKey = "瑞幸", action = "ASSIGN", categoryId = foodId, updatedAt = 1L))
            dao.insert(CategoryRuleEntity(matchType = "MERCHANT", matchKey = "滴滴", action = "ASSIGN", categoryId = transportId, updatedAt = 1L))
            dao.insert(CategoryRuleEntity(matchType = "COUNTERPARTY", matchKey = "张三", action = "EXCLUDE", categoryId = null, updatedAt = 1L))
            assertEquals(3, dao.count())

            try {
                dao.insert(CategoryRuleEntity(matchType = "MERCHANT", matchKey = "瑞幸", action = "ASSIGN", categoryId = transportId, updatedAt = 2L))
                fail("重复的 (matchType, matchKey) 应触发唯一约束")
            } catch (expected: SQLiteConstraintException) {
            }

            dao.deleteByCategory(foodId)
            assertEquals(2, dao.count())
            dao.deleteAll()
            assertEquals(0, dao.count())
        } finally {
            db.close()
        }
    }
}
