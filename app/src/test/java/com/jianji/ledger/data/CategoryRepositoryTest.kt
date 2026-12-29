package com.jianji.ledger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.data.local.CategoryRuleEntity
import com.jianji.ledger.domain.Category
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: CategoryRepository
    private var foodId = 0L
    private var otherId = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback(1_700_000_000_000L))
            .allowMainThreadQueries()
            .build()
        repo = CategoryRepository(db)
        runBlocking {
            foodId = db.categoryDao().getByBuiltinKey("food")!!.id
            otherId = db.categoryDao().getByBuiltinKey("other")!!.id
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test fun validateNameMessagesMatchSpec() {
        val existing = listOf(Category(1, "food", "餐饮", "#FF8A4C", 0, 1))
        assertEquals("请输入分类名称", CategoryRules.validateName("  ", existing))
        assertEquals("分类名称最多 8 个字", CategoryRules.validateName("一二三四五六七八九", existing))
        assertEquals("“待分类”是系统项，不能用作分类名", CategoryRules.validateName("待分类", existing))
        assertEquals("已有同名分类「餐饮」", CategoryRules.validateName("餐饮", existing))
        assertNull(CategoryRules.validateName(" 餐饮 ", existing, excludeId = 1))
        assertEquals("已有同名分类「餐饮」", CategoryRules.validateName(" 餐饮 ", existing, excludeId = 2))
        assertEquals(9, CategoryRules.CUSTOM_COLORS.size)
        assertEquals("#8B5CF6", CategoryRules.CUSTOM_COLORS.last())
        assertEquals("“待分类”是系统项，不能用作分类名", CategoryRules.validateName(" 待分类 ", existing))
        assertNull(CategoryRules.validateName(" 咖啡 ", existing))
    }

    @Test fun renameBuiltinKeepsBuiltinKeyAndDeleteCustomMigratesToOther() = runTest {
        val repo = CategoryRepository(db)
        val before = repo.observeAll().first().first { it.id == foodId }
        assertEquals(CategoryOpResult.Success(), repo.rename(foodId, "吃饭"))
        val renamed = repo.observeAll().first().first { it.builtinKey == "food" }
        assertEquals("吃饭", renamed.name)
        assertEquals(before.builtinKey, renamed.builtinKey)
        assertEquals(before.colorHex, renamed.colorHex)
        assertEquals(before.sortOrder, renamed.sortOrder)
        assertEquals(before.createdAt, renamed.createdAt)

        val customId = (repo.createCustom("咖啡", "#8B5CF6") as CategoryOpResult.Success).id!!
        val e = ExpenseRepository(db).addManual(1200, customId, 1_700_000_000_000, "拿铁")
        db.categoryRuleDao().insert(
            CategoryRuleEntity(matchType = "MERCHANT", matchKey = "瑞幸", action = "ASSIGN", categoryId = customId, updatedAt = 1L),
        )
        assertEquals(CategoryOpResult.Success(), repo.deleteCustom(customId))
        assertEquals(otherId, ExpenseRepository(db).getById(e)!!.categoryId)
        assertTrue(repo.observeAll().first().none { it.id == customId })
        assertEquals(0, db.categoryRuleDao().count())
    }

    @Test fun createCustomPlacesNewCategoryFirst() = runTest {
        val repo = CategoryRepository(db)
        val id = (repo.createCustom(" 咖啡 ", "#8B5CF6") as CategoryOpResult.Success).id!!
        val saved = repo.observeAll().first().first()
        assertEquals(id, saved.id)
        assertEquals("咖啡", saved.name)
        assertEquals("#8B5CF6", saved.colorHex)
        assertNull(saved.builtinKey)
        assertEquals(-1, saved.sortOrder)
        assertEquals(listOf(3L, 2L, 1L), CategoryRules.moveItem(listOf(1L, 2L, 3L), 2, 0))
        assertEquals(listOf(1L, 3L, 2L), CategoryRules.moveItem(listOf(1L, 2L, 3L), 1, 2))
    }

    @Test fun createCustomRejectsInvalidNameAndColor() = runTest {
        assertEquals(CategoryOpResult.Error("请输入分类名称"), repo.createCustom("  ", "#8B5CF6"))
        assertEquals(CategoryOpResult.Error("分类名称最多 8 个字"), repo.createCustom("一二三四五六七八九", "#8B5CF6"))
        assertEquals(CategoryOpResult.Error("“待分类”是系统项，不能用作分类名"), repo.createCustom("待分类", "#8B5CF6"))
        assertEquals(CategoryOpResult.Error("已有同名分类「餐饮」"), repo.createCustom(" 餐饮 ", "#8B5CF6"))
        val badColor = repo.createCustom("咖啡", "#000000")
        assertTrue(badColor is CategoryOpResult.Error)
        assertEquals(9, repo.observeAll().first().size)
    }

    @Test fun renameRejectsInvalidAndMissing() = runTest {
        assertEquals(CategoryOpResult.Error("已有同名分类「交通」"), repo.rename(foodId, "交通"))
        assertTrue(repo.rename(foodId, " ") is CategoryOpResult.Error)
        assertTrue(repo.rename(9999L, "咖啡") is CategoryOpResult.Error)
        assertEquals("餐饮", repo.observeAll().first().first { it.id == foodId }.name)
        assertEquals(CategoryOpResult.Success(), repo.rename(foodId, " 吃饭 "))
        assertEquals("吃饭", repo.observeAll().first().first { it.id == foodId }.name)
    }

    @Test fun deleteRejectsBuiltinAndMissing() = runTest {
        assertEquals(CategoryOpResult.Error("内置分类不可删除"), repo.deleteCustom(foodId))
        assertEquals(CategoryOpResult.Error("内置分类不可删除"), repo.deleteCustom(otherId))
        val missing = repo.deleteCustom(9999L)
        assertTrue(missing is CategoryOpResult.Error)
        assertEquals(9, repo.observeAll().first().size)
        assertNotNull(db.categoryDao().getById(otherId))
    }

    @Test fun reorderAcceptsOnlyExactDistinctIdSet() = runTest {
        val current = repo.observeAll().first()
        val reversed = current.map { it.id }.reversed()
        repo.reorder(reversed)
        assertEquals(reversed, repo.observeAll().first().map { it.id })
        assertEquals((0..8).toList(), repo.observeAll().first().map { it.sortOrder })

        val ids = repo.observeAll().first().map { it.id }
        repo.reorder(ids.drop(1))
        repo.reorder(ids + 9999L)
        repo.reorder(ids + ids.first())
        repo.reorder(emptyList())
        assertEquals(reversed, repo.observeAll().first().map { it.id })
    }
}
