package com.jianji.ledger.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jianji.ledger.ui.auto.AutoPlaceholderScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppShellTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bottomBarShowsFiveSlotsAndAutoPlaceholderExplainsScope() {
        var selected: MainTab? = null
        var added = false
        composeRule.setContent {
            AppBottomBar(
                selected = MainTab.HOME,
                onSelect = { selected = it },
                onAdd = { added = true },
            )
        }
        composeRule.onNodeWithText("月度").assertExists()
        composeRule.onNodeWithText("自动记账").assertExists()
        composeRule.onNodeWithText("统计").assertExists()
        composeRule.onNodeWithText("设置").assertExists()
        composeRule.onNodeWithContentDescription("记一笔").performClick()
        assertTrue(added)
        composeRule.onNodeWithText("统计").performClick()
        assertEquals(MainTab.STATS, selected)
    }

    @Test
    fun autoPlaceholderShowsNotOpenYetCopy() {
        var added = false
        composeRule.setContent {
            AutoPlaceholderScreen(onAdd = { added = true })
        }
        composeRule.onNodeWithText("自动记账").assertExists()
        composeRule.onNodeWithText("后续版本提供").assertExists()
        composeRule.onNodeWithText("自动记账将在后续版本开放").assertExists()
        composeRule.onNodeWithText("暂未开放").assertExists()
        composeRule.onNodeWithText("只做手动记一笔与离线语音记一笔", substring = true).assertExists()
        composeRule.onNodeWithText("当前版本支持").assertExists()
        composeRule.onNodeWithText("记一笔").performClick()
        assertTrue(added)
    }
}
