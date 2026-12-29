package com.jianji.ledger.voice

import java.time.ZoneId

/** 语音文本解析结果：金额（分）、命中的内置分类 builtinKey（未命中为 null）、备注（可为 null）。 */
data class VoiceParseResult(
    val amountCents: Int,
    val categoryBuiltinKey: String?,
    val note: String?,
)

/**
 * 离线语音文本解析器（纯 Kotlin，无 Android / context 依赖）。
 *
 * - 金额：阿拉伯数字（可选 ¥/￥ 前缀、最多两位小数、可带元/块/圆/块钱单位或无单位纯数字）；
 *   中文数字口语金额（“二十五块八”=2580、“三十二块五”=3250、“一百二”=12000、“十二块三角”=1230、
 *   “五毛/五角”=50、“一块五”=150、“五分”=5）以及混合表达（“25块5”=2550）。
 * - 分类：原文（去空白）经 [VoiceCategoryKeywords.match] 匹配，未命中返回 null。
 * - 备注：去掉金额片段与填充词后剩余文本，保留分类关键词；空白归一化，去首尾标点/空白，空则 null。
 */
object VoiceParser {
    private const val CN_DIGITS = "零〇一二两三四五六七八九"
    private const val CN_NUMERALS = "零〇一二两三四五六七八九十百千万亿壹贰叁肆伍陆柒捌玖拾佰仟萬"
    private const val SMALL_DIGITS = "零〇一二两三四五六七八九\\d"

    private const val ARABIC_YUAN = "\\d+(?:\\.\\d{1,2})?"
    private const val ARABIC_YUAN_BOUNDED = "(?<![\\d.])($ARABIC_YUAN)(?!\\d|\\.\\d)"
    private const val YUAN_UNITS = "(?:块钱|块|元|圆)"

    // 阿拉伯数字 + 货币符号前缀，如“¥25”“￥32.50元”
    private val CURRENCY_PREFIXED = Regex(
        "[¥￥]\\s*($ARABIC_YUAN)(?!\\d|\\.\\d)(?:\\s*$YUAN_UNITS)?",
    )

    // 阿拉伯数字 + 元/块/圆 + 可选角分（“25元”“25块5”“25块5毛”“25元5分”“25块5毛5分”）
    private val ARABIC_WITH_UNIT = Regex(
        "$ARABIC_YUAN_BOUNDED\\s*$YUAN_UNITS(?:" +
            "(?:\\s*([$SMALL_DIGITS])\\s*[毛角](?:\\s*([$SMALL_DIGITS])\\s*分?)?)" +
            "|(?:\\s*([$SMALL_DIGITS])\\s*分)" +
            "|([$SMALL_DIGITS])(?![$SMALL_DIGITS])" +
            ")?",
    )

    // 中文数字 + 元/块/圆 + 可选角分（“二十五块八”“十二块三角”“一块五毛”）
    private val CHINESE_WITH_UNIT = Regex(
        "([$CN_NUMERALS]+)\\s*$YUAN_UNITS(?:" +
            "(?:\\s*([$SMALL_DIGITS])\\s*[毛角](?:\\s*([$SMALL_DIGITS])\\s*分?)?)" +
            "|(?:\\s*([$SMALL_DIGITS])\\s*分)" +
            "|([$SMALL_DIGITS])(?![$SMALL_DIGITS])" +
            ")?",
    )

    // 单独的角/毛：“五毛”“五角”“15毛”“五毛五”
    private val ARABIC_JIAO = Regex(
        "(?<![\\d.])(\\d+|[$CN_DIGITS])\\s*[毛角](?:\\s*([$SMALL_DIGITS])\\s*分)?",
    )

    // 单独的分：“5分”“五分”
    private val ARABIC_FEN = Regex(
        "(?<![\\d.])(\\d+|[$CN_DIGITS])\\s*分",
    )

    // 多字中文数字 + 角/分：“十五毛”“十五分”
    private val CHINESE_JIAO = Regex(
        "([$CN_NUMERALS]+)\\s*[毛角](?:\\s*([$SMALL_DIGITS])\\s*分)?",
    )
    private val CHINESE_FEN = Regex(
        "([$CN_NUMERALS]+)\\s*分",
    )

    // 无单位纯阿拉伯数字（“午饭 25”“超市 86.3”“午饭25”）
    private val ARABIC_PLAIN = Regex(
        "(?<![\\d.¥￥])(\\d+(?:\\.\\d{1,2})?)(?!\\d|\\.\\d)(?!\\s*(?:块钱|块|元|圆|毛|角|分))",
    )

    // 无单位中文数字（“一百二”=120 元）
    private val CHINESE_PLAIN = Regex(
        "([$CN_NUMERALS]+)",
    )

