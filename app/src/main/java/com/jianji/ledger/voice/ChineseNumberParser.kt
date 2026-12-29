package com.jianji.ledger.voice

/**
 * 中文整数解析器（纯 Kotlin、无 Android 依赖）。
 *
 * 支持：零〇一二两三四五六七八九十百千万亿 + 大写 零壹贰叁肆伍陆柒捌玖拾佰仟萬。
 * 口语省略末位规则：单位后直接跟单个数字且句子结束（或后接更大单位，如“一百二万”）时补零，
 * 如“一百二”=120、“两千三百”=2300、“一万二”=12000。
 * 非法输入（空串、未知字符、连续单位、开头“百/千/万/亿”、连续零、溢出 Int）返回 null。
 */
object ChineseNumberParser {
    private const val TEN = 10L
    private const val HUNDRED = 100L
    private const val THOUSAND = 1000L
    private const val TEN_THOUSAND = 10_000L
    private const val HUNDRED_MILLION = 100_000_000L

    fun parseInteger(text: String): Int? {
        if (text.isEmpty()) return null

        var total = 0L
        var section = 0L
        var number = -1L
        // 当前万段内最近使用的 十/百/千，用于校验单位递减与口语省略
        var lastUnit = 0L
        // 口语省略末位时，末尾单个数字应乘的系数（最近单位 / 10）
        var omittedMultiplier = 0L
        var prevWasZero = false
        var afterBigUnit = false
        var hasWan = false
        var hasYi = false
        var seenAny = false

        for (i in text.indices) {
            val c = text[i]
            val digit = digitOf(c)
            if (digit != null) {
                if (digit == 0L) {
                    if (!seenAny) {
                        // 仅允许单独一个“零/〇”表示 0
                        return if (i == text.lastIndex) 0 else null
                    }
                    if (prevWasZero || number != -1L) return null
                    prevWasZero = true
                    omittedMultiplier = 0
                    continue
                }
                if (prevWasZero) {
                    prevWasZero = false
                } else if (number != -1L) {
                    // 两个非零数字之间缺少单位，如“一二”
                    return null
                }
                number = digit
                afterBigUnit = false
                seenAny = true
                continue
            }

            val unit = unitOf(c) ?: return null
            if (prevWasZero) return null

            if (unit == TEN || unit == HUNDRED || unit == THOUSAND) {
                if (lastUnit != 0L && unit >= lastUnit) return null
                var n = number
                if (n == -1L) {
                    val implicitOne = unit == TEN && (
                        lastUnit > TEN ||
                            (lastUnit == 0L && !afterBigUnit && total == 0L && section == 0L)
                        )
                    if (!implicitOne) return null
                    n = 1L
                }
                section += n * unit
                number = -1L
                lastUnit = unit
                omittedMultiplier = unit / 10
                afterBigUnit = false
                seenAny = true
            } else if (unit == TEN_THOUSAND) {
                if (hasWan) return null
                if (number == -1L && section == 0L) return null
                val pending = pendingValue(number, omittedMultiplier, lastUnit)
                total += (section + pending) * unit
                hasWan = true
                number = -1L
                section = 0L
                lastUnit = 0L
                omittedMultiplier = unit / 10
                afterBigUnit = true
                seenAny = true
            } else if (unit == HUNDRED_MILLION) {
                if (hasYi) return null
                if (number == -1L && section == 0L && total == 0L) return null
                val pending = pendingValue(number, omittedMultiplier, lastUnit)
                total = (total + section + pending) * unit
                hasYi = true
                hasWan = false
                number = -1L
                section = 0L
                lastUnit = 0L
                omittedMultiplier = unit / 10
                afterBigUnit = true
                seenAny = true
            } else {
                return null
            }
        }

        if (!seenAny || prevWasZero) return null
        if (number != -1L) {
            section += if (omittedMultiplier > 0L) number * omittedMultiplier else number
        }
        val result = total + section
        if (result > Int.MAX_VALUE) return null
        return result.toInt()
    }

    /**
     * 计算单位（万/亿）前挂起的数字：只有百/千之后的口语省略才放大（如“一百二万”=120 万），
     * 其余情况按原数字处理。
     */
    private fun pendingValue(number: Long, omittedMultiplier: Long, lastUnit: Long): Long {
        if (number == -1L) return 0L
        return if (omittedMultiplier > 0L && lastUnit >= HUNDRED) number * omittedMultiplier else number
    }

    private fun digitOf(c: Char): Long? = when (c) {
        '零', '〇', '0' -> 0L
        '一', '壹' -> 1L
        '二', '两', '贰' -> 2L
        '三', '叁' -> 3L
        '四', '肆' -> 4L
        '五', '伍' -> 5L
        '六', '陆' -> 6L
        '七', '柒' -> 7L
        '八', '捌' -> 8L
        '九', '玖' -> 9L
        else -> null
    }

    private fun unitOf(c: Char): Long? = when (c) {
        '十', '拾' -> TEN
        '百', '佰' -> HUNDRED
        '千', '仟' -> THOUSAND
        '万', '萬' -> TEN_THOUSAND
        '亿' -> HUNDRED_MILLION
        else -> null
    }
}
