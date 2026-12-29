package com.jianji.ledger.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyFormatTest {
    @Test fun parsesValidYuanAmounts() {
        assertEquals(2500, MoneyFormat.parseYuanToCents("25"))
        assertEquals(2550, MoneyFormat.parseYuanToCents("25.5"))
        assertEquals(3250, MoneyFormat.parseYuanToCents(" ￥32.50 "))
        assertEquals(120000, MoneyFormat.parseYuanToCents("1,200"))
    }

    @Test fun rejectsInvalidAmounts() {
        listOf("", "0", "-1", "12.345", ".", "1e3", "abc", "99999999999").forEach {
            assertNull("应拒绝: $it", MoneyFormat.parseYuanToCents(it))
        }
    }

    @Test fun formatsWithGroupingAndTwoDecimals() {
        assertEquals("1,234.56", MoneyFormat.formatCents(123456))
        assertEquals("¥1,234.56", MoneyFormat.formatYuan(123456))
    }
}
