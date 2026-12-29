package com.jianji.ledger.data

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PendingNotificationManagerTest {
    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        // Robolectric 默认不授予运行时通知权限；显式授予以验证正常发通知路径。
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun notifyAndCancelUseRecordIdAsTagAndId() {
        val mgr = PendingNotificationManager(app)
        mgr.ensureChannel()

        mgr.notifyPending(42L, 2500, "午饭")
        val nm = app.getSystemService(NotificationManager::class.java)
        val n = nm.activeNotifications.single { it.tag == "42" && it.id == 42 }.notification
        assertEquals("有一笔待分类", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(text.contains("¥25.00"))
        assertTrue(text.contains("「午饭」"))

        mgr.cancelPending(42L)
        assertTrue(nm.activeNotifications.none { it.tag == "42" && it.id == 42 })
    }

    @Test
    fun blankNoteUsesFallbackBody() {
        val mgr = PendingNotificationManager(app)
        mgr.notifyPending(7L, 2500, "   ")
        val nm = app.getSystemService(NotificationManager::class.java)
        val n = nm.activeNotifications.single { it.tag == "7" && it.id == 7 }.notification
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertEquals("记了一笔 ¥25.00，点此选分类", text)
        mgr.cancelPending(7L)
    }
}