    // 填充词：长词优先，避免“花了/花掉/一共”被拆开
    private val FILLER_REGEX = Regex("一共|花了|花掉|用了|花|共")

    fun parse(rawText: String, zone: ZoneId = ZoneId.systemDefault()): VoiceParseResult? {
        if (rawText.isBlank()) return null
        val amount = findAmount(rawText) ?: return null
        val categoryKey = VoiceCategoryKeywords.match(rawText.filterNot { it.isWhitespace() })
        val note = extractNote(rawText, amount.range.first, amount.range.last)
        return VoiceParseResult(amount.cents, categoryKey, note)
    }

    private data class AmountMatch(val cents: Int, val range: IntRange)

    private fun findAmount(text: String): AmountMatch? {
        // 1. 货币符号前缀的阿拉伯金额
        CURRENCY_PREFIXED.find(text)?.let { m ->
            val cents = parseArabicYuan(m.groupValues[1])
            if (cents != null && cents > 0) return AmountMatch(cents, m.range)
        }

        // 2. 阿拉伯数字 + 元/块/圆（含角分）
        ARABIC_WITH_UNIT.find(text)?.let { m ->
            val base = parseArabicYuan(m.groupValues[1])
            if (base != null) {
                val extra = fractionalCents(
                    jiao = m.groupValues[2].ifEmpty { m.groupValues[5] },
                    fen = m.groupValues[3].ifEmpty { m.groupValues[4] },
                )
                val cents = addCents(base, extra)
                if (cents != null && cents > 0) return AmountMatch(cents, m.range)
            }
        }

        // 3. 中文数字 + 元/块/圆（含角分）
        CHINESE_WITH_UNIT.find(text)?.let { m ->
            val yuan = ChineseNumberParser.parseInteger(m.groupValues[1]) ?: return@let
            if (yuan < 0) return@let
            val base = multiplyCents(yuan.toLong(), 100L) ?: return@let
            val extra = fractionalCents(
                jiao = m.groupValues[2].ifEmpty { m.groupValues[5] },
                fen = m.groupValues[3].ifEmpty { m.groupValues[4] },
            )
            val cents = addCents(base, extra)
            if (cents != null && cents > 0) return AmountMatch(cents, m.range)
        }

        // 4. 单独的毛/角（“五毛”“五角”“15毛”）
        ARABIC_JIAO.find(text)?.let { m ->
            val jiaoValue = parseSmallValue(m.groupValues[1]) ?: return@let
            val fenValue = if (m.groupValues[2].isEmpty()) 0 else parseSmallValue(m.groupValues[2]) ?: return@let
            val base = multiplyCents(jiaoValue.toLong(), 10L) ?: return@let
            val cents = addCents(base, fenValue) ?: return@let
            if (cents > 0) return AmountMatch(cents, m.range)
        }

        // 5. 单独的分（“5分”“五分”，按分计）
        ARABIC_FEN.find(text)?.let { m ->
            val fenValue = parseSmallValue(m.groupValues[1]) ?: return@let
            if (fenValue > 0) return AmountMatch(fenValue, m.range)
        }

        // 6. 多字中文数字 + 角/分
        CHINESE_JIAO.find(text)?.let { m ->
            val jiaoValue = ChineseNumberParser.parseInteger(m.groupValues[1]) ?: return@let
            if (jiaoValue < 0) return@let
            val fenValue = if (m.groupValues[2].isEmpty()) 0 else parseSmallValue(m.groupValues[2]) ?: return@let
            val base = multiplyCents(jiaoValue.toLong(), 10L) ?: return@let
            val cents = addCents(base, fenValue) ?: return@let
            if (cents > 0) return AmountMatch(cents, m.range)
        }
        CHINESE_FEN.find(text)?.let { m ->
            val fenValue = ChineseNumberParser.parseInteger(m.groupValues[1]) ?: return@let
            if (fenValue > 0) return AmountMatch(fenValue, m.range)
        }

        // 7. 无单位纯阿拉伯数字（按元计）
        ARABIC_PLAIN.find(text)?.let { m ->
            val cents = parseArabicYuan(m.groupValues[1])
            if (cents != null && cents > 0) return AmountMatch(cents, m.range)
        }

        // 8. 无单位中文数字（按元计，如“一百二”=12000 分）
        CHINESE_PLAIN.find(text)?.let { m ->
            val yuan = ChineseNumberParser.parseInteger(m.groupValues[1]) ?: return@let
            if (yuan <= 0) return@let
            val cents = multiplyCents(yuan.toLong(), 100L) ?: return@let
            if (cents > 0) return AmountMatch(cents, m.range)
        }
        return null
    }

