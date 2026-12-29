package com.jianji.ledger.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.data.CategoryOpResult
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.Expense
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** 分类管理列表行：内置/自建、当前自然月该分类的记录数（不含待分类）。 */
data class CategoryRow(
    val id: Long,
    val name: String,
    val colorHex: String,
    val builtin: Boolean,
    val monthCount: Int,
)

/**
 * 分类管理弹层的状态持有者。
 *
 * 约定（与 AddEditViewModel 一致）：
 * - [rename]、[create]、[deleteCustom] 与 [reorder] 通过 [blockingCall] 同步等待挂起仓库调用完成，
 *   返回时数据库已提交；成功后立即调用 [refreshRowsNow] 同步刷新 [rows]，
 *   因此调用方与测试在方法返回后即可观察到最新列表与顺序。
 * - 日常变化由 init 中 [combine] 收集分类与记录 Flow 自动更新 [rows]。
 */
class CategoryManageViewModel(
    private val categoryRepository: CategoryRepository,
    private val expenseRepository: ExpenseRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val todayProvider: () -> LocalDate = { LocalDate.now(zone) },
) : ViewModel() {

    private val _rows = MutableStateFlow<List<CategoryRow>>(emptyList())
    val rows: StateFlow<List<CategoryRow>> = _rows.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                categoryRepository.observeAll(),
                expenseRepository.observeAll(),
            ) { categories, expenses -> buildRows(categories, expenses) }
                .collect { _rows.value = it }
        }
    }

    /** 重命名分类：成功返回 null，失败返回仓库错误文案。 */
    fun rename(id: Long, name: String): String? =
        runCategoryOp { categoryRepository.rename(id, name) }

    /** 新增自建分类（由仓库排到最前）：成功返回 null，失败返回仓库错误文案。 */
    fun create(name: String, colorHex: String): String? =
        runCategoryOp { categoryRepository.createCustom(name, colorHex) }

    /** 删除自建分类（其下记录归入“其他”、相关规则删除）：成功返回 null，失败返回仓库错误文案。 */
    fun deleteCustom(id: Long): String? =
        runCategoryOp { categoryRepository.deleteCustom(id) }

    /**
     * 按新顺序持久化分类排序（拖动松手后调用）。
     * 同步等待仓库事务完成并刷新 [rows]，返回后即可立即观察到新顺序；非法列表由仓库忽略。
     */
    fun reorder(orderedIds: List<Long>) {
        try {
            blockingCall { categoryRepository.reorder(orderedIds) }
        } catch (e: Exception) {
            return
        }
        refreshRowsNow()
    }

    private fun runCategoryOp(call: suspend () -> CategoryOpResult): String? {
        val result = try {
            blockingCall { call() }
        } catch (e: Exception) {
            return e.message?.takeIf { it.isNotBlank() } ?: OPERATION_FAILED_MESSAGE
        }
        return when (result) {
            is CategoryOpResult.Success -> {
                refreshRowsNow()
                null
            }
            is CategoryOpResult.Error -> result.message
        }
    }

    private fun buildRows(categories: List<Category>, expenses: List<Expense>): List<CategoryRow> {
        val month = YearMonth.from(todayProvider())
        val counts = HashMap<Long, Int>()
        expenses.forEach { expense ->
            val categoryId = expense.categoryId ?: return@forEach
            if (DateTimeUtils.yearMonthOf(expense.occurredAt, zone) == month) {
                counts[categoryId] = (counts[categoryId] ?: 0) + 1
            }
        }
        return categories
            .sortedBy { it.sortOrder }
            .map { category ->
                CategoryRow(
                    id = category.id,
                    name = category.name,
                    colorHex = category.colorHex,
                    builtin = category.builtinKey != null,
                    monthCount = counts[category.id] ?: 0,
                )
            }
    }

    /** 写操作提交后同步重读分类与记录，保证方法返回时 [rows] 已是最新状态。 */
    private fun refreshRowsNow() {
        val fresh = runCatching {
            blockingCall {
                val categories = categoryRepository.observeAll().first()
                val expenses = expenseRepository.observeAll().first()
                buildRows(categories, expenses)
            }
        }.getOrNull() ?: return
        _rows.value = fresh
    }

    private fun <T> blockingCall(block: suspend () -> T): T =
        runBlocking { withContext(Dispatchers.IO) { block() } }

    private companion object {
        const val OPERATION_FAILED_MESSAGE = "操作失败，请重试"
    }
}
