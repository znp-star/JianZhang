package com.jianji.ledger.ui.pending

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.local.AppDatabase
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PendingPickerViewModelTest {
    private val zone = ZoneId.of("Asia/Shanghai")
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

    private suspend fun addPending(amountCents: Int, at: LocalDateTime, note: String): Long =
        expenseRepo.addVoice(amountCents, null, at.atZone(zone).toInstant().toEpochMilli(), note)

    @Test
    fun pendingIsSortedNewestFirstAndAssignOnlyUpdatesThatRecord() = runTest {
        val older = addPending(800, LocalDateTime.of(2026, 12, 10, 9, 0), "红包")
        val newer = addPending(1200, LocalDateTime.of(2026, 12, 20, 12, 0), "午饭")
        expenseRepo.addManual(500, foodId, LocalDateTime.of(2026, 12, 21, 8, 0).atZone(zone).toInstant().toEpochMilli(), "早餐")

        val vm = PendingPickerViewModel(expenseRepo, categoryRepo)
        val pending = vm.pending.first { it.size == 2 }
        assertEquals(listOf(newer, older), pending.map { it.id })
        assertEquals(9, vm.categories.first { it.isNotEmpty() }.size)

        vm.assign(newer, foodId)
        val remaining = vm.pending.first { it.size == 1 }
        assertEquals(listOf(older), remaining.map { it.id })
        assertEquals(foodId, expenseRepo.getById(newer)!!.categoryId)
        assertNull(expenseRepo.getById(older)!!.categoryId)
        // 不写任何记忆规则
        assertEquals(0, db.categoryRuleDao().count())
        assertTrue(expenseRepo.observeAll().first().any { it.id == older && it.categoryId == null })
    }
}
