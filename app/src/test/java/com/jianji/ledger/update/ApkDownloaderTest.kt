package com.jianji.ledger.update

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.Arrays
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ApkDownloaderTest {
    private fun tempDir(): File = Files.createTempDirectory("jianzhang-apk-test").toFile()

    private fun info(size: Long) = UpdateInfo(
        versionName = "1.1.0",
        notes = "",
        apkSizeBytes = size,
        downloadUrl = "https://example.com/a.apk",
        releaseUrl = "https://example.com",
    )

    @Test
    fun downloadsToPartThenRenamesAndReportsProgress() = runTest {
        val bytes = ByteArray(10_000) { it.toByte() }
        val dir = tempDir()
        val progress = mutableListOf<Long>()
        val totals = mutableListOf<Long>()
        var sawPartDuringDownload = false
        val result = ApkDownloader(
            StreamFetcher { ByteArrayInputStream(bytes) },
            UnconfinedTestDispatcher(testScheduler),
        ).download(info(10_000), dir) { downloaded, total ->
            progress += downloaded
            totals += total
            if (File(dir, "jianzhang-1.1.0.apk.part").exists()) sawPartDuringDownload = true
        }

        val file = (result as DownloadResult.Success).file
        assertEquals("jianzhang-1.1.0.apk", file.name)
        assertEquals(dir, file.parentFile)
        assertArrayEquals(bytes, file.readBytes())
        assertEquals(10_000L, progress.last())
        assertTrue(progress.zipWithNext().all { (a, b) -> b > a })
        assertTrue(totals.all { it == 10_000L })
        assertTrue(sawPartDuringDownload)
        assertFalse(File(dir, "jianzhang-1.1.0.apk.part").exists())
        assertEquals(listOf("jianzhang-1.1.0.apk"), dir.list()!!.toList())
    }

    @Test
    fun unknownTotalReportsDownloadedAsTotal() = runTest {
        val bytes = ByteArray(20_000) { 3 }
        val dir = tempDir()
        val totals = mutableListOf<Long>()
        val result = ApkDownloader(
            StreamFetcher { ByteArrayInputStream(bytes) },
            UnconfinedTestDispatcher(testScheduler),
        ).download(info(0), dir) { downloaded, total ->
            assertEquals(downloaded, total)
            totals += total
        }

        assertTrue(result is DownloadResult.Success)
        assertEquals(20_000L, totals.last())
        assertEquals(20_000L, (result as DownloadResult.Success).file.length())
    }

    @Test
    fun incompleteDownloadFailsAndCleansUp() = runTest {
        val dir = tempDir()
        val short = ApkDownloader(
            StreamFetcher { ByteArrayInputStream(ByteArray(10)) },
            UnconfinedTestDispatcher(testScheduler),
        ).download(info(100), dir) { _, _ -> }

        assertEquals(DownloadResult.Failed("下载不完整，请重试"), short)
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun zeroByteDownloadFailsAndCleansUp() = runTest {
        val dir = tempDir()
        val empty = ApkDownloader(
            StreamFetcher { ByteArrayInputStream(ByteArray(0)) },
            UnconfinedTestDispatcher(testScheduler),
        ).download(info(0), dir) { _, _ -> }

        assertEquals(DownloadResult.Failed("下载不完整，请重试"), empty)
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun ioFailureFailsAndCleansUp() = runTest {
        val dir = tempDir()
        val failed = ApkDownloader(
            StreamFetcher { throw IOException("network broken") },
            UnconfinedTestDispatcher(testScheduler),
        ).download(info(100), dir) { _, _ -> }

        assertEquals(DownloadResult.Failed("下载失败，请检查网络或存储空间"), failed)
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun cancellationExceptionFromStreamCleansPartAndReturnsCancelled() = runTest {
        val dir = tempDir()
        val stream = object : InputStream() {
            private var emitted = 0
            override fun read(): Int {
                if (emitted < 100) {
                    emitted++
                    return 1
                }
                throw CancellationException("cancelled")
            }
        }
        val result = ApkDownloader(
            StreamFetcher { stream },
            UnconfinedTestDispatcher(testScheduler),
        ).download(info(1_000), dir) { _, _ -> }

        assertEquals(DownloadResult.Cancelled, result)
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun cancellingJobStopsDownloadAndRemovesPart() = runBlocking {
        val dir = tempDir()
        val firstChunkSeen = CompletableDeferred<Unit>()
        val stream = ThrottledStream(chunkSize = 8 * 1024, delayMs = 5, maxBytes = 64L * 1024 * 1024)
        val downloader = ApkDownloader(StreamFetcher { stream }, Dispatchers.IO)
        var progressCalls = 0
        val job = launch(Dispatchers.IO) {
            downloader.download(info(100L * 1024 * 1024), dir) { _, _ ->
                progressCalls++
                firstChunkSeen.complete(Unit)
            }
        }
        firstChunkSeen.await()
        job.cancel()
        job.join()

        assertTrue(job.isCancelled)
        assertTrue(progressCalls >= 1)
        assertFalse(File(dir, "jianzhang-1.1.0.apk.part").exists())
        assertFalse(File(dir, "jianzhang-1.1.0.apk").exists())
    }

    @Test
    fun resolveHttpsRedirectFollowsOnlyHttpsTargets() {
        assertEquals(
            "https://release-assets.githubusercontent.com/file?sig=1",
            resolveHttpsRedirect(
                "https://github.com/znp-star/JianZhang/releases/download/v1.0.5/a.apk",
                "https://release-assets.githubusercontent.com/file?sig=1",
            ),
        )
        assertEquals(
            "https://github.com/x/a.apk",
            resolveHttpsRedirect("https://github.com/a/b.apk", "/x/a.apk"),
        )
        assertNull(resolveHttpsRedirect("https://github.com/a/b.apk", "http://example.com/a.apk"))
        assertNull(resolveHttpsRedirect("https://github.com/a/b.apk", null))
        assertNull(resolveHttpsRedirect("https://github.com/a/b.apk", "   "))
    }

    @Test
    fun urlStreamFetcherRejectsNonHttps() {
        assertThrows(IllegalArgumentException::class.java) {
            UrlStreamFetcher().open("http://example.com/a.apk")
        }
    }

    /** 限速无限流：用于在真实 Dispatchers.IO 上触发协程取消并留出清理窗口。 */
    private class ThrottledStream(
        private val chunkSize: Int,
        private val delayMs: Long,
        private val maxBytes: Long,
    ) : InputStream() {
        private var served = 0L

        override fun read(): Int {
            throw UnsupportedOperationException("bulk read only")
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (served >= maxBytes) return -1
            if (delayMs > 0) Thread.sleep(delayMs)
            val count = minOf(len.toLong(), chunkSize.toLong(), maxBytes - served).toInt()
            if (count <= 0) return -1
            Arrays.fill(b, off, off + count, 7.toByte())
            served += count
            return count
        }
    }
}
