package com.jianji.ledger.ui.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.ui.components.HomeFilter
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 25)
    private lateinit var db: AppDatabase
    private lateinit var expenseRepo: ExpenseRepository
    private lateinit var categoryRepo: CategoryRepository
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var dataStoreScope: CoroutineScope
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
        dataStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        settingsRepo = SettingsRepository(
            PreferenceDataStoreFactory.create(
                scope = dataStoreScope,
                produceFile = { File(tempFolder.newFolder(), "settings.preferences_pb") },
            ),
        )
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        db.close()
        Dispatchers.resetMain()
    }

    private fun newVm(today: LocalDate = this.today) = HomeViewModel(
        expenseRepository = expenseRepo,
        categoryRepository = categoryRepo,
        settingsRepository = settingsRepo,
        zone = zone,
        todayProvider = { today },
    )

    private suspend fun addFood(amountCents: Int, at: LocalDateTime): Long =
        expenseRepo.addManual(amountCents, foodId, at.atZone(zone).toInstant().toEpochMilli(), "餐饮记录")

    private suspend fun addPending(amountCents: Int, at: LocalDateTime, note: String): Long =
        expenseRepo.addVoice(amountCents, null, at.atZone(zone).toInstant().toEpochMilli(), note)

    @Test
    fun previousMonthRespectsBoundsClearsFilterAndNextStopsAtToday() = runTest {
        addFood(2500, LocalDateTime.of(2026, 10, 5, 8, 0))
        addPending(800, LocalDateTime.of(2026, 12, 10, 9, 0), "红包")

        val vm = newVm()
        val initial = vm.uiState.first { it != null }!!
        assertEquals(YearMonth.of(2026, 12), initial.month)
        assertEquals(1, initial.totalCount)
        assertEquals(800, initial.summary.totalCents)
        assertEquals(YearMonth.of(2026, 10), vm.monthBounds.value.start)
        assertEquals(YearMonth.of(2026, 12), vm.monthBounds.value.endInclusive)

        vm.previousMonth()
        val november = vm.uiState.first { it?.month == YearMonth.of(2026, 11) }!!
        assertEquals(0, november.totalCount)

        vm.setFilter(HomeFilter.Pending)
        vm.previousMonth()
        val october = vm.uiState.first { it?.month == YearMonth.of(2026, 10) }!!
        assertEquals(HomeFilter.All, october.filter)
        assertEquals(1, october.totalCount)

        // 已到最早记录月份，再点上个月不变化
        vm.previousMonth()
        assertEquals(YearMonth.of(2026, 10), vm.uiState.value?.month)

        vm.nextMonth()
        vm.uiState.first { it?.month == YearMonth.of(2026, 11) }
        vm.nextMonth()
        vm.uiState.first { it?.month == YearMonth.of(2026, 12) }
        // 上限为当前月，再点下个月不变化
        vm.nextMonth()
        assertEquals(YearMonth.of(2026, 12), vm.uiState.value?.month)
    }

    @Test
    fun filterOnlyChangesGroupsAndDeleteRemovesRecord() = runTest {
        addFood(2500, LocalDateTime.of(2026, 12, 25, 8, 12))
        val pendingId = addPending(800, LocalDateTime.of(2026, 12, 10, 9, 0), "红包")

        val vm = newVm()
        vm.uiState.first { it != null }
        vm.setFilter(HomeFilter.Pending)
        val pending = vm.uiState.first { it?.filter == HomeFilter.Pending }!!
        assertEquals(listOf(pendingId), pending.groups.flatMap { it.items }.map { it.expense.id })
        assertEquals(3300, pending.summary.totalCents)
        assertEquals(2, pending.totalCount)

        vm.deleteExpense(pendingId)
        val afterDelete = vm.uiState.first { it != null && it.totalCount == 1 }!!
        assertEquals(2500, afterDelete.summary.totalCents)
        assertEquals(HomeFilter.Pending, afterDelete.filter)
        assertTrue(afterDelete.pending.isEmpty())
        assertTrue(afterDelete.groups.isEmpty())
    }
}
