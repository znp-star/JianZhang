package com.jianji.ledger.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.data.CategoryOpResult
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
) : ViewModel() {

    private val _draft = MutableStateFlow<ExpenseDraft?>(null)
    val draft: StateFlow<ExpenseDraft?> = _draft.asStateFlow()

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
        originalExpense = null
        _draft.value = ExpenseDraft(
            date = DateTimeUtils.localDateOf(now.toEpochMilli(), zone),
            source = ExpenseSource.MANUAL,
        )
    }

    /** 仅手动 / 语音记录可编辑；加载失败或来源不支持时 draft 保持为 null。 */
    fun startEdit(id: Long) {
        loadJob?.cancel()
        originalExpense = null
        _draft.value = null
        loadJob = viewModelScope.launch {
            val expense = runCatching { expenseRepository.getById(id) }.getOrNull() ?: return@launch
            if (expense.source != ExpenseSource.MANUAL && expense.source != ExpenseSource.VOICE) return@launch
            originalExpense = expense
            _draft.value = expenseToDraft(expense, zone)
        }
    }

    fun onAmountChange(value: String) {
        updateDraft { it.copy(amountText = sanitizeAmountInput(value)) }
    }

    fun onCategorySelect(categoryId: Long) {
        updateDraft { it.copy(categoryId = categoryId) }
    }

    fun onNoteChange(value: String) {
        updateDraft { it.copy(note = value) }
    }

    fun onDateSelect(date: LocalDate) {
        updateDraft { it.copy(date = date) }
    }

    /**
     * 校验并保存当前草稿。返回 null 表示成功；否则返回用户可见的错误文案。
     * 新增记录调用 [ExpenseRepository.addManual]（M1 只产生手动记录），编辑记录调用 [ExpenseRepository.update]；
     * 备注非空时记入常用备注。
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
    }
}
