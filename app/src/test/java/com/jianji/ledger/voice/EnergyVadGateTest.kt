package com.jianji.ledger.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class EnergyVadGateTest {
    @Test fun loudFramesCountAsSpeechAndSilenceAfterEnds() {
        val g = EnergyVadGate(EndpointTracker(frameMillis = 30, silenceAfterSpeechMs = 900))
        val loud = ShortArray(480) { 10_000 }
        val silent = ShortArray(480)
        repeat(5) { assertEquals(EndpointAction.Continue, g.onFrame(loud)) }
        repeat(30) { assertEquals(EndpointAction.Continue, g.onFrame(silent)) }
        assertEquals(EndpointAction.StopSilence, g.onFrame(silent))
    }

    @Test fun emptySamplesAreTreatedAsSilence() {
        val g = EnergyVadGate(EndpointTracker(frameMillis = 30, maxDurationMs = 60_000))
        repeat(1999) { assertEquals(EndpointAction.Continue, g.onFrame(ShortArray(0))) }
        assertEquals(EndpointAction.StopMaxDuration, g.onFrame(ShortArray(0)))
    }
}
