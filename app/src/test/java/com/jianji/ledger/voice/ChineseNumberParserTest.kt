package com.jianji.ledger.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChineseNumberParserTest {
    @Test fun parsesStandardAndColloquialIntegers() {
        mapOf(
            "二十五" to 25,
            "三十二" to 32,
            "一百二" to 120,
            "一百零五" to 105,
            "两千三百" to 2300,
            "十" to 10,
            "十二" to 12,
            "两" to 2,
            "一万二" to 12000,
            "壹佰贰拾" to 120,
        ).forEach { (k, v) -> assertEquals(k, v, ChineseNumberParser.parseInteger(k)) }
        listOf("", "abc", "十十", "百", "一百零零").forEach { assertNull(it, ChineseNumberParser.parseInteger(it)) }
    }

    @Test fun parsesAdditionalValidVariants() {
        mapOf(
            "零" to 0,
            "〇" to 0,
            "一" to 1,
            "九" to 9,
            "十五" to 15,
            "二十" to 20,
            "一百" to 100,
            "一百零五" to 105,
            "两百五" to 250,
            "三百五" to 350,
            "一千二" to 1200,
            "两千三百" to 2300,
            "一万零五" to 10005,
            "一万二千三百" to 12300,
            "十万" to 100000,
            "十二万" to 120000,
            "一百二万" to 1200000,
            "一亿二" to 120000000,
            "一亿零五万" to 100050000,
            "壹仟贰佰叁拾肆" to 1234,
            "贰万" to 20000,
            "一萬二" to 12000,
            "二十一亿四千七百四十八万三千六百四十七" to Int.MAX_VALUE,
        ).forEach { (k, v) -> assertEquals(k, v, ChineseNumberParser.parseInteger(k)) }
    }

    @Test fun rejectsMalformedOrOverflowInputs() {
        listOf(
            "",
            " ",
            "abc",
            "12",
            "十十",
            "百",
            "千",
            "万",
            "亿",
            "一百零零",
            "一百零",
            "一二",
            "一两",
            "一百二三",
            "一百百",
            "一百千",
            "一万万",
            "一亿亿",
            "一万十",
            "零五",
            "零零",
            " 十",
            "十 ",
            "一百元",
            "二十二亿",
            "二十一亿四千七百四十八万三千六百四十八",
            "九千九百九十九万亿",
        ).forEach { assertNull(it, ChineseNumberParser.parseInteger(it)) }
    }
}
