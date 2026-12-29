package com.jianji.ledger

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jianji.ledger.data.PendingNotificationManager
import com.jianji.ledger.ui.AppRoot
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** 待分类通知点击传入的记录 id；AppRoot 打开待分类弹层并定位后回调清空。 */
    val pendingFromIntent = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingFromIntent.value = extractPendingExpenseId(intent)
        val container = (application as JianZhangApp).container
        setContent {
            val pendingExpenseId by pendingFromIntent.collectAsStateWithLifecycle()
            AppRoot(
                container = container,
                pendingExpenseId = pendingExpenseId,
                onPendingConsumed = { pendingFromIntent.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractPendingExpenseId(intent)?.let { pendingFromIntent.value = it }
    }

    private fun extractPendingExpenseId(intent: Intent?): Long? {
        if (intent == null) return null
        val id = intent.getLongExtra(PendingNotificationManager.EXTRA_PENDING_EXPENSE_ID, -1L)
        intent.removeExtra(PendingNotificationManager.EXTRA_PENDING_EXPENSE_ID)
        return id.takeIf { it > 0 }
    }
}
