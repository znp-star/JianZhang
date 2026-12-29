package com.jianji.ledger.update

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [ShadowFileProvider::class])
class ApkInstallerTest {
    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    private fun apkInCache(): File {
        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        return File(dir, "a.apk").apply { writeBytes(byteArrayOf(1)) }
    }

    @Test
    fun buildsInstallIntentWithFileProviderUriAndFlags() {
        val apk = apkInCache()
        val intent = ApkInstaller(app).buildInstallIntent(apk)

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertEquals("content", intent.data!!.scheme)
        assertEquals("com.jianji.ledger.fileprovider", intent.data!!.authority)
    }

    @Test
    fun installStartsSystemInstaller() {
        val apk = apkInCache()

        assertTrue(ApkInstaller(app).install(apk))
        val started = shadowOf(app).nextStartedActivity
        assertNotNull(started)
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("application/vnd.android.package-archive", started.type)
        assertTrue(started.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun installReturnsFalseForFileOutsideSharedPaths() {
        val outside = File(app.filesDir, "outside.apk").apply { writeBytes(byteArrayOf(1)) }

        assertFalse(ApkInstaller(app).install(outside))
    }

    @Test
    fun openUnknownSourcesSettingsStartsSystemSettings() {
        ApkInstaller(app).openUnknownSourcesSettings()

        val started = shadowOf(app).nextStartedActivity
        assertNotNull(started)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, started.action)
        assertEquals("package:com.jianji.ledger", started.data.toString())
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
}
