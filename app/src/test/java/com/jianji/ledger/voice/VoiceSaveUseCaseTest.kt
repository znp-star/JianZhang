package com.jianji.ledger.voice

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.FakePendingNotifier
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.ui.pending.PendingPickerViewModel
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
class VoiceSaveUseCaseTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now: Instant = Instant.parse("2026-12-25T08:34:00Z")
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

    @Test
    fun saveDirectWithKnownCategoryDoesNotNotifyAndUndoDeletes() = runTest {
        val notifier = FakePendingNotifier()
        val useCase = VoiceSaveUseCase(expenseRepo, categoryRepo, notifier, zone)

        val out = useCase.saveDirect(VoiceParseResult(2500, "food", "午饭"), now)
        assertEquals(foodId, out.categoryId)
        assertEquals("餐饮", out.categoryName)
        assertEquals(2500, out.amountCents)
        assertEquals("午饭", out.note)

        val saved = expenseRepo.getById(out.expenseId)!!
        assertEquals(ExpenseSource.VOICE, saved.source)
        assertEquals("午饭", saved.note)
        assertEquals(foodId, saved.categoryId)
        assertEquals(2500, saved.amountCents)
        assertEquals(
            DateTimeUtils.newRecordOccurredAt(DateTimeUtils.localDateOf(now.toEpochMilli(), zone), now, zone),
            saved.occurredAt,
        )
        // 已知分类不产生待分类通知。
        assertTrue(notifier.notifications.isEmpty())
        assertTrue(notifier.events.none { it.startsWith("notify-pending") })

        useCase.undo(out)
        assertNull(expenseRepo.getById(out.expenseId))
        // 已知分类没有待分类通知需要取消，不产生多余事件。
        assertTrue(notifier.events.isEmpty())
    }

    @Test
    fun unknownCategoryCreatesPendingRecordNotifiesAndUndoCancels() = runTest {
        val notifier = FakePendingNotifier()
        val useCase = VoiceSaveUseCase(expenseRepo, categoryRepo, notifier, zone)

        val out = useCase.saveDirect(VoiceParseResult(2500, null, null), now)
        assertNull(out.categoryId)
        assertEquals("待分类", out.categoryName)
        assertNull(out.note)

        val saved = expenseRepo.getById(out.expenseId)!!
        assertNull(saved.categoryId)
        assertNull(saved.note)
        assertEquals(ExpenseSource.VOICE, saved.source)
        assertEquals(
            listOf("notify-pending:${out.expenseId}:2500:null"),
            notifier.events,
        )
        assertEquals(listOf(Triple(out.expenseId, 2500, null)), notifier.notifications)

        useCase.undo(out)
        assertNull(expenseRepo.getById(out.expenseId))
        assertEquals("cancel-pending:${out.expenseId}", notifier.events.last())
        assertEquals(listOf(out.expenseId), notifier.cancellations)
    }

    @Test
    fun assigningPendingVoiceRecordCancelsNotificationAndWritesNoRule() = runTest {
        // 让 viewModelScope 与测试共用同一调度器，advanceUntilIdle 可等待 assign 完成。
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val notifier = FakePendingNotifier()
        val useCase = VoiceSaveUseCase(expenseRepo, categoryRepo, notifier, zone)
        val out = useCase.saveDirect(VoiceParseResult(2500, null, "午饭"), now)

        val picker = PendingPickerViewModel(expenseRepo, categoryRepo, notifier)
        picker.pending.first { list -> list.any { it.id == out.expenseId } }
        picker.assign(out.expenseId, foodId)
        picker.pending.first { list -> list.none { it.id == out.expenseId } }
        advanceUntilIdle()

        assertEquals(foodId, expenseRepo.getById(out.expenseId)!!.categoryId)
        assertEquals("cancel-pending:${out.expenseId}", notifier.events.last())
        assertEquals(0, db.categoryRuleDao().count())
    }
}
