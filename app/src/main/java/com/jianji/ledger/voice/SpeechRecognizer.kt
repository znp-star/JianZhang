package com.jianji.ledger.voice

/**
 * 语音转写抽象：输入 16kHz 单声道 PCM16 样本，返回识别文本（可能为空串）。
 * 声明为 fun interface 便于测试用 lambda 构造假实现。
 */
fun interface SpeechRecognizer {
    suspend fun transcribe(samples: ShortArray, sampleRate: Int): String
}

/** 默认空实现：不加载模型、不识别，返回空串。 */
object NoopSpeechRecognizer : SpeechRecognizer {
    override suspend fun transcribe(samples: ShortArray, sampleRate: Int): String = ""
}
