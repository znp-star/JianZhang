package com.jianji.ledger.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jianji.ledger.domain.CategorySpend
import com.jianji.ledger.domain.MoneyFormat
import com.jianji.ledger.domain.MonthSummary
import com.jianji.ledger.domain.TrendPeriod
import com.jianji.ledger.domain.TrendPoint
import com.jianji.ledger.domain.TrendSeries
import com.jianji.ledger.ui.components.ExpenseView
import com.jianji.ledger.ui.components.HomeFilter
import com.jianji.ledger.ui.components.RecordRow
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.theme.LocalThemePalette
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onSelectFilter: (HomeFilter) -> Unit,
    onOpenDateView: (YearMonth) -> Unit,
    onEdit: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val bounds by viewModel.monthBounds.collectAsStateWithLifecycle()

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
            StatsHeader(
                month = current.month,
                onOpenDateView = { onOpenDateView(current.month) },
            )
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
                    swipeDeleteEnabled = false,
                    onEdit = onEdit,
                    onDeleteRequest = {},
                    editEnabled = false,
                )
            }
        }
        item(key = "spending") {
            SpendingShareCard(
                summary = current.summary,
                onSelectSpend = { spend ->
                    val filter = spend.categoryId
                        ?.let { HomeFilter.Category(it) }
                        ?: HomeFilter.Pending
                    onSelectFilter(filter)
                },
            )
        }
        item(key = "trend") {
            TrendCard(
                trend = current.trend,
                onPeriodChange = viewModel::setPeriod,
            )
        }
    }
}

@Composable
private fun StatsHeader(
    month: YearMonth,
    onOpenDateView: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val isDark = colorScheme.background.luminance() < 0.5f
    val accentText = if (isDark) colorScheme.primary else colorFromHex(palette.primaryDeepHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "统计",
                color = colorScheme.onBackground,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${month.year}年${month.monthValue}月 · 日历、支出占比与消费趋势",
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
            )
        }
        TextButton(
            onClick = onOpenDateView,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(colorScheme.primaryContainer)
                .border(1.dp, colorScheme.primary.copy(alpha = 0.22f), RoundedCornerShape(999.dp)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = null,
                tint = accentText,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "日期视图",
                color = accentText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
internal fun StatsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalThemePalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = colorFromHex(palette.glassHex),
        border = BorderStroke(1.dp, colorFromHex(palette.glassLineHex)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            content = content,
        )
    }
}

/**
 * 月历卡：统计页与日期视图共用。
 * 7 列网格（周一为每周第一天），前导空白占位；选中日期实心主色，今天描边，热力背景随金额比例变化。
 */
