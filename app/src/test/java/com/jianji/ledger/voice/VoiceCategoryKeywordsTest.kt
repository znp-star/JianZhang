package com.jianji.ledger.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCategoryKeywordsTest {
    @Test fun longestKeywordWinsAndMappingMatchesSpec() {
        assertEquals("food", VoiceCategoryKeywords.match("午饭"))
        assertEquals("food", VoiceCategoryKeywords.match("美团外卖"))
        assertEquals("daily", VoiceCategoryKeywords.match("超市"))
        assertEquals("transport", VoiceCategoryKeywords.match("打车"))
        assertEquals("housing", VoiceCategoryKeywords.match("房租"))
        assertEquals("entertainment", VoiceCategoryKeywords.match("电影票"))
        assertEquals("medical", VoiceCategoryKeywords.match("买药"))
        assertNull(VoiceCategoryKeywords.match("随便买点东西"))
    }

    @Test fun declaresAllBuiltinKeysInOrder() {
        assertEquals(
            listOf("food", "transport", "shopping", "daily", "housing", "entertainment", "medical", "social"),
            VoiceCategoryKeywords.KEYWORDS.keys.toList(),
        )
        assertTrue(VoiceCategoryKeywords.KEYWORDS.values.all { it.isNotEmpty() })
    }

    @Test fun coversSpokenKeywordsForEveryCategory() {
        mapOf(
            "food" to listOf("午饭", "早饭", "晚饭", "早餐", "午餐", "晚餐", "夜宵", "外卖", "奶茶", "咖啡", "瑞幸", "星巴克", "蜜雪冰城", "肯德基", "麦当劳", "食堂", "餐厅", "饭店", "火锅", "烧烤", "水果", "面", "饭"),
            "transport" to listOf("打车", "滴滴", "地铁", "公交", "高铁", "火车", "机票", "加油", "停车", "哈啰"),
            "shopping" to listOf("京东", "淘宝", "天猫", "拼多多", "抖音商城", "唯品会", "购物", "衣服", "鞋"),
            "daily" to listOf("超市", "便利店", "屈臣氏", "名创优品", "盒马", "山姆", "日用品"),
            "housing" to listOf("房租", "水电", "电费", "水费", "燃气", "物业", "宽带"),
            "entertainment" to listOf("电影", "猫眼", "淘票票", "腾讯视频", "爱奇艺", "哔哩哔哩", "游戏", "KTV"),
            "medical" to listOf("医院", "药房", "药店", "挂号", "体检", "买药", "看病"),
            "social" to listOf("礼品", "礼物", "花店", "蛋糕"),
        ).forEach { (key, words) ->
            words.forEach { assertEquals(it, key, VoiceCategoryKeywords.match(it)) }
        }
    }

    @Test fun prefersLongestKeywordAndKeepsCategoryKeywordsProtected() {
        assertEquals("food", VoiceCategoryKeywords.match("早餐店"))
        assertEquals("food", VoiceCategoryKeywords.match("火锅店"))
        assertEquals("transport", VoiceCategoryKeywords.match("共享单车"))
        assertEquals("entertainment", VoiceCategoryKeywords.match("ktv"))
        assertEquals("shopping", VoiceCategoryKeywords.match("抖音商城"))
        assertEquals("social", VoiceCategoryKeywords.match("生日蛋糕"))
        assertEquals("medical", VoiceCategoryKeywords.match("去医院看病"))
    }

    @Test fun returnsNullWhenNoKeywordOrOtherCategory() {
        listOf("", "   ", "随便买点东西", "理发", "红包", "25", "今天天气不错").forEach {
            assertNull(it, VoiceCategoryKeywords.match(it))
        }
    }
}
