package com.jianji.ledger.update

import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class HttpsReleaseFetcher(private val apiUrl: String) : ReleaseFetcher {
    init {
        require(apiUrl.startsWith("https://")) { "仅支持 HTTPS" }
    }

    override suspend fun fetchLatestReleaseJson(): String = withContext(Dispatchers.IO) {
        var currentUrl = apiUrl
        var redirects = 0
        while (true) {
            val connection = URL(currentUrl).openConnection() as HttpsURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 20_000
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Cache-Control", "no-cache")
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
                return@withContext connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    private companion object {
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        const val MAX_REDIRECTS = 5
    }
}