@Composable
internal fun StatsCalendarCard(
    state: StatsUiState,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val month = state.month
    val maxDayTotal = state.calendarDays.maxOfOrNull { it.totalCents }?.coerceAtLeast(1) ?: 1
    val leadingBlanks = month.atDay(1).dayOfWeek.value - 1 // 周一=0 … 周日=6
    val totalCells = leadingBlanks + state.calendarDays.size
    val rowCount = (totalCells + 6) / 7

    StatsCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${month.year}年${month.monthValue}月",
                    color = colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "合计 ${MoneyFormat.formatYuan(state.monthTotalCents)} · ${state.activeDays} 天有支出",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CalendarNavButton(
                    icon = Icons.Outlined.ChevronLeft,
                    contentDescription = "上个月",
                    enabled = canGoPrevious,
                    onClick = onPrevious,
                )
                CalendarNavButton(
                    icon = Icons.Outlined.ChevronRight,
                    contentDescription = "下个月",
                    enabled = canGoNext,
                    onClick = onNext,
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                Text(
                    text = label,
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (row in 0 until rowCount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    for (column in 0..6) {
                        val cellIndex = row * 7 + column
                        val dayIndex = cellIndex - leadingBlanks
                        if (cellIndex < leadingBlanks || dayIndex !in state.calendarDays.indices) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            )
                        } else {
                            val day = state.calendarDays[dayIndex]
                            CalendarDayCell(
                                day = day,
                                maxDayTotal = maxDayTotal,
                                isSelected = day.date == state.selectedDate,
                                onClick = { onSelectDay(day.date) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(0.08f, 0.16f, 0.28f).forEach { alpha ->
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colorScheme.primary.copy(alpha = alpha)),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "色块越深，当天支出越多；金额已扣退款、含待分类",
                color = colorScheme.onSurfaceVariant,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CalendarNavButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(colorScheme.surfaceVariant)
            .border(1.dp, colorScheme.outlineVariant, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.3f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun CalendarDayCell(
    day: CalendarDay,
    maxDayTotal: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val primary = colorScheme.primary
    val heatAlpha = if (day.hasRecords) {
        val ratio = (day.totalCents.toFloat() / maxDayTotal.toFloat()).coerceIn(0f, 1f)
        if (day.totalCents > 0) 0.08f + 0.20f * ratio.pow(0.7f) else 0.06f
    } else {
        0f
    }
    val cellBackground = when {
        isSelected -> primary
        day.hasRecords -> primary.copy(alpha = heatAlpha)
        else -> Color.Transparent
    }
    val borderColor = when {
        isSelected -> Color.Transparent
        day.isToday -> primary
        day.hasRecords -> colorFromHex(LocalThemePalette.current.chipBorderHex)
        else -> Color.Transparent
    }
    val numberColor = when {
        isSelected -> colorScheme.onPrimary
        day.isToday -> primary
        day.hasRecords -> colorScheme.onSurface
        else -> colorScheme.onSurfaceVariant
    }
    val amountColor = when {
        isSelected -> colorScheme.onPrimary.copy(alpha = 0.9f)
        else -> colorScheme.onSurface.copy(alpha = 0.82f)
    }
    val description = buildString {
        append("${day.date.monthValue}月${day.date.dayOfMonth}日")
        if (day.hasRecords) {
            append("，支出 ${MoneyFormat.formatYuan(day.totalCents)}")
        } else {
            append("，无支出")
        }
    }

    Box(
        modifier = modifier
            .height(44.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .clip(shape)
                .background(cellBackground)
                .border(1.dp, borderColor, shape)
                .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = day.date.dayOfMonth.toString(),
                color = numberColor,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            if (day.hasRecords) {
                Text(
                    text = "¥" + formatCalendarAmount(day.totalCents),
                    color = amountColor,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 选中日期明细卡：统计页与日期视图共用。
 * 统计页只读：swipeDeleteEnabled = false 且 editEnabled = false（不可左滑、不可点击编辑）；
 * 日期视图两者都为 true（可点击编辑、可左滑删除）。
 */
@Composable
internal fun SelectedDayDetailCard(
    selectedDate: LocalDate,
    today: LocalDate?,
    views: List<ExpenseView>,
    dayTotalCents: Int,
    swipeDeleteEnabled: Boolean,
    onEdit: (Long) -> Unit,
    onDeleteRequest: (ExpenseView) -> Unit,
    editEnabled: Boolean = true,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatSelectedDateLabel(selectedDate, today),
                color = colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (views.isEmpty()) "无记录" else "${views.size} 笔",
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (views.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = MoneyFormat.formatYuan(dayTotalCents),
                color = colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    if (views.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "这一天没有支出记录",
                color = colorScheme.onSurfaceVariant,
                fontSize = 12.5.sp,
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            views.forEach { view ->
                RecordRow(
                    view = view,
                    swipeDeleteEnabled = swipeDeleteEnabled,
                    onClick = { onEdit(view.expense.id) },
                    onDelete = { onDeleteRequest(view) },
                    modifier = Modifier.fillMaxWidth(),
                    clickable = editEnabled,
                )
            }
        }
    }
}

internal fun formatSelectedDateLabel(date: LocalDate, today: LocalDate?): String {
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

@Composable
private fun SpendingShareCard(
    summary: MonthSummary,
    onSelectSpend: (CategorySpend) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val isDark = colorScheme.background.luminance() < 0.5f
    val accentText = if (isDark) colorScheme.primary else colorFromHex(palette.primaryDeepHex)
    val spends = summary.spends
    var expanded by remember(summary) { mutableStateOf(false) }

    StatsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "支出占比",
                color = colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${spends.size} 项",
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DonutChart(spends = spends, totalCents = summary.totalCents)
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                if (spends.isEmpty()) {
                    Text(
                        text = "这个月还没有支出记录",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                } else {
                    spends.take(4).forEach { spend ->
                        SpendLegendRow(
                            spend = spend,
                            totalCents = summary.totalCents,
                            onClick = { onSelectSpend(spend) },
                        )
                    }
                }
            }
        }
        if (spends.size > 4 && expanded) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                spends.forEach { spend ->
                    SpendBarRow(
                        spend = spend,
                        totalCents = summary.totalCents,
                        onClick = { onSelectSpend(spend) },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = colorScheme.outlineVariant)
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "点分类图例查看该分类明细",
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
            )
            if (spends.size > 4) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (expanded) "收起" else "展开全部",
                        color = accentText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Outlined.KeyboardArrowUp
                        } else {
                            Icons.Outlined.KeyboardArrowDown
                        },
                        contentDescription = null,
                        tint = accentText,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DonutChart(
    spends: List<CategorySpend>,
    totalCents: Int,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val trackColor = colorScheme.surfaceVariant
    val strokeWidth = 22.dp
    Box(
        modifier = modifier.size(110.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val topLeft = Offset(inset, inset)
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            if (spends.isEmpty() || totalCents <= 0) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
            } else {
                var startAngle = -90f
                spends.forEach { spend ->
                    val sweep = spend.amountCents.toFloat() / totalCents.toFloat() * 360f
                    drawArc(
                        color = colorFromHex(spend.colorHex),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                    startAngle += sweep
                }
            }
        }
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(colorFromHex(palette.donutHoleHex))
                .border(1.dp, colorScheme.outlineVariant, CircleShape),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = spends.size.toString(),
                color = colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = "项支出",
                color = colorScheme.onSurfaceVariant,
                fontSize = 9.5.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SpendLegendRow(
    spend: CategorySpend,
    totalCents: Int,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val pct = if (totalCents > 0) spend.amountCents.toDouble() / totalCents.toDouble() * 100.0 else 0.0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(colorFromHex(spend.colorHex)),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = spend.name,
            color = colorScheme.onSurface,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = MoneyFormat.formatYuan(spend.amountCents),
            color = colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = String.format(Locale.US, "%.1f%%", pct),
            color = colorScheme.onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 40.dp),
        )
    }
}

@Composable
private fun SpendBarRow(
    spend: CategorySpend,
    totalCents: Int,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val color = colorFromHex(spend.colorHex)
    val fraction = if (totalCents > 0) {
        (spend.amountCents.toFloat() / totalCents.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.width(72.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = spend.name,
                color = colorScheme.onSurface,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(7.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(color),
            )
        }
        Spacer(Modifier.width(9.dp))
        Text(
            text = String.format(Locale.US, "%.1f%%", fraction * 100f),
            color = colorScheme.onSurface.copy(alpha = 0.8f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(46.dp),
        )
    }
}

@Composable
private fun TrendCard(
    trend: TrendSeries,
    onPeriodChange: (TrendPeriod) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var selectedIndex by remember(trend) { mutableStateOf<Int?>(null) }
    val points = trend.points
    val extremes = computeExtremeIndices(points)
    val maxIndex = extremes.first
    val minIndex = extremes.second
    val maxPoint = points.getOrNull(maxIndex)
    val minPoint = points.getOrNull(minIndex)

    StatsCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "消费趋势",
                color = colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = trend.subtitle,
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            TrendPeriodSwitch(
                selected = trend.period,
                onSelect = {
                    selectedIndex = null
                    onPeriodChange(it)
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        TrendChart(
            trend = trend,
            maxIndex = maxIndex,
            minIndex = minIndex,
            selectedIndex = selectedIndex,
            onToggleIndex = { index ->
                selectedIndex = if (selectedIndex == index) null else index
            },
        )
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.7f))
        Spacer(Modifier.height(9.dp))
        if (maxPoint != null && minPoint != null) {
            val summary = buildAnnotatedString {
                append("最高 ")
                withStyle(SpanStyle(color = colorScheme.onSurface, fontWeight = FontWeight.SemiBold)) {
                    append(maxPoint.name)
                }
                append(" ")
                withStyle(SpanStyle(color = colorScheme.onSurface, fontWeight = FontWeight.ExtraBold)) {
                    append(MoneyFormat.formatYuan(maxPoint.amountCents))
                }
                append(" · 最低 ")
                withStyle(SpanStyle(color = colorScheme.onSurface, fontWeight = FontWeight.SemiBold)) {
                    append(minPoint.name)
                }
                append(" ")
                withStyle(SpanStyle(color = colorScheme.onSurface, fontWeight = FontWeight.ExtraBold)) {
                    append(MoneyFormat.formatYuan(minPoint.amountCents))
                }
                append(" · 点圆点看金额")
            }
            Text(
                text = summary,
                color = colorScheme.onSurfaceVariant,
                fontSize = 10.8.sp,
                lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun TrendPeriodSwitch(
    selected: TrendPeriod,
    onSelect: (TrendPeriod) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val options = listOf(
        TrendPeriod.WEEK to "周",
        TrendPeriod.MONTH to "月",
        TrendPeriod.YEAR to "年",
    )
    val containerShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(containerShape)
            .background(colorScheme.surfaceVariant)
            .border(1.dp, colorScheme.outlineVariant, containerShape)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (period, label) ->
            val isSelected = period == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) colorScheme.primary else Color.Transparent)
                    .clickable(role = Role.Button) { onSelect(period) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun TrendChart(
    trend: TrendSeries,
    maxIndex: Int,
    minIndex: Int,
    selectedIndex: Int?,
    onToggleIndex: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val points = trend.points
    val primary = colorScheme.primary
    val surface = colorScheme.surface
    val outlineVariant = colorScheme.outlineVariant
    val onSurface = colorScheme.onSurface
    val onSurfaceVariant = colorScheme.onSurfaceVariant
    val amber = colorFromHex(palette.amberHex)
    val isDark = colorScheme.background.luminance() < 0.5f
    val deepPrimary = if (isDark) primary else colorFromHex(palette.primaryDeepHex)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var chartSize by remember { mutableStateOf(IntSize.Zero) }

    val padLeft = with(density) { 36.dp.toPx() }
    val padRight = with(density) { 14.dp.toPx() }
    val padTop = with(density) { 32.dp.toPx() }
    val padBottom = with(density) { 24.dp.toPx() }
    val width = chartSize.width.toFloat()
    val height = chartSize.height.toFloat()
    val plotLeft = padLeft
    val plotRight = (width - padRight).coerceAtLeast(plotLeft + 1f)
    val plotTop = padTop
    val plotBottom = (height - padBottom).coerceAtLeast(plotTop + 1f)
    val plotWidth = plotRight - plotLeft
    val plotHeight = plotBottom - plotTop
    val maxAmount = points.maxOfOrNull { it.amountCents } ?: 0
    val yMax = niceTrendMaxCents(maxAmount)
    val yMaxFloat = yMax.coerceAtLeast(1L).toFloat()
    val xs = points.indices.map { index ->
        if (points.size <= 1) plotLeft + plotWidth / 2f else plotLeft + plotWidth * index / (points.size - 1)
    }
    val ys = points.map { point ->
        plotBottom - (point.amountCents.toFloat() / yMaxFloat) * plotHeight
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(196.dp)
            .onSizeChanged { chartSize = it },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(points, chartSize, selectedIndex) {
                    detectTapGestures { tap ->
                        if (points.isEmpty()) return@detectTapGestures
                        val hitRadius = 24.dp.toPx()
                        var bestIndex = -1
                        var bestDistance = Float.MAX_VALUE
                        points.indices.forEach { index ->
                            val dx = xs[index] - tap.x
                            val dy = ys[index] - tap.y
                            val distance = dx * dx + dy * dy
                            if (distance < bestDistance) {
                                bestDistance = distance
                                bestIndex = index
                            }
                        }
                        if (bestIndex >= 0 && bestDistance <= hitRadius * hitRadius) {
                            onToggleIndex(bestIndex)
                        }
                    }
                },
        ) {
            if (points.isEmpty() || width <= 0f || height <= 0f) return@Canvas

            // 3 条水平参考线（0 / 一半 / 最大值）与纵轴刻度
            val tickStyle = TextStyle(fontSize = 9.sp, color = onSurfaceVariant)
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
            listOf(0L, yMax / 2, yMax).forEachIndexed { index, tick ->
                val gy = plotBottom - (tick.toFloat() / yMaxFloat) * plotHeight
                drawLine(
                    color = outlineVariant,
                    start = Offset(plotLeft, gy),
                    end = Offset(plotRight, gy),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (index == 0) null else dash,
                )
                val tickText = if (tick == 0L) "0" else formatTrendMoney(tick)
                val tickLayout = textMeasurer.measure(tickText, tickStyle, maxLines = 1, softWrap = false)
                drawText(
                    textLayoutResult = tickLayout,
                    topLeft = Offset(
                        plotLeft - 4.dp.toPx() - tickLayout.size.width,
                        gy - tickLayout.size.height / 2f,
                    ),
                )
            }

            // 平滑折线与渐变面积
            val linePath = Path()
            val areaPath = Path()
            linePath.moveTo(xs[0], ys[0])
            for (i in 0 until points.size - 1) {
                val p0x = if (i == 0) xs[i] else xs[i - 1]
                val p0y = if (i == 0) ys[i] else ys[i - 1]
                val p1x = xs[i]
                val p1y = ys[i]
                val p2x = xs[i + 1]
                val p2y = ys[i + 1]
                val p3x = if (i + 2 <= points.size - 1) xs[i + 2] else p2x
                val p3y = if (i + 2 <= points.size - 1) ys[i + 2] else p2y
                val cp1x = p1x + (p2x - p0x) / 6f
                val cp1y = p1y + (p2y - p0y) / 6f
                val cp2x = p2x - (p3x - p1x) / 6f
                val cp2y = p2y - (p3y - p1y) / 6f
                linePath.cubicTo(cp1x, cp1y, cp2x, cp2y, p2x, p2y)
            }
            areaPath.addPath(linePath)
            areaPath.lineTo(xs.last(), plotBottom)
            areaPath.lineTo(xs.first(), plotBottom)
            areaPath.close()
            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(primary.copy(alpha = 0.24f), primary.copy(alpha = 0f)),
                    startY = plotTop,
                    endY = plotBottom,
                ),
            )
            drawPath(
                path = linePath,
                color = primary,
                style = Stroke(
                    width = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            // 横轴标签
            val xLabelStyle = TextStyle(fontSize = 9.5.sp, color = onSurfaceVariant)
            points.forEachIndexed { index, point ->
                val labelLayout = textMeasurer.measure(point.label, xLabelStyle, maxLines = 1, softWrap = false)
                val lx = (xs[index] - labelLayout.size.width / 2f)
                    .coerceIn(0f, (width - labelLayout.size.width).coerceAtLeast(0f))
                drawText(
                    textLayoutResult = labelLayout,
                    topLeft = Offset(lx, height - labelLayout.size.height - 4.dp.toPx()),
                )
            }

            // 圆点与最高/最低短金额标注
            val tagBaseStyle = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold)
            points.forEachIndexed { index, point ->
                val isMax = index == maxIndex
                val isMin = index == minIndex
                val isSelected = index == selectedIndex
                val pointColor = when {
                    isMax -> amber
                    isMin -> deepPrimary
                    else -> primary
                }
                val center = Offset(xs[index], ys[index])
                val radius = when {
                    isSelected -> 5.5.dp.toPx()
                    isMax || isMin -> 5.dp.toPx()
                    else -> 4.dp.toPx()
                }
                drawCircle(color = surface, radius = radius, center = center)
                drawCircle(
                    color = pointColor,
                    radius = radius,
                    center = center,
                    style = Stroke(width = if (isSelected) 3.dp.toPx() else 2.2.dp.toPx()),
                )
                if ((isMax || isMin) && !isSelected) {
                    val tag = (if (isMax) "最高 " else "最低 ") + formatTrendMoney(point.amountCents.toLong())
                    val tagLayout = textMeasurer.measure(
                        tag,
                        tagBaseStyle.copy(color = pointColor),
                        maxLines = 1,
                        softWrap = false,
                    )
                    val tx = (xs[index] - tagLayout.size.width / 2f)
                        .coerceIn(0f, (width - tagLayout.size.width).coerceAtLeast(0f))
                    val ty = (ys[index] - 11.dp.toPx() - tagLayout.size.height)
                        .coerceAtLeast(2.dp.toPx())
                    drawText(
                        textLayoutResult = tagLayout,
                        topLeft = Offset(tx, ty),
                    )
                }
            }
        }

        // 点击圆点后的精确金额气泡
        val selected = selectedIndex
        if (selected != null && selected in points.indices && chartSize.width > 0) {
            val bubbleText = MoneyFormat.formatYuan(points[selected].amountCents)
            val estimatedWidth = with(density) { (bubbleText.length * 6.5f + 20f).dp.toPx() }
            val minBx = with(density) { plotLeft - 10.dp.toPx() }
            val maxBx = with(density) { (width - padRight - estimatedWidth + 10.dp.toPx()).coerceAtLeast(minBx) }
            val bx = (xs[selected] - estimatedWidth / 2f).coerceIn(minBx, maxBx)
            val by = with(density) { (ys[selected] - 42.dp.toPx()).coerceAtLeast(2.dp.toPx()) }
            Box(
                modifier = Modifier
                    .offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                    .clip(RoundedCornerShape(8.dp))
                    .background(colorScheme.inverseSurface)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = bubbleText,
                    color = colorScheme.inverseOnSurface,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** 最高/最低点下标；所有点相等（含全为 0）且不止一个点时，最低点取另一个点。 */
private fun computeExtremeIndices(points: List<TrendPoint>): Pair<Int, Int> {
    if (points.isEmpty()) return 0 to 0
    var maxIndex = 0
    var minIndex = 0
    points.forEachIndexed { index, point ->
        if (point.amountCents > points[maxIndex].amountCents) maxIndex = index
        if (point.amountCents < points[minIndex].amountCents) minIndex = index
    }
    if (maxIndex == minIndex && points.size > 1) {
        minIndex = if (maxIndex == 0) 1 else 0
    }
    return maxIndex to minIndex
}

/** 趋势纵轴上限（分），对应原型 niceTrendMax 的取整档位。 */
private fun niceTrendMaxCents(maxCents: Int): Long {
    val value = maxCents.coerceAtLeast(0).toLong()
    return when {
        value <= 10_000L -> maxOf(2_000L, ((value + 1_999L) / 2_000L) * 2_000L)
        value <= 100_000L -> ((value + 19_999L) / 20_000L) * 20_000L
        value <= 1_000_000L -> ((value + 99_999L) / 100_000L) * 100_000L
        value <= 10_000_000L -> ((value + 999_999L) / 1_000_000L) * 1_000_000L
        else -> ((value + 4_999_999L) / 5_000_000L) * 5_000_000L
    }
}
