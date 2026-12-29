package com.jianji.ledger.ui.stats

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.domain.TrendPeriod
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class StatsViewModelTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 25)
    private lateinit var db: AppDatabase
    private lateinit var expenseRepo: ExpenseRepository
    private lateinit var categoryRepo: CategoryRepository
    private var foodId = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback(1_700_000_000_000L))
            .allowMainThreadQueries()
            .build()
        runBlocking { foodId = db.categoryDao().getByBuiltinKey("food")!!.id }
        expenseRepo = ExpenseRepository(db)
        categoryRepo = CategoryRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun newVm() = StatsViewModel(
        expenseRepository = expenseRepo,
        categoryRepository = categoryRepo,
        zone = zone,
        todayProvider = { today },
    )

    private suspend fun addFood(amountCents: Int, at: LocalDateTime, note: String = "记录"): Long =
        expenseRepo.addManual(amountCents, foodId, at.atZone(zone).toInstant().toEpochMilli(), note)

    @Test
    fun monthNavigationStopsAtBoundsAndResetsSelectionToDefault() = runTest {
        addFood(2500, LocalDateTime.of(2026, 10, 5, 8, 0))
        addFood(800, LocalDateTime.of(2026, 12, 25, 9, 0))

        val vm = newVm()
        val initial = vm.uiState.first { it != null }!!
        assertEquals(YearMonth.of(2026, 12), initial.month)
        assertEquals(LocalDate.of(2026, 12, 25), initial.selectedDate)
        assertEquals(YearMonth.of(2026, 10), vm.monthBounds.value.start)
        assertEquals(YearMonth.of(2026, 12), vm.monthBounds.value.endInclusive)

        vm.selectDay(LocalDate.of(2026, 12, 1))
        vm.uiState.first { it?.selectedDate == LocalDate.of(2026, 12, 1) }

        // 已在当月时 jumpToMonth 不重置手动选中的日期
        vm.jumpToMonth(YearMonth.of(2026, 12))
        assertEquals(LocalDate.of(2026, 12, 1), vm.uiState.value?.selectedDate)
        // 不在当月的日期被忽略
        vm.selectDay(LocalDate.of(2026, 11, 30))
        assertEquals(LocalDate.of(2026, 12, 1), vm.uiState.value?.selectedDate)

        vm.previousMonth()
        val november = vm.uiState.first { it?.month == YearMonth.of(2026, 11) }!!
        assertEquals(LocalDate.of(2026, 11, 1), november.selectedDate) // 无记录：当月 1 号

        vm.previousMonth()
        val october = vm.uiState.first { it?.month == YearMonth.of(2026, 10) }!!
        assertEquals(LocalDate.of(2026, 10, 5), october.selectedDate) // 最后一条有记录日期
        assertEquals(2500, october.monthTotalCents)

        // 已到最早记录月份，再点上个月不变化
        vm.previousMonth()
        assertEquals(YearMonth.of(2026, 10), vm.uiState.value?.month)

        // jumpToMonth 不能超过当前月，且跨月时重置所选日期
        vm.jumpToMonth(YearMonth.of(2027, 2))
        val backToDecember = vm.uiState.first { it?.month == YearMonth.of(2026, 12) }!!
        assertEquals(LocalDate.of(2026, 12, 25), backToDecember.selectedDate)

        vm.jumpToMonth(YearMonth.of(2026, 10))
        vm.uiState.first { it?.month == YearMonth.of(2026, 10) }
        vm.nextMonth()
        vm.uiState.first { it?.month == YearMonth.of(2026, 11) }
        vm.nextMonth()
        vm.uiState.first { it?.month == YearMonth.of(2026, 12) }
        // 上限为当前月，再点下个月不变化
        vm.nextMonth()
        assertEquals(YearMonth.of(2026, 12), vm.uiState.value?.month)
    }

    @Test
    fun setPeriodAndDeleteRefreshState() = runTest {
        val first = addFood(2500, LocalDateTime.of(2026, 12, 25, 8, 12), "早餐")
        val second = addFood(500, LocalDateTime.of(2026, 12, 25, 9, 0), "咖啡")
        val vm = newVm()
        vm.uiState.first { it != null }!!

        vm.setPeriod(TrendPeriod.WEEK)
        val week = vm.uiState.first { it?.trend?.period == TrendPeriod.WEEK }!!
        assertEquals("最近 8 周", week.trend.subtitle)
        assertEquals(8, week.trend.points.size)

        vm.selectDay(LocalDate.of(2026, 12, 25))
        vm.deleteExpense(first)
        val after = vm.uiState.first { it != null && it.monthTotalCents == 500 }!!
        assertEquals(LocalDate.of(2026, 12, 25), after.selectedDate)
        assertEquals(listOf(second), after.selectedViews.map { it.expense.id })
        assertTrue(after.calendarDays.first { it.date.dayOfMonth == 25 }.hasRecords)

        vm.deleteExpense(second)
        val empty = vm.uiState.first { it != null && it.monthTotalCents == 0 }!!
        // 删除后选中的日期仍在当月：日期保持合法，明细为空
        assertEquals(LocalDate.of(2026, 12, 25), empty.selectedDate)
        assertTrue(empty.selectedViews.isEmpty())
        assertEquals(0, empty.activeDays)
        assertEquals(31, empty.calendarDays.size)
        assertEquals(TrendPeriod.WEEK, empty.trend.period)
    }
}
