package com.jianji.ledger.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceParserTest {
    @Test fun parsesSpecExamplesWithCategoryAndNote() {
        assertEquals(VoiceParseResult(2500, "food", "午饭"), VoiceParser.parse("午饭 25"))
        assertEquals(VoiceParseResult(3250, "transport", "打车"), VoiceParser.parse("打车三十二块五"))
        assertEquals(VoiceParseResult(8630, "daily", "超市"), VoiceParser.parse("超市 86.3"))
    }

    @Test fun parsesSpokenMoneyUnits() {
        assertEquals(2580, VoiceParser.parse("二十五块八")!!.amountCents)
        assertEquals(3250, VoiceParser.parse("三十二块五")!!.amountCents)
        assertEquals(12000, VoiceParser.parse("一百二")!!.amountCents)
        assertEquals(1230, VoiceParser.parse("十二块三角")!!.amountCents)
        assertEquals(50, VoiceParser.parse("五毛")!!.amountCents)
        assertEquals(150, VoiceParser.parse("一块五")!!.amountCents)
        assertEquals(2500, VoiceParser.parse("25元")!!.amountCents)
        assertEquals("午饭", VoiceParser.parse("午饭花了25块钱")!!.note)
        assertEquals("午饭", VoiceParser.parse("午饭 ¥25")!!.note)
    }

    @Test fun handlesMissingCategoryAndRejectsInvalid() {
        assertEquals(VoiceParseResult(2500, null, null), VoiceParser.parse("25"))
        assertNull(VoiceParser.parse(""))
        assertNull(VoiceParser.parse("午饭"))
        assertNull(VoiceParser.parse("0元"))
        assertNull(VoiceParser.parse("今天天气不错"))
    }

    @Test fun parsesAdditionalChineseAndMixedMoneyUnits() {
        assertEquals(5, VoiceParser.parse("五分")!!.amountCents)
        assertEquals(5, VoiceParser.parse("5分")!!.amountCents)
        assertEquals(50, VoiceParser.parse("五角")!!.amountCents)
        assertEquals(50, VoiceParser.parse("5毛")!!.amountCents)
        assertEquals(2550, VoiceParser.parse("25块5")!!.amountCents)
        assertEquals(10500, VoiceParser.parse("一百零五")!!.amountCents)
        assertEquals(150, VoiceParser.parse("一块五毛")!!.amountCents)
        assertEquals(1203, VoiceParser.parse("十二块三分")!!.amountCents)
        assertEquals(3235, VoiceParser.parse("三十二块三毛五分")!!.amountCents)
        assertEquals(12000, VoiceParser.parse("一百二")!!.amountCents)
        assertNull(VoiceParser.parse("一百二")!!.categoryBuiltinKey)
        assertNull(VoiceParser.parse("一百二")!!.note)
        assertEquals(2550, VoiceParser.parse("￥25.5")!!.amountCents)
        assertEquals(3200, VoiceParser.parse("¥32元")!!.amountCents)
        assertEquals(1200, VoiceParser.parse("十二")!!.amountCents)
        assertEquals(50, VoiceParser.parse("0.5元")!!.amountCents)
        assertEquals(50, VoiceParser.parse("¥0.5")!!.amountCents)
    }

    @Test fun cleansNotesByRemovingAmountAndFillersButKeepingKeywords() {
        assertEquals(VoiceParseResult(2500, "food", "午饭"), VoiceParser.parse("午饭花了25块钱"))
        assertEquals(VoiceParseResult(2500, "food", "午饭"), VoiceParser.parse("午饭 ¥25"))
        assertEquals(VoiceParseResult(2500, "food", "午饭"), VoiceParser.parse("午饭用了25元"))
        assertEquals(VoiceParseResult(3250, "transport", "打车"), VoiceParser.parse("打车共三十二块五"))
        assertEquals(VoiceParseResult(8630, "daily", "超市"), VoiceParser.parse("超市一共86.3"))
        assertNull(VoiceParser.parse("一共25")!!.note)
        assertNull(VoiceParser.parse("花了25")!!.note)
        assertNull(VoiceParser.parse("花掉25")!!.note)
        assertNull(VoiceParser.parse("用了25")!!.note)
        assertNull(VoiceParser.parse("花25")!!.note)
        assertEquals(VoiceParseResult(3000, "social", "花店"), VoiceParser.parse("花店 30"))
        assertEquals(VoiceParseResult(3000, "transport", "共享单车"), VoiceParser.parse("共享单车30"))
        assertEquals(VoiceParseResult(2500, null, "随便买点"), VoiceParser.parse("随便买点，25"))
        assertEquals(VoiceParseResult(2500, "food", "午饭 很好吃"), VoiceParser.parse("  午饭   25   很好吃  "))
        assertEquals(VoiceParseResult(30000, "entertainment", "KTV"), VoiceParser.parse("KTV 300"))
    }

    @Test fun rejectsZeroNegativeMalformedAndOverflowAmounts() {
        listOf(
            "",
            "   ",
            "午饭",
            "0元",
            "0",
            "0.00元",
            "今天天气不错",
            "12.345元",
            "999999999999999999999元",
            "21474836.48元",
        ).forEach { assertNull(it, VoiceParser.parse(it)) }
        assertEquals(Int.MAX_VALUE, VoiceParser.parse("21474836.47元")!!.amountCents)
    }
}
