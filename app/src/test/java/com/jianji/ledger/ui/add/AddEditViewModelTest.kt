package com.jianji.ledger.ui.add

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.data.local.ExpenseEntity
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.ExpenseSource
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddEditViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now: Instant = Instant.parse("2026-12-25T08:34:00Z") // 北京时间 16:34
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

    private fun newVm() = AddEditViewModel(
        expenseRepository = expenseRepo,
        categoryRepository = categoryRepo,
        settingsRepository = settingsRepo,
        zone = zone,
    )

    @Test
    fun startNewInitializesDraftWithLocalDateAndManualSource() {
        val vm = newVm()
        vm.startNew(now)
        val draft = vm.draft.value!!
        assertEquals("", draft.amountText)
        assertNull(draft.categoryId)
        assertEquals("", draft.note)
        assertEquals(LocalDate.of(2026, 12, 25), draft.date)
        assertNull(draft.editingId)
        assertEquals(ExpenseSource.MANUAL, draft.source)
    }

    @Test
    fun saveValidatesThenPersistsManualRecordAndRemembersNote() = runTest {
        val vm = newVm()
        vm.startNew(now)
        assertEquals("请输入正确的金额", vm.save(now))
        vm.onAmountChange("25.5")
        assertEquals("请选择一个分类", vm.save(now))

        vm.onCategorySelect(foodId)
        vm.onNoteChange("  午饭  ")
        assertNull(vm.save(now))

        val saved = expenseRepo.observeAll().first().single()
        assertEquals(2550, saved.amountCents)
        assertEquals(foodId, saved.categoryId)
        assertEquals("午饭", saved.note)
        assertEquals(ExpenseSource.MANUAL, saved.source)
        assertEquals(DateTimeUtils.newRecordOccurredAt(LocalDate.of(2026, 12, 25), now, zone), saved.occurredAt)
        assertEquals(listOf("午饭"), settingsRepo.settings.first().commonNotes)
    }

    @Test
    fun saveWithBlankNoteStoresNullAndDoesNotRememberIt() = runTest {
        val vm = newVm()
        vm.startNew(now)
        vm.onAmountChange("12")
        vm.onCategorySelect(foodId)
        vm.onNoteChange("   ")
        assertNull(vm.save(now))

        val saved = expenseRepo.observeAll().first().single()
        assertNull(saved.note)
        assertTrue(settingsRepo.settings.first().commonNotes.isEmpty())
    }

    @Test
    fun saveRejectsInvalidAmountWithoutWriting() = runTest {
        val vm = newVm()
        vm.startNew(now)
        vm.onAmountChange("0")
        vm.onCategorySelect(foodId)
        assertEquals("请输入正确的金额", vm.save(now))
        assertTrue(expenseRepo.observeAll().first().isEmpty())
    }

    @Test
    fun startEditLoadsDraftAndUpdateKeepsOriginalTimeAndClearsNote() = runTest {
        val occurredAt = LocalDateTime.of(2026, 12, 31, 8, 12).atZone(zone).toInstant().toEpochMilli()
        val id = expenseRepo.addManual(2550, foodId, occurredAt, "午饭")

        val vm = newVm()
        vm.startEdit(id)
        val draft = vm.draft.first { it != null }!!
        assertEquals("25.50", draft.amountText)
        assertEquals("午饭", draft.note)
        assertEquals(LocalDate.of(2026, 12, 31), draft.date)
        assertEquals(id, draft.editingId)

        vm.onAmountChange("30")
        vm.onDateSelect(LocalDate.of(2027, 1, 2))
        vm.onNoteChange("   ")
        assertNull(vm.save(now))

        val updated = expenseRepo.getById(id)!!
        assertEquals(3000, updated.amountCents)
        assertEquals(foodId, updated.categoryId)
        assertEquals(LocalDateTime.of(2027, 1, 2, 8, 12), Instant.ofEpochMilli(updated.occurredAt).atZone(zone).toLocalDateTime())
        assertNull(updated.note)
        assertEquals(ExpenseSource.MANUAL, updated.source)
        assertEquals(1, expenseRepo.observeAll().first().size)
    }

    @Test
    fun startEditPreservesSourceAndEditingVoiceRecordDoesNotCreateNewOne() = runTest {
        val occurredAt = LocalDateTime.of(2026, 12, 20, 9, 30).atZone(zone).toInstant().toEpochMilli()
        val otherId = db.categoryDao().getByBuiltinKey("transport")!!.id
        val id = expenseRepo.addVoice(800, null, occurredAt, "打车")
        val vm = newVm()
        vm.startEdit(id)
        val draft = vm.draft.first { it != null }!!
        assertEquals(ExpenseSource.VOICE, draft.source)
        assertNull(draft.categoryId)

        vm.onCategorySelect(otherId)
        assertNull(vm.save(now))
        val updated = expenseRepo.getById(id)!!
        assertEquals(otherId, updated.categoryId)
        assertEquals(ExpenseSource.VOICE, updated.source)
        assertEquals(1, expenseRepo.observeAll().first().size)
    }

    @Test
    fun startEditIgnoresMissingAndAutoSourceRecords() = runTest {
        val autoId = db.expenseDao().insert(
            ExpenseEntity(
                amountCents = 100,
                refundedCents = 0,
                merchant = "商户",
                categoryId = null,
                occurredAt = 1_000L,
                note = "自动记录",
                source = "AUTO_ACCESSIBILITY",
                txnType = "PAYMENT",
                app = null,
                orderNo = null,
                createdAt = 1L,
            ),
        )
        val vm = newVm()
        vm.startEdit(autoId)
        Thread.sleep(300)
        assertNull(vm.draft.value)

        vm.startEdit(9999L)
        Thread.sleep(300)
        assertNull(vm.draft.value)
    }

    @Test
    fun createCategoryReturnsErrorsAndSelectsNewCategoryKeepingOtherFields() = runTest {
        val vm = newVm()
        vm.startNew(now)
        vm.onAmountChange("18.8")
        vm.onNoteChange("咖啡")
        vm.onDateSelect(LocalDate.of(2026, 12, 20))

        assertEquals("请输入分类名称", vm.createCategory("  ", "#1F55D6"))
        assertEquals("已有同名分类「餐饮」", vm.createCategory("餐饮", "#1F55D6"))
        assertEquals("“待分类”是系统项，不能用作分类名", vm.createCategory("待分类", "#1F55D6"))

        assertNull(vm.createCategory("咖啡", "#1F55D6"))
        val categories = vm.categories.first { list -> list.any { it.name == "咖啡" } }
        val newCategory = categories.first { it.name == "咖啡" }
        assertEquals(newCategory.id, categories.first().id)

        val draft = vm.draft.value!!
        assertEquals(newCategory.id, draft.categoryId)
        assertEquals("18.8", draft.amountText)
        assertEquals("咖啡", draft.note)
        assertEquals(LocalDate.of(2026, 12, 20), draft.date)

        assertNull(vm.save(now))
        val saved = expenseRepo.observeAll().first().single()
        assertEquals(newCategory.id, saved.categoryId)
        assertEquals("咖啡", saved.note)
    }

    @Test
    fun commonNotesCanBeRememberedAndDeleted() = runTest {
        val vm = newVm()
        vm.rememberCommonNote("早餐")
        vm.rememberCommonNote("午餐")
        vm.rememberCommonNote("   ")

        val notes = vm.commonNotes.first { it.size == 2 }
        assertEquals(listOf("午餐", "早餐"), notes)

        vm.deleteCommonNote(0)
        val afterDelete = vm.commonNotes.first { it == listOf("早餐") }
        assertEquals(listOf("早餐"), afterDelete)
        assertEquals(listOf("早餐"), settingsRepo.settings.first().commonNotes)
    }
}
