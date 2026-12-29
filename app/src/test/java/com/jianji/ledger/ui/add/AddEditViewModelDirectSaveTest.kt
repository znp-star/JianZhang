package com.jianji.ledger.ui.add

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.FakePendingNotifier
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.voice.AudioSource
import com.jianji.ledger.voice.EnergyVadGate
import com.jianji.ledger.voice.SpeechRecognizer
import com.jianji.ledger.voice.VoiceInputState
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddEditViewModelDirectSaveTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now: Instant = Instant.parse("2026-12-25T08:34:00Z")
    private lateinit var db: AppDatabase
    private lateinit var expenseRepo: ExpenseRepository
    private lateinit var categoryRepo: CategoryRepository
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var notifier: FakePendingNotifier
    private var foodId = 0L

    private class FakeAudioSource : AudioSource {
        var onFrame: ((ShortArray) -> Unit)? = null
        var onError: ((Throwable) -> Unit)? = null
        var started = 0
        var stopped = 0

        override fun start(onFrame: (ShortArray) -> Unit, onError: (Throwable) -> Unit) {
            started++
            this.onFrame = onFrame
            this.onError = onError
        }

        override fun stop() {
            stopped++
        }

        override fun release() {
            stopped++
        }
    }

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
        notifier = FakePendingNotifier()
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun setDirectVoiceSave(enabled: Boolean) {
        settingsRepo.setDirectVoiceSave(enabled)
    }

    private fun newVm(
        recognizer: SpeechRecognizer = SpeechRecognizer { _, _ -> "午饭 25" },
        scope: CoroutineScope? = null,
        audioSource: AudioSource = FakeAudioSource(),
    ) = AddEditViewModel(
        expenseRepository = expenseRepo,
        categoryRepository = categoryRepo,
        settingsRepository = settingsRepo,
        zone = zone,
        speechRecognizer = recognizer,
        ensureVoiceReady = { true },
        voiceControllerScope = scope,
        voiceRecorderFactory = { audioSource },
        voiceEndpointFactory = { EnergyVadGate() },
        pendingNotifier = notifier,
    )

    @Test
    fun directSaveOnSavesImmediatelyWhenEnabledAndParsed() = runTest {
        setDirectVoiceSave(true)
        val src = FakeAudioSource()
        val vm = newVm(recognizer = SpeechRecognizer { _, _ -> "午饭 25" }, scope = this, audioSource = src)
        vm.startNew(now)

        vm.onMicTap()
        advanceUntilIdle()
        assertTrue(vm.voiceState.value is VoiceInputState.Recording)
        vm.onMicTap()
        advanceUntilIdle()
        assertEquals(VoiceInputState.Idle, vm.voiceState.value)

        val outcome = vm.directSaveOutcome.value!!
        val saved = expenseRepo.getById(outcome.expenseId)!!
        assertEquals(2500, saved.amountCents)
        assertEquals("午饭", saved.note)
        assertEquals(ExpenseSource.VOICE, saved.source)
        assertEquals(foodId, saved.categoryId)
        assertEquals(foodId, outcome.categoryId)
        assertEquals("餐饮", outcome.categoryName)
        // 直接入账不回填草稿，也不保留旧错误。
        assertEquals("", vm.draft.value!!.amountText)
        assertEquals(ExpenseSource.MANUAL, vm.draft.value!!.source)
        assertNull(vm.errorMessage.value)
        assertNull(vm.voiceError.value)

        vm.undoDirectSave()
        assertNull(expenseRepo.getById(outcome.expenseId))
        assertNull(vm.directSaveOutcome.value)
        assertTrue(notifier.notifications.isEmpty())
        assertTrue(notifier.cancellations.isEmpty())
    }

    @Test
    fun directSaveUnknownCategoryCreatesPendingRecordNotifiesAndUndoCancels() = runTest {
        setDirectVoiceSave(true)
        val vm = newVm(recognizer = SpeechRecognizer { _, _ -> "随便买点 25" }, scope = this)
        vm.startNew(now)
        vm.onMicTap()
        advanceUntilIdle()
        vm.onMicTap()
        advanceUntilIdle()

        val outcome = vm.directSaveOutcome.value!!
        val saved = expenseRepo.getById(outcome.expenseId)!!
        assertNull(saved.categoryId)
        assertEquals(2500, saved.amountCents)
        assertEquals("随便买点", saved.note)
        assertEquals(ExpenseSource.VOICE, saved.source)
        assertNull(outcome.categoryId)
        assertEquals("待分类", outcome.categoryName)
        assertEquals(listOf(Triple(outcome.expenseId, 2500, "随便买点")), notifier.notifications)

        vm.undoDirectSave()
        assertNull(expenseRepo.getById(outcome.expenseId))
        assertNull(vm.directSaveOutcome.value)
        assertEquals("cancel-pending:${outcome.expenseId}", notifier.events.last())
    }

    @Test
    fun directSaveAmountOnlyNotifiesWithNullNote() = runTest {
        setDirectVoiceSave(true)
        val vm = newVm(recognizer = SpeechRecognizer { _, _ -> "25" }, scope = this)
        vm.startNew(now)
        vm.onMicTap()
        advanceUntilIdle()
        vm.onMicTap()
        advanceUntilIdle()

        val outcome = vm.directSaveOutcome.value!!
        assertEquals(listOf(Triple(outcome.expenseId, 2500, null)), notifier.notifications)
        assertEquals("待分类", outcome.categoryName)
        vm.undoDirectSave()
        assertNull(expenseRepo.getById(outcome.expenseId))
        assertEquals("cancel-pending:${outcome.expenseId}", notifier.events.last())
    }

    @Test
    fun directSaveDisabledStillPrefillsDraftWithoutSaving() = runTest {
        setDirectVoiceSave(false)
        val vm = newVm(recognizer = SpeechRecognizer { _, _ -> "午饭 25" }, scope = this)
        vm.startNew(now)
        vm.onMicTap()
        advanceUntilIdle()
        vm.onMicTap()
        advanceUntilIdle()

        assertNull(vm.directSaveOutcome.value)
        assertTrue(expenseRepo.observeAll().first().isEmpty())
        val draft = vm.draft.value!!
        assertEquals("25.00", draft.amountText)
        assertEquals(foodId, draft.categoryId)
        assertEquals("午饭", draft.note)
        assertEquals(ExpenseSource.VOICE, draft.source)
        assertTrue(notifier.events.isEmpty())
    }

    @Test
    fun directSaveParseFailureShowsRetryMessageAndSavesNothing() = runTest {
        setDirectVoiceSave(true)
        val vm = newVm(recognizer = SpeechRecognizer { _, _ -> "今天天气不错" }, scope = this)
        vm.startNew(now)
        vm.onMicTap()
        advanceUntilIdle()
        vm.onMicTap()
        advanceUntilIdle()

        assertNull(vm.directSaveOutcome.value)
        assertEquals("没拆出金额，请再说一次", vm.errorMessage.value)
        assertTrue(expenseRepo.observeAll().first().isEmpty())
    }
}
