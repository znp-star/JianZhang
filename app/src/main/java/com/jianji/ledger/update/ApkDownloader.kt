package com.jianji.ledger.update

import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

sealed interface DownloadResult {
    data class Success(val file: File) : DownloadResult
    data object Cancelled : DownloadResult
    data class Failed(val message: String) : DownloadResult
}

fun interface StreamFetcher {
    fun open(url: String): InputStream
}

/** 把重定向 Location 解析为绝对地址，且仅允许 https（相对地址按当前地址解析）。 */
internal fun resolveHttpsRedirect(currentUrl: String, location: String?): String? {
    if (location.isNullOrBlank()) return null
    val resolved = runCatching { URL(URL(currentUrl), location).toString() }.getOrNull() ?: return null
    return resolved.takeIf { it.startsWith("https://") }
}

class UrlStreamFetcher : StreamFetcher {
    override fun open(url: String): InputStream {
        require(url.startsWith("https://")) { "仅支持 HTTPS" }
        var currentUrl = url
        var redirects = 0
        while (true) {
            val connection = URL(currentUrl).openConnection() as HttpsURLConnection
            try {
                connection.connectTimeout = 15_000
                // GitHub Release 附件可能较大，读超时放宽到 30 秒，避免弱网下误判失败。
                connection.readTimeout = 30_000
                connection.instanceFollowRedirects = false
                connection.requestMethod = "GET"
                connection.setRequestProperty("User-Agent", "JianZhang-Android")
                val code = connection.responseCode
                if (code in REDIRECT_CODES) {
                    val next = resolveHttpsRedirect(currentUrl, connection.getHeaderField("Location"))
                    connection.disconnect()
                    if (next == null || redirects >= MAX_REDIRECTS) {
                        throw IOException("HTTP $code")
                    }
                    currentUrl = next
                    redirects++
                    continue
                }
                if (code != HttpsURLConnection.HTTP_OK) {
                    throw IOException("HTTP $code")
                }
                // 流关闭时一并断开连接，避免底层连接泄漏。
                return object : FilterInputStream(connection.inputStream) {
                    override fun close() {
                        try {
                            super.close()
                        } finally {
                            connection.disconnect()
                        }
                    }
                }
            } catch (t: Throwable) {
                connection.disconnect()
                throw t
            }
        }
    }

    private companion object {
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        const val MAX_REDIRECTS = 5
    }
}

class ApkDownloader(
    private val fetcher: StreamFetcher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun download(
        info: UpdateInfo,
        targetDir: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): DownloadResult = withContext(ioDispatcher) {
        val safeVersion = info.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(targetDir, "jianzhang-$safeVersion.apk")
        val part = File(targetDir, "${target.name}.part")
        try {
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                return@withContext DownloadResult.Failed(STORAGE_FAILED_MESSAGE)
            }
            coroutineContext.ensureActive()
            var downloaded = 0L
            fetcher.open(info.downloadUrl).use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                        downloaded += read
                        val total = if (info.apkSizeBytes > 0) info.apkSizeBytes else downloaded
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }
            coroutineContext.ensureActive()
            if (downloaded <= 0L || (info.apkSizeBytes > 0L && downloaded != info.apkSizeBytes)) {
                part.delete()
                return@withContext DownloadResult.Failed(INCOMPLETE_MESSAGE)
            }
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            if (!target.isFile || target.length() <= 0L) {
                target.delete()
                return@withContext DownloadResult.Failed(STORAGE_FAILED_MESSAGE)
            }
            DownloadResult.Success(target)
        } catch (e: CancellationException) {
            part.delete()
            DownloadResult.Cancelled
        } catch (e: Exception) {
            part.delete()
            DownloadResult.Failed(STORAGE_FAILED_MESSAGE)
        }
    }

    private companion object {
        const val BUFFER_SIZE = 8 * 1024
        const val INCOMPLETE_MESSAGE = "下载不完整，请重试"
        const val STORAGE_FAILED_MESSAGE = "下载失败，请检查网络或存储空间"
    }
}
