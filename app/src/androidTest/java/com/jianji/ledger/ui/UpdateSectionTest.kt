package com.jianji.ledger.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jianji.ledger.ui.settings.UpdateSection
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateSectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aboutSectionShowsVersionAndActions() {
        var checked = false
        var auto by mutableStateOf(true)
        composeRule.setContent {
            UpdateSection(
                autoCheckUpdate = auto,
                currentVersion = "1.0.0",
                onAutoCheckUpdateChange = { auto = it },
                onCheckForUpdate = { checked = true },
            )
        }
        composeRule.onNodeWithText("关于与更新").assertExists()
        composeRule.onNodeWithText("当前版本 v1.0.0", substring = true).assertExists()
        composeRule.onNodeWithText("检查更新").performClick()
        assertTrue(checked)
        composeRule.onNodeWithText("自动检查更新").assertExists()
        composeRule.onNodeWithText("启动时在后台检查新版本并提示").assertExists()
        composeRule.onNodeWithText("简账 v1.0.0 · 数据仅存本机").assertExists()
    }

    @Test
    fun autoCheckSwitchToggles() {
        var auto by mutableStateOf(true)
        composeRule.setContent {
            UpdateSection(
                autoCheckUpdate = auto,
                currentVersion = "1.0.0",
                onAutoCheckUpdateChange = { auto = it },
                onCheckForUpdate = {},
            )
        }
        composeRule.onNodeWithContentDescription("自动检查更新").performClick()
        composeRule.waitForIdle()
        assertFalse(auto)
        composeRule.onNodeWithContentDescription("自动检查更新").performClick()
        composeRule.waitForIdle()
        assertTrue(auto)
    }
}
