package com.jianji.ledger.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal val releaseJson = """{"tag_name":"v1.1.0","html_url":"https://github.com/znp-star/JianZhang/releases/tag/v1.1.0","body":"新增分类拖拽\n修复若干问题","assets":[{"name":"jianzhang-v1.1.0.apk","size":230000000,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.1.0/jianzhang-v1.1.0.apk"},{"name":"README.md","size":10,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.1.0/README.md"}]}"""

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
}
