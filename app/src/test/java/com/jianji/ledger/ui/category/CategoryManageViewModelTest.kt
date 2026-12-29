package com.jianji.ledger.ui.category

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.data.local.CategoryRuleEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CategoryManageViewModelTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val fixedToday: LocalDate = LocalDate.of(2026, 12, 25)

    private lateinit var db: AppDatabase
    private lateinit var categoryRepo: CategoryRepository
    private lateinit var expenseRepo: ExpenseRepository
    private var foodId = 0L
    private var otherId = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback(1_700_000_000_000L))
            .allowMainThreadQueries()
            .build()
        categoryRepo = CategoryRepository(db)
        expenseRepo = ExpenseRepository(db)
        runBlocking {
            foodId = db.categoryDao().getByBuiltinKey("food")!!.id
            otherId = db.categoryDao().getByBuiltinKey("other")!!.id
        }
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun newVm(today: LocalDate = fixedToday) = CategoryManageViewModel(
        categoryRepository = categoryRepo,
        expenseRepository = expenseRepo,
        zone = zone,
        todayProvider = { today },
    )

    private fun occurredAt(year: Int, month: Int, day: Int, hour: Int = 8, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private suspend fun CategoryManageViewModel.awaitRows(
        predicate: (List<CategoryRow>) -> Boolean,
    ): List<CategoryRow> = rows.first(predicate)

    /** 与计划 Task 11 的场景断言一致（rows 在同步方法返回后可立即观察）。 */
    @Test
    fun renameCreateDeleteAndRowCountsWork() = runTest {
        val vm = newVm()
        val initial = vm.rows.first { it.size == 9 }
        assertEquals(
            listOf("餐饮", "交通", "购物", "日用", "居住", "娱乐", "医疗", "人情", "其他"),
            initial.map { it.name },
        )
        assertTrue(initial.all { it.builtin })
        assertTrue(initial.all { it.monthCount == 0 })

        // 仓库按 excludeId = 自身校验重名，因此与其它分类同名才报错；改成当前同名允许。
        assertEquals("已有同名分类「交通」", vm.rename(foodId, "交通"))
        assertEquals("“待分类”是系统项，不能用作分类名", vm.rename(foodId, "待分类"))
        assertNull(vm.rename(foodId, "吃饭"))
        assertNull(vm.create("咖啡", "#8B5CF6"))
        val rows = vm.rows.first()
        assertEquals("咖啡", rows.first().name)
        assertFalse(rows.first().builtin)
        assertEquals("吃饭", rows.first { it.id == foodId }.name)
        assertTrue(rows.first { it.id == foodId }.builtin)
        val customId = rows.first().id

        expenseRepo.addManual(
            1000,
            customId,
            LocalDateTime.of(2026, 12, 25, 8, 0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli(),
            "拿铁",
        )
        assertEquals(
            1,
            vm.awaitRows { list -> list.first { it.id == customId }.monthCount == 1 }
                .first { it.id == customId }.monthCount,
        )
        assertNull(vm.deleteCustom(customId))
        assertTrue(vm.rows.first().none { it.id == customId })
        assertEquals("内置分类不可删除", vm.deleteCustom(foodId))
        val beforeReorder = vm.rows.first().map { it.id }
        vm.reorder(beforeReorder.reversed())
        assertEquals(beforeReorder.reversed(), vm.rows.first().map { it.id })
    }

    @Test
    fun renameRejectsInvalidNamesAndSucceedsWithoutChangingBuiltinFlag() = runTest {
        val vm = newVm()
        vm.awaitRows { it.size == 9 }

        assertEquals("已有同名分类「交通」", vm.rename(foodId, "交通"))
        assertEquals("“待分类”是系统项，不能用作分类名", vm.rename(foodId, "待分类"))
        assertEquals("请输入分类名称", vm.rename(foodId, "   "))
        assertEquals("分类名称最多 8 个字", vm.rename(foodId, "一二三四五六七八九"))
        assertEquals("分类不存在", vm.rename(9999L, "咖啡"))
        assertEquals("餐饮", vm.rows.first().first { it.id == foodId }.name)

        // 与自身当前名称相同不算重名（仓库排除自身）；成功后 rows 立即可见。
        assertNull(vm.rename(foodId, " 餐饮 "))
        assertEquals("餐饮", vm.rows.first().first { it.id == foodId }.name)
        assertNull(vm.rename(foodId, " 吃饭 "))
        val renamed = vm.rows.first().first { it.id == foodId }
        assertEquals("吃饭", renamed.name)
        assertTrue(renamed.builtin)
        assertEquals("#FF8A4C", renamed.colorHex)
        assertEquals("吃饭", categoryRepo.observeAll().first().first { it.id == foodId }.name)
    }

    @Test
    fun createCustomPlacesNewCategoryFirstAndReturnsErrors() = runTest {
        val vm = newVm()
        vm.awaitRows { it.size == 9 }

        assertEquals("请输入分类名称", vm.create("  ", "#8B5CF6"))
        assertEquals("分类名称最多 8 个字", vm.create("一二三四五六七八九", "#8B5CF6"))
        assertEquals("“待分类”是系统项，不能用作分类名", vm.create("待分类", "#8B5CF6"))
        assertEquals("已有同名分类「餐饮」", vm.create(" 餐饮 ", "#8B5CF6"))
        assertEquals("请选择有效的分类颜色", vm.create("咖啡", "#000000"))
        assertEquals(9, vm.rows.first().size)

        assertNull(vm.create(" 咖啡 ", "#8B5CF6"))
        val rows = vm.rows.first()
        assertEquals(10, rows.size)
        val created = rows.first()
        assertEquals("咖啡", created.name)
        assertEquals("#8B5CF6", created.colorHex)
        assertFalse(created.builtin)
        assertEquals(0, created.monthCount)
        assertEquals(created.id, categoryRepo.observeAll().first().first().id)
    }

    @Test
    fun monthCountCountsOnlyCurrentMonthNonPendingRecordsInZone() = runTest {
        val vm = newVm(today = LocalDate.of(2026, 12, 25))
        vm.awaitRows { it.size == 9 }
        assertNull(vm.create("咖啡", "#8B5CF6"))
        val customId = vm.rows.first().first().id

        // 上海时间 2026-12-01 00:30（UTC 仍是 11-30）：应计入 2026-12
        expenseRepo.addManual(100, foodId, occurredAt(2026, 12, 1, 0, 30), null)
        // 上海时间 2026-11-30 23:30：上个月，不计入
        expenseRepo.addManual(100, foodId, occurredAt(2026, 11, 30, 23, 30), null)
        // 上海时间 2026-12-31 23:59：本月，计入
        expenseRepo.addManual(100, foodId, occurredAt(2026, 12, 31, 23, 59), null)
        // 待分类记录（categoryId = null）不计入任何分类
        expenseRepo.addVoice(100, null, occurredAt(2026, 12, 10), "待分类")
        // 自建分类本月一条
        expenseRepo.addManual(100, customId, occurredAt(2026, 12, 20), "拿铁")

        val rows = vm.awaitRows { list ->
            list.first { it.id == foodId }.monthCount == 2 &&
                list.first { it.id == customId }.monthCount == 1 &&
                list.first { it.id == otherId }.monthCount == 0
        }
        val counts = rows.associate { it.id to it.monthCount }
        assertEquals(2, counts[foodId])
        assertEquals(1, counts[customId])
        assertEquals(0, counts[otherId])
        assertEquals(3, counts.values.sum())

        // todayProvider 指向下个月时，2026-12 的记录不再计入。
        val nextMonthVm = newVm(today = LocalDate.of(2027, 1, 5))
        val nextMonthRows = nextMonthVm.awaitRows { it.size == 10 }
        assertTrue(nextMonthRows.all { it.monthCount == 0 })
    }

    @Test
    fun deleteCustomMigratesExpensesToOtherAndClearsOnlyItsRules() = runTest {
        val vm = newVm()
        vm.awaitRows { it.size == 9 }
        assertNull(vm.create("咖啡", "#8B5CF6"))
        val customId = vm.rows.first().first().id
        val customExpenseId = expenseRepo.addManual(1200, customId, occurredAt(2026, 12, 20), "拿铁")
        expenseRepo.addManual(500, otherId, occurredAt(2026, 12, 21), null)
        db.categoryRuleDao().insert(
            CategoryRuleEntity(
                matchType = "MERCHANT",
                matchKey = "瑞幸",
                action = "ASSIGN",
                categoryId = customId,
                updatedAt = 1L,
            ),
        )
        db.categoryRuleDao().insert(
            CategoryRuleEntity(
                matchType = "MERCHANT",
                matchKey = "美团",
                action = "ASSIGN",
                categoryId = foodId,
                updatedAt = 2L,
            ),
        )

        vm.awaitRows { list ->
            list.first { it.id == customId }.monthCount == 1 &&
                list.first { it.id == otherId }.monthCount == 1
        }

        assertNull(vm.deleteCustom(customId))

        assertEquals(otherId, expenseRepo.getById(customExpenseId)!!.categoryId)
        assertEquals(1, db.categoryRuleDao().count())
        val rows = vm.rows.first()
        assertEquals(9, rows.size)
        assertTrue(rows.none { it.id == customId })
        assertEquals(2, rows.first { it.id == otherId }.monthCount)
        assertTrue(categoryRepo.observeAll().first().none { it.id == customId })
    }

    @Test
    fun deleteRejectsBuiltinAndMissingCategories() = runTest {
        val vm = newVm()
        vm.awaitRows { it.size == 9 }

        assertEquals("内置分类不可删除", vm.deleteCustom(foodId))
        assertEquals("内置分类不可删除", vm.deleteCustom(otherId))
        assertEquals("分类不存在", vm.deleteCustom(9999L))
        assertEquals(9, vm.rows.first().size)
        assertTrue(categoryRepo.observeAll().first().any { it.id == otherId })
    }

    @Test
    fun reorderPersistsNewOrderAndUpdatesRowsImmediately() = runTest {
        val vm = newVm()
        val initial = vm.awaitRows { it.size == 9 }
        val reversed = initial.map { it.id }.reversed()

        vm.reorder(reversed)
        assertEquals(reversed, vm.rows.first().map { it.id })
        assertEquals((0..8).toList(), categoryRepo.observeAll().first().map { it.sortOrder })

        // 非法列表（缺项 / 重复）被仓库忽略，rows 保持上一次有效顺序。
        vm.reorder(reversed.drop(1))
        assertEquals(reversed, vm.rows.first().map { it.id })
        vm.reorder(reversed + reversed.first())
        assertEquals(reversed, vm.rows.first().map { it.id })

        // 新增分类仍排最前：仓库把新分类的 sortOrder 设为当前最小值 - 1（即 -1）。
        assertNull(vm.create("咖啡", "#8B5CF6"))
        val idsAfterCreate = vm.rows.first().map { it.id }
        assertEquals(10, idsAfterCreate.size)
        assertEquals("咖啡", vm.rows.first().first().name)
        assertEquals(reversed, idsAfterCreate.drop(1))
        assertEquals(listOf(-1) + (0..8).toList(), categoryRepo.observeAll().first().map { it.sortOrder })
    }

    @Test
    fun moveCategoryIdPerformsRemoveAndInsertMove() {
        assertEquals(listOf(2L, 3L, 1L), moveCategoryId(listOf(1L, 2L, 3L), 0, 2))
        assertEquals(listOf(3L, 1L, 2L), moveCategoryId(listOf(1L, 2L, 3L), 2, 0))
        assertEquals(listOf(1L, 3L, 2L), moveCategoryId(listOf(1L, 2L, 3L), 1, 2))
        assertEquals(listOf(1L, 2L, 3L), moveCategoryId(listOf(1L, 2L, 3L), 1, 1))
        assertEquals(listOf(1L, 2L, 3L), moveCategoryId(listOf(1L, 2L, 3L), -1, 2))
        assertEquals(listOf(1L, 2L, 3L), moveCategoryId(listOf(1L, 2L, 3L), 0, 3))
        assertEquals(listOf(1L), moveCategoryId(listOf(1L), 0, 0))
        assertEquals(emptyList<Long>(), moveCategoryId(emptyList(), 0, 0))
    }

    @Test
    fun dragTargetIndexEstimatesTargetByRowSlot() {
        val slot = 66f
        assertEquals(0, dragTargetIndex(0, 0f, slot, 4))
        assertEquals(0, dragTargetIndex(0, 32f, slot, 4))
        assertEquals(1, dragTargetIndex(0, 33f, slot, 4))
        assertEquals(1, dragTargetIndex(0, 98f, slot, 4))
        assertEquals(2, dragTargetIndex(0, 99f, slot, 4))
        assertEquals(0, dragTargetIndex(0, -500f, slot, 4))
        assertEquals(3, dragTargetIndex(0, 500f, slot, 4))
        assertEquals(2, dragTargetIndex(2, -30f, slot, 4))
        assertEquals(1, dragTargetIndex(2, -50f, slot, 4))
        assertEquals(0, dragTargetIndex(2, -100f, slot, 4))
        assertEquals(1, dragTargetIndex(1, 10f, 0f, 4))
        assertEquals(0, dragTargetIndex(0, 100f, slot, 1))
    }
}
