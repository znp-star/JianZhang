package com.jianji.ledger.data

import com.jianji.ledger.domain.Category

sealed interface CategoryOpResult {
    data class Success(val id: Long? = null) : CategoryOpResult

    data class Error(val message: String) : CategoryOpResult
}

object CategoryRules {
    const val MAX_NAME_LENGTH = 8
    const val RESERVED_PENDING_NAME = "待分类"

    /** 原型 v0.4 自定义分类可选低饱和色（九色，与内置分类同一色板）。 */
    val CUSTOM_COLORS: List<String> = listOf(
        "#C07A4E",
        "#4E80BE",
        "#8578BE",
        "#4B9A99",
        "#B76D8C",
        "#BE6161",
        "#C29A3E",
        "#8B97A9",
        "#1F55D6",
    )

    /**
     * 校验分类名称（先去除首尾空白），合法返回 null，否则返回用户可见的中文错误文案。
     */
    fun validateName(rawName: String, existing: List<Category>, excludeId: Long? = null): String? {
        val name = rawName.trim()
        if (name.isEmpty()) return "请输入分类名称"
        if (name.length > MAX_NAME_LENGTH) return "分类名称最多 $MAX_NAME_LENGTH 个字"
        if (name == RESERVED_PENDING_NAME) return "“$RESERVED_PENDING_NAME”是系统项，不能用作分类名"
        val duplicate = existing.any { it.id != excludeId && it.name == name }
        if (duplicate) return "已有同名分类「$name」"
        return null
    }

    /**
     * 将 [from] 与 [to] 位置的元素互换（对应计划断言：moveItem([1,2,3], 2, 0) == [3,2,1]）；越界时原样返回。
     */
    fun moveItem(list: List<Long>, from: Int, to: Int): List<Long> {
        if (from !in list.indices || to !in list.indices) return list
        if (from == to) return list
        val result = list.toMutableList()
        val item = result[from]
        result[from] = result[to]
        result[to] = item
        return result
    }
}
