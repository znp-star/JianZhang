package com.jianji.ledger.voice

import kotlin.coroutines.coroutineContext
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 语音输入状态机的状态。 */
sealed interface VoiceInputState {
    data object Idle : VoiceInputState
    data object Loading : VoiceInputState
    data class Recording(val elapsedMs: Long, val amplitude: Float) : VoiceInputState
    data object Transcribing : VoiceInputState
    data class Error(val message: String) : VoiceInputState
}

/**
 * 语音输入状态机：把「准备模型 → 录音 → 端点检测 → 识别」串成单飞会话。
 *
 * - [onMicTap]：Idle/Error 时开始一次会话；Recording 时结束录音并转写；Loading/Transcribing 忽略。
 * - 录音帧通过 [AudioSource.start] 的帧回调累积，VAD 返回 StopSilence/StopMaxDuration 时自动结束录音。
 * - 识别结果非空时回调 [onParsed]；空串、识别异常、模型加载失败、录音失败均通过 [onError] 报告中文文案，
 *   随后状态回到 [VoiceInputState.Idle]，以便用户直接重试。
 * - [cancel] 停止录音、释放资源并复位 Idle，不触发 [onParsed]；[release] 之后不再接受新的会话。
 */
class VoiceInputController(
    private val recognizer: SpeechRecognizer,
    private val recorderFactory: () -> AudioSource,
    private val endpointFactory: () -> EnergyVadGate,
    private val scope: CoroutineScope,
    private val ensureReady: suspend () -> Boolean = { true },
    private val sampleRate: Int = VoiceAssets.SAMPLE_RATE,
) {
    private class Session {
        var job: Job? = null
        var recorder: AudioSource? = null
        var stopSignal: CompletableDeferred<Boolean>? = null
        val frames = ArrayList<ShortArray>()
        var totalSamples = 0
        var elapsedMs = 0L
        var amplitude = 0f
    }

    private data class FrameResult(
        val action: EndpointAction,
        val elapsedMs: Long,
        val amplitude: Float,
    )

    private val _state = MutableStateFlow<VoiceInputState>(VoiceInputState.Idle)
    val state: StateFlow<VoiceInputState> = _state.asStateFlow()

    /** 识别出非空原文时回调（已去除首尾空白）。 */
    var onParsed: ((String) -> Unit)? = null

    /** 模型加载失败、录音失败、未听清或识别异常时回调用户可见的中文文案。 */
    var onError: ((String) -> Unit)? = null

    @Volatile
    private var activeSession: Session? = null

    @Volatile
    private var released = false

    fun onMicTap() {
        when (_state.value) {
            is VoiceInputState.Idle, is VoiceInputState.Error -> startSession()
            is VoiceInputState.Recording -> requestStop()
            is VoiceInputState.Loading, is VoiceInputState.Transcribing -> Unit
        }
    }

    fun toggleRecording() = onMicTap()

    /**
     * 按住说话：按下时开始一次会话（仅 Idle/Error 状态生效）。
     * 与 [onMicTap] 的点击切换不同，配合 [pressEnd] 实现「按住录音、松开解析」。
     */
    fun pressStart() {
        when (_state.value) {
            is VoiceInputState.Idle, is VoiceInputState.Error -> startSession()
            else -> Unit
        }
    }

    /**
     * 松开麦克风：录音中则结束录音并转写；按住不足 [MIN_PRESS_MS] 或模型尚未就绪就松手时
     * 取消本次会话并给出中文提示，避免把极短片段送去识别后报「没拆出金额」。
     */
    fun pressEnd() {
        when (_state.value) {
            is VoiceInputState.Loading -> cancelWithHint(PRESS_NOT_READY_MESSAGE)
            is VoiceInputState.Recording -> {
                val session = activeSession
                if (session != null && session.elapsedMs < MIN_PRESS_MS) {
                    cancelWithHint(PRESS_TOO_SHORT_MESSAGE)
                } else {
                    requestStop()
                }
            }
            else -> Unit
        }
    }

    private fun cancelWithHint(message: String) {
        cancel()
        _state.value = VoiceInputState.Error(message)
        runCatching { onError?.invoke(message) }
        if (_state.value is VoiceInputState.Error) {
            _state.value = VoiceInputState.Idle
        }
    }

    fun cancel() {
        val session = activeSession
        activeSession = null
        if (session != null) {
            session.job?.cancel()
            stopRecorder(session)
        }
        _state.value = VoiceInputState.Idle
    }

    fun release() {
        released = true
        cancel()
    }

    private fun startSession() {
        if (released) return
        val session = Session()
        activeSession = session
        _state.value = VoiceInputState.Loading
        val job = try {
            scope.launch { runSession(session) }
        } catch (t: Throwable) {
            if (activeSession === session) {
                activeSession = null
                _state.value = VoiceInputState.Idle
            }
            return
        }
        session.job = job
    }

    private fun requestStop() {
        val session = activeSession ?: return
        val signal = synchronized(session) { session.stopSignal }
        signal?.complete(false)
    }

    private suspend fun runSession(session: Session) {
        try {
            val ready = try {
                ensureReady()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                false
            }
            coroutineContext.ensureActive()
            if (activeSession !== session) return
            if (!ready) {
                reportFailure(session, LOAD_FAILED_MESSAGE)
                return
            }

            val gate = endpointFactory()
            val source = recorderFactory()
            val signal = CompletableDeferred<Boolean>()
            synchronized(session) {
                session.recorder = source
                session.stopSignal = signal
            }

            var startFailed = false
            try {
                source.start(
                    onFrame = { frame -> handleFrame(session, gate, signal, frame) },
                    onError = { handleRecorderError(session, signal) },
                )
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                startFailed = true
            }
            if (startFailed) {
                stopRecorder(session)
                reportFailure(session, RECORD_FAILED_MESSAGE)
                return
            }
            coroutineContext.ensureActive()
            if (activeSession !== session) return

            val recordingState = synchronized(session) {
                VoiceInputState.Recording(session.elapsedMs, session.amplitude)
            }
            _state.value = recordingState

            val recordFailed = signal.await()
            stopRecorder(session)
            coroutineContext.ensureActive()
            if (activeSession !== session) return
            if (recordFailed) {
                reportFailure(session, RECORD_FAILED_MESSAGE)
                return
            }

            _state.value = VoiceInputState.Transcribing
            val samples = mergeFrames(session)
            val text = try {
                recognizer.transcribe(samples, sampleRate)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                reportFailure(session, TRANSCRIBE_FAILED_MESSAGE)
                return
            }
            coroutineContext.ensureActive()
            if (activeSession !== session) return

            val result = text.trim()
            if (result.isEmpty()) {
                reportFailure(session, EMPTY_RESULT_MESSAGE)
                return
            }
            runCatching { onParsed?.invoke(result) }
            if (activeSession === session) {
                _state.value = VoiceInputState.Idle
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            reportFailure(session, RECORD_FAILED_MESSAGE)
        } finally {
            stopRecorder(session)
            if (activeSession === session) {
                activeSession = null
                _state.value = VoiceInputState.Idle
            }
        }
    }

    private fun handleFrame(
        session: Session,
        gate: EnergyVadGate,
        signal: CompletableDeferred<Boolean>,
        samples: ShortArray,
    ) {
        if (activeSession !== session) return
        val frame = if (samples.isEmpty()) samples else samples.copyOf()
        val result = synchronized(session) {
            if (activeSession !== session || signal.isCompleted) return
            session.frames.add(frame)
            session.totalSamples += frame.size
            val frameMs = if (sampleRate > 0) frame.size * 1000L / sampleRate else DEFAULT_FRAME_MILLIS
            session.elapsedMs += frameMs
            session.amplitude = normalizedRms(frame)
            val action = gate.onFrame(frame)
            FrameResult(action, session.elapsedMs, session.amplitude)
        }
        if (activeSession !== session) return
        _state.value = VoiceInputState.Recording(result.elapsedMs, result.amplitude)
        if (result.action != EndpointAction.Continue) {
            signal.complete(false)
        }
    }

    private fun handleRecorderError(session: Session, signal: CompletableDeferred<Boolean>) {
        if (activeSession !== session) return
        signal.complete(true)
    }

    private fun reportFailure(session: Session, message: String) {
        if (activeSession !== session) return
        _state.value = VoiceInputState.Error(message)
        runCatching { onError?.invoke(message) }
        if (activeSession === session) {
            _state.value = VoiceInputState.Idle
        }
    }

    private fun stopRecorder(session: Session) {
        val recorder = synchronized(session) {
            val current = session.recorder
            session.recorder = null
            current
        }
        if (recorder != null) {
            runCatching { recorder.stop() }
        }
    }

    /** 合并全部 PCM 帧；按总长度一次性分配，避免逐帧拼接造成 O(n²)。 */
    private fun mergeFrames(session: Session): ShortArray {
        val (frames, total) = synchronized(session) {
            val snapshot = session.frames.toList()
            snapshot to session.totalSamples
        }
        val merged = ShortArray(total)
        var offset = 0
        for (frame in frames) {
            if (offset + frame.size > total) break
            frame.copyInto(merged, offset)
            offset += frame.size
        }
        return if (offset == total) merged else merged.copyOf(offset)
    }

    private fun normalizedRms(samples: ShortArray): Float {
        if (samples.isEmpty()) return 0f
        var sumSquares = 0.0
        for (sample in samples) {
            val normalized = sample / 32768.0
            sumSquares += normalized * normalized
        }
        return sqrt(sumSquares / samples.size).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        const val LOAD_FAILED_MESSAGE = "语音模型加载失败，请重试"
        const val RECORD_FAILED_MESSAGE = "录音失败，请检查麦克风权限"
        const val EMPTY_RESULT_MESSAGE = "没听清，请再试一次"
        const val TRANSCRIBE_FAILED_MESSAGE = "语音识别失败，请重试"
        const val PRESS_TOO_SHORT_MESSAGE = "按住时间太短，请按住麦克风说完再松开"
        const val PRESS_NOT_READY_MESSAGE = "语音模型还在准备，请稍候再按住说话"
        private const val MIN_PRESS_MS = 300L
        private const val DEFAULT_FRAME_MILLIS = 30L
    }
}
