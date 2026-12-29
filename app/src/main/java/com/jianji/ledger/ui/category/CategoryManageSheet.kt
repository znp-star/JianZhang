package com.jianji.ledger.ui.category

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jianji.ledger.ui.add.CategoryNameDialog
import com.jianji.ledger.ui.add.NewCategoryDialog
import com.jianji.ledger.ui.components.colorFromHex
import kotlin.math.roundToInt
import com.jianji.ledger.ui.theme.LocalThemePalette
import androidx.compose.ui.graphics.Color

private val ROW_HEIGHT = 60.dp
private val ROW_GAP = 6.dp
private val ROW_SLOT = ROW_HEIGHT + ROW_GAP

/** 拖动中的临时状态：记录开始拖动的分类、当时顺序、起始/目标索引与累计位移。 */
private data class DragState(
    val id: Long,
    val ids: List<Long>,
    val startIndex: Int,
    val targetIndex: Int,
    val offsetY: Float,
)

/**
 * 拖动插入排序：把 [from] 位置的元素取出并插入 [to] 位置，其余元素依次顺移。
 * 与 [com.jianji.ledger.data.CategoryRules.moveItem]（交换语义）不同，这里用于拖动排序。
 * 越界或原地移动时返回原列表。
 */
internal fun moveCategoryId(orderedIds: List<Long>, from: Int, to: Int): List<Long> {
    if (from !in orderedIds.indices || to !in orderedIds.indices || from == to) return orderedIds
    val result = orderedIds.toMutableList()
    val moved = result.removeAt(from)
    result.add(to, moved)
    return result
}

/**
 * 按固定行槽高度（行高 + 间距）把拖动位移换算为目标索引，结果限制在 0..itemCount-1。
 */
internal fun dragTargetIndex(startIndex: Int, offsetY: Float, rowSlotPx: Float, itemCount: Int): Int {
    if (itemCount <= 0) return startIndex
    if (rowSlotPx <= 0f) return startIndex.coerceIn(0, itemCount - 1)
    val delta = (offsetY / rowSlotPx).roundToInt()
    return (startIndex + delta).coerceIn(0, itemCount - 1)
}

