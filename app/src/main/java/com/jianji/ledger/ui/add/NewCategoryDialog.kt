package com.jianji.ledger.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jianji.ledger.data.CategoryRules
import com.jianji.ledger.ui.components.colorFromHex

/**
 * 新建分类弹窗（记一笔 / 编辑记录与后续分类管理共用样式）：
 * - 名称单行、最多 [CategoryRules.MAX_NAME_LENGTH] 个字
 * - 颜色从 [CategoryRules.CUSTOM_COLORS] 九色中选择
 * - [onCreate] 返回错误文案时保留弹窗并显示在输入框下方；返回 null 表示成功并关闭弹窗
 */
@Composable
fun NewCategoryDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, colorHex: String) -> String?,
) {
    val colorScheme = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(CategoryRules.CUSTOM_COLORS.first()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "新建分类",
                color = colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                val fieldShape = RoundedCornerShape(11.dp)
                BasicTextField(
                    value = name,
                    onValueChange = { value ->
                        if (value.length <= CategoryRules.MAX_NAME_LENGTH) {
                            name = value
                            errorMessage = null
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .semantics { contentDescription = "分类名称" },
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(fieldShape)
                                .background(colorScheme.surfaceVariant)
                                .border(1.dp, colorScheme.outlineVariant, fieldShape)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (name.isEmpty()) {
                                Text(
                                    text = "分类名称（最多 8 个字）",
                                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    fontSize = 13.sp,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                if (errorMessage != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = errorMessage!!,
                        color = colorScheme.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "颜色",
                    color = colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryRules.CUSTOM_COLORS.chunked(5).forEach { rowColors ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowColors.forEach { hex ->
                                val selected = hex == selectedColor
                                val index = CategoryRules.CUSTOM_COLORS.indexOf(hex)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = 2.dp,
                                            color = if (selected) colorScheme.primary else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .selectable(
                                            selected = selected,
                                            role = Role.RadioButton,
                                            onClick = {
                                                selectedColor = hex
                                                errorMessage = null
                                            },
                                        )
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(colorFromHex(hex))
                                        .semantics { contentDescription = "颜色 ${index + 1}" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val error = onCreate(name, selectedColor)
                    if (error == null) {
                        onDismiss()
                    } else {
                        errorMessage = error
                    }
                },
            ) {
                Text(
                    text = "创建并选中",
                    color = colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "取消",
                    color = colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

/**
 * 通用分类改名弹窗（分类管理重命名等场景复用）：
 * - 标题 [title]，可选说明 [subtitle]，输入框初始值 [initialName]，最多 [CategoryRules.MAX_NAME_LENGTH] 个字
 * - 确认按钮文案 [confirmLabel]；点击调用 [onConfirm]，返回错误文案时保留弹窗并显示在输入框下方，
 *   返回 null 表示成功并关闭弹窗
 */
@Composable
fun CategoryNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> String?,
    onDismiss: () -> Unit,
    subtitle: String? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    var name by remember(initialName) { mutableStateOf(initialName) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = title,
                color = colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                val fieldShape = RoundedCornerShape(11.dp)
                BasicTextField(
                    value = name,
                    onValueChange = { value ->
                        if (value.length <= CategoryRules.MAX_NAME_LENGTH) {
                            name = value
                            errorMessage = null
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .semantics { contentDescription = "分类名称" },
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(fieldShape)
                                .background(colorScheme.surfaceVariant)
                                .border(1.dp, colorScheme.outlineVariant, fieldShape)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (name.isEmpty()) {
                                Text(
                                    text = "分类名称（最多 8 个字）",
                                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    fontSize = 13.sp,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                if (errorMessage != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = errorMessage!!,
                        color = colorScheme.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val error = onConfirm(name)
                    if (error == null) {
                        onDismiss()
                    } else {
                        errorMessage = error
                    }
                },
            ) {
                Text(
                    text = confirmLabel,
                    color = colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "取消",
                    color = colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
