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

    @Test
    fun factoryDefaultsRoundTripPreservesCleanState() {
        val defaults = com.example.viewmodel.DspWorkbenchState(dspMasterEnabled = true)
        val serialized = com.example.data.WorkbenchStateSerializer.toJson(defaults)
        val dirty = com.example.viewmodel.DspWorkbenchState(
            dspMasterEnabled = false,
            hasCompletedSpeakerScan = true,
            masterGainDb = 4.5f,
            activeGenre = "EDM / Club Bass"
        )
        val restored = com.example.data.WorkbenchStateSerializer.applyFromJson(dirty, serialized)
        assertEquals(true, restored.dspMasterEnabled)
        assertEquals(false, restored.hasCompletedSpeakerScan)
        assertEquals(-1.0f, restored.masterGainDb, 0.01f)
        assertEquals("SQ Competition", restored.activeGenre)
        assertEquals(0f, restored.channels.first().eqBands.first().gainDb, 0.01f)
    }

    @Test
    fun vocalStudioAndUpscaleRoundTrip() {
        val original = com.example.viewmodel.DspWorkbenchState(
            vocalStudio = com.example.model.VocalStudioConfig(
                singerVoiceClarityPercent = 91f,
                microBeatsClarityPercent = 85f,
                spatialMode = com.example.model.SpatialEngineMode.AURO_3D,
                chorusSpatialSpreadPercent = 94f
            ),
            upscale = com.example.model.AudioUpscaleConfig(
                enabled = true,
                targetFormat = com.example.model.UpscaleFormat.WAV_32_384,
                hfRestorePercent = 95f
            )
        )
        val raw = com.example.data.WorkbenchStateSerializer.toJson(original)
        val restored = com.example.data.WorkbenchStateSerializer.applyFromJson(
            com.example.viewmodel.DspWorkbenchState(),
            raw
        )
        assertEquals(91f, restored.vocalStudio.singerVoiceClarityPercent, 0.01f)
        assertEquals(85f, restored.vocalStudio.microBeatsClarityPercent, 0.01f)
        assertEquals(com.example.model.SpatialEngineMode.AURO_3D, restored.vocalStudio.spatialMode)
        assertEquals(94f, restored.vocalStudio.chorusSpatialSpreadPercent, 0.01f)
        assertEquals(true, restored.upscale.enabled)
        assertEquals(com.example.model.UpscaleFormat.WAV_32_384, restored.upscale.targetFormat)
        assertEquals(95f, restored.upscale.hfRestorePercent, 0.01f)
    }

    @Test
    fun studioPluginRackRoundTrip() {
        val original = com.example.viewmodel.DspWorkbenchState(
            pluginRack = com.example.model.StudioPluginRackConfig(
                rackEnabled = true,
                pultecEnabled = false,
                pultecSubBoostDb = 4.2f,
                exciterEnabled = true,
                exciterAirPercent = 76f,
                imagerEnabled = true,
                imagerMonoBassHz = 120f,
                imagerSideWidthPercent = 132f,
                transientEnabled = true,
                transientAttackPercent = 52f,
                clarityMaximizerEnabled = false,
                deMudCutDb = 3.4f,
                loudnessTarget = com.example.model.LoudnessTarget.AUDIOPHILE_16
            )
        )
        val raw = com.example.data.WorkbenchStateSerializer.toJson(original)
        val restored = com.example.data.WorkbenchStateSerializer.applyFromJson(
            com.example.viewmodel.DspWorkbenchState(),
            raw
        )
        assertEquals(true, restored.pluginRack.rackEnabled)
        assertEquals(false, restored.pluginRack.pultecEnabled)
        assertEquals(4.2f, restored.pluginRack.pultecSubBoostDb, 0.01f)
        assertEquals(76f, restored.pluginRack.exciterAirPercent, 0.01f)
        assertEquals(120f, restored.pluginRack.imagerMonoBassHz, 0.01f)
        assertEquals(132f, restored.pluginRack.imagerSideWidthPercent, 0.01f)
        assertEquals(52f, restored.pluginRack.transientAttackPercent, 0.01f)
        assertEquals(false, restored.pluginRack.clarityMaximizerEnabled)
        assertEquals(3.4f, restored.pluginRack.deMudCutDb, 0.01f)
        assertEquals(com.example.model.LoudnessTarget.AUDIOPHILE_16, restored.pluginRack.loudnessTarget)
    }

    @Test
    fun masterBassToneRoundTrip() {
        val original = com.example.viewmodel.DspWorkbenchState(
            masterBassTone = com.example.model.MasterBassToneConfig(
                masterEnabled = true,
                bassEnabled = false,
                bassDb = 5.5f,
                subBassEnabled = true,
                subBassDb = 8.0f,
                punchBassEnabled = true,
                punchBassDb = 4.0f,
                deepBassEnabled = true,
                deepBassDb = 6.5f,
                bassBoosterEnabled = true,
                bassBoosterGainPercent = 78f,
                trebleEnabled = true,
                trebleDb = 3.5f,
                midEnabled = false,
                midDb = -2.0f,
                vocalEnabled = true,
                vocalDb = 4.5f,
                softClipGuardEnabled = false,
                activePreset = com.example.model.MasterTonePreset.SPL_BASS
            )
        )
        val raw = com.example.data.WorkbenchStateSerializer.toJson(original)
        val restored = com.example.data.WorkbenchStateSerializer.applyFromJson(
            com.example.viewmodel.DspWorkbenchState(),
            raw
        )
        val mbt = restored.masterBassTone
        assertEquals(true, mbt.masterEnabled)
        assertEquals(false, mbt.bassEnabled)
        assertEquals(5.5f, mbt.bassDb, 0.01f)
        assertEquals(8.0f, mbt.subBassDb, 0.01f)
        assertEquals(4.0f, mbt.punchBassDb, 0.01f)
        assertEquals(6.5f, mbt.deepBassDb, 0.01f)
        assertEquals(78f, mbt.bassBoosterGainPercent, 0.01f)
        assertEquals(3.5f, mbt.trebleDb, 0.01f)
        assertEquals(false, mbt.midEnabled)
        assertEquals(-2.0f, mbt.midDb, 0.01f)
        assertEquals(4.5f, mbt.vocalDb, 0.01f)
        assertEquals(false, mbt.softClipGuardEnabled)
        assertEquals(com.example.model.MasterTonePreset.SPL_BASS, mbt.activePreset)
    }
}
