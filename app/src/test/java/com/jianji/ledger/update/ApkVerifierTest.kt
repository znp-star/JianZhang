package com.jianji.ledger.update

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class ApkVerifierTest {
    private val info = UpdateInfo(
        versionName = "1.1.0",
        notes = "",
        apkSizeBytes = 1,
        downloadUrl = "https://e/a.apk",
        releaseUrl = "",
    )

    private fun tempApk(bytes: ByteArray = byteArrayOf(1)): File =
        File(Files.createTempDirectory("jianzhang-verify").toFile(), "a.apk").apply { writeBytes(bytes) }

    @Test
    fun verifiesPackageNameAndVersion() {
        val f = tempApk()
        assertEquals(
            ApkVerification.Valid,
            ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }).verify(f, info),
        )
        assertEquals(
            ApkVerification.Invalid("安装包校验失败"),
            ApkVerifier(ApkInspector { ApkIdentity("com.other", 2, "1.1.0") }).verify(f, info),
        )
        assertEquals(
            ApkVerification.Invalid("安装包版本不一致"),
            ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.2.0") }).verify(f, info),
        )
        assertEquals(
            ApkVerification.Invalid("安装包校验失败"),
            ApkVerifier(ApkInspector { null }).verify(f, info),
        )
        assertEquals(
            ApkVerification.Invalid("安装包无效"),
            ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") })
                .verify(File(f.parentFile, "missing.apk"), info),
        )
    }

    @Test
    fun rejectsEmptyFileAndInspectorExceptions() {
        val empty = tempApk(byteArrayOf())
        val identity = ApkIdentity("com.jianji.ledger", 2, "1.1.0")
        assertEquals(
            ApkVerification.Invalid("安装包无效"),
            ApkVerifier(ApkInspector { identity }).verify(empty, info),
        )
        val ok = tempApk()
        assertEquals(
            ApkVerification.Invalid("安装包校验失败"),
            ApkVerifier(ApkInspector { throw IllegalStateException("parse failed") }).verify(ok, info),
        )
    }

    @Test
    fun customExpectedPackageIsRespected() {
        val f = tempApk()
        val inspector = ApkInspector { ApkIdentity("com.custom.app", 2, "1.1.0") }
        assertEquals(ApkVerification.Valid, ApkVerifier(inspector, "com.custom.app").verify(f, info))
        assertEquals(
            ApkVerification.Invalid("安装包校验失败"),
            ApkVerifier(inspector, "com.jianji.ledger").verify(f, info),
        )
    }
}
