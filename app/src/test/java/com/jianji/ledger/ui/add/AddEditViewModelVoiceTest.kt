package com.jianji.ledger.ui.add

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.voice.AudioSource
import com.jianji.ledger.voice.EnergyVadGate
import com.jianji.ledger.voice.NoopSpeechRecognizer
import com.jianji.ledger.voice.SpeechRecognizer
import com.jianji.ledger.voice.VoiceInputState
import com.jianji.ledger.voice.VoiceParser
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
import org.junit.Assert.assertFalse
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
class AddEditViewModelVoiceTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now: Instant = Instant.parse("2026-12-25T08:34:00Z")
    private lateinit var db: AppDatabase
    private lateinit var expenseRepo: ExpenseRepository
    private lateinit var categoryRepo: CategoryRepository
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var dataStoreScope: CoroutineScope
    private var foodId = 0L
    private var transportId = 0L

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
        runBlocking {
            foodId = db.categoryDao().getByBuiltinKey("food")!!.id
            transportId = db.categoryDao().getByBuiltinKey("transport")!!.id
        }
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

    private fun newVm(
        recognizer: SpeechRecognizer = NoopSpeechRecognizer,
        ensureReady: suspend () -> Boolean = { true },
        parser: (String) -> com.jianji.ledger.voice.VoiceParseResult? = { VoiceParser.parse(it) },
        scope: CoroutineScope? = null,
        audioSource: AudioSource = FakeAudioSource(),
    ) = AddEditViewModel(
        expenseRepository = expenseRepo,
        categoryRepository = categoryRepo,
        settingsRepository = settingsRepo,
        zone = zone,
        speechRecognizer = recognizer,
        ensureVoiceReady = ensureReady,
        parser = parser,
        voiceControllerScope = scope,
        voiceRecorderFactory = { audioSource },
        voiceEndpointFactory = { EnergyVadGate() },
    )

    @Test
    fun recognizedTextPrefillsDraftAsVoiceRecord() = runTest {
        val vm = newVm()
        vm.startNew(now)
        assertTrue(vm.voiceUiVisible.value)

        vm.onVoiceRecognized("打车三十二块五")
        val d = vm.draft.value!!
        assertEquals("32.50", d.amountText)
        assertEquals(transportId, d.categoryId)
        assertEquals("打车", d.note)
        assertEquals(ExpenseSource.VOICE, d.source)
        assertNull(d.editingId)
        assertNull(vm.errorMessage.value)
        assertNull(vm.voiceError.value)

        assertEquals(null, vm.save(now))
        val saved = expenseRepo.observeAll().first().first()
        assertEquals(ExpenseSource.VOICE, saved.source)
        assertEquals(3250, saved.amountCents)
        assertEquals(transportId, saved.categoryId)
        assertEquals("打车", saved.note)
        assertEquals(listOf("打车"), settingsRepo.settings.first().commonNotes)
    }

    @Test
    fun noAmountShowsRetryMessageAndKeepsDraft() = runTest {
        val vm = newVm()
        vm.startNew(now)
        vm.onAmountChange("12.5")
        vm.onNoteChange("原备注")
        vm.onVoiceRecognized("今天天气不错")
        assertEquals("没拆出金额，请再说一次", vm.errorMessage.value)
        assertNull(vm.voiceError.value)
        val d = vm.draft.value!!
        assertEquals("12.5", d.amountText)
        assertEquals("原备注", d.note)
        assertEquals(ExpenseSource.MANUAL, d.source)
    }

    @Test
    fun voiceParsedUnknownCategoryLeavesCategoryUnselected() = runTest {
        val vm = newVm()
        vm.startNew(now)
        vm.onVoiceRecognized("随便买点 25")
        val d = vm.draft.value!!
        assertEquals("25.00", d.amountText)
        assertNull(d.categoryId)
        assertEquals(ExpenseSource.VOICE, d.source)
        assertNull(vm.errorMessage.value)

        // 未选分类保存仍提示选择分类，不会写入待分类记录
        assertEquals("请选择一个分类", vm.save(now))
        assertTrue(expenseRepo.observeAll().first().isEmpty())

        vm.onCategorySelect(foodId)
        assertNull(vm.save(now))
        val saved = expenseRepo.observeAll().first().single()
        assertEquals(ExpenseSource.VOICE, saved.source)
        assertEquals(2500, saved.amountCents)
        assertEquals(foodId, saved.categoryId)
    }

    @Test
    fun recognizedTextWithoutNoteKeepsExistingNote() = runTest {
        val vm = newVm()
        vm.startNew(now)
        vm.onNoteChange("已有备注")
        vm.onVoiceRecognized("25")
        val d = vm.draft.value!!
        assertEquals("25.00", d.amountText)
        assertNull(d.categoryId)
        assertEquals("已有备注", d.note)
        assertEquals(ExpenseSource.VOICE, d.source)
    }

    @Test
    fun invalidParserResultShowsRetryMessage() = runTest {
        val vm = newVm(parser = { null })
        vm.startNew(now)
        vm.onVoiceRecognized("随便说点什么")
        assertEquals("没拆出金额，请再说一次", vm.errorMessage.value)
        assertEquals("", vm.draft.value!!.amountText)
    }

    @Test
    fun editingRecordHidesVoiceUiAndIgnoresVoiceInput() = runTest {
        val id = expenseRepo.addManual(1200, foodId, 1_000L, "早饭")
        val vm = newVm()
        vm.startNew(now)
        assertTrue(vm.voiceUiVisible.value)

        vm.startEdit(id)
        assertFalse(vm.voiceUiVisible.value)
        val draft = vm.draft.first { it != null }!!
        assertEquals(id, draft.editingId)
        vm.onVoiceRecognized("打车三十二块五")
        assertEquals("12.00", vm.draft.value!!.amountText)
        assertEquals("早饭", vm.draft.value!!.note)

        vm.onMicTap()
        assertEquals(VoiceInputState.Idle, vm.voiceState.value)
    }

    @Test
    fun permissionDeniedSetsVisibleError() = runTest {
        val vm = newVm()
        vm.startNew(now)
        vm.onVoicePermissionDenied()
        assertEquals("需要麦克风权限才能语音记账", vm.errorMessage.value)
        assertEquals("需要麦克风权限才能语音记账", vm.voiceError.value)
    }

    @Test
    fun micTapFlowRecordsTranscribesAndPrefillsDraft() = runTest {
        val src = FakeAudioSource()
        val vm = newVm(
            recognizer = SpeechRecognizer { _, _ -> "午饭 25" },
            scope = this,
            audioSource = src,
        )
        vm.startNew(now)
        vm.onMicTap()
        advanceUntilIdle()
        assertTrue(vm.voiceState.value is VoiceInputState.Recording)
        assertEquals(1, src.started)

        vm.onMicTap()
        advanceUntilIdle()
        assertEquals(VoiceInputState.Idle, vm.voiceState.value)
        assertEquals(1, src.stopped)
        val d = vm.draft.value!!
        assertEquals("25.00", d.amountText)
        assertEquals(foodId, d.categoryId)
        assertEquals("午饭", d.note)
        assertEquals(ExpenseSource.VOICE, d.source)
        assertNull(vm.voiceError.value)
        assertNull(vm.errorMessage.value)
    }

    @Test
    fun micTapFlowReportsRecognitionFailureAsVoiceError() = runTest {
        val src = FakeAudioSource()
        val vm = newVm(
            recognizer = SpeechRecognizer { _, _ -> throw IllegalStateException("boom") },
            scope = this,
            audioSource = src,
        )
        vm.startNew(now)
        vm.onMicTap()
        advanceUntilIdle()
        vm.onMicTap()
        advanceUntilIdle()
        assertEquals(VoiceInputState.Idle, vm.voiceState.value)
        assertEquals("语音识别失败，请重试", vm.voiceError.value)
        assertEquals("语音识别失败，请重试", vm.errorMessage.value)
        assertEquals("", vm.draft.value!!.amountText)
    }

    @Test
    fun micTapFlowReportsModelLoadFailure() = runTest {
        val src = FakeAudioSource()
        val vm = newVm(
            recognizer = SpeechRecognizer { _, _ -> "午饭 25" },
            ensureReady = { false },
            scope = this,
            audioSource = src,
        )
        vm.startNew(now)
        vm.onMicTap()
        advanceUntilIdle()
        assertEquals(VoiceInputState.Idle, vm.voiceState.value)
        assertEquals("语音模型加载失败，请重试", vm.voiceError.value)
        assertEquals("语音模型加载失败，请重试", vm.errorMessage.value)
        assertEquals(0, src.started)
    }

    @Test
    fun cancelVoiceStopsRecordingAndClearsPendingResult() = runTest {
        val src = FakeAudioSource()
        val vm = newVm(
            recognizer = SpeechRecognizer { _, _ -> "午饭 25" },
            scope = this,
            audioSource = src,
        )
        vm.startNew(now)
        vm.onMicTap()
        advanceUntilIdle()
        assertTrue(vm.voiceState.value is VoiceInputState.Recording)

        vm.cancelVoice()
        advanceUntilIdle()
        assertEquals(VoiceInputState.Idle, vm.voiceState.value)
        assertEquals(1, src.stopped)
        assertEquals("", vm.draft.value!!.amountText)
        assertEquals(ExpenseSource.MANUAL, vm.draft.value!!.source)
    }

    @Test
    fun pressHoldFlowRecordsTranscribesAndPrefillsDraft() = runTest {
        val src = FakeAudioSource()
        val vm = newVm(
            recognizer = SpeechRecognizer { _, _ -> "午饭 25" },
            scope = this,
            audioSource = src,
        )
        vm.startNew(now)
        vm.onVoicePressStart()
        advanceUntilIdle()
        assertTrue(vm.voiceState.value is VoiceInputState.Recording)
        repeat(12) { src.onFrame!!(ShortArray(480) { 10_000 }) } // 按住 360ms

        vm.onVoicePressEnd()
        advanceUntilIdle()

        val d = vm.draft.value!!
        assertEquals("25.00", d.amountText)
        assertEquals(foodId, d.categoryId)
        assertEquals("午饭", d.note)
        assertEquals(ExpenseSource.VOICE, d.source)
        assertNull(vm.voiceError.value)
        assertNull(vm.errorMessage.value)
    }

    @Test
    fun permissionGrantedPromptsToHoldAgain() = runTest {
        val vm = newVm()
        vm.startNew(now)
        vm.onVoicePermissionGranted()
        assertEquals("已获得麦克风权限，请按住麦克风说话", vm.voiceError.value)
        assertNull(vm.errorMessage.value)
    }
}
