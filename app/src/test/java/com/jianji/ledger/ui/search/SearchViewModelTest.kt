package com.jianji.ledger.ui.search

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.data.local.ExpenseEntity
import java.time.OffsetDateTime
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SearchViewModelTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private lateinit var db: AppDatabase
    private lateinit var expenseRepo: ExpenseRepository
    private lateinit var categoryRepo: CategoryRepository
    private var foodId = 0L
    private var transportId = 0L

    // 固定 fixture：覆盖备注、分类、待分类、金额、日期、来源与跨日期排序。
    private var luckinLatestId = 0L
    private var voiceLunchId = 0L
    private var rentId = 0L
    private var subwayId = 0L
    private var luckinOlderId = 0L
    private var untitledId = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback(1_700_000_000_000L))
            .allowMainThreadQueries()
            .build()
        expenseRepo = ExpenseRepository(db)
        categoryRepo = CategoryRepository(db)
        runBlocking {
            foodId = db.categoryDao().getByBuiltinKey("food")!!.id
            transportId = db.categoryDao().getByBuiltinKey("transport")!!.id
            luckinLatestId = expenseRepo.addManual(
                amountCents = 1990,
                categoryId = foodId,
                occurredAt = millis("2026-12-25T08:12+08:00"),
                note = "瑞幸咖啡",
            )
            voiceLunchId = expenseRepo.addVoice(
                amountCents = 2500,
                categoryId = null,
                occurredAt = millis("2026-12-24T12:00+08:00"),
                note = "午饭",
            )
            // 待分类且来源为手动：addManual 不允许空分类，这里直接写入实体模拟无分类的手动记录。
            rentId = db.expenseDao().insert(
                ExpenseEntity(
                    amountCents = 20000,
                    refundedCents = 0,
                    merchant = null,
                    categoryId = null,
                    occurredAt = millis("2026-12-24T18:00+08:00"),
                    note = "房东张 房租",
                    source = "MANUAL",
                    txnType = "PAYMENT",
                    app = null,
                    orderNo = null,
                    createdAt = 1_700_000_000_000L,
                ),
            )
            subwayId = expenseRepo.addManual(
                amountCents = 500,
                categoryId = transportId,
                occurredAt = millis("2026-12-24T09:00+08:00"),
                note = "地铁",
            )
            luckinOlderId = expenseRepo.addManual(
                amountCents = 1800,
                categoryId = foodId,
                occurredAt = millis("2026-12-20T10:00+08:00"),
                note = "瑞幸咖啡",
            )
            untitledId = expenseRepo.addManual(
                amountCents = 1200,
                categoryId = transportId,
                occurredAt = millis("2026-12-01T10:00+08:00"),
                note = null,
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun millis(iso: String): Long = OffsetDateTime.parse(iso).toInstant().toEpochMilli()

    private fun newViewModel() = SearchViewModel(expenseRepo, categoryRepo, zone)

    @Test
    fun queryUpdatesResultsAndShowsDateAndSourceMatches() = runTest {
        val vm = newViewModel()
        val initial = vm.uiState.first { it.query.isEmpty() && !it.hasSearched }
        assertTrue(initial.results.isEmpty())

        vm.onQueryChange("瑞幸")
        val luckin = vm.uiState.first { it.hasSearched && it.query == "瑞幸" }
        assertEquals(listOf("瑞幸咖啡", "瑞幸咖啡"), luckin.results.map { it.title })
        assertEquals(listOf(luckinLatestId, luckinOlderId), luckin.results.map { it.expense.id })
        assertTrue(luckin.results.all { it.categoryName == "餐饮" && it.categoryColorHex == "#FF8A4C" })

        vm.onQueryChange("语音")
        val voice = vm.uiState.first { it.query == "语音" && it.hasSearched }
        assertEquals(listOf("午饭"), voice.results.map { it.title })
        assertEquals(voiceLunchId, voice.results.single().expense.id)
        // 待分类名称/颜色与首页保持一致
        assertEquals("待分类", voice.results.single().categoryName)
        assertEquals("#F97316", voice.results.single().categoryColorHex)

        vm.clearQuery()
        val empty = vm.uiState.first { it.query.isEmpty() }
        assertFalse(empty.hasSearched)
        assertTrue(empty.results.isEmpty())
    }

    @Test
    fun matchesCategoryPendingAmountAndDateWithNewestFirstOrder() = runTest {
        val vm = newViewModel()

        vm.onQueryChange("餐饮")
        val byCategory = vm.uiState.first { it.query == "餐饮" && it.hasSearched }
        assertEquals(listOf(luckinLatestId, luckinOlderId), byCategory.results.map { it.expense.id })

        vm.onQueryChange("待分类")
        val pending = vm.uiState.first { it.query == "待分类" && it.hasSearched }
        // 同为 12 月 24 日：18:00 房租排在 12:00 午饭之前
        assertEquals(listOf(rentId, voiceLunchId), pending.results.map { it.expense.id })
        assertEquals(listOf("房东张 房租", "午饭"), pending.results.map { it.title })

        vm.onQueryChange("200")
        val byAmount = vm.uiState.first { it.query == "200" && it.hasSearched }
        assertEquals(listOf(rentId), byAmount.results.map { it.expense.id })
        assertEquals("房东张 房租", byAmount.results.single().title)

        vm.onQueryChange("12月24日")
        val byChineseDate = vm.uiState.first { it.query == "12月24日" && it.hasSearched }
        assertEquals(listOf(rentId, voiceLunchId, subwayId), byChineseDate.results.map { it.expense.id })

        vm.onQueryChange("2026-12-25")
        val byIsoDate = vm.uiState.first { it.query == "2026-12-25" && it.hasSearched }
        assertEquals(listOf(luckinLatestId), byIsoDate.results.map { it.expense.id })

        vm.onQueryChange("交通")
        val byTransport = vm.uiState.first { it.query == "交通" && it.hasSearched }
        assertEquals(listOf(subwayId, untitledId), byTransport.results.map { it.expense.id })
        // 空备注统一显示“未填写备注”
        assertEquals("未填写备注", byTransport.results.last().title)
        assertEquals("交通", byTransport.results.last().categoryName)
    }

    @Test
    fun noMatchKeepsHasSearchedTrueAndWhitespaceQueryIsNotSearched() = runTest {
        val vm = newViewModel()

        vm.onQueryChange("不存在")
        val none = vm.uiState.first { it.query == "不存在" && it.hasSearched }
        assertTrue(none.results.isEmpty())

        vm.onQueryChange("   ")
        val blank = vm.uiState.first { it.query == "   " && !it.hasSearched }
        assertFalse(blank.hasSearched)
        assertTrue(blank.results.isEmpty())
    }

    @Test
    fun deleteExpenseRefreshesResultsInRealTime() = runTest {
        val vm = newViewModel()
        vm.onQueryChange("瑞幸")
        val before = vm.uiState.first { it.query == "瑞幸" && it.hasSearched && it.results.size == 2 }
        assertEquals(listOf(luckinLatestId, luckinOlderId), before.results.map { it.expense.id })

        vm.deleteExpense(luckinLatestId)
        val after = vm.uiState.first { it.query == "瑞幸" && it.hasSearched && it.results.size == 1 }
        assertEquals(listOf(luckinOlderId), after.results.map { it.expense.id })

        vm.onQueryChange("语音")
        vm.deleteExpense(voiceLunchId)
        val empty = vm.uiState.first { it.query == "语音" && it.hasSearched && it.results.isEmpty() }
        assertTrue(empty.results.isEmpty())
    }
}
