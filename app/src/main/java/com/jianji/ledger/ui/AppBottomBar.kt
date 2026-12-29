package com.jianji.ledger.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.theme.LocalThemePalette

/**
 * 原型 v0.4 的悬浮毛玻璃胶囊底部导航：
 * 月度 / 自动记账 / 居中纯色主色“＋” / 统计 / 设置；选中项为浮起的白色药丸。
 */
@Composable
fun AppBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalThemePalette.current
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 10.dp, top = 2.dp)
                .height(56.dp),
            shape = RoundedCornerShape(24.dp),
            color = colorFromHex(palette.tabBackgroundHex),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, colorFromHex(palette.glassLineHex)),
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp),

                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomBarTab(
                    label = "月度",
                    icon = Icons.Outlined.GridView,
                    selected = selected == MainTab.HOME,
                    onClick = { onSelect(MainTab.HOME) },
                )
                BottomBarTab(
                    label = "自动记账",
                    icon = Icons.Outlined.Bolt,
                    selected = selected == MainTab.AUTO,
                    onClick = { onSelect(MainTab.AUTO) },
                )
                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    FilledIconButton(
                        onClick = onAdd,
                        modifier = Modifier
                            .size(44.dp)
                            .drawBehind {
                                // 原型 .tab-action：主色 30% 的柔和投影（向下偏移、不扩散成大灰影）。
                                val baseRadius = size.minDimension / 2f
                                val glowRadius = baseRadius + 7.dp.toPx()
                                val center = Offset(size.width / 2f, size.height / 2f + 2.dp.toPx())
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            primary.copy(alpha = 0.38f),
                                            primary.copy(alpha = 0f),
                                        ),
                                        center = center,
                                        radius = glowRadius,
                                    ),
                                    radius = glowRadius,
                                    center = center,
                                )
                            },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "记一笔",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                BottomBarTab(
                    label = "统计",
                    icon = Icons.Outlined.BarChart,
                    selected = selected == MainTab.STATS,
                    onClick = { onSelect(MainTab.STATS) },
                )
                BottomBarTab(
                    label = "设置",
                    icon = Icons.Outlined.Tune,
                    selected = selected == MainTab.SETTINGS,
                    onClick = { onSelect(MainTab.SETTINGS) },
                )
            }
        }
    }
}

@Composable
private fun RowScope.BottomBarTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val isDark = colorScheme.background.luminance() < 0.5f
    val contentColor = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant
    val capsuleColor = if (selected) {
        if (isDark) colorFromHex(palette.glassStrongHex) else Color(0xE0FFFFFF)
    } else {
        Color.Transparent
    }
    // 选中胶囊统一为本格等宽等高（所有菜单一致），不随文字长短变宽。
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(vertical = 6.dp, horizontal = 3.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(capsuleColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                lineHeight = 13.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
