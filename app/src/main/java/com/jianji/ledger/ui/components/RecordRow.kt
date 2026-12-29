package com.jianji.ledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jianji.ledger.domain.MoneyFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * 单条记录行：分类色块图标 + 标题 + “分类名 · HH:mm”（可选日期）+ 右对齐金额。
 * 通过 [SwipeDeleteContainer] 支持左滑删除；[swipeDeleteEnabled]=false 时不可左滑且不渲染删除节点。
 */
@Composable
fun RecordRow(
    view: ExpenseView,
    swipeDeleteEnabled: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isPending = view.expense.categoryId == null
    val isDark = colorScheme.background.luminance() < 0.5f
    val rowShape = RoundedCornerShape(12.dp)
    val categoryColor = colorFromHex(view.categoryColorHex)
    val swipeState = LocalSwipeDeleteState.current

    val rowBackground = when {
        isPending && isDark -> Color(0x26F59E0B)
        isPending -> Color(0xFFFEF3D9)
        else -> colorScheme.surface
    }
    val rowBorder = when {
        isPending -> Color(0x59F59E0B)
        else -> colorScheme.outlineVariant
    }

    val localTime = Instant.ofEpochMilli(view.expense.occurredAt).atZone(ZoneId.systemDefault())
    val metaText = buildAnnotatedString {
        withStyle(SpanStyle(color = categoryColor, fontWeight = FontWeight.Bold)) {
            append(view.categoryName)
        }
        append(" · ")
        append(String.format(Locale.US, "%02d:%02d", localTime.hour, localTime.minute))
        if (showDate) {
            append(" · ")
            append("${localTime.monthValue}月${localTime.dayOfMonth}日")
        }
    }

    SwipeDeleteContainer(
        enabled = swipeDeleteEnabled,
        onDelete = onDelete,
        modifier = modifier.testTag("record_row_${view.expense.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(rowShape)
                .background(rowBackground)
                .border(1.dp, rowBorder, rowShape)
                .clickable(role = Role.Button) {
                    val state = swipeState
                    if (state == null || (!state.isOpen && !state.dragging && !state.suppressClick)) {
                        onClick()
                    }
                }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(categoryColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                    contentDescription = null,
                    tint = categoryColor,
                    modifier = Modifier.size(17.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = view.title,
                    color = colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaText,
                    fontSize = 10.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = MoneyFormat.formatYuan(view.expense.amountCents),
                color = colorScheme.onSurface,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.End,
            )
        }
    }
}
