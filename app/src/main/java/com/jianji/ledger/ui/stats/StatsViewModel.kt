package com.jianji.ledger.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.TrendPeriod
import com.jianji.ledger.ui.home.monthBounds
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

/**
 * 统计页与日期视图共享的状态持有者。
 * 月份范围复用 [monthBounds]：上限为当前月，下限为最早记录月份。
 */
class StatsViewModel(
    private val expenseRepository: ExpenseRepository,
    categoryRepository: CategoryRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    todayProvider: () -> LocalDate = { LocalDate.now(zone) },
) : ViewModel() {

    private val todayFlow = MutableStateFlow(todayProvider())
    private val selectedMonth = MutableStateFlow(YearMonth.from(todayFlow.value))

    /** null 表示未手动选日期，由 [buildStatsUiState] 自动回落（今天 / 最后有记录日期 / 当月 1 号）。 */
    private val selectedDate = MutableStateFlow<LocalDate?>(null)
    private val trendPeriod = MutableStateFlow(TrendPeriod.MONTH)

    private val _monthBounds =
        MutableStateFlow(YearMonth.from(todayFlow.value)..YearMonth.from(todayFlow.value))
    val monthBounds: StateFlow<ClosedRange<YearMonth>> = _monthBounds.asStateFlow()

    private var latestExpenses: List<Expense> = emptyList()

    private val viewState = combine(selectedMonth, selectedDate, trendPeriod) { month, date, period ->
        Triple(month, date, period)
    }

    val uiState: StateFlow<StatsUiState?> = combine(
        expenseRepository.observeAll(),
        categoryRepository.observeAll(),
        todayFlow,
        viewState,
    ) { expenses, categories, today, (month, date, period) ->
        latestExpenses = expenses
        _monthBounds.value = monthBounds(expenses, YearMonth.from(today), zone)
        buildStatsUiState(
            expenses = expenses,
            categories = categories,
            month = month,
            selectedDate = date ?: today,
            period = period,
            today = today,
            zone = zone,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun previousMonth() {
        val target = selectedMonth.value.minusMonths(1)
        if (target >= currentBounds().start) {
            selectedMonth.value = target
            selectedDate.value = null
        }
    }

    fun nextMonth() {
        val target = selectedMonth.value.plusMonths(1)
        if (target <= currentBounds().endInclusive) {
            selectedMonth.value = target
            selectedDate.value = null
        }
    }

    fun selectDay(date: LocalDate) {
        if (YearMonth.from(date) == selectedMonth.value) {
            selectedDate.value = date
        }
    }

    fun setPeriod(period: TrendPeriod) {
        trendPeriod.value = period
    }

    /**
     * 切到指定月份（日期视图进入时调用）。上限不超过当前月；
     * 同月不重置已选日期，跨月时清空所选日期让默认日期生效。
     */
    fun jumpToMonth(month: YearMonth) {
        val capped = minOf(month, YearMonth.from(todayFlow.value))
        if (selectedMonth.value != capped) {
            selectedMonth.value = capped
            selectedDate.value = null
        }
    }

    /** 仅日期视图使用：删除记录后由仓库 Flow 自动刷新状态。 */
    fun deleteExpense(id: Long) {
        viewModelScope.launch { expenseRepository.delete(id) }
    }

    private fun currentBounds(): ClosedRange<YearMonth> =
        monthBounds(latestExpenses, YearMonth.from(todayFlow.value), zone)
}
