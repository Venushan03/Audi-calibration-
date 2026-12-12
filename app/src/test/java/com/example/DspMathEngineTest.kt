package com.example

import com.example.audio.DspMathEngine
import com.example.model.RewMeasurementSnapshot
import com.example.model.SpeakerChannel
import com.example.model.TargetCurveType
import com.example.model.default10BandEq
import com.example.model.defaultChannels
import com.example.model.recalculateTimeAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class DspMathEngineTest {

    @Test
    fun fftDetects1kHzTonePeak() {
        val sampleRate = 48000
        val samples = ShortArray(2048) { i ->
            (sin(2.0 * PI * 1000.0 * i / sampleRate) * 16000.0).toInt().toShort()
        }
        val bins = DspMathEngine.computeFftBins(samples, sampleRate)
        assertEquals(31, bins.size)
        val idx1k = 17 // 1000 Hz in 31-band ISO 1/3-octave array
        val idx250 = 11
        assertTrue("1kHz bin (${bins[idx1k]}) should exceed 250Hz (${bins[idx250]})", bins[idx1k] > bins[idx250] + 10f)
    }

    @Test
    fun autoEqAttenuatesResonantPeak() {
        val bands = default10BandEq()
        val meas = RewMeasurementSnapshot() // Has 81 dB peak at 125 Hz vs ~72 dB target
        val solved = DspMathEngine.generateAutoEqBands(bands, meas, TargetCurveType.FLAT_REFERENCE)
        val band125 = solved.first { it.freqHz == 125f }
        assertTrue("Expected negative cut at 125 Hz resonance peak, got ${band125.gainDb}", band125.gainDb < -3f)
    }

    @Test
    fun timeAlignmentSetsFarthestSpeakerToZeroDelay() {
        val aligned = recalculateTimeAlignment(defaultChannels())
        val sub = aligned.first { it.channel == SpeakerChannel.SUBWOOFER }
        val fl = aligned.first { it.channel == SpeakerChannel.FRONT_LEFT }
        assertEquals(0f, sub.delayMs, 0.01f)
        assertTrue("Closest speaker FL should have positive delay", fl.delayMs > 2.0f)
    }
}
