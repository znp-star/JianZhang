package com.jianji.ledger.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.ui.components.HomeFilter
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(
    private val expenseRepository: ExpenseRepository,
    categoryRepository: CategoryRepository,
    settingsRepository: SettingsRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    todayProvider: () -> LocalDate = { LocalDate.now(zone) },
) : ViewModel() {

    private val todayMonth = MutableStateFlow(YearMonth.from(todayProvider()))
    private val selectedMonth = MutableStateFlow(todayMonth.value)
    private val filterState = MutableStateFlow<HomeFilter>(HomeFilter.All)

    private val _monthBounds =
        MutableStateFlow<ClosedRange<YearMonth>>(todayMonth.value..todayMonth.value)
    val monthBounds: StateFlow<ClosedRange<YearMonth>> = _monthBounds.asStateFlow()

    val categories: StateFlow<List<Category>> = categoryRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var latestExpenses: List<Expense> = emptyList()

    private val monthAndFilter = combine(selectedMonth, filterState) { month, filter ->
        month to filter
    }

    val uiState: StateFlow<HomeViewData?> = combine(
        expenseRepository.observeAll(),
        categoryRepository.observeAll(),
        settingsRepository.settings,
        todayMonth,
        monthAndFilter,
    ) { expenses, categories, _, today, (month, filter) ->
        latestExpenses = expenses
        _monthBounds.value = monthBounds(expenses, today, zone)
        buildHomeViewData(expenses, categories, month, filter, zone)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun previousMonth() {
        val target = selectedMonth.value.minusMonths(1)
        if (target >= currentBounds().start) {
            selectedMonth.value = target
            filterState.value = HomeFilter.All
        }
    }

    fun nextMonth() {
        val target = selectedMonth.value.plusMonths(1)
        if (target <= currentBounds().endInclusive) {
            selectedMonth.value = target
            filterState.value = HomeFilter.All
        }
    }

    fun setFilter(filter: HomeFilter) {
        filterState.value = filter
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch { expenseRepository.delete(id) }
    }

    private fun currentBounds(): ClosedRange<YearMonth> =
        monthBounds(latestExpenses, todayMonth.value, zone)
}
