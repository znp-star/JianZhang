package com.jianji.ledger.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jianji.ledger.ui.privacy.PrivacySheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivacySheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun privacyCopyMatchesV1Promises() {
        composeRule.setContent { PrivacySheet(onDismiss = {}) }
        composeRule.onNodeWithText("隐私与权限说明").assertExists()
        composeRule.onNodeWithText("数据只在这台手机 · 只记支出", substring = true).assertExists()
        composeRule.onNodeWithText("当前版本不读取屏幕与通知", substring = true).assertExists()
        composeRule.onNodeWithText("不申请无障碍", substring = true).assertExists()
        composeRule.onNodeWithText("联网仅用于检查更新", substring = true).assertExists()
        composeRule.onNodeWithText("权限最小化", substring = true).assertExists()
        composeRule.onNodeWithText("自动记账后续版本提供", substring = true).assertExists()
        composeRule.onNodeWithText("导出与备份自控", substring = true).assertExists()
        composeRule.onNodeWithText("除检查更新外，应用不发起任何网络请求", substring = true).assertExists()
    }
}
