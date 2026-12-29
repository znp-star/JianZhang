package com.jianji.ledger.data

/** 待分类记录的通知抽象：真实运行使用系统通知，单元测试可注入假实现。 */
interface PendingNotifier {
    fun notifyPending(expenseId: Long, amountCents: Int, note: String?)

    fun cancelPending(expenseId: Long)
}

/** 不发送任何通知的空实现，用于未注入通知器或纯逻辑测试。 */
object NoopPendingNotifier : PendingNotifier {
    override fun notifyPending(expenseId: Long, amountCents: Int, note: String?) = Unit

    override fun cancelPending(expenseId: Long) = Unit
}
