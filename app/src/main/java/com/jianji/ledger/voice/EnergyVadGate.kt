package com.jianji.ledger.voice

import kotlin.math.sqrt

/**
 * 能量 VAD 网关：把 PCM16 样本帧换算为归一化 rms（0..1），再交给 [EndpointTracker] 判断端点。
 * 空样本帧按 rms = 0（静音）处理。
 */
class EnergyVadGate(private val tracker: EndpointTracker = EndpointTracker()) {
    /** 处理一帧 PCM16 样本，返回端点动作。 */
    fun onFrame(samples: ShortArray): EndpointAction {
        if (samples.isEmpty()) return tracker.onFrame(0f)
        var sumSquares = 0.0
        for (sample in samples) {
            val normalized = sample / 32768.0
            sumSquares += normalized * normalized
        }
        val rms = sqrt(sumSquares / samples.size).toFloat()
        return tracker.onFrame(rms)
    }

    /** 重置内部端点追踪状态。 */
    fun reset() {
        tracker.reset()
    }
}
