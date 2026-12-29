package com.jianji.ledger.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.domain.TxnType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExpenseRepositoryTest {

    private lateinit var db: AppDatabase
    private var foodId = 0L
    private var otherId = 0L
    private val fixedNow = 1_700_000_123_456L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback(1_700_000_000_000L))
            .allowMainThreadQueries()
            .build()
        runBlocking {
            foodId = db.categoryDao().getByBuiltinKey("food")!!.id
            otherId = db.categoryDao().getByBuiltinKey("other")!!.id
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test fun addManualRejectsNonPositiveAndAddVoiceAllowsPending() = runTest {
        val repo = ExpenseRepository(db)
        expectIae { repo.addManual(0, foodId, 1_000, null) }
        expectIae { repo.addManual(-1, foodId, 1_000, null) }
        val id = repo.addVoice(2500, null, 1_000, "  午饭 25  ")
        val saved = repo.getById(id)!!
        assertEquals(null, saved.categoryId)
        assertEquals("午饭 25", saved.note)
        assertEquals(ExpenseSource.VOICE, saved.source)
        assertEquals(TxnType.PAYMENT, saved.txnType)
        assertEquals(0, saved.refundedCents)
        assertNull(saved.merchant)
        assertNull(saved.app)
        assertNull(saved.orderNo)
        assertEquals(2500, saved.amountCents)
        assertEquals(1_000L, saved.occurredAt)
        assertNull(repo.getById(repo.addManual(100, foodId, 1_000, "   "))!!.note)
    }

    @Test fun addManualWritesV1FieldsAndUsesClock() = runTest {
        val repo = ExpenseRepository(db, now = { fixedNow })
        val id = repo.addManual(1888, foodId, 12_345L, "  咖啡  ")
        val saved = repo.getById(id)!!
        assertEquals(1888, saved.amountCents)
        assertEquals(foodId, saved.categoryId)
        assertEquals(12_345L, saved.occurredAt)
        assertEquals("咖啡", saved.note)
        assertEquals(ExpenseSource.MANUAL, saved.source)
        assertEquals(TxnType.PAYMENT, saved.txnType)
        assertEquals(0, saved.refundedCents)
        assertNull(saved.merchant)
        assertNull(saved.app)
        assertNull(saved.orderNo)
        assertEquals(fixedNow, saved.createdAt)
    }

    @Test fun addRejectsMissingCategory() = runTest {
        val repo = ExpenseRepository(db)
        expectIae { repo.addManual(100, 9999L, 1_000, null) }
        expectIae { repo.addVoice(100, 9999L, 1_000, null) }
        expectIae { repo.addVoice(0, null, 1_000, null) }
        assertEquals(emptyList<Any>(), repo.observeAll().first())
    }

    @Test fun updateAndAssignCategoryAndDeleteWork() = runTest {
        val repo = ExpenseRepository(db, now = { fixedNow })
        val id = repo.addManual(100, foodId, 1_000, null)
        repo.update(id, 250, otherId, 2_000, "改")
        repo.assignCategory(id, foodId)
        assertEquals(listOf(250, foodId, 2_000L, "改"), repo.getById(id)!!.let { listOf(it.amountCents, it.categoryId, it.occurredAt, it.note) })
        val after = repo.getById(id)!!
        assertEquals(ExpenseSource.MANUAL, after.source)
        assertEquals(TxnType.PAYMENT, after.txnType)
        assertEquals(fixedNow, after.createdAt)
        assertEquals(0, after.refundedCents)
        repo.update(id, 300, otherId, 3_000, "   ")
        assertNull(repo.getById(id)!!.note)
        repo.delete(id)
        assertNull(repo.getById(id))
    }

    @Test fun updateRejectsInvalidArguments() = runTest {
        val repo = ExpenseRepository(db)
        val id = repo.addManual(100, foodId, 1_000, null)
        expectIae { repo.update(id, 0, foodId, 2_000, null) }
        expectIae { repo.update(id, 100, 9999L, 2_000, null) }
        expectIae { repo.update(9999L, 100, foodId, 2_000, null) }
        expectIae { repo.assignCategory(id, 9999L) }
        assertEquals(100, repo.getById(id)!!.amountCents)
        assertEquals(foodId, repo.getById(id)!!.categoryId)
    }

    @Test fun observeAllReturnsNewestFirst() = runTest {
        val repo = ExpenseRepository(db)
        val a = repo.addManual(100, foodId, 1_000, "a")
        val b = repo.addManual(200, foodId, 3_000, "b")
        val c = repo.addVoice(300, null, 2_000, "c")
        assertEquals(listOf(b, c, a), repo.observeAll().first().map { it.id })
    }

    private suspend fun expectIae(block: suspend () -> Unit) {
        try {
            block()
            fail("应抛出 IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // 预期异常
        }
    }
}
