package com.jianji.ledger.ui.privacy

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.theme.LocalThemePalette

/** 隐私与权限说明五条信息块（文案来自 v1 规划与原型）。 */
private val PRIVACY_BLOCKS: List<Pair<String, String>> = listOf(
    "账本与语音离线处理" to
        "记账、月度统计、语音识别都在本机完成，账本与语音数据不会上传；联网仅用于检查更新（访问 GitHub Releases 获取版本信息与安装包），不会上传任何账本、语音或使用数据。",
    "当前版本不读取屏幕与通知" to
        "第一版只提供手动记账与离线语音记账，不申请无障碍、通知使用权或常驻前台服务权限，不读取微信、支付宝或其他应用的页面和通知。",
    "权限最小化" to
        "仅在使用语音时申请麦克风权限；待分类提醒需要通知权限（可拒绝，应用内仍会提示）；检查更新与安装更新需要网络与“安装未知应用”权限。",
    "自动记账后续版本提供" to
        "自动记账（微信 / 支付宝）将在兼容性验证完成后通过更新加入；届时会在应用内单独说明新增权限与数据处理方式，由你决定是否开启。",
    "导出与备份自控" to
        "只有你手动点导出 CSV / 备份 JSON 时才会写出文件；恢复 JSON 会先完整校验，再在单个事务中整库覆盖，失败时保留原数据。",
)

private const val PRIVACY_FOOTNOTE =
    "安装包内仍可在系统设置中核实权限列表与流量使用；除检查更新外，应用不发起任何网络请求。"

/**
 * 隐私与权限说明底部弹层：说明 v1 只在本机处理账本与离线语音，不读取屏幕与通知，
 * 并披露未来自动记账与检查更新涉及的权限边界。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySheet(onDismiss: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorFromHex(palette.sheetBackgroundHex),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                        text = "隐私与权限说明",
                        color = colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "数据只在这台手机 · 只记支出",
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
                        .semantics { contentDescription = "关闭隐私说明" },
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

            PRIVACY_BLOCKS.forEachIndexed { index, (title, body) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = colorScheme.onPrimaryContainer,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Spacer(Modifier.size(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = body,
                            color = colorScheme.onSurfaceVariant,
                            fontSize = 11.5.sp,
                            lineHeight = 19.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = PRIVACY_FOOTNOTE,
                color = colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 18.sp,
            )

            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "关闭",
                    color = colorScheme.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
