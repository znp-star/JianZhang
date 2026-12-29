package com.jianji.ledger.ui.pending

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.PendingNotifier
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.MoneyFormat
import com.jianji.ledger.ui.add.CategoryPickerGrid
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.components.toExpenseView
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.jianji.ledger.ui.theme.LocalThemePalette
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color

/**
 * 待分类弹层的状态持有者：只读取待分类记录与分类列表，分配时只更新该记录的分类，不写任何记忆规则。
 * [focusId] 对应的记录排在最前并高亮，用于从待分类通知进入时快速定位。
 */
class PendingPickerViewModel(
    private val expenseRepository: ExpenseRepository,
    categoryRepository: CategoryRepository,
    private val notifier: PendingNotifier? = null,
    focusId: Long? = null,
) : ViewModel() {

    private val _focusId = MutableStateFlow(focusId)
    val focusId: StateFlow<Long?> = _focusId.asStateFlow()

    val pending: StateFlow<List<Expense>> =
        combine(expenseRepository.observeAll(), _focusId) { expenses, focus ->
            expenses
                .filter { it.categoryId == null }
                .sortedWith(
                    compareByDescending<Expense> { focus != null && it.id == focus }
                        .thenByDescending { it.occurredAt },
                )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categories: StateFlow<List<Category>> = categoryRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setFocusId(expenseId: Long?) {
        _focusId.value = expenseId
    }

    fun assign(expenseId: Long, categoryId: Long) {
        viewModelScope.launch {
            // 分类可能在弹层打开期间被删除；失败时保持原状态，不崩溃。
            val result = runCatching { expenseRepository.assignCategory(expenseId, categoryId) }
            if (result.isSuccess) {
                runCatching { notifier?.cancelPending(expenseId) }
            }
        }
    }
}

/**
 * 待分类选择底部弹层：逐条展示待分类记录（标题 / 日期 / 金额）与分类网格，点击分类即归到该笔记录。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingPickerSheet(
    viewModel: PendingPickerViewModel,
    onDismiss: () -> Unit,
    onEdit: (Long) -> Unit,
) {
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val focusId by viewModel.focusId.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val zone = remember { ZoneId.systemDefault() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorFromHex(palette.sheetBackgroundHex),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "给这笔选分类",
                        color = colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "选完只归到这笔记录，不写记忆规则",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant)
                        .border(1.dp, colorScheme.outlineVariant, CircleShape)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { contentDescription = "关闭" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            if (pending.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "没有待分类的记录",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 12.5.sp,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    pending.forEach { expense ->
                        PendingRecordCard(
                            expense = expense,
                            categories = categories,
                            zone = zone,
                            highlighted = focusId != null && expense.id == focusId,
                            onEdit = { onEdit(expense.id) },
                            onAssign = { categoryId -> viewModel.assign(expense.id, categoryId) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "稍后再说",
                    color = colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun PendingRecordCard(
    expense: Expense,
    categories: List<Category>,
    zone: ZoneId,
    highlighted: Boolean,
    onEdit: () -> Unit,
    onAssign: (Long) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val isDark = colorScheme.background.luminance() < 0.5f
    val view = remember(expense, categories) { toExpenseView(expense, categories) }
    val date = remember(expense.occurredAt, zone) { DateTimeUtils.localDateOf(expense.occurredAt, zone) }
    val pendingColor = if (isDark) colorFromHex(palette.amberHex) else Color(0xFFC4870F)
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                if (highlighted) colorScheme.primaryContainer else colorFromHex(palette.rowBackgroundHex),
            )
            .border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = if (highlighted) colorScheme.primary else colorFromHex(palette.rowBorderHex),
                shape = cardShape,
            )
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onEdit)
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorFromHex(palette.amberSoftHex)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                    contentDescription = null,
                    tint = pendingColor,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = view.title,
                    color = colorScheme.onSurface,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${date.monthValue}月${date.dayOfMonth}日 · ${view.categoryName}",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = MoneyFormat.formatYuan(expense.amountCents),
                color = colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "编辑记录",
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(9.dp))
        CategoryPickerGrid(
            categories = categories,
            selectedId = null,
            onSelect = { category -> onAssign(category.id) },
        )
    }
}
