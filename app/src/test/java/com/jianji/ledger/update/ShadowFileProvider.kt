package com.jianji.ledger.update

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.xmlpull.v1.XmlPullParser

/**
 * 仅用于 Robolectric（Windows 宿主）的 FileProvider 测试替身。
 *
 * androidx FileProvider 的 SimplePathStrategy 以硬编码 "/" 拼接根路径做前缀匹配，
 * 在 Windows 上 java.io.File 使用 "\" 分隔符，真实实现必然找不到已配置的根目录。
 * 本 shadow 仍通过 PackageManager 读取合并后 Manifest 的 provider 与 @xml/file_paths，
 * 按与 FileProvider 相同的 cache-path 根目录规则校验文件并生成 content:// URI。
 */
@Implements(FileProvider::class)
class ShadowFileProvider {
    companion object {
        @JvmStatic
        @Implementation
        fun getUriForFile(context: Context, authority: String, file: File): Uri {
            val info = context.packageManager.resolveContentProvider(authority, PackageManager.GET_META_DATA)
                ?: throw IllegalArgumentException("Couldn't find provider for authority $authority")
            val parser = info.loadXmlMetaData(context.packageManager, "android.support.FILE_PROVIDER_PATHS")
                ?: throw IllegalArgumentException("Missing android.support.FILE_PROVIDER_PATHS meta-data")

            val roots = mutableListOf<Pair<String, File>>()
            try {
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "cache-path") {
                        val name = parser.getAttributeValue(null, "name")
                        val path = parser.getAttributeValue(null, "path") ?: ""
                        roots += name to File(context.cacheDir, path)
                    }
                    event = parser.next()
                }
            } finally {
                parser.close()
            }

            val canonicalFile = file.canonicalFile
            val matched = roots
                .map { (name, root) -> name to root.canonicalFile }
                .filter { (_, root) -> canonicalFile.path.startsWith(root.path + File.separator) }
                .maxByOrNull { (_, root) -> root.path.length }
                ?: throw IllegalArgumentException(
                    "Failed to find configured root that contains ${canonicalFile.path}",
                )
            val relative = canonicalFile.path.substring(matched.second.path.length + 1)
            return Uri.Builder()
                .scheme("content")
                .authority(authority)
                .appendPath(matched.first)
                .appendPath(relative)
                .build()
        }
    }
}
