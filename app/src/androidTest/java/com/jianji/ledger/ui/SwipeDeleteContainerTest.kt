package com.jianji.ledger.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jianji.ledger.ui.components.SwipeDeleteContainer
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SwipeDeleteContainerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun swipeLeftRevealsDeleteAndClickFiresCallback() {
        var deleted = false
        composeRule.setContent {
            SwipeDeleteContainer(onDelete = { deleted = true }) {
                Text(
                    text = "瑞幸咖啡",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("row_content"),
                )
            }
        }
        // 初始静止状态不渲染删除层，也不存在删除语义节点
        composeRule.onNodeWithContentDescription("删除").assertDoesNotExist()
        composeRule.onNodeWithText("删除").assertDoesNotExist()

        composeRule.onNodeWithTag("row_content").performTouchInput { swipeLeft() }
        composeRule.onNodeWithContentDescription("删除").assertExists().performClick()
        assertTrue(deleted)
    }

    @Test
    fun disabledSwipeHasNoDeleteNode() {
        composeRule.setContent {
            SwipeDeleteContainer(enabled = false, onDelete = {}) {
                Text(
                    text = "统计明细行",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("row_content"),
                )
            }
        }
        composeRule.onNodeWithTag("row_content").performTouchInput { swipeLeft() }
        composeRule.onNodeWithContentDescription("删除").assertDoesNotExist()
        composeRule.onNodeWithText("删除").assertDoesNotExist()
    }

    @Test
    fun restingStateHasNoDeleteSemantics() {
        composeRule.setContent {
            SwipeDeleteContainer(onDelete = {}) {
                Text(
                    text = "瑞幸咖啡",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("row_content"),
                )
            }
        }
        composeRule.onNodeWithContentDescription("删除").assertDoesNotExist()
    }
}
