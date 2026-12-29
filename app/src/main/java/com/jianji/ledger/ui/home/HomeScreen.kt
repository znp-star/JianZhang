package com.jianji.ledger.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.MoneyFormat
import com.jianji.ledger.ui.components.ExpenseView
import com.jianji.ledger.ui.components.HomeFilter
import com.jianji.ledger.ui.components.RecordRow
import com.jianji.ledger.ui.components.UNTITLED_EXPENSE_TITLE
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.theme.LocalThemePalette
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    searchEnabled: Boolean,
    onSearch: () -> Unit,
    onAdd: () -> Unit,
    onOpenStats: () -> Unit,
    onEdit: (Long) -> Unit,
    onPickPending: () -> Unit,
    onClearFilter: () -> Unit = { viewModel.setFilter(HomeFilter.All) },
) {
    // onAdd 由 AppRoot 底部导航栏的“记一笔”触发，本页不直接使用。
    val data by viewModel.uiState.collectAsStateWithLifecycle()
    val bounds by viewModel.monthBounds.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<ExpenseView?>(null) }

    val current = data
    if (current == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val today = remember { LocalDate.now() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "topbar") {
            HomeTopBar(searchEnabled = searchEnabled, onSearch = onSearch)
        }
        item(key = "hero") {
            HeroCard(
                month = current.month,
                data = current,
                canGoPrevious = bounds?.let { current.month > it.start } ?: false,
                canGoNext = bounds?.let { current.month < it.endInclusive } ?: false,
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
                onOpenStats = onOpenStats,
            )
        }
        if (current.pending.isNotEmpty()) {
            item(key = "pending") {
                PendingBanner(
                    pending = current.pending,
                    pendingCents = current.summary.pendingCents,
                    onPickPending = onPickPending,
                )
            }
        }
        item(key = "details") {
            DetailCard(
                data = current,
                categories = categories,
                today = today,
                onOpenStats = onOpenStats,
                onEdit = onEdit,
                onDeleteRequest = { pendingDelete = it },
                onClearFilter = onClearFilter,
            )
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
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
private fun HomeTopBar(
    searchEnabled: Boolean,
    onSearch: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "¥",
                color = colorScheme.onPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Spacer(Modifier.width(9.dp))
        Text(
            text = "简账",
            color = colorScheme.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.2.sp,
        )
        Spacer(Modifier.weight(1f))
        if (searchEnabled) {
            Surface(
                shape = CircleShape,
                color = colorFromHex(palette.glassHex),
                border = BorderStroke(1.dp, colorFromHex(palette.glassLineHex)),
            ) {
                IconButton(
                    onClick = onSearch,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "搜索账单",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    month: YearMonth,
    data: HomeViewData,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenStats: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colorFromHex(palette.glassHex))
            .border(1.dp, colorFromHex(palette.glassLineHex), shape)
            .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "本月总支出",
                color = colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MonthArrowButton(
                    icon = Icons.Outlined.ChevronLeft,
                    contentDescription = "上个月",
                    enabled = canGoPrevious,
                    onClick = onPrevious,
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colorFromHex(palette.chipBackgroundHex))
                        .border(1.dp, colorFromHex(palette.chipBorderHex), RoundedCornerShape(999.dp))
                        .clickable(role = Role.Button, onClick = onOpenStats)
                        .padding(start = 10.dp, end = 9.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "${month.year}年${month.monthValue}月",
                        color = colorScheme.onSurface,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                }
                MonthArrowButton(
                    icon = Icons.Outlined.ChevronRight,
                    contentDescription = "下个月",
                    enabled = canGoNext,
                    onClick = onNext,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "¥",
                color = colorScheme.onSurfaceVariant,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = MoneyFormat.formatYuan(data.summary.totalCents).removePrefix("¥").removePrefix("￥"),
                color = colorScheme.onSurface,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height(4.dp))
        val subtitle = if (data.summary.pendingCents > 0) {
            "含待分类 ${MoneyFormat.formatYuan(data.summary.pendingCents)} · 只统计本月支出"
        } else {
            "只统计本月支出记录"
        }
        Text(
            text = subtitle,
            color = colorScheme.onSurfaceVariant,
            fontSize = 11.5.sp,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HeroChip(
                label = "支出笔数",
                value = "${data.totalCount} 笔",
                modifier = Modifier.weight(1f),
            )
            HeroChip(
                label = "有支出天数",
                value = "${data.activeDays} 天",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HeroChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(colorFromHex(palette.chipBackgroundHex))
            .border(1.dp, colorFromHex(palette.chipBorderHex), shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            color = colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun MonthArrowButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(colorFromHex(palette.chipBackgroundHex))
            .border(1.dp, colorFromHex(palette.chipBorderHex), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.32f),
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun PendingBanner(
    pending: List<Expense>,
    pendingCents: Int,
    onPickPending: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val isDark = colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape(22.dp)
    val iconTint = if (isDark) colorFromHex(palette.amberHex) else Color(0xFFC4870F)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colorFromHex(palette.glassHex))
            .border(1.dp, colorFromHex(palette.glassLineHex), shape)
            .padding(start = 13.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colorFromHex(palette.amberSoftHex)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${pending.size} 笔待分类 · ${MoneyFormat.formatYuan(pendingCents)}",
                color = colorScheme.onSurface,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = pending.joinToString("、") { it.note?.takeIf(String::isNotBlank) ?: UNTITLED_EXPENSE_TITLE },
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(colorScheme.primary)
                .clickable(role = Role.Button, onClick = onPickPending)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            Text(
                text = "去分类",
                color = colorScheme.onPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DetailCard(
    data: HomeViewData,
    categories: List<Category>,
    today: LocalDate,
    onOpenStats: () -> Unit,
    onEdit: (Long) -> Unit,
    onDeleteRequest: (ExpenseView) -> Unit,
    onClearFilter: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val isDark = colorScheme.background.luminance() < 0.5f
    val accentText = if (isDark) colorScheme.primary else colorFromHex(palette.primaryDeepHex)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colorFromHex(palette.glassHex),
        border = BorderStroke(1.dp, colorFromHex(palette.glassLineHex)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (data.filter == HomeFilter.All) {
                        Text(
                            text = "明细 ${data.totalCount} 笔",
                            color = colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    } else {
                        Text(
                            text = "明细",
                            color = colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        FilterChip(
                            filter = data.filter,
                            categories = categories,
                            onClear = onClearFilter,
                            accentText = accentText,
                        )
                    }
                }
                Text(
                    text = "统计 ›",
                    color = accentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onOpenStats)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            if (data.groups.isEmpty()) {
                EmptyDetail(
                    filterActive = data.filter != HomeFilter.All,
                    onClearFilter = onClearFilter,
                )
            } else {
                data.groups.forEachIndexed { index, group ->
                    if (index > 0) Spacer(Modifier.height(10.dp))
                    DayGroup(
                        group = group,
                        today = today,
                        onEdit = onEdit,
                        onDeleteRequest = onDeleteRequest,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    filter: HomeFilter,
    categories: List<Category>,
    onClear: () -> Unit,
    accentText: Color = MaterialTheme.colorScheme.primary,
) {
    val colorScheme = MaterialTheme.colorScheme
    val label = when (filter) {
        HomeFilter.All -> ""
        HomeFilter.Pending -> "待分类"
        is HomeFilter.Category -> categories.firstOrNull { it.id == filter.categoryId }?.name ?: "未知分类"
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colorScheme.primaryContainer)
            .border(1.dp, colorScheme.primary.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
            .padding(start = 9.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "仅看：$label",
            color = accentText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClear)
                .semantics { contentDescription = "清除筛选" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                tint = accentText,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun EmptyDetail(
    filterActive: Boolean,
    onClearFilter: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val accentText = if (colorScheme.background.luminance() < 0.5f) {
        colorScheme.primary
    } else {
        colorFromHex(palette.primaryDeepHex)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 26.dp, bottom = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colorFromHex(palette.iconNeutralBackgroundHex)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.AccountBalanceWallet,
                contentDescription = null,
                tint = colorFromHex(palette.iconNeutralTintHex),
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (filterActive) "这个分类还没有记录" else "这个月还没有记录",
            color = colorScheme.onSurfaceVariant,
            fontSize = 12.5.sp,
        )
        if (filterActive) {
            Spacer(Modifier.height(2.dp))
            TextButton(onClick = onClearFilter) {
                Text(
                    text = "清除筛选",
                    color = accentText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun DayGroup(
    group: ExpenseDayGroup,
    today: LocalDate,
    onEdit: (Long) -> Unit,
    onDeleteRequest: (ExpenseView) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatDayLabel(group.date, today),
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = MoneyFormat.formatYuan(group.subtotalCents),
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            group.items.forEach { item ->
                RecordRow(
                    view = item,
                    swipeDeleteEnabled = true,
                    onClick = { onEdit(item.expense.id) },
                    onDelete = { onDeleteRequest(item) },
                )
            }
        }
    }
}

private fun formatDayLabel(date: LocalDate, today: LocalDate): String {
    val weekday = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
    val prefix = if (date == today) "今天 · " else ""
    return "$prefix${date.monthValue}月${date.dayOfMonth}日 · $weekday"
}
