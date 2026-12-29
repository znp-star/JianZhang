package com.jianji.ledger.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jianji.ledger.data.backup.RestoreResult
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.theme.LocalThemePalette
import com.jianji.ledger.ui.theme.ThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置页：外观（明暗模式与四套预设主题）、记账偏好、分类管理入口、
 * CSV/JSON 导出与恢复（SAF + 恢复前确认）、隐私说明入口与“关于与更新”。
 * 不显示自动记账/记忆管理行；更新相关的联网操作仅在用户手动检查或开启自动检查时触发。
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    updateViewModel: UpdateViewModel,
    appVersionName: String = "1.0.0",
    onOpenCategoryManage: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val categoryCount by viewModel.categoryCount.collectAsStateWithLifecycle()
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingRestoreRaw by remember { mutableStateOf<String?>(null) }

    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // 开启“语音直接入账”时申请通知权限；用户拒绝也照常开启设置，只是不发送待分类系统通知。
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }
    val onDirectVoiceSaveChange: (Boolean) -> Unit = { enabled ->
        viewModel.setDirectVoiceSave(enabled)
        if (enabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    // 导出 CSV：系统文件选择器创建文档后写入 UTF-8 文本。
    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val csv = viewModel.buildCsv()
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("无法打开导出文件")
                        output.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    }
                }
                showMessage(if (result.isSuccess) "已导出 CSV" else "导出失败")
            }
        }
    }

    // 备份 JSON：记录、分类与设置，不含调试日志。
    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val json = viewModel.buildBackup(appVersionName)
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: error("无法打开备份文件")
                        output.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    }
                }
                showMessage(if (result.isSuccess) "已备份 JSON" else "备份失败")
            }
        }
    }

    // 恢复 JSON：先读取文本，弹出覆盖确认框后再校验并整库恢复。
    val restoreImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: error("无法打开备份文件")
                        input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    }
                }.getOrNull()
                if (raw == null) {
                    showMessage("恢复失败：无法读取备份文件")
                } else {
                    pendingRestoreRaw = raw
                }
            }
        }
    }

    pendingRestoreRaw?.let { raw ->
        AlertDialog(
            onDismissRequest = { pendingRestoreRaw = null },
            containerColor = colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "恢复 JSON 备份？",
                    color = colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = {
                Text(
                    text = "将使用备份整库覆盖当前账本，且不可撤销。建议先导出当前备份。校验失败时会保留原数据。",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestoreRaw = null
                        scope.launch {
                            val result = runCatching {
                                withContext(Dispatchers.IO) { viewModel.restoreBackup(raw) }
                            }.getOrElse { error ->
                                RestoreResult.Error(
                                    error.message?.takeIf { it.isNotBlank() } ?: "数据写入异常",
                                )
                            }
                            val message = when (result) {
                                RestoreResult.Success -> "已从备份恢复"
                                is RestoreResult.Error -> {
                                    val detail = result.message
                                    if (detail.startsWith("恢复失败")) detail else "恢复失败：$detail"
                                }
                            }
                            showMessage(message)
                        }
                    },
                ) {
                    Text(
                        text = "覆盖恢复",
                        color = colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreRaw = null }) {
                    Text(
                        text = "取消",
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "me") {
                MeCard()
            }
            item(key = "appearance") {
                SettingsGroup("外观") {
                    AppearanceSection(
                        themeSetting = settings.themeSetting,
                        themePreset = settings.themePreset,
                        fontSize = settings.fontSize,
                        onThemeSetting = viewModel::setThemeSetting,
                        onThemePreset = viewModel::setThemePreset,
                        onFontSize = viewModel::setFontSize,
                    )
                }
            }
            item(key = "bookkeeping") {
                SettingsGroup("记账") {
                    BookkeepingCard(
                        settings = settings,
                        categoryCount = categoryCount,
                        commonCategoryOptions = viewModel.commonCategoryOptions(categoryCount),
                        onCommonCategoryCountChange = viewModel::setCommonCategoryCount,
                        onSearchEnabledChange = viewModel::setSearchEnabled,
                        onOpenCategoryManage = onOpenCategoryManage,
                        onDirectVoiceSaveChange = onDirectVoiceSaveChange,
                    )
                }
            }
            item(key = "data") {
                SettingsGroup("数据") {
                    DataCard(
                        onExportCsv = { csvExportLauncher.launch("jianzhang.csv") },
                        onBackupJson = { backupExportLauncher.launch("jianzhang_backup.json") },
                        onRestoreJson = {
                            restoreImportLauncher.launch(
                                arrayOf("application/json", "text/plain", "*/*"),
                            )
                        },
                    )
                }
            }
            item(key = "privacy") {
                PrivacyCard(onOpenPrivacy = onOpenPrivacy)
            }
            item(key = "about") {
                UpdateSection(
                    autoCheckUpdate = settings.autoCheckUpdate,
                    currentVersion = appVersionName,
                    onAutoCheckUpdateChange = { viewModel.setAutoCheckUpdate(it) },
                    onCheckForUpdate = { updateViewModel.checkForUpdate() },
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun SettingsGroup(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
        content()
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    borderColor: Color = colorFromHex(LocalThemePalette.current.glassLineHex),
    content: @Composable () -> Unit,
) {
    val palette = LocalThemePalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colorFromHex(palette.glassHex),
        border = BorderStroke(1.dp, borderColor),
        content = content,
    )
}

@Composable
private fun MeCard() {
    val colorScheme = MaterialTheme.colorScheme
    SettingsCard(shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "¥",
                        color = colorScheme.onPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "简账",
                        color = colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "只记支出 · 数据只存在这台手机",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BadgeChip(Icons.Outlined.Shield, "账本本地存储")
                BadgeChip(Icons.Filled.Check, "本地存储")
                BadgeChip(Icons.Outlined.Mic, "离线语音")
            }
        }
    }
}

@Composable
private fun BadgeChip(icon: ImageVector, label: String) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                color = colorScheme.onSurfaceVariant,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RowIcon(
    icon: ImageVector,
    highlighted: Boolean = false,
    amber: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val background = when {
        amber -> colorFromHex(palette.amberSoftHex)
        highlighted -> colorScheme.primaryContainer
        else -> colorFromHex(palette.iconNeutralBackgroundHex)
    }
    val tint = when {
        amber -> colorFromHex(palette.amberInkHex)
        highlighted -> colorScheme.primary
        else -> colorFromHex(palette.iconNeutralTintHex)
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun AppearanceSection(
    themeSetting: ThemeSetting,
    themePreset: ThemePreset,
    fontSize: FontSizeSetting,
    onThemeSetting: (ThemeSetting) -> Unit,
    onThemePreset: (ThemePreset) -> Unit,
    onFontSize: (FontSizeSetting) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val darkTheme = when (themeSetting) {
        ThemeSetting.LIGHT -> false
        ThemeSetting.DARK -> true
        ThemeSetting.SYSTEM -> isSystemInDarkTheme()
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 外观模式：三张等宽大卡（原型 v0.4）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val modes = listOf(
                Triple(ThemeSetting.LIGHT, "浅色", Icons.Outlined.LightMode),
                Triple(ThemeSetting.DARK, "深色", Icons.Outlined.DarkMode),
                Triple(ThemeSetting.SYSTEM, "跟随系统", Icons.Outlined.SettingsBrightness),
            )
            modes.forEach { (option, label, icon) ->
                AppearanceModeCard(
                    label = label,
                    icon = icon,
                    selected = option == themeSetting,
                    darkTheme = darkTheme,
                    isLightMode = option == ThemeSetting.LIGHT,
                    onClick = { onThemeSetting(option) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // 字号 + 主题：同一张玻璃卡上下两段（原型 v0.4）
        SettingsCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "字号",
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Aa",
                        color = colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(colorScheme.surfaceVariant)
                        .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(11.dp))
                        .padding(4.dp),
                ) {
                    FontSizeSetting.entries.forEach { option ->
                        val selected = option == fontSize
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colorScheme.surface else Color.Transparent)
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { onFontSize(option) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.label,
                                color = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "主题",
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = themePreset.label,
                        color = colorScheme.primary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ThemePreset.entries.forEach { preset ->
                        PresetCard(
                            preset = preset,
                            selected = preset == themePreset,
                            darkTheme = darkTheme,
                            onClick = { onThemePreset(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceModeCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    darkTheme: Boolean,
    isLightMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val selectedBg = if (darkTheme) Color(0xFFF2F5FB) else Color(0xFF3A4760)
    val selectedContent = if (darkTheme) Color(0xFF0F172A) else Color.White
    val bg = if (selected) selectedBg else colorScheme.surfaceVariant
    val content = if (selected) selectedContent else colorScheme.onSurfaceVariant
    val iconTint = if (selected && isLightMode) Color(0xFFE3A21A) else content
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .height(70.dp)
            .clip(shape)
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else colorScheme.outlineVariant,
                shape = shape,
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = content,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun PresetCard(
    preset: ThemePreset,
    selected: Boolean,
    darkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val dotColor = colorFromHex(ThemeTokens.primaryHex(preset, darkTheme))
    val shape = RoundedCornerShape(11.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colorScheme.surfaceVariant else Color.Transparent)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(dotColor)
                .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
        )
        Text(
            text = preset.label,
            color = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun BookkeepingCard(
    settings: AppSettings,
    categoryCount: Int,
    commonCategoryOptions: List<Int>,
    onCommonCategoryCountChange: (Int) -> Unit,
    onSearchEnabledChange: (Boolean) -> Unit,
    onOpenCategoryManage: () -> Unit,
    onDirectVoiceSaveChange: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var menuExpanded by remember { mutableStateOf(false) }

    SettingsCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 记一笔常用分类
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RowIcon(Icons.AutoMirrored.Outlined.Label, highlighted = true)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "记一笔常用分类",
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = commonCategorySubtitle(settings.commonCategoryCount, categoryCount),
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
                Box {
                    Surface(
                        onClick = { menuExpanded = true },
                        shape = RoundedCornerShape(9.dp),
                        color = colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant),
                        modifier = Modifier.semantics {
                            contentDescription = "记一笔默认显示分类数"
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 9.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${settings.commonCategoryCount} 个",
                                color = colorScheme.onSurface,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        commonCategoryOptions.forEach { option ->
                            val selected = option == settings.commonCategoryCount
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "$option 个",
                                        color = if (selected) colorScheme.primary else colorScheme.onSurface,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onCommonCategoryCountChange(option)
                                },
                            )
                        }
                    }
                }
            }
            RowDivider()

            // 账单搜索
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RowIcon(Icons.Outlined.Search, highlighted = true)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "账单搜索",
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = if (settings.searchEnabled) {
                            "已开启：首页可搜索全部账单"
                        } else {
                            "已关闭：首页隐藏搜索入口"
                        },
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
                Switch(
                    checked = settings.searchEnabled,
                    onCheckedChange = onSearchEnabledChange,
                    modifier = Modifier.semantics { contentDescription = "账单搜索" },
                )
            }
            RowDivider()

            // 分类管理入口
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onOpenCategoryManage)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RowIcon(Icons.AutoMirrored.Outlined.Label, highlighted = false)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "分类管理",
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = "$categoryCount 个分类 · 点击改名、拖拽排序，自建可删除",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            RowDivider()

            // 语音直接入账
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RowIcon(Icons.Outlined.Mic, highlighted = true)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "语音直接入账",
                        color = colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = "开启后，语音解析成功直接保存并可撤销；关闭时先填表单确认",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                    )
                }
                Switch(
                    checked = settings.directVoiceSave,
                    onCheckedChange = onDirectVoiceSaveChange,
                    modifier = Modifier.semantics { contentDescription = "语音直接入账" },
                )
            }
        }
    }
}

@Composable
private fun DataCard(
    onExportCsv: () -> Unit,
    onBackupJson: () -> Unit,
    onRestoreJson: () -> Unit,
) {
    SettingsCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            ActionRow(
                icon = Icons.Outlined.Download,
                title = "导出 CSV",
                subtitle = "明细表格 · 可用 Excel 打开",
                highlighted = true,
                onClick = onExportCsv,
            )
            RowDivider()
            ActionRow(
                icon = Icons.Outlined.Description,
                title = "备份 JSON",
                subtitle = "记录、分类与设置 · 不含调试日志",
                highlighted = false,
                onClick = onBackupJson,
            )
            RowDivider()
            ActionRow(
                icon = Icons.Outlined.Upload,
                title = "恢复 JSON",
                subtitle = "整库覆盖 · 导入前确认",
                highlighted = false,
                amber = true,
                onClick = onRestoreJson,
            )
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    amber: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RowIcon(icon = icon, highlighted = highlighted, amber = amber)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colorScheme.onSurface,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun PrivacyCard(onOpenPrivacy: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    SettingsCard(borderColor = colorScheme.primary.copy(alpha = 0.28f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = colorScheme.onPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "隐私保护",
                    color = colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "账本数据只存在本机；当前版本只做手动与离线语音记账，不读取其他应用页面或通知；只有检查更新会联网。",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "查看隐私与权限说明 ›",
                    color = colorScheme.primary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onOpenPrivacy)
                        .padding(top = 9.dp, bottom = 6.dp, end = 6.dp),
                )
            }
        }
    }
}

private fun themeSettingLabel(setting: ThemeSetting): String = when (setting) {
    ThemeSetting.LIGHT -> "浅色"
    ThemeSetting.DARK -> "深色"
    ThemeSetting.SYSTEM -> "跟随系统"
}

private fun commonCategorySubtitle(commonCategoryCount: Int, categoryCount: Int): String =
    if (categoryCount > 0 && commonCategoryCount >= categoryCount) {
        "默认显示全部 $categoryCount 个"
    } else {
        "默认显示前 $commonCategoryCount 个，其余收进“更多”"
    }
