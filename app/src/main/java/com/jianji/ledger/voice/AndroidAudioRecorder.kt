package com.jianji.ledger.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

/**
 * 基于 [AudioRecord] 的 PCM16 录音源：16kHz 单声道、30ms/帧（480 samples）。
 *
 * - 读取循环运行在独立后台线程，不阻塞调用线程；
 * - 不写任何音频文件，音频仅以 [ShortArray] 帧通过回调存在于内存；
 * - 缺少 `RECORD_AUDIO` 权限时框架会抛出 [SecurityException]，初始化失败抛出 [IllegalStateException]；
 * - [stop] / [release] 幂等，停止读取并释放 [AudioRecord]。
 */
class AndroidAudioRecorder : AudioSource {
    private val lock = Any()

    @Volatile
    private var active = false
    private var recorder: AudioRecord? = null
    private var worker: Thread? = null

    @SuppressLint("MissingPermission")
    override fun start(onFrame: (ShortArray) -> Unit, onError: (Throwable) -> Unit) {
        synchronized(lock) {
            if (active) throw IllegalStateException("录音已在进行中")
            val created = createRecorder()
            try {
                created.startRecording()
                if (created.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IllegalStateException("麦克风启动失败")
                }
            } catch (t: Throwable) {
                runCatching { created.release() }
                throw t
            }

            val thread = Thread({ readLoop(created, onFrame, onError) }, THREAD_NAME).apply {
                isDaemon = true
            }
            recorder = created
            worker = thread
            active = true
            try {
                thread.start()
            } catch (t: Throwable) {
                active = false
                recorder = null
                worker = null
                runCatching { created.stop() }
                runCatching { created.release() }
                throw IllegalStateException("录音线程启动失败", t)
            }
        }
    }

    override fun stop() {
        val toRelease: AudioRecord?
        val threadToJoin: Thread?
        synchronized(lock) {
            active = false
            toRelease = recorder
            recorder = null
            threadToJoin = worker
            worker = null
        }
        if (toRelease != null) {
            runCatching { toRelease.stop() }
            runCatching { toRelease.release() }
        }
        if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
            runCatching { threadToJoin.join(JOIN_TIMEOUT_MS) }
        }
    }

    override fun release() {
        stop()
    }

    private fun createRecorder(): AudioRecord {
        val minBufferBytes = AudioRecord.getMinBufferSize(
            VoiceAssets.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufferBytes <= 0) {
            throw IllegalStateException("麦克风不支持当前录音参数")
        }
        val bufferBytes = maxOf(minBufferBytes, FRAME_SAMPLES * BYTES_PER_SAMPLE * 4)
        val created = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                VoiceAssets.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes,
            )
        } catch (e: SecurityException) {
            throw e
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("麦克风初始化失败", e)
        } catch (e: UnsupportedOperationException) {
            throw IllegalStateException("麦克风初始化失败", e)
        }
        if (created.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { created.release() }
            throw IllegalStateException("麦克风初始化失败")
        }
        return created
    }

    private fun readLoop(
        audioRecord: AudioRecord,
        onFrame: (ShortArray) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        val buffer = ShortArray(FRAME_SAMPLES)
        try {
            while (active) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (!active) break
                when {
                    read > 0 -> onFrame(buffer.copyOf(read))
                    read < 0 -> throw IllegalStateException("读取麦克风数据失败（错误码 $read）")
                }
            }
        } catch (t: Throwable) {
            if (active) runCatching { onError(t) }
        } finally {
            releaseFromWorker(audioRecord)
        }
    }

    /** 读取线程异常退出时释放仍由本线程持有的录音资源；已被 stop() 回收则跳过。 */
    private fun releaseFromWorker(audioRecord: AudioRecord) {
        val shouldRelease = synchronized(lock) {
            if (recorder === audioRecord) {
                active = false
                recorder = null
                worker = null
                true
            } else {
                false
            }
        }
        if (shouldRelease) {
            runCatching { audioRecord.stop() }
            runCatching { audioRecord.release() }
        }
    }

    private companion object {
        const val THREAD_NAME = "JianZhang-AudioRecorder"
        const val FRAME_MILLIS = 30
        const val FRAME_SAMPLES = VoiceAssets.SAMPLE_RATE * FRAME_MILLIS / 1000
        const val BYTES_PER_SAMPLE = 2
        const val JOIN_TIMEOUT_MS = 500L
    }
}
