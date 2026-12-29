package com.jianji.ledger.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.domain.searchExpenses
import com.jianji.ledger.ui.components.ExpenseView
import com.jianji.ledger.ui.components.toExpenseView
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String,
    val results: List<ExpenseView>,
    val hasSearched: Boolean,
)

/**
 * 账单搜索状态：查询 trim 后为空视为未搜索；否则用 [searchExpenses] 检索全部账本，
 * 并复用 [toExpenseView] 映射为与首页一致的展示模型（待分类名称/颜色、未填写备注标题）。
 */
class SearchViewModel(
    private val expenseRepository: ExpenseRepository,
    categoryRepository: CategoryRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    private val query = MutableStateFlow("")

    val uiState: StateFlow<SearchUiState> = combine(
        expenseRepository.observeAll(),
        categoryRepository.observeAll(),
        query,
    ) { expenses, categories, rawQuery ->
        if (rawQuery.isBlank()) {
            SearchUiState(query = rawQuery, results = emptyList(), hasSearched = false)
        } else {
            val categoryById = categories.associateBy { it.id }
            val results = searchExpenses(expenses, categories, rawQuery, zone)
                .map { expense -> toExpenseView(expense, categoryById) }
            SearchUiState(query = rawQuery, results = results, hasSearched = true)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SearchUiState(query = "", results = emptyList(), hasSearched = false),
    )

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun clearQuery() {
        query.value = ""
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch { expenseRepository.delete(id) }
    }
}
