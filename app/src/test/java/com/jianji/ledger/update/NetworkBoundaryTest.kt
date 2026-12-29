package com.jianji.ledger.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 网络边界与权限清单守护测试：唯一联网用途是 update/ 内的 GitHub Releases 检查与下载，
 * Manifest 只声明 4 项必要权限，构建配置中只有 UPDATE_API_URL 一处 GitHub 地址。
 */
class NetworkBoundaryTest {

    /**
     * 定位 app 模块目录（其下含 src/main/java）。
     * Gradle 单测工作目录通常是 app/，但 IDE 或不同调用方式可能在仓库根目录或其它位置，
     * 因此从当前目录、子目录 app/、父目录及父目录/app 依次探测，避免仅在本机工作目录通过。
     */
    private fun appModuleDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val candidates = listOfNotNull(
            cwd,
            File(cwd, "app"),
            cwd.parentFile?.let { File(it, "app") },
            cwd.parentFile,
        )
        return candidates.firstOrNull { File(it, "src/main/java").isDirectory }
            ?: error("无法定位 app/src/main/java，当前工作目录: $cwd")
    }

    private fun sourceRoot(): File = File(appModuleDir(), "src/main/java")

    private fun manifestFile(): File = File(appModuleDir(), "src/main/AndroidManifest.xml")

    private fun gradleFile(): File = File(appModuleDir(), "build.gradle.kts")

    @Test
    fun onlyUpdatePackageReferencesNetworkApis() {
        val sourceRoot = sourceRoot()
        val networkApi = Regex(
            "HttpURLConnection|HttpsURLConnection|java\\.net\\.URL\\b|OkHttp|Retrofit|URLConnection",
        )
        val hits = sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file -> networkApi.containsMatchIn(file.readText()) }
            .map { it.relativeTo(sourceRoot).invariantSeparatorsPath }
            .toList()
        val offenders = hits.filterNot { it.startsWith("com/jianji/ledger/update/") }

        assertTrue("只有 update/ 可发起网络调用，实际边界外命中: $offenders", offenders.isEmpty())
        assertTrue("未扫描到任何网络 API 使用，请检查源码定位是否正确: $sourceRoot", hits.isNotEmpty())
    }

    @Test
    fun manifestDeclaresOnlyAllowedPermissions() {
        val manifest = manifestFile().readText()
        val permissions = Regex("uses-permission[^>]*android:name=\"([^\"]+)\"")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toSet()

        assertEquals(
            setOf(
                "android.permission.RECORD_AUDIO",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.INTERNET",
                "android.permission.REQUEST_INSTALL_PACKAGES",
            ),
            permissions,
        )
        assertFalse(manifest.contains("ACCESS_NETWORK_STATE"))
        assertFalse(manifest.contains("BIND_ACCESSIBILITY_SERVICE"))
        assertFalse(manifest.contains("BIND_NOTIFICATION_LISTENER_SERVICE"))
        assertFalse(manifest.contains("FOREGROUND_SERVICE"))
        assertFalse(manifest.contains("SYSTEM_ALERT_WINDOW"))
    }

    @Test
    fun manifestDeclaresNoServiceOrReceiverComponents() {
        val manifest = manifestFile().readText()
        val components = Regex("<(service|receiver)\\b[^>]*>").findAll(manifest)
            .map { it.value }
            .toList()
        assertTrue("v1 不允许声明 service/receiver 组件，实际: $components", components.isEmpty())

        val providers = Regex("<provider[^>]*android:name=\"([^\"]+)\"").findAll(manifest)
            .map { it.groupValues[1] }
            .toSet()
        assertEquals(setOf("androidx.core.content.FileProvider"), providers)
    }

    @Test
    fun onlyUpdateBuildConfigCarriesGitHubUrl() {
        val gradle = gradleFile().readText()
        val githubMentions = Regex("github\\.com|api\\.github\\.com").findAll(gradle).count()
        assertEquals("构建配置中只允许 UPDATE_API_URL 一处 GitHub 地址", 1, githubMentions)
    }
}
