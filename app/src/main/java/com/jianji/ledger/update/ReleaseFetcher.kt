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
        val connection = URL(apiUrl).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "JianZhang-Android")
            val code = connection.responseCode
            if (code != HttpsURLConnection.HTTP_OK) {
                throw IOException("HTTP $code")
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
