package com.jianji.ledger.ui.add

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.DateTimeUtils
import com.jianji.ledger.domain.TxnType
import com.jianji.ledger.ui.components.ChineseDatePickerDialog
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.voice.VoiceInputCard
import java.time.format.DateTimeFormatter
import com.jianji.ledger.ui.theme.LocalThemePalette
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.defaultMinSize

private val DATE_LABEL_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd")

/**
 * 记一笔 / 编辑记录底部弹层。
 * 标题、副标题、金额、分类网格（常用 + 更多 + 新建）、常用备注、备注、日期（只到天）、来源标签与保存按钮。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AddEditSheet(
    viewModel: AddEditViewModel,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val draftState by viewModel.draft.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val voiceUiVisible by viewModel.voiceUiVisible.collectAsStateWithLifecycle()
    val viewModelErrorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 离开组合（弹层关闭/切页）时立即停止录音并释放 AudioRecord。
    DisposableEffect(Unit) {
        onDispose { viewModel.cancelVoice() }
    }
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.onVoicePermissionGranted() else viewModel.onVoicePermissionDenied()
    }
    val hasAudioPermission = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }
    // 长按录音：按下开始、松开结束；未授权时先申请权限（系统弹窗会打断本次按压）。
    val onVoiceMicPressStart: () -> Unit = {
        if (hasAudioPermission()) {
            viewModel.onVoicePressStart()
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    val onVoiceMicPressEnd: () -> Unit = { viewModel.onVoicePressEnd() }
    // 无障碍双击的点击切换兜底。
    val onVoiceMicClick: () -> Unit = {
        if (hasAudioPermission()) {
            viewModel.onMicTap()
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val draft = draftState ?: return
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val commonNotes by viewModel.commonNotes.collectAsStateWithLifecycle()
    val commonCategoryCount by viewModel.commonCategoryCount.collectAsStateWithLifecycle()

    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isEditing = draft.editingId != null
    var expanded by remember(draft.editingId) { mutableStateOf(false) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val visibleCount = minOf(commonCategoryCount, categories.size).coerceAtLeast(0)
    val hiddenCount = (categories.size - commonCategoryCount).coerceAtLeast(0)
    val shownCategories = if (expanded) categories else categories.take(visibleCount)

    // 编辑的记录如果属于被收进“更多”的分类，自动展开，保证当前分类可见。
    LaunchedEffect(draft.editingId, categories.size) {
        if (draft.editingId != null) {
            val index = categories.indexOfFirst { it.id == draft.categoryId }
            if (index >= visibleCount) expanded = true
        }
    }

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
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        ) {
            // 标题栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isEditing) "编辑记录" else "记一笔",
                        color = colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    if (isEditing) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "修改后保存",
                            color = colorScheme.onSurfaceVariant,
                            fontSize = 11.5.sp,
                        )
                    }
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

            // 金额输入
            var amountFocused by remember { mutableStateOf(false) }
            val amountShape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(amountShape)
                    .background(if (amountFocused) colorScheme.surface else colorScheme.surfaceVariant)
                    .border(
                        width = 1.5.dp,
                        color = if (amountFocused) colorScheme.primary else colorScheme.outlineVariant,
                        shape = amountShape,
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "¥",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.amountText.isEmpty()) {
                        Text(
                            text = "0.00",
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    BasicTextField(
                        value = draft.amountText,
                        onValueChange = { value ->
                            viewModel.onAmountChange(value)
                            errorMessage = null
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = colorScheme.onSurface,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        cursorBrush = SolidColor(colorScheme.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { amountFocused = it.isFocused }
                            .semantics { contentDescription = "金额" },
                    )
                }
            }

            // 分类标题行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "分类",
                    color = colorScheme.onSurface,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "＋ 新建",
                        color = colorScheme.primary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { showNewCategoryDialog = true }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                    if (hiddenCount > 0) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { expanded = !expanded }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (expanded) "收起" else "更多 $hiddenCount 个",
                                color = colorScheme.primary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                imageVector = if (expanded) {
                                    Icons.Outlined.KeyboardArrowUp
                                } else {
                                    Icons.Outlined.KeyboardArrowDown
                                },
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            // 分类网格
            CategoryPickerGrid(
                categories = shownCategories,
                selectedId = draft.categoryId,
                onSelect = { category ->
                    viewModel.onCategorySelect(category.id)
                    errorMessage = null
                },
            )

            // 常用备注
            if (commonNotes.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "常用备注",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .padding(end = 2.dp),
                    )
                    commonNotes.forEachIndexed { index, note ->
                        val selected = draft.note == note
                        val chipShape = RoundedCornerShape(8.dp)
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 52.dp, minHeight = 26.dp)
                                .clip(chipShape)
                                .background(
                                    if (selected) colorScheme.primaryContainer else colorScheme.surface,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colorScheme.primary else colorScheme.outlineVariant,
                                    shape = chipShape,
                                )
                                .combinedClickable(
                                    onClick = {
                                        viewModel.onNoteChange(note)
                                        errorMessage = null
                                    },
                                    onLongClick = {
                                        viewModel.deleteCommonNote(index)
                                        Toast.makeText(
                                            context,
                                            "已删除常用备注「$note」",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                )
                                .padding(horizontal = 12.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = note,
                                color = if (selected) {
                                    colorScheme.onPrimaryContainer
                                } else {
                                    colorScheme.onSurface
                                },
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // 备注输入
            Spacer(Modifier.height(4.dp))
            var noteFocused by remember { mutableStateOf(false) }
            val noteShape = RoundedCornerShape(11.dp)
            BasicTextField(
                value = draft.note,
                onValueChange = { value ->
                    viewModel.onNoteChange(value)
                    errorMessage = null
                },
                singleLine = true,
                textStyle = TextStyle(
                    color = colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .onFocusChanged { noteFocused = it.isFocused }
                    .semantics { contentDescription = "备注" },
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(noteShape)
                            .background(if (noteFocused) colorScheme.surface else colorScheme.surfaceVariant)
                            .border(
                                width = 1.dp,
                                color = if (noteFocused) colorScheme.primary else colorScheme.outlineVariant,
                                shape = noteShape,
                            )
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (draft.note.isEmpty()) {
                            Text(
                                text = "备注（选填）",
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                fontSize = 13.sp,
                            )
                        }
                        innerTextField()
                    }
                },
            )

            // 日期（只到天）
            Text(
                text = "日期",
                color = colorScheme.onSurface,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
            )
            val dateShape = RoundedCornerShape(11.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(dateShape)
                    .background(colorScheme.surfaceVariant)
                    .border(1.dp, colorScheme.outlineVariant, dateShape)
                    .clickable(role = Role.Button) { showDatePicker = true }
                    .semantics { contentDescription = "修改日期" }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = draft.date.format(DATE_LABEL_FORMATTER),
                    color = colorScheme.onSurface,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }

            // 语音输入卡片：仅新记录显示，编辑记录时隐藏
            if (!isEditing && voiceUiVisible) {
                Spacer(Modifier.height(8.dp))
                VoiceInputCard(
                    state = voiceState,
                    onMicPressStart = onVoiceMicPressStart,
                    onMicPressEnd = onVoiceMicPressEnd,
                    onMicClick = onVoiceMicClick,
                    errorText = voiceError,
                )
            }

            // 编辑时的来源 / 类型标签
            if (isEditing) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoTag(text = draft.source.label)
                    InfoTag(text = TxnType.PAYMENT.label)
                }
            }

            // 错误提示（语音错误已在卡片内展示同一文案时不重复显示）
            val displayedError = errorMessage ?: viewModelErrorMessage?.takeIf { it != voiceError }
            if (displayedError != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = displayedError,
                    color = colorScheme.error,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // 保存
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val error = viewModel.save()
                    if (error == null) {
                        errorMessage = null
                        onSaved()
                    } else {
                        errorMessage = error
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isEditing) "保存修改" else "保存",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    if (showDatePicker) {
        ChineseDatePickerDialog(
            initialDate = draft.date,
            onDismiss = { showDatePicker = false },
            onConfirm = { date ->
                viewModel.onDateSelect(date)
                errorMessage = null
                showDatePicker = false
            },
        )
    }

    if (showNewCategoryDialog) {
        NewCategoryDialog(
            onDismiss = { showNewCategoryDialog = false },
            onCreate = { name, colorHex ->
                val error = viewModel.createCategory(name, colorHex)
                if (error == null) {
                    // 新分类排在最前，收起“更多”也能看到并保持选中。
                    expanded = false
                    errorMessage = null
                }
                error
            },
        )
    }
}

/** 三列分类选择网格，记一笔弹层与待分类选择弹层共用。 */
@Composable
internal fun CategoryPickerGrid(
    categories: List<Category>,
    selectedId: Long?,
    onSelect: (Category) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        categories.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rowItems.forEach { category ->
                    CategoryPill(
                        category = category,
                        selected = category.id == selectedId,
                        onClick = { onSelect(category) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CategoryPill(
    category: Category,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val shape = RoundedCornerShape(13.dp)
    val isDark = colorScheme.background.luminance() < 0.5f
    val accentText = if (isDark) colorScheme.primary else colorFromHex(palette.primaryDeepHex)
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(if (selected) colorScheme.primaryContainer else colorFromHex(palette.surfaceVariantHex))
            .border(
                width = 1.5.dp,
                color = if (selected) colorScheme.primary else Color.Transparent,
                shape = shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 原型 v0.4：分类胶囊里的图标统一中性蓝灰，选中后为主色实底。
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (selected) colorScheme.primary else colorFromHex(palette.iconNeutralBackgroundHex),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = if (selected) colorScheme.onPrimary else colorFromHex(palette.iconNeutralTintHex),
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = category.name,
            color = if (selected) accentText else colorFromHex(palette.inkSecondaryHex),
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun categoryIcon(category: Category): ImageVector = when (category.builtinKey) {
    "food" -> Icons.Outlined.Restaurant
    "transport" -> Icons.Outlined.DirectionsBus
    "shopping" -> Icons.Outlined.ShoppingBag
    "daily" -> Icons.Outlined.CleaningServices
    "housing" -> Icons.Outlined.Home
    "entertainment" -> Icons.Outlined.SportsEsports
    "medical" -> Icons.Outlined.LocalHospital
    "social" -> Icons.Outlined.CardGiftcard
    "other" -> Icons.Outlined.MoreHoriz
    else -> Icons.AutoMirrored.Outlined.Label
}

@Composable
private fun InfoTag(text: String) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colorScheme.surfaceVariant)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = colorScheme.onSurfaceVariant,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
