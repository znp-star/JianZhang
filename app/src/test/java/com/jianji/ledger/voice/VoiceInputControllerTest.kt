package com.jianji.ledger.voice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceInputControllerTest {

    private class FakeRecognizer(
        var text: String = "午饭 25",
        var fail: Throwable? = null,
    ) : SpeechRecognizer {
        var calls = 0
        var lastSamples: ShortArray? = null
        var lastSampleRate: Int? = null

        override suspend fun transcribe(samples: ShortArray, sampleRate: Int): String {
            calls++
            lastSamples = samples
            lastSampleRate = sampleRate
            fail?.let { throw it }
            return text
        }
    }

    private class FakeAudioSource(
        private val failOnStart: Throwable? = null,
        private val emitOnStart: List<ShortArray> = emptyList(),
    ) : AudioSource {
        var onFrame: ((ShortArray) -> Unit)? = null
        var onError: ((Throwable) -> Unit)? = null
        var started = 0
        var stopped = 0

        override fun start(onFrame: (ShortArray) -> Unit, onError: (Throwable) -> Unit) {
            started++
            failOnStart?.let { throw it }
            this.onFrame = onFrame
            this.onError = onError
            emitOnStart.forEach { onFrame(it) }
        }

        override fun stop() {
            stopped++
        }

        override fun release() {
            stopped++
        }
    }

    @Test
    fun tapStartsRecordingThenTapStopsAndEmitsParsedText() = runTest {
        val recog = FakeRecognizer()
        val src = FakeAudioSource()
        var parsed: String? = null
        var error: String? = null
        val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this)
        c.onParsed = { parsed = it }
        c.onError = { error = it }

        c.onMicTap()
        runCurrent()
        assertTrue(c.state.value is VoiceInputState.Recording)
        assertEquals(1, src.started)

        c.onMicTap()
        advanceUntilIdle()
        assertEquals("午饭 25", parsed)
        assertNull(error)
        assertEquals(1, src.stopped)
        assertEquals(1, recog.calls)
        assertEquals(VoiceAssets.SAMPLE_RATE, recog.lastSampleRate)
        assertEquals(VoiceInputState.Idle, c.state.value)
    }

    @Test
    fun recognitionFailureReportsChineseErrorAndReturnsToIdle() = runTest {
        val recog = FakeRecognizer(fail = IllegalStateException("boom"))
        val src = FakeAudioSource()
        var error: String? = null
        val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this)
        c.onError = { error = it }

        c.onMicTap()
        advanceUntilIdle()
        c.onMicTap()
        advanceUntilIdle()
        assertEquals("语音识别失败，请重试", error)
        assertEquals(VoiceInputState.Idle, c.state.value)
        assertEquals(1, src.stopped)
    }

    @Test
    fun blankRecognitionTextReportsNotHeardAndReturnsToIdle() = runTest {
        val recog = FakeRecognizer(text = "   ")
        val src = FakeAudioSource()
        var parsed: String? = null
        var error: String? = null
        val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this)
        c.onParsed = { parsed = it }
        c.onError = { error = it }

        c.onMicTap()
        advanceUntilIdle()
        c.onMicTap()
        advanceUntilIdle()
        assertNull(parsed)
        assertEquals("没听清，请再试一次", error)
        assertEquals(VoiceInputState.Idle, c.state.value)
    }

    @Test
    fun modelLoadFailureReportsErrorAndAllowsRetry() = runTest {
        val src = FakeAudioSource()
        var ready = false
        var error: String? = null
        val c = VoiceInputController(
            recognizer = FakeRecognizer(),
            recorderFactory = { src },
            endpointFactory = { EnergyVadGate() },
            scope = this,
            ensureReady = { ready },
        )
        c.onError = { error = it }

        c.onMicTap()
        advanceUntilIdle()
        assertEquals("语音模型加载失败，请重试", error)
        assertEquals(VoiceInputState.Idle, c.state.value)
        assertEquals(0, src.started)

        ready = true
        error = null
        c.onMicTap()
        runCurrent()
        assertTrue(c.state.value is VoiceInputState.Recording)
        assertEquals(1, src.started)
        assertNull(error)
        c.cancel()
        advanceUntilIdle()
        assertEquals(VoiceInputState.Idle, c.state.value)
    }

    @Test
    fun recorderStartFailureReportsPermissionErrorAndReleases() = runTest {
        val src = FakeAudioSource(failOnStart = SecurityException("no permission"))
        var error: String? = null
        val c = VoiceInputController(FakeRecognizer(), { src }, { EnergyVadGate() }, this)
        c.onError = { error = it }

        c.onMicTap()
        advanceUntilIdle()
        assertEquals("录音失败，请检查麦克风权限", error)
        assertEquals(VoiceInputState.Idle, c.state.value)
        assertEquals(1, src.stopped)
    }

    @Test
    fun recorderErrorCallbackReportsFailureAndReleases() = runTest {
        val src = FakeAudioSource()
        var error: String? = null
        var parsed: String? = null
        val c = VoiceInputController(FakeRecognizer(), { src }, { EnergyVadGate() }, this)
        c.onError = { error = it }
        c.onParsed = { parsed = it }

        c.onMicTap()
        runCurrent()
        src.onError!!(IllegalStateException("read failed"))
        advanceUntilIdle()
        assertEquals("录音失败，请检查麦克风权限", error)
        assertEquals(VoiceInputState.Idle, c.state.value)
        assertEquals(1, src.stopped)
        assertNull(parsed)
    }

    @Test
    fun framesUpdateElapsedAndAmplitudeAndVadSilenceEndsRecording() = runTest {
        val recog = FakeRecognizer(text = "午饭 25")
        val src = FakeAudioSource()
        var parsed: String? = null
        val c = VoiceInputController(
            recognizer = recog,
            recorderFactory = { src },
            endpointFactory = { EnergyVadGate(EndpointTracker(frameMillis = 30, silenceAfterSpeechMs = 900)) },
            scope = this,
        )
        c.onParsed = { parsed = it }

        c.onMicTap()
        runCurrent()
        val loud = ShortArray(480) { 10_000 }
        val silent = ShortArray(480)
        src.onFrame!!(loud)
        val afterLoud = c.state.value as VoiceInputState.Recording
        assertEquals(30L, afterLoud.elapsedMs)
        assertTrue(afterLoud.amplitude > 0.2f && afterLoud.amplitude <= 1f)

        // 说话后静音 30 帧（900ms）仍继续，第 31 帧（930ms）触发 StopSilence
        repeat(30) { src.onFrame!!(silent) }
        assertEquals(930L, (c.state.value as VoiceInputState.Recording).elapsedMs)
        src.onFrame!!(silent)

        advanceUntilIdle()
        assertEquals("午饭 25", parsed)
        assertEquals(1, src.stopped)
        assertEquals(VoiceInputState.Idle, c.state.value)
        assertEquals(32 * 480, recog.lastSamples!!.size)
    }

    @Test
    fun cancelDuringRecordingStopsWithoutParsingAndResetsToIdle() = runTest {
        val recog = FakeRecognizer()
        val src = FakeAudioSource()
        var parsed: String? = null
        val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this)
        c.onParsed = { parsed = it }

        c.onMicTap()
        runCurrent()
        assertTrue(c.state.value is VoiceInputState.Recording)

        c.cancel()
        advanceUntilIdle()
        assertNull(parsed)
        assertEquals(0, recog.calls)
        assertEquals(1, src.stopped)
        assertEquals(VoiceInputState.Idle, c.state.value)
    }

    @Test
    fun tapsDuringLoadingAndTranscribingAreIgnored() = runTest {
        val src = FakeAudioSource()
        val readyGate = CompletableDeferred<Boolean>()
        val transcribeGate = CompletableDeferred<String>()
        var calls = 0
        val recog = SpeechRecognizer { _, _ ->
            calls++
            transcribeGate.await()
        }
        val c = VoiceInputController(
            recognizer = recog,
            recorderFactory = { src },
            endpointFactory = { EnergyVadGate() },
            scope = this,
            ensureReady = { readyGate.await() },
        )

        c.onMicTap()
        runCurrent()
        assertEquals(VoiceInputState.Loading, c.state.value)
        c.onMicTap() // Loading 中忽略
        runCurrent()
        assertEquals(VoiceInputState.Loading, c.state.value)

        readyGate.complete(true)
        runCurrent()
        assertTrue(c.state.value is VoiceInputState.Recording)
        assertEquals(1, src.started)

        c.onMicTap()
        runCurrent()
        assertEquals(VoiceInputState.Transcribing, c.state.value)
        c.onMicTap() // Transcribing 中忽略，不重新开始录音
        runCurrent()
        assertEquals(VoiceInputState.Transcribing, c.state.value)
        assertEquals(1, src.started)

        transcribeGate.complete("午饭 25")
        advanceUntilIdle()
        assertEquals(1, calls)
        assertEquals(VoiceInputState.Idle, c.state.value)
    }

    @Test
    fun releaseStopsRecordingAndPreventsFurtherSessions() = runTest {
        val src = FakeAudioSource()
        val recog = FakeRecognizer()
        var parsed: String? = null
        val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this)
        c.onParsed = { parsed = it }

        c.onMicTap()
        runCurrent()
        c.release()
        advanceUntilIdle()
        assertEquals(VoiceInputState.Idle, c.state.value)
        assertEquals(1, src.stopped)
        assertEquals(0, recog.calls)
        assertNull(parsed)

        c.onMicTap()
        advanceUntilIdle()
        assertEquals(1, src.started)
        assertEquals(VoiceInputState.Idle, c.state.value)
        assertEquals(0, recog.calls)
    }

    @Test
    fun pressHoldStartsAndReleaseStopsAndParses() = runTest {
        val recog = FakeRecognizer()
        val src = FakeAudioSource()
        var parsed: String? = null
        val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this)
        c.onParsed = { parsed = it }

        c.pressStart()
        runCurrent()
        assertTrue(c.state.value is VoiceInputState.Recording)
        assertEquals(1, src.started)

        val loud = ShortArray(480) { 10_000 }
        repeat(12) { src.onFrame!!(loud) } // 按住录音 360ms
        c.pressEnd()
        advanceUntilIdle()

        assertEquals("午饭 25", parsed)
        assertEquals(1, recog.calls)
        assertEquals(1, src.stopped)
        assertEquals(VoiceInputState.Idle, c.state.value)
    }

    @Test
    fun shortPressCancelsParsingAndReportsHoldHint() = runTest {
        val recog = FakeRecognizer()
        val src = FakeAudioSource()
        var parsed: String? = null
        var error: String? = null
        val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this)
        c.onParsed = { parsed = it }
        c.onError = { error = it }

        c.pressStart()
        runCurrent()
        src.onFrame!!(ShortArray(480) { 10_000 }) // 仅 30ms 就松手
        c.pressEnd()
        advanceUntilIdle()

        assertNull(parsed)
        assertEquals(0, recog.calls)
        assertEquals(VoiceInputController.PRESS_TOO_SHORT_MESSAGE, error)
        assertEquals(VoiceInputState.Idle, c.state.value)
        assertEquals(1, src.stopped)
    }

    @Test
    fun releaseBeforeModelReadyCancelsWithHint() = runTest {
        val recog = FakeRecognizer()
        val src = FakeAudioSource()
        val readyGate = CompletableDeferred<Boolean>()
        var error: String? = null
        val c = VoiceInputController(
            recognizer = recog,
            recorderFactory = { src },
            endpointFactory = { EnergyVadGate() },
            scope = this,
            ensureReady = { readyGate.await() },
        )
        c.onError = { error = it }

        c.pressStart()
        runCurrent()
        assertEquals(VoiceInputState.Loading, c.state.value)
        c.pressEnd()
        advanceUntilIdle()
        readyGate.complete(true)
        advanceUntilIdle()

        assertEquals(VoiceInputController.PRESS_NOT_READY_MESSAGE, error)
        assertEquals(0, recog.calls)
        assertEquals(0, src.started)
        assertEquals(VoiceInputState.Idle, c.state.value)
    }
}
