package com.jianji.ledger.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val RevealWidth = 76.dp
private val RowCornerSize = 12.dp
private val RowShape = RoundedCornerShape(RowCornerSize)

/** 滑动容器的内部状态，供同包内的记录行在滑动后抑制误触点击。 */
@Stable
internal class SwipeDeleteState {
    var offsetX by mutableFloatStateOf(0f)
    var dragging by mutableStateOf(false)
    var suppressClick by mutableStateOf(false)
    val isOpen: Boolean get() = offsetX < 0f
}

internal val LocalSwipeDeleteState = compositionLocalOf<SwipeDeleteState?> { null }

/**
 * 左滑露出删除按钮的容器。
 * - enabled=false：直接渲染 content，不提供删除语义节点，也不响应左滑；
 * - enabled=true：静止状态不渲染删除层；左滑最多 76dp，超过一半松手吸附展开，否则回到 0；
 * - 滑开后再点内容区只收起；滑动结束后的短暂时间内抑制内容点击，避免误触打开编辑。
 */
@Composable
fun SwipeDeleteContainer(
    enabled: Boolean = true,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        CompositionLocalProvider(LocalSwipeDeleteState provides null) {
            Box(modifier = modifier) {
                content()
            }
        }
        return
    }
    EnabledSwipeDeleteContainer(
        onDelete = onDelete,
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun EnabledSwipeDeleteContainer(
    onDelete: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val state = remember { SwipeDeleteState() }
    val maxOffsetPx = with(LocalDensity.current) { RevealWidth.toPx() }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var suppressJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            settleJob?.cancel()
            suppressJob?.cancel()
        }
    }

    fun settle(open: Boolean) {
        settleJob?.cancel()
        state.dragging = false
        val target = if (open) -maxOffsetPx else 0f
        if (state.offsetX == target) {
            state.offsetX = target
            return
        }
        settleJob = scope.launch {
            animate(
                initialValue = state.offsetX,
                targetValue = target,
                animationSpec = tween(durationMillis = 180),
            ) { value, _ ->
                state.offsetX = value
            }
            state.offsetX = target
        }
    }

    fun finishGesture() {
        state.dragging = false
        val shouldOpen = state.offsetX < -maxOffsetPx / 2f
        settle(shouldOpen)
        suppressJob?.cancel()
        suppressJob = scope.launch {
            delay(300)
            state.suppressClick = false
        }
    }

    fun close() {
        if (state.dragging) return
        settle(open = false)
    }

    CompositionLocalProvider(LocalSwipeDeleteState provides state) {
        Box(
            modifier = modifier
                .clip(RowShape)
                .pointerInput(maxOffsetPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            settleJob?.cancel()
                            suppressJob?.cancel()
                            state.dragging = true
                            state.suppressClick = true
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            state.offsetX = (state.offsetX + dragAmount).coerceIn(-maxOffsetPx, 0f)
                        },
                        onDragEnd = { finishGesture() },
                        onDragCancel = { finishGesture() },
                    )
                },
        ) {
            // 仅滑开/拖动中才渲染红色删除层，静止状态不进入组合与语义树，也不会透出红色。
            if (state.offsetX < 0f) {
                DeleteLayer(
                    state = state,
                    onDelete = {
                        close()
                        onDelete()
                    },
                )
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(state.offsetX.roundToInt(), 0) }
                    .fillMaxWidth(),
            ) {
                content()
                if (state.offsetX < 0f) {
                    // 滑开后内容区上方覆盖透明点击层：点内容只收起，不触发内容 onClick。
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                onClickLabel = "收起",
                                onClick = { close() },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.DeleteLayer(
    state: SwipeDeleteState,
    onDelete: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    // 红色删除层宽度只跟随已滑开的距离，不再向内容下方多垫 16dp；
    // 否则半透明玻璃记录行会把底下的红色透出来，看起来像占用了金额区域。
    val visibleWidth = with(LocalDensity.current) {
        (-state.offsetX).coerceIn(0f, RevealWidth.toPx()).toDp()
    }
    Box(modifier = Modifier.matchParentSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(visibleWidth)
                .fillMaxHeight()
                .clip(
                    RoundedCornerShape(
                        topStart = 0.dp,
                        bottomStart = 0.dp,
                        topEnd = RowCornerSize,
                        bottomEnd = RowCornerSize,
                    ),
                )
                .background(colorScheme.error)
                .clickable(role = Role.Button, onClick = onDelete)
                .semantics { contentDescription = "删除" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = null,
                tint = colorScheme.onError,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "删除",
                color = colorScheme.onError,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