    /** 解析阿拉伯数字元金额为分；非法或超过 Int 分上限返回 null。 */
    private fun parseArabicYuan(text: String): Int? {
        val dot = text.indexOf('.')
        val integerPart = if (dot >= 0) text.substring(0, dot) else text
        val fractionPart = if (dot >= 0) text.substring(dot + 1) else ""
        if (integerPart.isEmpty() || fractionPart.length > 2) return null
        val yuan = integerPart.toLongOrNull() ?: return null
        val base = multiplyCents(yuan, 100L) ?: return null
        val fraction = when (fractionPart.length) {
            0 -> 0
            1 -> fractionPart.toInt() * 10
            else -> fractionPart.toInt()
        }
        return addCents(base, fraction)
    }

    private fun parseSmallValue(text: String): Int? {
        if (text.isEmpty()) return null
        if (text.all { it.isDigit() }) return text.toIntOrNull()
        if (text.length != 1) return null
        return singleDigit(text[0])
    }

    private fun singleDigit(c: Char): Int? = when (c) {
        in '0'..'9' -> c - '0'
        '零', '〇' -> 0
        '一', '壹' -> 1
        '二', '两', '贰' -> 2
        '三', '叁' -> 3
        '四', '肆' -> 4
        '五', '伍' -> 5
        '六', '陆' -> 6
        '七', '柒' -> 7
        '八', '捌' -> 8
        '九', '玖' -> 9
        else -> null
    }

    private fun fractionalCents(jiao: String, fen: String): Int {
        val j = if (jiao.isEmpty()) 0 else singleDigit(jiao[0]) ?: 0
        val f = if (fen.isEmpty()) 0 else singleDigit(fen[0]) ?: 0
        return j * 10 + f
    }

    /** 元→分换算（允许 0，便于“0.5 元”等小数金额）；超过 Int 分上限返回 null。 */
    private fun multiplyCents(value: Long, multiplier: Long): Int? {
        if (value < 0) return null
        if (value > Int.MAX_VALUE.toLong() / multiplier) return null
        return (value * multiplier).toInt()
    }

    private fun addCents(base: Int, extra: Int): Int? {
        if (base < 0 || extra < 0) return null
        val sum = base.toLong() + extra.toLong()
        if (sum > Int.MAX_VALUE.toLong()) return null
        return sum.toInt()
    }

    /** 去掉金额片段与填充词，压缩空白并清理首尾标点；空则返回 null。 */
    private fun extractNote(rawText: String, amountStart: Int, amountEnd: Int): String? {
        val remaining = buildString {
            append(rawText, 0, amountStart)
            append(rawText, amountEnd + 1, rawText.length)
        }
        val withoutFillers = stripFillers(remaining)
        return cleanNote(withoutFillers)
    }

    /**
     * 去掉填充词（花了/用了/花掉/一共/花/共），但跳过分类关键词覆盖的位置，
     * 避免误删“花店”“共享单车”等关键词中的字。
     */
    private fun stripFillers(text: String): String {
        if (text.isEmpty()) return text
        val protected = BooleanArray(text.length)
        for (keywords in VoiceCategoryKeywords.KEYWORDS.values) {
            for (keyword in keywords) {
                if (keyword.isEmpty()) continue
                var idx = text.indexOf(keyword, ignoreCase = true)
                while (idx >= 0) {
                    for (i in idx until idx + keyword.length) protected[i] = true
                    idx = text.indexOf(keyword, idx + 1, ignoreCase = true)
                }
            }
        }
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val match = FILLER_REGEX.find(text, i)?.takeIf { it.range.first == i }
            if (match != null) {
                var overlapsProtected = false
                for (j in match.range) {
                    if (protected[j]) {
                        overlapsProtected = true
                        break
                    }
                }
                if (!overlapsProtected) {
                    i = match.range.last + 1
                    continue
                }
            }
            sb.append(text[i])
            i++
        }
        return sb.toString()
    }

    private fun cleanNote(text: String): String? {
        val normalized = normalizeWhitespace(text)
        var start = 0
        var end = normalized.length
        while (start < end && !normalized[start].isLetterOrDigit()) start++
        while (end > start && !normalized[end - 1].isLetterOrDigit()) end--
        if (start >= end) return null
        val result = normalized.substring(start, end).trim()
        return result.ifEmpty { null }
    }

    private fun normalizeWhitespace(text: String): String {
        val sb = StringBuilder(text.length)
        var lastWasSpace = false
        for (ch in text) {
            if (ch.isWhitespace()) {
                if (!lastWasSpace) sb.append(' ')
                lastWasSpace = true
            } else {
                sb.append(ch)
                lastWasSpace = false
            }
        }
        return sb.toString()
    }
}
