package com.jianji.ledger.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal val releaseJson = """{"tag_name":"v1.1.0","html_url":"https://github.com/znp-star/JianZhang/releases/tag/v1.1.0","body":"新增分类拖拽\n修复若干问题","assets":[{"name":"jianzhang-v1.1.0.apk","size":230000000,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.1.0/jianzhang-v1.1.0.apk"},{"name":"README.md","size":10,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.1.0/README.md"}]}"""

internal val splitReleaseJson = """{"tag_name":"v1.0.2","html_url":"https://github.com/znp-star/JianZhang/releases/tag/v1.0.2","body":"ABI 拆分","assets":[{"name":"jianzhang-1.0.2-x86.apk","size":300,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.0.2/jianzhang-1.0.2-x86.apk"},{"name":"jianzhang-1.0.2-armeabi-v7a.apk","size":280,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.0.2/jianzhang-1.0.2-armeabi-v7a.apk"},{"name":"jianzhang-1.0.2-x86_64.apk","size":295,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.0.2/jianzhang-1.0.2-x86_64.apk"},{"name":"jianzhang-1.0.2-arm64-v8a.apk","size":300,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.0.2/jianzhang-1.0.2-arm64-v8a.apk"},{"name":"README.md","size":10,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.0.2/README.md"}]}"""

class ReleaseParserTest {
    @Test
    fun parsesLatestReleaseApkAsset() {
        val info = ReleaseParser().parse(releaseJson)!!
        assertEquals("1.1.0", info.versionName)
        assertEquals("新增分类拖拽\n修复若干问题", info.notes)
        assertEquals(230000000L, info.apkSizeBytes)
        assertTrue(info.downloadUrl.endsWith("jianzhang-v1.1.0.apk"))
        assertEquals("https://github.com/znp-star/JianZhang/releases/tag/v1.1.0", info.releaseUrl)
        assertNull(info.sha256)
    }

    @Test
    fun rejectsMissingApkOrNonHttpsOrBadJson() {
        assertNull(ReleaseParser().parse("""{"tag_name":"v1.1.0","assets":[]}"""))
        assertNull(
            ReleaseParser().parse(
                releaseJson.replace(
                    "https://github.com/znp-star/JianZhang/releases/download/v1.1.0/jianzhang-v1.1.0.apk",
                    "http://example.com/a.apk",
                ),
            ),
        )
        assertNull(ReleaseParser().parse("<html>error</html>"))
    }

    @Test
    fun rejectsEmptyTagMissingBodyEmptyAssetsAndZeroSize() {
        assertNull(
            ReleaseParser().parse(
                """{"tag_name":"","assets":[{"name":"a.apk","size":10,"browser_download_url":"https://e/a.apk"}]}""",
            ),
        )
        assertNull(
            ReleaseParser().parse(
                """{"tag_name":"v1.1.0","assets":[{"name":"a.apk","size":0,"browser_download_url":"https://e/a.apk"}]}""",
            ),
        )
        assertNull(ReleaseParser().parse("""{"tag_name":"v1.1.0"}"""))
        val noBody = ReleaseParser().parse(
            """{"tag_name":"v1.1.0","assets":[{"name":"a.apk","size":10,"browser_download_url":"https://e/a.apk"}]}""",
        )!!
        assertEquals("", noBody.notes)
        assertEquals("", noBody.releaseUrl)
    }

    @Test
    fun selectsApkMatchingDeviceAbiFromSplitAssets() {
        val parser = ReleaseParser()
        assertTrue(parser.parse(splitReleaseJson, listOf("arm64-v8a"))!!.downloadUrl.endsWith("-arm64-v8a.apk"))
        assertTrue(parser.parse(splitReleaseJson, listOf("armeabi-v7a"))!!.downloadUrl.endsWith("-armeabi-v7a.apk"))
        assertTrue(parser.parse(splitReleaseJson, listOf("x86"))!!.downloadUrl.endsWith("-x86.apk"))
        // x86_64 设备不应误选 x86 包
        assertTrue(parser.parse(splitReleaseJson, listOf("x86_64", "x86"))!!.downloadUrl.endsWith("-x86_64.apk"))
        // 未提供设备 ABI 或匹配不到时默认 arm64-v8a
        assertTrue(parser.parse(splitReleaseJson)!!.downloadUrl.endsWith("-arm64-v8a.apk"))
        assertTrue(parser.parse(splitReleaseJson, listOf("mips"))!!.downloadUrl.endsWith("-arm64-v8a.apk"))
    }
}
