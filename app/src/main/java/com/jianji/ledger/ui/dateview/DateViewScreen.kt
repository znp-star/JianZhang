package com.jianji.ledger.ui.dateview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jianji.ledger.domain.MoneyFormat
import com.jianji.ledger.ui.components.ExpenseView
import com.jianji.ledger.ui.stats.SelectedDayDetailCard
import com.jianji.ledger.ui.stats.StatsCalendarCard
import com.jianji.ledger.ui.stats.StatsCard
import com.jianji.ledger.ui.stats.StatsViewModel
import java.time.YearMonth
import androidx.compose.foundation.border
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.theme.LocalThemePalette

/**
 * 独立日期视图：复用统计页月历卡与选中日期明细，但当天明细支持左滑删除（删除前二次确认）。
 * 与统计页共享同一个 [StatsViewModel]。
 */
@Composable
fun DateViewScreen(
    month: YearMonth,
    viewModel: StatsViewModel,
    onClose: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val bounds by viewModel.monthBounds.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<ExpenseView?>(null) }

    LaunchedEffect(month) {
        viewModel.jumpToMonth(month)
    }
    BackHandler { onClose() }

    val current = state
    if (current == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val today = current.calendarDays.firstOrNull { it.isToday }?.date
    val selectedDayTotal = current.calendarDays.firstOrNull { it.date == current.selectedDate }?.totalCents ?: 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") {
            DateViewHeader(onClose = onClose)
        }
        item(key = "calendar") {
            StatsCalendarCard(
                state = current,
                canGoPrevious = current.month > bounds.start,
                canGoNext = current.month < bounds.endInclusive,
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
                onSelectDay = viewModel::selectDay,
            )
        }
        item(key = "selected_day") {
            StatsCard {
                SelectedDayDetailCard(
                    selectedDate = current.selectedDate,
                    today = today,
                    views = current.selectedViews,
                    dayTotalCents = selectedDayTotal,
                    swipeDeleteEnabled = true,
                    onEdit = onEdit,
                    onDeleteRequest = { pendingDelete = it },
                )
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("删除这笔记录？") },
            text = {
                Text(
                    "${target.title} · ${MoneyFormat.formatYuan(target.expense.amountCents)}，删除后不可恢复。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.expense.id
                        pendingDelete = null
                        viewModel.deleteExpense(id)
                    },
                ) {
                    Text(
                        text = "删除",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun DateViewHeader(onClose: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    Row(
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colorFromHex(palette.glassHex))
                .border(1.dp, colorFromHex(palette.glassLineHex), CircleShape)
                .clickable(role = Role.Button, onClick = onClose)
                .semantics { contentDescription = "返回统计" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = null,
                tint = colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "日期视图",
                color = colorScheme.onBackground,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "按天查看支出，点日期看当天明细",
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
            )
        }
    }
}
