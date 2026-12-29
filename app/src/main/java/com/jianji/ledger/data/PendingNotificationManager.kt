package com.jianji.ledger.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jianji.ledger.MainActivity
import com.jianji.ledger.domain.MoneyFormat

/**
 * 待分类系统通知：以记录 id 作为 tag 与通知 id，点击后打开首页并定位该笔待分类记录。
 * 没有通知权限、渠道不可用或系统拒绝时静默返回，不影响直接入账本身。
 */
class PendingNotificationManager(private val context: Context) : PendingNotifier {

    private val appContext: Context = context.applicationContext ?: context

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "语音直接入账未匹配到分类时提醒选择分类"
            }
            manager.createNotificationChannel(channel)
        } catch (e: SecurityException) {
            // 无权限或系统限制时忽略，渠道缺失时后续 notify 也会被安全兜底。
        }
    }

    override fun notifyPending(expenseId: Long, amountCents: Int, note: String?) {
        ensureChannel()
        try {
            if (!canPostNotifications()) return
            val manager = NotificationManagerCompat.from(appContext)
            if (!manager.areNotificationsEnabled()) return

            val amountText = MoneyFormat.formatYuan(amountCents)
            val contentText = if (note.isNullOrBlank()) {
                "记了一笔 $amountText，点此选分类"
            } else {
                "记了一笔 $amountText · 「$note」，点此选分类"
            }

            val intent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_PENDING_EXPENSE_ID, expenseId)
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                expenseId.toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(NOTIFICATION_TITLE)
                .setContentText(contentText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setOnlyAlertOnce(true)
                .build()

            manager.notify(expenseId.toString(), expenseId.toInt(), notification)
        } catch (e: SecurityException) {
            // 无通知权限或系统拒绝时直接放弃发送，不崩溃。
        }
    }

    override fun cancelPending(expenseId: Long) {
        try {
            NotificationManagerCompat.from(appContext).cancel(expenseId.toString(), expenseId.toInt())
        } catch (e: SecurityException) {
            // 取消失败不影响业务数据。
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return true
    }

    companion object {
        const val CHANNEL_ID = "pending_category"
        const val EXTRA_PENDING_EXPENSE_ID = "pending_expense_id"
        private const val CHANNEL_NAME = "待分类提醒"
        private const val NOTIFICATION_TITLE = "有一笔待分类"
    }
}
