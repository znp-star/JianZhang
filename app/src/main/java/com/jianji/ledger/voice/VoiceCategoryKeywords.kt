package com.jianji.ledger.voice

/**
 * 语音文本分类关键词词典（纯 Kotlin）。
 *
 * key 为内置分类 builtinKey；同长度关键词冲突时按 [KEYWORDS] 声明顺序靠前者优先。
 * “超市”归 daily；“理发”归 other（不在词典内）；“红包”为转账类，不参与语音消费分类。
 */
object VoiceCategoryKeywords {
    val KEYWORDS: Map<String, List<String>> = linkedMapOf(
        "food" to listOf(
            "午饭", "早饭", "晚饭", "早餐", "午餐", "晚餐", "夜宵", "外卖",
            "奶茶", "咖啡", "瑞幸", "星巴克", "蜜雪冰城", "肯德基", "麦当劳",
            "食堂", "餐厅", "饭店", "火锅", "烧烤", "水果", "面", "饭",
            "早餐店", "面条", "米线", "螺蛳粉", "麻辣烫", "包子", "馒头", "饺子",
            "炸鸡", "披萨", "汉堡", "面包", "零食", "买菜", "菜市场", "饮料", "啤酒",
        ),
        "transport" to listOf(
            "打车", "滴滴", "地铁", "公交", "高铁", "火车", "机票", "加油", "停车", "哈啰",
            "出租车", "网约车", "飞机", "航班", "汽油", "油费", "过路费", "停车费",
            "共享单车", "单车", "大巴", "船票",
        ),
        "shopping" to listOf(
            "京东", "淘宝", "天猫", "拼多多", "抖音商城", "唯品会", "购物", "衣服", "鞋",
            "鞋子", "裤子", "裙子", "外套", "袜子", "包包", "化妆品", "护肤品",
            "数码", "手机", "电脑", "耳机", "家电", "商场", "百货", "得物",
        ),
        "daily" to listOf(
            "超市", "便利店", "屈臣氏", "名创优品", "盒马", "山姆", "日用品",
            "生活用品", "沃尔玛", "永辉超市", "大润发", "全家", "罗森", "洗护", "纸巾",
        ),
        "housing" to listOf(
            "房租", "水电", "电费", "水费", "燃气", "物业", "宽带",
            "水电费", "燃气费", "物业费", "天然气", "煤气", "网费", "暖气", "取暖费",
        ),
        "entertainment" to listOf(
            "电影", "猫眼", "淘票票", "腾讯视频", "爱奇艺", "哔哩哔哩", "游戏", "KTV",
            "优酷", "芒果TV", "网易云音乐", "QQ音乐", "演出", "门票", "景区", "旅游",
            "健身", "网吧", "剧本杀", "密室", "桌游",
        ),
        "medical" to listOf(
            "医院", "药房", "药店", "挂号", "体检", "买药", "看病",
            "药品", "医药", "诊所", "门诊", "急诊", "住院", "手术", "牙科", "眼科", "疫苗",
        ),
        "social" to listOf(
            "礼品", "礼物", "花店", "蛋糕", "鲜花", "生日蛋糕", "请客", "送礼", "份子钱", "随礼",
        ),
    )

    /**
     * 在 [text] 中查找命中的分类：最长关键词优先，同长度按声明顺序靠前者优先；
     * 英文字母不区分大小写；无命中返回 null（不强行归 other）。
     */
    fun match(text: String): String? {
        if (text.isEmpty()) return null
        var bestKey: String? = null
        var bestLength = 0
        for ((key, keywords) in KEYWORDS) {
            for (keyword in keywords) {
                if (keyword.isEmpty() || keyword.length <= bestLength) continue
                if (text.contains(keyword, ignoreCase = true)) {
                    bestKey = key
                    bestLength = keyword.length
                }
            }
        }
        return bestKey
    }
}
