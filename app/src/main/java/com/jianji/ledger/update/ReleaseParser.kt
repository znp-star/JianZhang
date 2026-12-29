package com.jianji.ledger.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ReleaseParser(
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = false },
) {
    fun parse(raw: String): UpdateInfo? {
        return try {
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val tagName = root.stringOrNull("tag_name")?.takeIf { it.isNotBlank() } ?: return null
            val releaseUrl = root.stringOrNull("html_url").orEmpty()
            val notes = root.stringOrNull("body").orEmpty()
            val assets = root["assets"] as? JsonArray ?: return null
            val apk = assets.mapNotNull { it as? JsonObject }
                .firstOrNull { it.stringOrNull("name")?.endsWith(".apk") == true }
                ?: return null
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
