package com.jianji.ledger.update

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GitHubReleaseClientTest {
    @Test
    fun reportsAvailableUpToDateAndFailures() = runTest {
        val client = GitHubReleaseClient(ReleaseFetcher { releaseJson })
        assertTrue(client.check("1.0.0") is UpdateCheckResult.Available)
        assertEquals(UpdateCheckResult.UpToDate, client.check("1.1.0"))
        assertEquals(
            UpdateCheckResult.Failed("无法连接更新服务，请检查网络"),
            GitHubReleaseClient(ReleaseFetcher { throw IOException("timeout") }).check("1.0.0"),
        )
        assertEquals(
            UpdateCheckResult.Failed("更新信息格式异常"),
            GitHubReleaseClient(ReleaseFetcher { "{bad" }).check("1.0.0"),
        )
    }

    @Test
    fun availableCarriesParsedInfo() = runTest {
        val result = GitHubReleaseClient(ReleaseFetcher { releaseJson }).check("1.0.0")
        val info = (result as UpdateCheckResult.Available).info
        assertEquals("1.1.0", info.versionName)
        assertEquals(230000000L, info.apkSizeBytes)
    }

    @Test
    fun propagatesCancellation() = runTest {
        val client = GitHubReleaseClient(ReleaseFetcher { throw CancellationException("cancelled") })
        try {
            client.check("1.0.0")
            fail("CancellationException 应继续向上传播")
        } catch (expected: CancellationException) {
            assertEquals("cancelled", expected.message)
        }
    }

    @Test
    fun availableSelectsApkForDeviceAbi() = runTest {
        val result = GitHubReleaseClient(
            ReleaseFetcher { splitReleaseJson },
            deviceAbis = listOf("x86_64", "x86"),
        ).check("1.0.1")
        val info = (result as UpdateCheckResult.Available).info
        assertEquals("1.0.2", info.versionName)
        assertTrue(info.downloadUrl.endsWith("-x86_64.apk"))
    }
}
