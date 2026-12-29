package com.jianji.ledger.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointTrackerTest {
    @Test fun silenceEndsOnlyAfterSpeechAnd900msSilence() {
        val t = EndpointTracker(frameMillis = 30, silenceAfterSpeechMs = 900)
        repeat(10) { assertEquals(EndpointAction.Continue, t.onFrame(0.5f)) } // 300ms 说话
        assertEquals(EndpointAction.Continue, t.onFrame(0.0f))
        repeat(29) { assertEquals(EndpointAction.Continue, t.onFrame(0.0f)) } // 共 30 帧（900ms）静音仍继续
        assertEquals(EndpointAction.StopSilence, t.onFrame(0.0f)) // 第 31 帧（930ms）超过阈值后结束
        assertEquals(EndpointAction.StopSilence, t.onFrame(0.0f)) // 结束后不再返回 Continue
    }

    @Test fun pureSilenceDoesNotStopBeforeMaxDuration() {
        val t = EndpointTracker(frameMillis = 30, maxDurationMs = 60_000)
        repeat(1999) { assertEquals(EndpointAction.Continue, t.onFrame(0.0f)) }
        assertEquals(EndpointAction.StopMaxDuration, t.onFrame(0.0f))
        assertFalse(t.hasSpeech)
        assertEquals(60_000L, t.elapsedMs)
    }

    @Test fun continuousSpeechStopsAt60Seconds() {
        val t = EndpointTracker(frameMillis = 30, maxDurationMs = 60_000)
        repeat(1999) { assertEquals(EndpointAction.Continue, t.onFrame(0.5f)) }
        assertEquals(EndpointAction.StopMaxDuration, t.onFrame(0.5f))
        assertTrue(t.hasSpeech)
        assertEquals(60_000L, t.elapsedMs)
    }

    @Test fun shortPauseBelowThresholdDoesNotEnd() {
        val t = EndpointTracker(frameMillis = 30, silenceAfterSpeechMs = 900, speechThreshold = 0.02f)
        t.onFrame(0.5f)
        repeat(10) { t.onFrame(0.0f) } // 300ms 停顿，未达阈值
        t.onFrame(0.5f) // 重新说话，静音累计清零
        repeat(30) { assertEquals(EndpointAction.Continue, t.onFrame(0.0f)) }
        assertEquals(EndpointAction.StopSilence, t.onFrame(0.0f))
    }

    @Test fun resetClearsStateAndElapsed() {
        val t = EndpointTracker(frameMillis = 30, silenceAfterSpeechMs = 900)
        repeat(10) { t.onFrame(0.5f) }
        repeat(31) { t.onFrame(0.0f) }
        assertTrue(t.hasSpeech)

        t.reset()
        assertFalse(t.hasSpeech)
        assertEquals(0L, t.elapsedMs)
        assertEquals(EndpointAction.Continue, t.onFrame(0.0f))
        assertEquals(30L, t.elapsedMs)
    }
}
