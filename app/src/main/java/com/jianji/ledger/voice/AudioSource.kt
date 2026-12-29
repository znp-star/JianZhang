package com.jianji.ledger.voice

/**
 * 音频源抽象：以 PCM16 单声道帧的形式持续回调录音数据。
 * 实现不得在磁盘保存任何音频文件。
 */
interface AudioSource {
    /**
     * 开始采集音频。初始化失败或缺少麦克风权限时应抛出异常（SecurityException / IllegalStateException）。
     * @param onFrame 每采集到一帧 PCM16 样本回调一次（16kHz 下单帧 480 samples = 30ms）。
     * @param onError 采集线程运行期间发生异常时回调。
     */
    fun start(onFrame: (ShortArray) -> Unit, onError: (Throwable) -> Unit)

    /** 停止采集并释放底层录音资源；可重复调用。 */
    fun stop()

    /** 释放资源；可重复调用。 */
    fun release()
}
