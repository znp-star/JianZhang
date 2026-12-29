package com.jianji.ledger

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * M1 端到端验收 smoke：启动真实 MainActivity，验证底部导航五槽位、
 * 自动记账占位页文案与设置页的 M1 信息架构约束（无记忆管理 / 设置内无自动记账入口）。
 * 只依赖静态可点击导航，不依赖账本演示数据，确保在真实 DataStore/Room 状态下稳定运行。
 */
@RunWith(AndroidJUnit4::class)
class M1AcceptanceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchShowsBottomNavigationAndAutoPlaceholderPage() {
        // 启动后底部导航五个位置（月度/自动记账/记一笔/统计/设置）均可见
        composeRule.onNodeWithText("月度").assertExists()
        composeRule.onNodeWithText("自动记账").assertExists()
        composeRule.onNodeWithContentDescription("记一笔").assertExists()
        composeRule.onNodeWithText("统计").assertExists()
        composeRule.onNodeWithText("设置").assertExists()

        // 点“自动记账”显示占位页，说明后续版本开放
        composeRule.onNodeWithText("自动记账").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasText("自动记账将在后续版本开放"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("自动记账将在后续版本开放").assertExists()
        composeRule.onNodeWithText("暂未开放").assertExists()
    }

    @Test
    fun settingsShowsM1EntriesWithoutMemoryOrAutoBookingRow() {
        composeRule.onNodeWithText("设置").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()
        }

        // 记账分组入口
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("分类管理"))
        composeRule.onNodeWithText("分类管理").assertExists()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("语音直接入账"))
        composeRule.onNodeWithText("语音直接入账").assertExists()

        // 数据分组入口
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("导出 CSV"))
        composeRule.onNodeWithText("导出 CSV").assertExists()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("备份 JSON"))
        composeRule.onNodeWithText("备份 JSON").assertExists()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("恢复 JSON"))
        composeRule.onNodeWithText("恢复 JSON").assertExists()

        // 设置页不出现“记忆管理”或设置内的“自动记账”入口行
        composeRule.onNodeWithText("记忆管理", substring = true).assertDoesNotExist()
        composeRule.onNode(hasText("自动记账") and hasAnyAncestor(hasScrollAction()))
            .assertDoesNotExist()
        composeRule.onNodeWithText("自动记账入口", substring = true).assertDoesNotExist()
    }
}
