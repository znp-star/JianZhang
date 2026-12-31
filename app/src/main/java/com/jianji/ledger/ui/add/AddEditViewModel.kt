package com.jianji.ledger.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.data.CategoryOpResult
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.NoopPendingNotifier
import com.jianji.ledger.data.PendingNotifier
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.domain.MoneyFormat
import com.jianji.ledger.voice.AndroidAudioRecorder
import com.jianji.ledger.voice.AudioSource
import com.jianji.ledger.voice.EnergyVadGate
import com.jianji.ledger.voice.NoopSpeechRecognizer
import com.jianji.ledger.voice.SpeechRecognizer
import com.jianji.ledger.voice.VoiceInputController
import com.jianji.ledger.voice.VoiceInputState
import com.jianji.ledger.voice.VoiceParseResult
import com.jianji.ledger.voice.VoiceParser
import com.jianji.ledger.voice.VoiceSaveOutcome
import com.jianji.ledger.voice.VoiceSaveUseCase
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * 记一笔 / 编辑记录弹层的状态持有者。
 *
 * 约定：需要同步返回结果的方法（[save]、[createCategory]）通过 [blockingCall] 等待挂起仓库调用完成，
 * 其余触发型操作在 [viewModelScope] 中执行。后续语音能力扩展时新增构造参数请一律提供默认值。
 */
