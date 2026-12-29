package com.jianji.ledger.update

object VersionComparator {
    private const val MAX_SEGMENTS = 4

    /**
     * 归一化版本号为数字段列表：去掉前导 v/V，忽略 `-` 后的后缀，
     * 按 `.` 拆分为 1..4 段纯数字；任一段非法返回 null。
     */
    fun normalize(versionName: String): List<Int>? {
        val core = versionName.removePrefix("v").removePrefix("V").substringBefore("-")
        if (core.isEmpty()) return null
        val parts = core.split(".")
        if (parts.size > MAX_SEGMENTS) return null
        val segments = ArrayList<Int>(parts.size)
        for (part in parts) {
            if (part.isEmpty() || !part.all { it in '0'..'9' }) return null
            segments += part.toIntOrNull() ?: return null
        }
        return segments
    }

    /** 仅当候选版本高于当前版本时返回 true；任一方非法或相等、更低返回 false。 */
    fun isNewer(candidate: String, current: String): Boolean {
        val candidateParts = normalize(candidate) ?: return false
        val currentParts = normalize(current) ?: return false
        val length = maxOf(candidateParts.size, currentParts.size)
        for (index in 0 until length) {
            val candidateValue = candidateParts.getOrElse(index) { 0 }
            val currentValue = currentParts.getOrElse(index) { 0 }
            if (candidateValue != currentValue) return candidateValue > currentValue
        }
        return false
    }
}
