package com.jianji.ledger.data

object CommonNotes {
    const val MAX = 10

    /**
     * 添加常用备注：去首尾空白；空白原样返回；已存在则去重后置顶；最多保留 [MAX] 条。
     */
    fun add(notes: List<String>, rawText: String): List<String> {
        val text = rawText.trim()
        if (text.isEmpty()) return notes
        return (listOf(text) + notes.filter { it != text }).take(MAX)
    }

    /**
     * 删除指定下标备注；越界时安全返回原列表。
     */
    fun removeAt(notes: List<String>, index: Int): List<String> {
        if (index !in notes.indices) return notes
        return notes.toMutableList().apply { removeAt(index) }
    }
}
