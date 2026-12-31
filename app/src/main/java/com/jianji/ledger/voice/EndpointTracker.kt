package com.jianji.ledger.voice

/** 端点检测每帧的处理结果。 */
sealed interface EndpointAction {
    data object Continue : EndpointAction
    data object StopSilence : EndpointAction
    data object StopMaxDuration : EndpointAction
}

/**
 * 基于帧能量的端点追踪器（纯 Kotlin，无 Android 依赖）。
 *
 * 规则：
 * - 每帧累加 [elapsedMs]（每帧 [frameMillis] 毫秒）；
 * - `rms >= speechThreshold` 视为说话：置 [hasSpeech] 并清零静音累计；
 * - 说话后连续静音累计**超过** [silenceAfterSpeechMs] 返回 [EndpointAction.StopSilence]
 *   （默认 2000ms：30ms 帧下连续 66 个静音帧 = 1980ms 仍 Continue，第 67 帧 = 2010ms 结束，
 *   避免说话中自然停顿约 1 秒就被提前截断）；
 * - 任意帧达到 [maxDurationMs] 返回 [EndpointAction.StopMaxDuration]（优先于静音结束）；
 * - 全程静音不会因静音结束，只在达到 [maxDurationMs] 时返回 [EndpointAction.StopMaxDuration]；
 * - 一旦返回终止动作，后续帧继续返回同一终止动作，直到 [reset]。
 */
class EndpointTracker(
    private val frameMillis: Int = 30,
    private val silenceAfterSpeechMs: Int = 2_000,
    private val maxDurationMs: Int = 60_000,
    private val speechThreshold: Float = 0.02f,
) {
    init {
        require(frameMillis > 0) { "frameMillis 必须大于 0" }
        require(silenceAfterSpeechMs >= 0) { "silenceAfterSpeechMs 不能为负" }
        require(maxDurationMs > 0) { "maxDurationMs 必须大于 0" }
        require(speechThreshold >= 0f) { "speechThreshold 不能为负" }
    }

    /** 已累计的录音时长（毫秒）。 */
    var elapsedMs: Long = 0L
        private set

    /** 是否检测到过说话（rms 达到阈值）。 */
    var hasSpeech: Boolean = false
        private set

    /** 说话后连续静音的累计时长（毫秒）。 */
    private var silenceMs: Long = 0L

    /** 已触发的终止动作；非空时不再累计也不再返回 Continue。 */
    private var terminalAction: EndpointAction? = null

    /** 输入归一化 rms（0..1），返回本帧端点动作。 */
    fun onFrame(rms: Float): EndpointAction {
        terminalAction?.let { return it }

        elapsedMs += frameMillis
        if (rms >= speechThreshold) {
            hasSpeech = true
            silenceMs = 0L
        } else if (hasSpeech) {
            silenceMs += frameMillis
        }

        val action = when {
            elapsedMs >= maxDurationMs -> EndpointAction.StopMaxDuration
            hasSpeech && silenceMs > silenceAfterSpeechMs -> EndpointAction.StopSilence
            else -> EndpointAction.Continue
        }
        if (action != EndpointAction.Continue) {
            terminalAction = action
        }
        return action
    }

    /** 重置全部状态，供下一次录音复用。 */
    fun reset() {
        elapsedMs = 0L
        hasSpeech = false
        silenceMs = 0L
        terminalAction = null
    }
}