/**
 * 分类管理底部弹层：
 * - 展示全部分类（默认显示 / 收进更多、内置 / 自建、本月笔数），支持重命名、新增自建、删除自建与拖拽排序
 * - 拖拽排序：按住左侧六点手柄拖动，按固定行高估算目标索引，行内仅做视觉偏移（不改变组合顺序，
 *   避免手势节点重建导致拖动中断）；松手后一次性调用 [CategoryManageViewModel.reorder] 持久化。
 *   手柄与删除按钮不在“点击改行”的可点击区域内，拖动期间不会误触重命名弹窗。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManageSheet(
    viewModel: CategoryManageViewModel,
    commonCategoryCount: Int,
    onDismiss: () -> Unit,
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val rowSlotPx = with(LocalDensity.current) { ROW_SLOT.toPx() }

    var dragState by remember { mutableStateOf<DragState?>(null) }
    var renameTarget by remember { mutableStateOf<CategoryRow?>(null) }
    var deleteTarget by remember { mutableStateOf<CategoryRow?>(null) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }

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
            // 标题栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "分类管理",
                        color = colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "点击分类改名 · 按住左侧手柄拖动排序 · 前 $commonCategoryCount 个默认显示",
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

            // 分类列表
            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "暂无分类",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 12.5.sp,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ROW_GAP),
                ) {
                    rows.forEachIndexed { index, row ->
                        key(row.id) {
                            val drag = dragState
                            val isDragging = drag?.id == row.id
                            // 拖动行跟随手指位移；其余行在起始与目标之间时反向让位，形成实时插入预览。
                            val translationY = when {
                                drag == null -> 0f
                                isDragging -> drag.offsetY
                                drag.startIndex < drag.targetIndex &&
                                    index in (drag.startIndex + 1)..drag.targetIndex -> -rowSlotPx
                                drag.startIndex > drag.targetIndex &&
                                    index in drag.targetIndex until drag.startIndex -> rowSlotPx
                                else -> 0f
                            }
                            CategoryManageRow(
                                row = row,
                                defaultVisible = index < commonCategoryCount,
                                isDragging = isDragging,
                                translationY = translationY,
                                dragModifier = Modifier.pointerInput(row.id, rows) {
                                    detectDragGestures(
                                        onDragStart = {
                                            val startIndex = rows.indexOfFirst { it.id == row.id }
                                            if (startIndex >= 0) {
                                                dragState = DragState(
                                                    id = row.id,
                                                    ids = rows.map { it.id },
                                                    startIndex = startIndex,
                                                    targetIndex = startIndex,
                                                    offsetY = 0f,
                                                )
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val current = dragState ?: return@detectDragGestures
                                            if (current.id != row.id) return@detectDragGestures
                                            val newOffset = current.offsetY + dragAmount.y
                                            val newTarget = dragTargetIndex(
                                                startIndex = current.startIndex,
                                                offsetY = newOffset,
                                                rowSlotPx = rowSlotPx,
                                                itemCount = current.ids.size,
                                            )
                                            dragState = current.copy(offsetY = newOffset, targetIndex = newTarget)
                                        },
                                        onDragEnd = {
                                            val current = dragState
                                            dragState = null
                                            if (current != null && current.id == row.id) {
                                                val newOrder = moveCategoryId(
                                                    orderedIds = current.ids,
                                                    from = current.startIndex,
                                                    to = current.targetIndex,
                                                )
                                                if (newOrder != current.ids) {
                                                    viewModel.reorder(newOrder)
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            if (dragState?.id == row.id) dragState = null
                                        },
                                    )
                                },
                                onRename = { renameTarget = row },
                                onDelete = { deleteTarget = row },
                            )
                        }
                    }
                }
            }

            // 新增自建分类
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showNewCategoryDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "＋ 新增自建分类",
                    color = colorScheme.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            // 说明文字
            Spacer(Modifier.height(12.dp))
            Text(
                text = "点击任意分类可重命名（内置与自建均可，最多 8 个字）。分类顺序决定「记一笔」默认显示哪些常用分类，" +
                    "可在 设置 → 记一笔常用分类 调整数量，其余收进“更多”。内置分类不可删除；“其他”不可删除。" +
                    "自建分类可删除，删除时其下记录归入“其他”，指向它的记忆规则一并删除。",
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 17.sp,
            )
        }
    }

    // 重命名弹窗
    renameTarget?.let { target ->
        CategoryNameDialog(
            title = "重命名分类",
            initialName = target.name,
            confirmLabel = "保存名称",
            onConfirm = { name -> viewModel.rename(target.id, name) },
            onDismiss = { renameTarget = null },
            subtitle = "最多 8 个字 · 历史记录与记忆规则自动跟随",
        )
    }

    // 删除自建分类确认
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "删除自建分类「${target.name}」？",
                    color = colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = {
                Text(
                    text = "该分类下的记录将归入“其他”，且不可恢复。",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val error = viewModel.deleteCustom(target.id)
                        deleteTarget = null
                        if (error != null) {
                            Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text(
                        text = "删除",
                        color = colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(
                        text = "取消",
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }

    // 新增自建分类弹窗（复用记一笔的新建分类弹窗，失败文案保留在弹窗内）
    if (showNewCategoryDialog) {
        NewCategoryDialog(
            onDismiss = { showNewCategoryDialog = false },
            onCreate = { name, colorHex -> viewModel.create(name, colorHex) },
        )
    }
}

@Composable
private fun CategoryManageRow(
    row: CategoryRow,
    defaultVisible: Boolean,
    isDragging: Boolean,
    translationY: Float,
    dragModifier: Modifier,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val rowShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer { this.translationY = translationY }
            .clip(rowShape)
            .background(
                if (isDragging) {
                    colorScheme.primaryContainer
                } else {
                    colorFromHex(palette.rowBackgroundHex)
                },
            )
            .border(
                width = if (isDragging) 1.5.dp else 1.dp,
                color = if (isDragging) colorScheme.primary else colorFromHex(palette.rowBorderHex),
                shape = rowShape,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧六点拖动手柄：仅手柄区域响应拖拽
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(34.dp)
                .then(dragModifier)
                .semantics { contentDescription = "拖动调整 ${row.name} 的顺序" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.DragHandle,
                contentDescription = null,
                tint = if (isDragging) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        // 中间可点击区域：点击打开重命名弹窗
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onRename)
                .padding(horizontal = 2.dp)
                .semantics { contentDescription = "重命名分类 ${row.name}" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colorFromHex(palette.iconNeutralBackgroundHex)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Label,
                    contentDescription = null,
                    tint = colorFromHex(palette.iconNeutralTintHex),
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = row.name,
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = " · ${row.monthCount} 笔",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RowTag(
                        text = if (defaultVisible) "默认显示" else "收进更多",
                        highlighted = defaultVisible,
                    )
                    RowTag(text = if (row.builtin) "内置" else "自建", highlighted = false)
                }
            }
        }

        // 行尾删除按钮：仅自建分类显示，且独立于行点击区域
        if (!row.builtin) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(36.dp)
                    .clickable(role = Role.Button, onClick = onDelete)
                    .semantics { contentDescription = "删除自建分类 ${row.name}" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Spacer(Modifier.width(6.dp))
        }
    }
}

@Composable
private fun RowTag(text: String, highlighted: Boolean) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (highlighted) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = if (highlighted) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
