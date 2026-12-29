package com.jianji.ledger.ui.voice

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jianji.ledger.voice.VoiceInputState
import java.util.Locale

private val VOICE_CARD_START = Color(0xFF20285A)
private val VOICE_CARD_END = Color(0xFF6C79FF)
private val MIC_ICON_TINT = Color(0xFF4C5AF0)
private val VOICE_ERROR_TEXT = Color(0xFFFFD6D6)

/**
 * 记一笔弹层内的语音输入卡片（原型 .voice-box 风格）：
 * 深蓝到靛蓝渐变卡，左侧标题与状态副文案，右侧白色圆形麦克风按钮；录音时按钮脉冲高亮。
 * 点击按钮始终回调 [onMicTap]（录音中点击=结束录音；Loading/Transcribing 由控制器忽略）。
 */
@Composable
fun VoiceInputCard(
    state: VoiceInputState,
    onMicTap: () -> Unit,
    modifier: Modifier = Modifier,
    errorText: String? = null,
) {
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
        VoiceInputState.Idle, is VoiceInputState.Error -> "点右侧麦克风，自动拆出金额和分类"
        VoiceInputState.Loading -> "正在准备离线语音模型…"
        is VoiceInputState.Recording -> "正在听… ${formatElapsedSeconds(state.elapsedMs)} 秒"
        VoiceInputState.Transcribing -> "识别中…"
    }
    val shownError = errorText?.takeIf { it.isNotBlank() }
        ?: (state as? VoiceInputState.Error)?.message

    val shape = RoundedCornerShape(15.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 6.dp, shape = shape, clip = false)
            .clip(shape)
            .background(Brush.linearGradient(listOf(VOICE_CARD_START, VOICE_CARD_END)))
            .padding(horizontal = 12.dp, vertical = 11.dp),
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
                    text = "点一下，说一句就记好",
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.76f),
                    fontSize = 10.8.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .scale(if (isRecording) pulseScale else 1f)
                    .clip(CircleShape)
                    .background(if (isRecording) Color(0xFFFFF0F0) else Color.White)
                    .border(
                        width = 3.dp,
                        color = Color.White.copy(alpha = if (isRecording) 0.7f else 0.35f),
                        shape = CircleShape,
                    )
                    .clickable(role = Role.Button, onClick = onMicTap)
                    .semantics { contentDescription = "语音输入" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = MIC_ICON_TINT,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
        if (shownError != null) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 9.dp, vertical = 7.dp),
            ) {
                Text(
                    text = shownError,
                    color = VOICE_ERROR_TEXT,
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
