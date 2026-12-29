package com.jianji.ledger.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.theme.LocalThemePalette

/**
 * 设置页“关于与更新”分组：自动检查更新开关、检查更新入口与底部版本行。
 * 视觉与 SettingsScreen 的卡片/行样式保持一致，卡片与分组标题内聚在本组件中以便独立复用与测试。
 */
@Composable
fun UpdateSection(
    autoCheckUpdate: Boolean,
    currentVersion: String,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckForUpdate: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "关于与更新",
            color = colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = colorFromHex(palette.glassHex),
            border = BorderStroke(1.dp, colorFromHex(palette.glassLineHex)),
            ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    UpdateRowIcon(Icons.Outlined.Download, highlighted = true)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自动检查更新",
                            color = colorScheme.onSurface,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = "启动时在后台检查新版本并提示",
                            color = colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        )
                    }
                    Switch(
                        checked = autoCheckUpdate,
                        onCheckedChange = onAutoCheckUpdateChange,
                        modifier = Modifier.semantics { contentDescription = "自动检查更新" },
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(1.dp)
                        .background(colorScheme.outlineVariant),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onCheckForUpdate)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    UpdateRowIcon(Icons.Outlined.Refresh, highlighted = false)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "检查更新",
                            color = colorScheme.onSurface,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = "当前版本 v$currentVersion · 通过 GitHub Releases 分发",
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
        }
        Text(
            text = "简账 v$currentVersion · 数据仅存本机",
            color = colorScheme.onSurfaceVariant,
            fontSize = 10.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 2.dp),
        )
    }
}

@Composable
private fun UpdateRowIcon(
    icon: ImageVector,
    highlighted: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(
                if (highlighted) colorScheme.primaryContainer else colorFromHex(palette.iconNeutralBackgroundHex),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) colorScheme.primary else colorFromHex(palette.iconNeutralTintHex),
            modifier = Modifier.size(17.dp),
        )
    }
}

/** 安装包大小文案：不足 1MB 用 KB，否则保留 1 位小数的 MB（如 `230.0 MB`）。 */
internal fun formatSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    val oneMb = 1024L * 1024L
    return if (safe < oneMb) {
        "${(safe / 1024.0).roundToInt()} KB"
    } else {
        String.format(Locale.US, "%.1f MB", safe / oneMb.toDouble())
    }
}