class AddEditViewModel(
    private val expenseRepository: ExpenseRepository,
    private val categoryRepository: CategoryRepository,
    private val settingsRepository: SettingsRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    speechRecognizer: SpeechRecognizer = NoopSpeechRecognizer,
    ensureVoiceReady: suspend () -> Boolean = { true },
    parser: (String) -> VoiceParseResult? = { VoiceParser.parse(it) },
    voiceControllerScope: CoroutineScope? = null,
    voiceRecorderFactory: () -> AudioSource = { AndroidAudioRecorder() },
    voiceEndpointFactory: () -> EnergyVadGate = { EnergyVadGate() },
    pendingNotifier: PendingNotifier? = null,
) : ViewModel() {

    private val _draft = MutableStateFlow<ExpenseDraft?>(null)
    val draft: StateFlow<ExpenseDraft?> = _draft.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)

    /** 记一笔表单的可见错误（语音解析失败、权限拒绝等），由弹层统一展示。 */
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)

    /** 语音输入卡片内展示的错误文案。 */
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _voiceUiVisible = MutableStateFlow(false)

    /** 语音卡片仅在新记录时可见，编辑记录时隐藏。 */
    val voiceUiVisible: StateFlow<Boolean> = _voiceUiVisible.asStateFlow()

    private val _directSaveOutcome = MutableStateFlow<VoiceSaveOutcome?>(null)

    /** 语音直接入账成功后的结果；非空时由 AppRoot 关闭记一笔弹层、展示撤销 Snackbar。 */
    val directSaveOutcome: StateFlow<VoiceSaveOutcome?> = _directSaveOutcome.asStateFlow()

    private val voiceSaveUseCase: VoiceSaveUseCase = VoiceSaveUseCase(
        expenses = expenseRepository,
        categories = categoryRepository,
        notifier = pendingNotifier ?: NoopPendingNotifier,
        zone = zone,
    )

    private val voiceParser: (String) -> VoiceParseResult? = parser

    private val voiceController = VoiceInputController(
        recognizer = speechRecognizer,
        recorderFactory = voiceRecorderFactory,
        endpointFactory = voiceEndpointFactory,
        scope = voiceControllerScope ?: viewModelScope,
        ensureReady = ensureVoiceReady,
    ).apply {
        onParsed = { rawText -> onVoiceRecognized(rawText) }
        onError = { message -> onVoiceFailure(message) }
    }

    val voiceState: StateFlow<VoiceInputState> = voiceController.state

    val categories: StateFlow<List<Category>> = categoryRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val commonNotes: StateFlow<List<String>> = settingsRepository.settings
        .map { it.commonNotes }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val commonCategoryCount: StateFlow<Int> = settingsRepository.settings
        .map { it.commonCategoryCount }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings().commonCategoryCount)

    /** startEdit 加载到的原始记录，编辑保存时用于保留原记录的时分秒。 */
    private var originalExpense: Expense? = null
    private var loadJob: Job? = null

    fun startNew(now: Instant = Instant.now()) {
        loadJob?.cancel()
        voiceController.cancel()
        originalExpense = null
        clearErrors()
        _voiceUiVisible.value = true
        _draft.value = ExpenseDraft(
            date = DateTimeUtils.localDateOf(now.toEpochMilli(), zone),
            source = ExpenseSource.MANUAL,
        )
    }

    /** 仅手动 / 语音记录可编辑；加载失败或来源不支持时 draft 保持为 null。 */
    fun startEdit(id: Long) {
        loadJob?.cancel()
        voiceController.cancel()
        originalExpense = null
        clearErrors()
        _voiceUiVisible.value = false
        _draft.value = null
        loadJob = viewModelScope.launch {
            val expense = runCatching { expenseRepository.getById(id) }.getOrNull() ?: return@launch
            if (expense.source != ExpenseSource.MANUAL && expense.source != ExpenseSource.VOICE) return@launch
            originalExpense = expense
            _draft.value = expenseToDraft(expense, zone)
        }
    }

    fun onAmountChange(value: String) {
        clearErrors()
        updateDraft { it.copy(amountText = sanitizeAmountInput(value)) }
    }

    fun onCategorySelect(categoryId: Long) {
        clearErrors()
        updateDraft { it.copy(categoryId = categoryId) }
    }

    fun onNoteChange(value: String) {
        clearErrors()
        updateDraft { it.copy(note = value) }
    }

    fun onDateSelect(date: LocalDate) {
        clearErrors()
        updateDraft { it.copy(date = date) }
    }

    /** 点按语音卡片麦克风：仅新记录且表单存在时触发；每次新会话前清空旧的语音错误。 */
    fun onMicTap() {
        val current = _draft.value ?: return
        if (current.editingId != null || !_voiceUiVisible.value) return
        clearErrors()
        voiceController.onMicTap()
    }

    /** 按住麦克风：仅新记录且表单存在时开始录音；每次新会话前清空旧的语音错误。 */
    fun onVoicePressStart() {
        val current = _draft.value ?: return
        if (current.editingId != null || !_voiceUiVisible.value) return
        clearErrors()
        voiceController.pressStart()
    }

    /** 松开麦克风：结束录音并进入识别解析（按住过短会由控制器给出提示）。 */
    fun onVoicePressEnd() {
        voiceController.pressEnd()
    }

    /** 用户刚授予麦克风权限：按住手势已被系统弹窗打断，提示再次按住说话。 */
    fun onVoicePermissionGranted() {
        _voiceError.value = VOICE_PERMISSION_GRANTED_HINT
    }

    /** 用户拒绝麦克风权限时由弹层回调。 */
    fun onVoicePermissionDenied() {
        val message = VOICE_PERMISSION_MESSAGE
        _errorMessage.value = message
        _voiceError.value = message
    }

    /**
     * 语音识别原文处理：解析失败只提示重试、不改动已填内容。
     * 解析成功且设置开启“语音直接入账”时立即保存并写入 [directSaveOutcome]，不回填草稿；
     * 未开启时回填金额、匹配内置分类、保留已有备注（解析出备注时覆盖），来源记为语音。
     */
    fun onVoiceRecognized(rawText: String) {
        val current = _draft.value ?: return
        if (current.editingId != null) return
        val result = runCatching { voiceParser(rawText) }.getOrNull()
        if (result == null) {
            _errorMessage.value = PARSE_FAILED_MESSAGE
            _voiceError.value = null
            return
        }
        val directVoiceSave = runCatching {
            blockingCall { settingsRepository.settings.first().directVoiceSave }
        }.getOrDefault(false)
        if (directVoiceSave) {
            saveDirectly(result)
            return
        }
        val categoryId = result.categoryBuiltinKey?.let { key -> resolveCategoryId(key) }
        _draft.value = current.copy(
            amountText = MoneyFormat.formatCents(result.amountCents).replace(",", ""),
            categoryId = categoryId,
            note = result.note ?: current.note,
            source = ExpenseSource.VOICE,
        )
        clearErrors()
    }

    private fun saveDirectly(result: VoiceParseResult) {
        try {
            val outcome = blockingCall { voiceSaveUseCase.saveDirect(result, Instant.now()) }
            clearErrors()
            _directSaveOutcome.value = outcome
        } catch (e: Exception) {
            _errorMessage.value = SAVE_FAILED_MESSAGE
            _voiceError.value = null
        }
    }

    /** AppRoot 处理完 Snackbar 后清空直接入账结果。 */
    fun consumeDirectSaveOutcome() {
        _directSaveOutcome.value = null
    }

    /** 撤销最近一次语音直接入账：删除记录，若为待分类同时取消通知。失败时保留 outcome 并提示错误。 */
    fun undoDirectSave() {
        val outcome = _directSaveOutcome.value ?: return
        try {
            blockingCall { voiceSaveUseCase.undo(outcome) }
            _directSaveOutcome.value = null
        } catch (e: Exception) {
            _errorMessage.value = SAVE_FAILED_MESSAGE
        }
    }

    /** 停止并取消正在进行的语音输入（弹层关闭或离开组合时调用）。 */
    fun cancelVoice() {
        voiceController.cancel()
    }

    private fun onVoiceFailure(message: String) {
        _errorMessage.value = message
        _voiceError.value = message
    }

    private fun clearErrors() {
        _errorMessage.value = null
        _voiceError.value = null
    }

    private fun resolveCategoryId(builtinKey: String): Long? {
        categories.value.firstOrNull { it.builtinKey == builtinKey }?.let { return it.id }
        val loaded = runCatching {
            blockingCall { categoryRepository.observeAll().first() }
        }.getOrNull() ?: return null
        return loaded.firstOrNull { it.builtinKey == builtinKey }?.id
    }

    override fun onCleared() {
        voiceController.release()
        super.onCleared()
    }

    /**
     * 校验并保存当前草稿。返回 null 表示成功；否则返回用户可见的错误文案。
     * 新增记录：来源为语音时调用 [ExpenseRepository.addVoice]，否则调用 [ExpenseRepository.addManual]；
     * 编辑记录调用 [ExpenseRepository.update]（来源保持不变）；备注非空时记入常用备注。
     */
    fun save(now: Instant = Instant.now()): String? {
        val current = _draft.value ?: return "请先填写记录"
        val original = if (current.editingId != null) originalExpense else null
        return when (val validation = validateDraft(current, now, original, zone)) {
            is DraftValidation.Invalid -> validation.message
            is DraftValidation.Valid -> persist(current, validation.input)
        }
    }

    private fun persist(draft: ExpenseDraft, input: DraftInput): String? {
        val editingId = draft.editingId
        try {
            blockingCall {
                if (editingId != null) {
                    expenseRepository.update(
                        id = editingId,
                        amountCents = input.amountCents,
                        categoryId = input.categoryId,
                        occurredAt = input.occurredAt,
                        note = input.note,
                    )
                } else if (draft.source == ExpenseSource.VOICE) {
                    expenseRepository.addVoice(
                        amountCents = input.amountCents,
                        categoryId = input.categoryId,
                        occurredAt = input.occurredAt,
                        note = input.note,
                    )
                } else {
                    expenseRepository.addManual(
                        amountCents = input.amountCents,
                        categoryId = input.categoryId,
                        occurredAt = input.occurredAt,
                        note = input.note,
                    )
                }
            }
        } catch (e: IllegalArgumentException) {
            return e.message?.takeIf { it.isNotBlank() } ?: SAVE_FAILED_MESSAGE
        } catch (e: Exception) {
            return SAVE_FAILED_MESSAGE
        }
        // 记录已落库；常用备注记忆失败不应让用户误以为保存失败而重复提交。
        if (input.note != null) {
            runCatching { blockingCall { settingsRepository.rememberCommonNote(input.note) } }
        }
        return null
    }

    /** 新增自建分类：成功返回 null 并自动选中新分类（保留金额/备注/日期），失败返回错误文案。 */
    fun createCategory(name: String, colorHex: String): String? {
        val result = try {
            blockingCall { categoryRepository.createCustom(name, colorHex) }
        } catch (e: Exception) {
            return e.message?.takeIf { it.isNotBlank() } ?: CREATE_FAILED_MESSAGE
        }
        return when (result) {
            is CategoryOpResult.Success -> {
                result.id?.let { newId ->
                    _draft.value = _draft.value?.copy(categoryId = newId)
                }
                null
            }
            is CategoryOpResult.Error -> result.message
        }
    }

    /** 立即记忆一条常用备注（去空白后为空则忽略）。 */
    fun rememberCommonNote(text: String) {
        val note = text.trim()
        if (note.isEmpty()) return
        viewModelScope.launch { settingsRepository.rememberCommonNote(note) }
    }

    /** 按索引删除一条常用备注。 */
    fun deleteCommonNote(index: Int) {
        if (index !in commonNotes.value.indices) return
        viewModelScope.launch { settingsRepository.deleteCommonNote(index) }
    }

    private fun updateDraft(transform: (ExpenseDraft) -> ExpenseDraft) {
        _draft.value = _draft.value?.let(transform)
    }

    /**
     * 在 IO 调度器上执行挂起仓库调用并等待结果，使 [save] / [createCategory] 能同步返回错误文案。
     * Room 与 DataStore 的挂起方法本身会切到各自的后台调度器，这里避免占用主线程等待。
     */
    private fun <T> blockingCall(block: suspend () -> T): T =
        runBlocking { withContext(Dispatchers.IO) { block() } }

    private companion object {
        const val SAVE_FAILED_MESSAGE = "保存失败，请重试"
        const val CREATE_FAILED_MESSAGE = "新建分类失败，请重试"
        const val PARSE_FAILED_MESSAGE = "没拆出金额，请再说一次"
        const val VOICE_PERMISSION_MESSAGE = "需要麦克风权限才能语音记账"
    const val VOICE_PERMISSION_GRANTED_HINT = "已获得麦克风权限，请按住麦克风说话"
    }
}
