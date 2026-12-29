package com.jianji.ledger.voice

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface VoiceEngineState {
    data object Unloaded : VoiceEngineState
    data object Loading : VoiceEngineState
    data object Ready : VoiceEngineState
    data class Failed(val message: String) : VoiceEngineState
}

/**
 * 基于 sherpa-onnx 的离线语音识别引擎（SenseVoice-Small int8，非流式）。
 * 构造轻量；模型在首次 [ensureLoaded] 时复制到应用私有目录并加载。
 */
class OfflineVoiceEngine(private val context: Context) : SpeechRecognizer, Closeable {
    private val appContext: Context = context.applicationContext ?: context
    private val _state = MutableStateFlow<VoiceEngineState>(VoiceEngineState.Unloaded)
    val state: StateFlow<VoiceEngineState> = _state.asStateFlow()

    private val loadMutex = Mutex()
    private val transcribeMutex = Mutex()
    private val nativeLock = Any()
    private val stateLock = Any()

    @Volatile
    private var recognizer: OfflineRecognizer? = null

    @Volatile
    private var closed = false

    /**
     * 单飞加载模型：并发调用只会真正加载一次，失败后允许再次调用重试。
     * @return 模型是否已就绪。
     */
    suspend fun ensureLoaded(): Boolean {
        if (closed) return false
        if (_state.value == VoiceEngineState.Ready && recognizer != null) return true
        return loadMutex.withLock {
            if (closed) return@withLock false
            if (_state.value == VoiceEngineState.Ready && recognizer != null) return@withLock true
            updateState(VoiceEngineState.Loading)
            try {
                // 复制与 native 初始化都是阻塞操作，不可被调用方取消打断，避免 native 资源泄漏。
                val created = withContext(NonCancellable + Dispatchers.IO) { createRecognizer() }
                val accepted = synchronized(nativeLock) {
                    if (closed) {
                        false
                    } else {
                        recognizer = created
                        true
                    }
                }
                if (accepted) {
                    updateState(VoiceEngineState.Ready)
                    true
                } else {
                    withContext(NonCancellable + Dispatchers.IO) { created.release() }
                    false
                }
            } catch (cancel: CancellationException) {
                if (recognizer == null) updateState(VoiceEngineState.Unloaded)
                throw cancel
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to load offline voice model", t)
                updateState(VoiceEngineState.Failed(LOAD_ERROR_MESSAGE))
                false
            }
        }
    }

    /**
     * 转写 PCM16 单声道音频。
     * @throws IllegalArgumentException 样本为空、采样率非法或模型未就绪。
     */
    override suspend fun transcribe(samples: ShortArray, sampleRate: Int): String {
        require(samples.isNotEmpty()) { "音频样本不能为空" }
        require(sampleRate > 0) { "采样率必须大于 0" }
        if (!ensureLoaded()) {
            throw IllegalArgumentException(LOAD_ERROR_MESSAGE)
        }
        val floats = withContext(Dispatchers.Default) {
            FloatArray(samples.size) { index -> samples[index] / 32768.0f }
        }
        return transcribeMutex.withLock {
            withContext(Dispatchers.Default) {
                synchronized(nativeLock) {
                    val active = recognizer ?: throw IllegalArgumentException(LOAD_ERROR_MESSAGE)
                    val stream = active.createStream()
                    try {
                        stream.acceptWaveform(floats, sampleRate)
                        active.decode(stream)
                        active.getResult(stream).text.trim()
                    } finally {
                        stream.release()
                    }
                }
            }
        }
    }

    /** 释放 native 识别器；可重复调用，关闭后不可再次加载。 */
    override fun close() {
        synchronized(nativeLock) {
            closed = true
            val active = recognizer
            recognizer = null
            try {
                active?.release()
            } finally {
                updateState(VoiceEngineState.Unloaded)
            }
        }
    }

    private fun updateState(newState: VoiceEngineState) {
        synchronized(stateLock) { _state.value = newState }
    }

    private fun createRecognizer(): OfflineRecognizer {
        val modelDir = File(appContext.filesDir, VoiceAssets.MODEL_ASSET_DIR)
        val modelPaths = VoiceAssets.requiredFiles().associateWith { name ->
            copyAssetIfNeeded("${VoiceAssets.MODEL_ASSET_DIR}/$name", File(modelDir, name)).absolutePath
        }
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = VoiceAssets.SAMPLE_RATE, featureDim = 80),
            modelConfig = OfflineModelConfig(
                senseVoice = OfflineSenseVoiceModelConfig(
                    model = modelPaths.getValue(VoiceAssets.MODEL_FILE),
                    language = "zh",
                    useInverseTextNormalization = true,
                ),
                tokens = modelPaths.getValue(VoiceAssets.TOKENS_FILE),
                numThreads = 2,
                provider = "cpu",
                debug = false,
            ),
            decodingMethod = "greedy_search",
        )
        return OfflineRecognizer(assetManager = null, config = config)
    }

    /** 将 assets 中的模型文件复制到内部存储；目标已存在且大小匹配时跳过。 */
    private fun copyAssetIfNeeded(assetPath: String, target: File): File {
        val assetSize = runCatching {
            appContext.assets.openFd(assetPath).use { it.length }
        }.getOrNull()
        if (target.isFile && assetSize != null && target.length() == assetSize && assetSize > 0L) {
            return target
        }
        val parent = target.parentFile ?: throw IOException("无效的模型目录：${target.path}")
        if (!parent.isDirectory && !parent.mkdirs()) {
            throw IOException("无法创建模型目录：${parent.path}")
        }
        val tmp = File(parent, "${target.name}.tmp")
        if (tmp.exists()) tmp.delete()
        appContext.assets.open(assetPath).use { input ->
            FileOutputStream(tmp).use { output -> input.copyTo(output) }
        }
        val copied = tmp.length()
        if (copied <= 0L || (assetSize != null && copied != assetSize)) {
            tmp.delete()
            throw IOException("模型资源复制不完整：$assetPath")
        }
        if (target.exists() && !target.delete()) {
            tmp.delete()
            throw IOException("无法替换旧模型文件：${target.path}")
        }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("无法写入模型文件：${target.path}")
        }
        return target
    }

    private companion object {
        const val TAG = "OfflineVoiceEngine"
        const val LOAD_ERROR_MESSAGE = "语音模型加载失败，请重试"
    }
}
