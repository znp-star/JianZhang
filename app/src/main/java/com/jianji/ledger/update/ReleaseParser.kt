package com.jianji.ledger.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ReleaseParser(
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = false },
) {
    /**
     * 解析最新 Release；当 Release 提供分 ABI 的多个 APK 时，按 [deviceAbis] 优先匹配当前设备架构，
     * 未提供或匹配不到时默认选择 arm64-v8a（兼容旧的单一 APK 附件与旧版本调用方）。
     */
    fun parse(raw: String, deviceAbis: List<String> = emptyList()): UpdateInfo? {
        return try {
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val tagName = root.stringOrNull("tag_name")?.takeIf { it.isNotBlank() } ?: return null
            val releaseUrl = root.stringOrNull("html_url").orEmpty()
            val notes = root.stringOrNull("body").orEmpty()
            val assets = root["assets"] as? JsonArray ?: return null
            val apk = selectApk(assets.mapNotNull { it as? JsonObject }, deviceAbis) ?: return null
            val downloadUrl = apk.stringOrNull("browser_download_url") ?: return null
            if (!downloadUrl.startsWith("https://")) return null
            val size = apk.longOrNull("size") ?: return null
            if (size <= 0L) return null
            UpdateInfo(
                versionName = tagName.removePrefix("v"),
                notes = notes,
                apkSizeBytes = size,
                downloadUrl = downloadUrl,
                releaseUrl = releaseUrl,
                sha256 = null,
            )
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
    }

    private fun selectApk(assets: List<JsonObject>, deviceAbis: List<String>): JsonObject? {
        val apks = assets.filter { it.stringOrNull("name")?.endsWith(".apk", ignoreCase = true) == true }
        if (apks.isEmpty()) return null
        val abiAssets = apks.filter { asset ->
            val name = asset.stringOrNull("name") ?: return@filter false
            KNOWN_ABIS.any { supportsAbi(name, it) }
        }
        // 单一通用 APK：保持原有行为，取第一个 .apk
        if (abiAssets.isEmpty()) return apks.first()
        val wanted = (deviceAbis + KNOWN_ABIS).map { it.lowercase() }.distinct()
        for (abi in wanted) {
            abiAssets.firstOrNull { asset ->
                val name = asset.stringOrNull("name") ?: return@firstOrNull false
                supportsAbi(name, abi)
            }?.let { return it }
        }
        return abiAssets.first()
    }

    private fun supportsAbi(assetName: String, abi: String): Boolean {
        val lower = assetName.lowercase()
        val token = abi.lowercase()
        return lower.endsWith("-$token.apk") ||
            lower.contains("-$token-") ||
            lower.contains("_$token.") ||
            lower.contains("_${token}_")
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull || !primitive.isString) return null
        return primitive.content
    }

    private fun JsonObject.longOrNull(key: String): Long? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive is JsonNull || primitive.isString) return null
        return primitive.content.toLongOrNull()
    }
}
