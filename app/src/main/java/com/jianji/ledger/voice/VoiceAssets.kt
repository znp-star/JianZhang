package com.jianji.ledger.voice

/** 随 APK 打包的离线语音模型资源约定。 */
object VoiceAssets {
    const val SAMPLE_RATE = 16000
    const val MODEL_ASSET_DIR = "sensevoice-small-int8"
    const val MODEL_FILE = "model.int8.onnx"
    const val TOKENS_FILE = "tokens.txt"

    /** 模型运行时必须从 assets 复制到内部存储的文件名（相对 [MODEL_ASSET_DIR]）。 */
    fun requiredFiles(): List<String> = listOf(MODEL_FILE, TOKENS_FILE)
}
