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

    @Test
    fun vocalAutotuneQuantizesPitchToSelectedScale() {
        val (tunedHz, label) = DspMathEngine.quantizePitchToScale(
            freqHz = 272.0f, // Slightly sharp above C#4, nearest in C Major is C4 (261.6) or D4 (293.66)
            key = com.example.model.MusicalNote.C,
            scale = com.example.model.VocalScale.MAJOR,
            flexTunePercent = 0f
        )
        assertTrue("Expected quantized frequency near C4 or D4, got $tunedHz ($label)", tunedHz > 250f && tunedHz < 305f)
        assertTrue("Expected note label, got $label", label.startsWith("C") || label.startsWith("D"))
    }

    @Test
    fun workbenchSerializerPreservesCalibrationAndMasterBypassState() {
        val original = com.example.viewmodel.DspWorkbenchState(
            dspMasterEnabled = false,
            hasCompletedSpeakerScan = true,
            visualizerStyle = com.example.model.VisualizerBarStyle.MIRROR_WAVE,
            masterGainDb = 2.5f,
            vocalAutotune = com.example.model.VocalAutotuneConfig(
                enabled = true,
                keyNote = com.example.model.MusicalNote.F,
                scale = com.example.model.VocalScale.PENTATONIC,
                retuneSpeedMs = 12f
            )
        ).let { base ->
            val modChannels = base.channels.map { ch ->
                if (ch.channel == SpeakerChannel.FRONT_LEFT) {
                    ch.copy(eqBands = ch.eqBands.mapIndexed { idx, b -> if (idx == 1) b.copy(gainDb = -5.5f) else b })
                } else ch
            }
            base.copy(channels = modChannels)
        }

        val json = com.example.data.WorkbenchStateSerializer.toJson(original)
        val restored = com.example.data.WorkbenchStateSerializer.applyFromJson(
            com.example.viewmodel.DspWorkbenchState(),
            json
        )

        assertEquals(false, restored.dspMasterEnabled)
        assertEquals(true, restored.hasCompletedSpeakerScan)
        assertEquals(com.example.model.VisualizerBarStyle.MIRROR_WAVE, restored.visualizerStyle)
        assertEquals(2.5f, restored.masterGainDb, 0.01f)
        assertEquals(true, restored.vocalAutotune.enabled)
        assertEquals(com.example.model.MusicalNote.F, restored.vocalAutotune.keyNote)
        assertEquals(-5.5f, restored.channels.first { it.channel == SpeakerChannel.FRONT_LEFT }.eqBands[1].gainDb, 0.01f)
    }
}
