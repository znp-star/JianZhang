package com.jianji.ledger.ui.voice

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jianji.ledger.ui.components.colorFromHex
import com.jianji.ledger.ui.theme.LocalThemePalette
import com.jianji.ledger.voice.VoiceInputState
import java.util.Locale
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role

/**
 * 记一笔弹层内的语音输入卡片（原型 v0.4 .voice-box 浅色玻璃风格）：
 * 主色 8% → 4% 的浅蓝玻璃渐变 + 主色描边，左侧标题与状态副文案，右侧主色圆形麦克风按钮；录音时按钮脉冲高亮。
 * 麦克风采用「按住说话、松开结束」：按下回调 [onMicPressStart]，抬起/取消回调 [onMicPressEnd]；
 * 无障碍双击通过语义 onClick 走 [onMicClick] 的点击切换兜底。
 */
@Composable
fun VoiceInputCard(
    state: VoiceInputState,
    onMicPressStart: () -> Unit,
    onMicPressEnd: () -> Unit,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier,
    errorText: String? = null,
) {
    val currentOnMicPressStart by rememberUpdatedState(onMicPressStart)
    val currentOnMicPressEnd by rememberUpdatedState(onMicPressEnd)
    val currentOnMicClick by rememberUpdatedState(onMicClick)
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalThemePalette.current
    val isDark = colorScheme.background.luminance() < 0.5f
    val isRecording = state is VoiceInputState.Recording
    // 仅录音时启动脉冲动画，空闲时不产生额外帧回调。
    val pulseScale = if (isRecording) {
        val pulseTransition = rememberInfiniteTransition(label = "voiceMicPulse")
        val scale by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 550),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "voiceMicScale",
        )
        scale
    } else {
        1f
    }

    val subtitle = when (state) {
        VoiceInputState.Idle, is VoiceInputState.Error -> "按住右侧麦克风说话，松开自动拆出金额和分类"
        VoiceInputState.Loading -> "正在准备离线语音模型…"
        is VoiceInputState.Recording -> "正在听… ${formatElapsedSeconds(state.elapsedMs)} 秒（松开结束）"
        VoiceInputState.Transcribing -> "识别中…"
    }
    val shownError = errorText?.takeIf { it.isNotBlank() }
        ?: (state as? VoiceInputState.Error)?.message

    val shape = RoundedCornerShape(18.dp)
    val borderColor = colorScheme.primary.copy(alpha = if (isDark) 0.20f else 0.14f)
    val gradient = if (isDark) {
        listOf(colorScheme.primary.copy(alpha = 0.12f), colorScheme.primary.copy(alpha = 0.05f))
    } else {
        listOf(colorScheme.primary.copy(alpha = 0.08f), colorScheme.primary.copy(alpha = 0.04f))
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(gradient))
            .border(1.dp, borderColor, shape)
            .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 2.dp),
            ) {
                Text(
                    text = "按住说话，松开就记好",
                    color = colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 10.8.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .scale(if (isRecording) pulseScale else 1f)
                    .clip(CircleShape)
                    .background(
                        if (state is VoiceInputState.Recording) colorScheme.error else colorScheme.primary,
                    )
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            currentOnMicPressStart()
                            try {
                                waitForUpOrCancellation()
                            } finally {
                                currentOnMicPressEnd()
                            }
                        }
                    }
                    .semantics {
                        contentDescription = "按住说话，松开结束"
                        role = Role.Button
                        onClick(label = "语音输入") {
                            currentOnMicClick()
                            true
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = if (state is VoiceInputState.Recording) Color.White else colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (shownError != null) {
            Spacer(Modifier.height(9.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorFromHex(palette.rowBackgroundHex))
                    .border(1.dp, colorFromHex(palette.rowBorderHex), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = shownError,
                    color = colorScheme.error,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}

private fun formatElapsedSeconds(elapsedMs: Long): String =
    String.format(Locale.US, "%.1f", (elapsedMs.coerceAtLeast(0L)) / 1000.0)
