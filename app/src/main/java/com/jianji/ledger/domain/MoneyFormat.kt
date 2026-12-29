package com.jianji.ledger.domain

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object MoneyFormat {
    private val PLAIN_AMOUNT_REGEX = Regex("^\\d+(\\.\\d{1,2})?$")

    /** 解析用户输入的元金额为分；非法、非正数或超出 Int 范围返回 null。 */
    fun parseYuanToCents(raw: String): Int? {
        val normalized = raw.trim().filterNot {
            it == '¥' || it == '￥' || it == ',' || it.isWhitespace()
        }
        if (!PLAIN_AMOUNT_REGEX.matches(normalized)) return null
        return try {
            val cents = BigDecimal(normalized).movePointRight(2).intValueExact()
            cents.takeIf { it > 0 }
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** 分转带千分位的两位小数金额，例如 123456 -> "1,234.56"。 */
    fun formatCents(cents: Int): String =
        DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
            .format(BigDecimal.valueOf(cents.toLong(), 2))

    /** 分转带 ¥ 前缀的金额，例如 123456 -> "¥1,234.56"。 */
    fun formatYuan(cents: Int): String = "¥${formatCents(cents)}"
}
