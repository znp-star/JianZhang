package com.jianji.ledger.data

/** 测试用待分类通知记录器：按调用顺序记录 notify/cancel 事件与参数。 */
class FakePendingNotifier : PendingNotifier {
    val events = mutableListOf<String>()
    val notifications = mutableListOf<Triple<Long, Int, String?>>()
    val cancellations = mutableListOf<Long>()

    override fun notifyPending(expenseId: Long, amountCents: Int, note: String?) {
        notifications += Triple(expenseId, amountCents, note)
        events += "notify-pending:$expenseId:$amountCents:$note"
    }

    override fun cancelPending(expenseId: Long) {
        cancellations += expenseId
        events += "cancel-pending:$expenseId"
    }
}
