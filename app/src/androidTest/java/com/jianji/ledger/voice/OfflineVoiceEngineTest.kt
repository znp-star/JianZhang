package com.jianji.ledger.voice

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 真机 / 模拟器验证：随 APK 打包的 SenseVoice 模型可加载、静音识别不崩溃、空样本安全失败。 */
@RunWith(AndroidJUnit4::class)
class OfflineVoiceEngineTest {
    @Test
    fun loadsBundledModelAndHandlesSilence() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val engine = OfflineVoiceEngine(ctx)
        try {
            assertTrue("模型应能加载", engine.ensureLoaded())
            assertEquals(VoiceEngineState.Ready, engine.state.value)
            val result = engine.transcribe(ShortArray(16_000), 16_000) // 1 秒静音
            assertNotNull(result)
        } finally {
            engine.close()
        }
    }

    @Test
    fun missingOrEmptySamplesFailSafely() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val engine = OfflineVoiceEngine(ctx)
        try {
            engine.ensureLoaded()
            val error = runCatching { engine.transcribe(ShortArray(0), 16_000) }.exceptionOrNull()
            assertTrue(
                "空样本应抛 IllegalArgumentException，实际：$error",
                error is IllegalArgumentException,
            )
        } finally {
            engine.close()
        }
    }
}
