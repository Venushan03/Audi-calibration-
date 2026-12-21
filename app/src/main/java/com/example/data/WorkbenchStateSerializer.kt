package com.example.data

import com.example.model.AudioUpscaleConfig
import com.example.model.ChannelCalibration
import com.example.model.CrossoverSlope
import com.example.model.EqBand
import com.example.model.FilterType
import com.example.model.HarmonicSaturationConfig
import com.example.model.InstrumentFocusMode
import com.example.model.LimiterConfig
import com.example.model.LoudnessTarget
import com.example.model.MasterBassToneConfig
import com.example.model.MasterTonePreset
import com.example.model.MusicalNote
import com.example.model.OversamplingFilterMode
import com.example.model.SaturationMode
import com.example.model.SpatialEngineMode
import com.example.model.SpeakerChannel
import com.example.model.StudioPluginRackConfig
import com.example.model.TargetCurveType
import com.example.model.UpscaleFormat
import com.example.model.VisualizerBarStyle
import com.example.model.VocalAutotuneConfig
import com.example.model.VocalScale
import com.example.model.VocalStudioConfig
import com.example.model.computeTargetCurve
import com.example.model.default10BandEq
import com.example.model.defaultChannels
import com.example.model.defaultMultibandCompressor
import com.example.viewmodel.DspWorkbenchState
import com.example.viewmodel.SweetSpotMode
import java.io.StringReader
import java.io.StringWriter
import java.util.Properties

object WorkbenchStateSerializer {

    fun toJson(state: DspWorkbenchState): String {
        val props = Properties()
        props.setProperty("dspMasterEnabled", state.dspMasterEnabled.toString())
        props.setProperty("hasCompletedSpeakerScan", state.hasCompletedSpeakerScan.toString())
        props.setProperty("visualizerStyle", state.visualizerStyle.name)
        props.setProperty("selectedChannel", state.selectedChannel.name)
        props.setProperty("targetCurve", state.targetCurve.name)
        props.setProperty("sweetSpot", state.sweetSpot.name)
        props.setProperty("masterGainDb", state.masterGainDb.toString())
        props.setProperty("activeGenre", state.activeGenre)
        props.setProperty("vehicleName", state.vehicleName)

        state.channels.forEach { ch ->
            val p = "ch.${ch.channel.name}"
            props.setProperty("$p.detected", ch.detected.toString())
            props.setProperty("$p.resonantHz", ch.resonantHz.toString())
            props.setProperty("$p.distanceCm", ch.distanceCm.toString())
            props.setProperty("$p.delayMs", ch.delayMs.toString())
            props.setProperty("$p.gainDb", ch.gainDb.toString())
            props.setProperty("$p.hpfHz", ch.hpfHz.toString())
            props.setProperty("$p.lpfHz", ch.lpfHz.toString())
            props.setProperty("$p.slope", ch.slope.name)
            props.setProperty("$p.phaseInverted", ch.phaseInverted.toString())
            props.setProperty("$p.muted", ch.muted.toString())
            props.setProperty("$p.solo", ch.solo.toString())
            ch.eqBands.forEach { b ->
                val bp = "$p.eq.${b.index}"
                props.setProperty(bp, "${b.gainDb}|${b.qFactor}|${b.filterType.name}|${b.enabled}")
            }
        }

        state.compressorBands.forEach { c ->
            val cp = "comp.${c.index}"
            props.setProperty(cp, "${c.thresholdDb}|${c.ratio}|${c.attackMs}|${c.releaseMs}|${c.makeupDb}|${c.bypassed}")
        }

        props.setProperty("sat.enabled", state.saturation.enabled.toString())
        props.setProperty("sat.mode", state.saturation.mode.name)
        props.setProperty("sat.drivePercent", state.saturation.drivePercent.toString())
        props.setProperty("sat.evenHarmonicMix", state.saturation.evenHarmonicMix.toString())
        props.setProperty("sat.oddHarmonicMix", state.saturation.oddHarmonicMix.toString())
        props.setProperty("sat.subHarmonicBoostDb", state.saturation.subHarmonicBoostDb.toString())
        props.setProperty("sat.wetDryPercent", state.saturation.wetDryPercent.toString())

        props.setProperty("lim.enabled", state.limiter.enabled.toString())
        props.setProperty("lim.ceilingDb", state.limiter.ceilingDb.toString())
        props.setProperty("lim.lookaheadMs", state.limiter.lookaheadMs.toString())
        props.setProperty("lim.stereoWidthPercent", state.limiter.stereoWidthPercent.toString())

        props.setProperty("voc.enabled", state.vocalAutotune.enabled.toString())
        props.setProperty("voc.presetName", state.vocalAutotune.presetName)
        props.setProperty("voc.keyNote", state.vocalAutotune.keyNote.name)
        props.setProperty("voc.scale", state.vocalAutotune.scale.name)
        props.setProperty("voc.retuneSpeedMs", state.vocalAutotune.retuneSpeedMs.toString())
        props.setProperty("voc.humanizePercent", state.vocalAutotune.humanizePercent.toString())
        props.setProperty("voc.flexTunePercent", state.vocalAutotune.flexTunePercent.toString())
        props.setProperty("voc.formantShiftSemitones", state.vocalAutotune.formantShiftSemitones.toString())
        props.setProperty("voc.deEsserDb", state.vocalAutotune.deEsserDb.toString())
        props.setProperty("voc.vocalAirGainDb", state.vocalAutotune.vocalAirGainDb.toString())

        props.setProperty("vstudio.singerClarity", state.vocalStudio.singerVoiceClarityPercent.toString())
        props.setProperty("vstudio.voicePresenceDb", state.vocalStudio.voicePresenceDb.toString())
        props.setProperty("vstudio.voiceWarmthDb", state.vocalStudio.voiceWarmthDb.toString())
        props.setProperty("vstudio.breathDeEss", state.vocalStudio.breathDeEssPercent.toString())
        props.setProperty("vstudio.microBeats", state.vocalStudio.microBeatsClarityPercent.toString())
        props.setProperty("vstudio.instrumentFocus", state.vocalStudio.instrumentFocusPercent.toString())
        props.setProperty("vstudio.subBeatPunch", state.vocalStudio.subBeatPunchPercent.toString())
        props.setProperty("vstudio.focusMode", state.vocalStudio.instrumentFocusMode.name)
        props.setProperty("vstudio.spatialMode", state.vocalStudio.spatialMode.name)
        props.setProperty("vstudio.musicWidth", state.vocalStudio.musicSpatialWidthPercent.toString())
        props.setProperty("vstudio.voiceLock", state.vocalStudio.voiceSpatialLockPercent.toString())
        props.setProperty("vstudio.chorusSpread", state.vocalStudio.chorusSpatialSpreadPercent.toString())
        props.setProperty("vstudio.cabinDepth", state.vocalStudio.cabinImmersionDepthPercent.toString())

        props.setProperty("upscale.enabled", state.upscale.enabled.toString())
        props.setProperty("upscale.format", state.upscale.targetFormat.name)
        props.setProperty("upscale.filter", state.upscale.filterMode.name)
        props.setProperty("upscale.hfRestore", state.upscale.hfRestorePercent.toString())
        props.setProperty("upscale.bitDepth", state.upscale.bitDepthExpandPercent.toString())
        props.setProperty("upscale.microDetail", state.upscale.microDetailPercent.toString())
        props.setProperty("upscale.phaseCoherence", state.upscale.phaseCoherencePercent.toString())
        props.setProperty("upscale.headroomDb", state.upscale.outputGainHeadroomDb.toString())

        props.setProperty("rack.enabled", state.pluginRack.rackEnabled.toString())
        props.setProperty("rack.pultecEnabled", state.pluginRack.pultecEnabled.toString())
        props.setProperty("rack.pultecSubBoost", state.pluginRack.pultecSubBoostDb.toString())
        props.setProperty("rack.pultecTighten", state.pluginRack.pultecTightenDb.toString())
        props.setProperty("rack.pultecSilkAir", state.pluginRack.pultecSilkAirDb.toString())
        props.setProperty("rack.exciterEnabled", state.pluginRack.exciterEnabled.toString())
        props.setProperty("rack.exciterAir", state.pluginRack.exciterAirPercent.toString())
        props.setProperty("rack.exciterSubBody", state.pluginRack.exciterSubBodyPercent.toString())
        props.setProperty("rack.imagerEnabled", state.pluginRack.imagerEnabled.toString())
        props.setProperty("rack.imagerMonoBass", state.pluginRack.imagerMonoBassHz.toString())
        props.setProperty("rack.imagerSideWidth", state.pluginRack.imagerSideWidthPercent.toString())
        props.setProperty("rack.imagerMidFocus", state.pluginRack.imagerMidFocusDb.toString())
        props.setProperty("rack.transientEnabled", state.pluginRack.transientEnabled.toString())
        props.setProperty("rack.transientAttack", state.pluginRack.transientAttackPercent.toString())
        props.setProperty("rack.transientSustain", state.pluginRack.transientSustainPercent.toString())
        props.setProperty("rack.clarityEnabled", state.pluginRack.clarityMaximizerEnabled.toString())
        props.setProperty("rack.deMud", state.pluginRack.deMudCutDb.toString())
        props.setProperty("rack.deHarsh", state.pluginRack.deHarshCutDb.toString())
        props.setProperty("rack.loudness", state.pluginRack.loudnessTarget.name)

        val mbt = state.masterBassTone
        props.setProperty("mbt.masterEnabled", mbt.masterEnabled.toString())
        props.setProperty("mbt.bassEnabled", mbt.bassEnabled.toString())
        props.setProperty("mbt.bassDb", mbt.bassDb.toString())
        props.setProperty("mbt.subBassEnabled", mbt.subBassEnabled.toString())
        props.setProperty("mbt.subBassDb", mbt.subBassDb.toString())
        props.setProperty("mbt.punchBassEnabled", mbt.punchBassEnabled.toString())
        props.setProperty("mbt.punchBassDb", mbt.punchBassDb.toString())
        props.setProperty("mbt.deepBassEnabled", mbt.deepBassEnabled.toString())
        props.setProperty("mbt.deepBassDb", mbt.deepBassDb.toString())
        props.setProperty("mbt.bassBoosterEnabled", mbt.bassBoosterEnabled.toString())
        props.setProperty("mbt.bassBoosterGain", mbt.bassBoosterGainPercent.toString())
        props.setProperty("mbt.trebleEnabled", mbt.trebleEnabled.toString())
        props.setProperty("mbt.trebleDb", mbt.trebleDb.toString())
        props.setProperty("mbt.midEnabled", mbt.midEnabled.toString())
        props.setProperty("mbt.midDb", mbt.midDb.toString())
        props.setProperty("mbt.vocalEnabled", mbt.vocalEnabled.toString())
        props.setProperty("mbt.vocalDb", mbt.vocalDb.toString())
        props.setProperty("mbt.softClipGuard", mbt.softClipGuardEnabled.toString())
        props.setProperty("mbt.preset", mbt.activePreset.name)

        val writer = StringWriter()
        props.store(writer, "ApexTuneWorkbench")
        return writer.toString()
    }

    fun applyFromJson(base: DspWorkbenchState, rawSnapshot: String): DspWorkbenchState {
        val props = Properties()
        props.load(StringReader(rawSnapshot))

        val dspMasterEnabled = props.getProperty("dspMasterEnabled")?.toBooleanStrictOrNull() ?: base.dspMasterEnabled
        val hasCompletedScan = props.getProperty("hasCompletedSpeakerScan")?.toBooleanStrictOrNull() ?: base.hasCompletedSpeakerScan
        val visualizerStyle = VisualizerBarStyle.entries.firstOrNull {
            it.name == props.getProperty("visualizerStyle")
        } ?: base.visualizerStyle
        val selectedChannel = SpeakerChannel.entries.firstOrNull {
            it.name == props.getProperty("selectedChannel")
        } ?: base.selectedChannel
        val targetCurve = TargetCurveType.entries.firstOrNull {
            it.name == props.getProperty("targetCurve")
        } ?: base.targetCurve
        val sweetSpot = SweetSpotMode.entries.firstOrNull {
            it.name == props.getProperty("sweetSpot")
        } ?: base.sweetSpot
        val masterGainDb = props.getProperty("masterGainDb")?.toFloatOrNull() ?: base.masterGainDb
        val activeGenre = props.getProperty("activeGenre") ?: base.activeGenre
        val vehicleName = props.getProperty("vehicleName") ?: base.vehicleName

        val chDefaults = defaultChannels().associateBy { it.channel }
        val restoredChannels = SpeakerChannel.entries.map { spk ->
            val defCh = chDefaults.getValue(spk)
            val p = "ch.${spk.name}"
            if (props.getProperty("$p.detected") == null) {
                defCh
            } else {
                val eqDefaults = default10BandEq()
                val bands = (0 until 10).map { bIdx ->
                    val bDef = eqDefaults[bIdx]
                    val raw = props.getProperty("$p.eq.$bIdx")
                    val parts = raw?.split("|")
                    if (parts != null && parts.size == 4) {
                        EqBand(
                            index = bIdx,
                            freqHz = bDef.freqHz,
                            gainDb = (parts[0].toFloatOrNull() ?: 0f).coerceIn(-12f, 12f),
                            qFactor = (parts[1].toFloatOrNull() ?: bDef.qFactor).coerceIn(0.4f, 8f),
                            filterType = FilterType.entries.firstOrNull { it.name == parts[2] } ?: bDef.filterType,
                            enabled = parts[3].toBooleanStrictOrNull() ?: true
                        )
                    } else bDef
                }
                ChannelCalibration(
                    channel = spk,
                    detected = props.getProperty("$p.detected")?.toBooleanStrictOrNull() ?: defCh.detected,
                    resonantHz = props.getProperty("$p.resonantHz")?.toFloatOrNull() ?: defCh.resonantHz,
                    distanceCm = (props.getProperty("$p.distanceCm")?.toFloatOrNull() ?: defCh.distanceCm).coerceIn(30f, 350f),
                    delayMs = (props.getProperty("$p.delayMs")?.toFloatOrNull() ?: defCh.delayMs).coerceIn(0f, 20f),
                    gainDb = (props.getProperty("$p.gainDb")?.toFloatOrNull() ?: 0f).coerceIn(-18f, 12f),
                    hpfHz = (props.getProperty("$p.hpfHz")?.toFloatOrNull() ?: defCh.hpfHz).coerceIn(20f, 500f),
                    lpfHz = (props.getProperty("$p.lpfHz")?.toFloatOrNull() ?: defCh.lpfHz).coerceIn(45f, 20000f),
                    slope = CrossoverSlope.entries.firstOrNull { it.name == props.getProperty("$p.slope") } ?: defCh.slope,
                    phaseInverted = props.getProperty("$p.phaseInverted")?.toBooleanStrictOrNull() ?: false,
                    muted = props.getProperty("$p.muted")?.toBooleanStrictOrNull() ?: false,
                    solo = props.getProperty("$p.solo")?.toBooleanStrictOrNull() ?: false,
                    eqBands = bands
                )
            }
        }

        val compDefaults = defaultMultibandCompressor()
        val restoredComp = compDefaults.map { defBand ->
            val raw = props.getProperty("comp.${defBand.index}")
            val parts = raw?.split("|")
            if (parts != null && parts.size == 6) {
                defBand.copy(
                    thresholdDb = parts[0].toFloatOrNull() ?: defBand.thresholdDb,
                    ratio = parts[1].toFloatOrNull() ?: defBand.ratio,
                    attackMs = parts[2].toFloatOrNull() ?: defBand.attackMs,
                    releaseMs = parts[3].toFloatOrNull() ?: defBand.releaseMs,
                    makeupDb = parts[4].toFloatOrNull() ?: defBand.makeupDb,
                    bypassed = parts[5].toBooleanStrictOrNull() ?: false
                )
            } else defBand
        }

        val restoredSat = if (props.getProperty("sat.enabled") != null) {
            HarmonicSaturationConfig(
                enabled = props.getProperty("sat.enabled")?.toBooleanStrictOrNull() ?: true,
                mode = SaturationMode.entries.firstOrNull { it.name == props.getProperty("sat.mode") } ?: SaturationMode.TAPE_WARMTH,
                drivePercent = props.getProperty("sat.drivePercent")?.toFloatOrNull() ?: 24f,
                evenHarmonicMix = props.getProperty("sat.evenHarmonicMix")?.toFloatOrNull() ?: 62f,
                oddHarmonicMix = props.getProperty("sat.oddHarmonicMix")?.toFloatOrNull() ?: 38f,
                subHarmonicBoostDb = props.getProperty("sat.subHarmonicBoostDb")?.toFloatOrNull() ?: 2.0f,
                wetDryPercent = props.getProperty("sat.wetDryPercent")?.toFloatOrNull() ?: 45f
            )
        } else base.saturation

        val restoredLim = if (props.getProperty("lim.enabled") != null) {
            LimiterConfig(
                enabled = props.getProperty("lim.enabled")?.toBooleanStrictOrNull() ?: true,
                ceilingDb = props.getProperty("lim.ceilingDb")?.toFloatOrNull() ?: -0.3f,
                lookaheadMs = props.getProperty("lim.lookaheadMs")?.toFloatOrNull() ?: 3.5f,
                stereoWidthPercent = props.getProperty("lim.stereoWidthPercent")?.toFloatOrNull() ?: 108f
            )
        } else base.limiter

        val restoredVocal = if (props.getProperty("voc.enabled") != null) {
            VocalAutotuneConfig(
                enabled = props.getProperty("voc.enabled")?.toBooleanStrictOrNull() ?: false,
                presetName = props.getProperty("voc.presetName") ?: "Studio Natural",
                keyNote = MusicalNote.entries.firstOrNull { it.name == props.getProperty("voc.keyNote") } ?: MusicalNote.C,
                scale = VocalScale.entries.firstOrNull { it.name == props.getProperty("voc.scale") } ?: VocalScale.MAJOR,
                retuneSpeedMs = props.getProperty("voc.retuneSpeedMs")?.toFloatOrNull() ?: 22f,
                humanizePercent = props.getProperty("voc.humanizePercent")?.toFloatOrNull() ?: 45f,
                flexTunePercent = props.getProperty("voc.flexTunePercent")?.toFloatOrNull() ?: 35f,
                formantShiftSemitones = props.getProperty("voc.formantShiftSemitones")?.toFloatOrNull() ?: 0f,
                deEsserDb = props.getProperty("voc.deEsserDb")?.toFloatOrNull() ?: 6.5f,
                vocalAirGainDb = props.getProperty("voc.vocalAirGainDb")?.toFloatOrNull() ?: 2.5f
            )
        } else base.vocalAutotune

        val restoredVocalStudio = if (props.getProperty("vstudio.singerClarity") != null) {
            VocalStudioConfig(
                singerVoiceClarityPercent = props.getProperty("vstudio.singerClarity")?.toFloatOrNull() ?: 68f,
                voicePresenceDb = props.getProperty("vstudio.voicePresenceDb")?.toFloatOrNull() ?: 3.0f,
                voiceWarmthDb = props.getProperty("vstudio.voiceWarmthDb")?.toFloatOrNull() ?: 1.2f,
                breathDeEssPercent = props.getProperty("vstudio.breathDeEss")?.toFloatOrNull() ?: 52f,
                microBeatsClarityPercent = props.getProperty("vstudio.microBeats")?.toFloatOrNull() ?: 72f,
                instrumentFocusPercent = props.getProperty("vstudio.instrumentFocus")?.toFloatOrNull() ?: 64f,
                subBeatPunchPercent = props.getProperty("vstudio.subBeatPunch")?.toFloatOrNull() ?: 58f,
                instrumentFocusMode = InstrumentFocusMode.entries.firstOrNull {
                    it.name == props.getProperty("vstudio.focusMode")
                } ?: InstrumentFocusMode.MICRO_BEATS,
                spatialMode = SpatialEngineMode.entries.firstOrNull {
                    it.name == props.getProperty("vstudio.spatialMode")
                } ?: SpatialEngineMode.DOLBY_DIGITAL,
                musicSpatialWidthPercent = props.getProperty("vstudio.musicWidth")?.toFloatOrNull() ?: 118f,
                voiceSpatialLockPercent = props.getProperty("vstudio.voiceLock")?.toFloatOrNull() ?: 82f,
                chorusSpatialSpreadPercent = props.getProperty("vstudio.chorusSpread")?.toFloatOrNull() ?: 76f,
                cabinImmersionDepthPercent = props.getProperty("vstudio.cabinDepth")?.toFloatOrNull() ?: 70f
            )
        } else base.vocalStudio

        val restoredUpscale = if (props.getProperty("upscale.enabled") != null) {
            AudioUpscaleConfig(
                enabled = props.getProperty("upscale.enabled")?.toBooleanStrictOrNull() ?: false,
                targetFormat = UpscaleFormat.entries.firstOrNull {
                    it.name == props.getProperty("upscale.format")
                } ?: UpscaleFormat.FLAC_24_192,
                filterMode = OversamplingFilterMode.entries.firstOrNull {
                    it.name == props.getProperty("upscale.filter")
                } ?: OversamplingFilterMode.SINC_128,
                hfRestorePercent = props.getProperty("upscale.hfRestore")?.toFloatOrNull() ?: 78f,
                bitDepthExpandPercent = props.getProperty("upscale.bitDepth")?.toFloatOrNull() ?: 84f,
                microDetailPercent = props.getProperty("upscale.microDetail")?.toFloatOrNull() ?: 74f,
                phaseCoherencePercent = props.getProperty("upscale.phaseCoherence")?.toFloatOrNull() ?: 80f,
                outputGainHeadroomDb = props.getProperty("upscale.headroomDb")?.toFloatOrNull() ?: 0f
            )
        } else base.upscale

        val restoredRack = if (props.getProperty("rack.enabled") != null) {
            StudioPluginRackConfig(
                rackEnabled = props.getProperty("rack.enabled")?.toBooleanStrictOrNull() ?: true,
                pultecEnabled = props.getProperty("rack.pultecEnabled")?.toBooleanStrictOrNull() ?: true,
                pultecSubBoostDb = props.getProperty("rack.pultecSubBoost")?.toFloatOrNull() ?: 2.4f,
                pultecTightenDb = props.getProperty("rack.pultecTighten")?.toFloatOrNull() ?: 1.6f,
                pultecSilkAirDb = props.getProperty("rack.pultecSilkAir")?.toFloatOrNull() ?: 2.2f,
                exciterEnabled = props.getProperty("rack.exciterEnabled")?.toBooleanStrictOrNull() ?: true,
                exciterAirPercent = props.getProperty("rack.exciterAir")?.toFloatOrNull() ?: 54f,
                exciterSubBodyPercent = props.getProperty("rack.exciterSubBody")?.toFloatOrNull() ?: 48f,
                imagerEnabled = props.getProperty("rack.imagerEnabled")?.toBooleanStrictOrNull() ?: true,
                imagerMonoBassHz = props.getProperty("rack.imagerMonoBass")?.toFloatOrNull() ?: 95f,
                imagerSideWidthPercent = props.getProperty("rack.imagerSideWidth")?.toFloatOrNull() ?: 116f,
                imagerMidFocusDb = props.getProperty("rack.imagerMidFocus")?.toFloatOrNull() ?: 1.0f,
                transientEnabled = props.getProperty("rack.transientEnabled")?.toBooleanStrictOrNull() ?: true,
                transientAttackPercent = props.getProperty("rack.transientAttack")?.toFloatOrNull() ?: 38f,
                transientSustainPercent = props.getProperty("rack.transientSustain")?.toFloatOrNull() ?: 14f,
                clarityMaximizerEnabled = props.getProperty("rack.clarityEnabled")?.toBooleanStrictOrNull() ?: true,
                deMudCutDb = props.getProperty("rack.deMud")?.toFloatOrNull() ?: 2.2f,
                deHarshCutDb = props.getProperty("rack.deHarsh")?.toFloatOrNull() ?: 1.5f,
                loudnessTarget = LoudnessTarget.entries.firstOrNull {
                    it.name == props.getProperty("rack.loudness")
                } ?: LoudnessTarget.CAR_CLUB_11
            )
        } else base.pluginRack

        val restoredMasterBassTone = if (props.getProperty("mbt.masterEnabled") != null) {
            MasterBassToneConfig(
                masterEnabled = props.getProperty("mbt.masterEnabled")?.toBooleanStrictOrNull() ?: true,
                bassEnabled = props.getProperty("mbt.bassEnabled")?.toBooleanStrictOrNull() ?: true,
                bassDb = (props.getProperty("mbt.bassDb")?.toFloatOrNull() ?: 2.0f).coerceIn(-12f, 12f),
                subBassEnabled = props.getProperty("mbt.subBassEnabled")?.toBooleanStrictOrNull() ?: true,
                subBassDb = (props.getProperty("mbt.subBassDb")?.toFloatOrNull() ?: 3.0f).coerceIn(-12f, 12f),
                punchBassEnabled = props.getProperty("mbt.punchBassEnabled")?.toBooleanStrictOrNull() ?: true,
                punchBassDb = (props.getProperty("mbt.punchBassDb")?.toFloatOrNull() ?: 1.5f).coerceIn(-12f, 12f),
                deepBassEnabled = props.getProperty("mbt.deepBassEnabled")?.toBooleanStrictOrNull() ?: true,
                deepBassDb = (props.getProperty("mbt.deepBassDb")?.toFloatOrNull() ?: 2.5f).coerceIn(-12f, 12f),
                bassBoosterEnabled = props.getProperty("mbt.bassBoosterEnabled")?.toBooleanStrictOrNull() ?: true,
                bassBoosterGainPercent = (props.getProperty("mbt.bassBoosterGain")?.toFloatOrNull() ?: 40f).coerceIn(0f, 100f),
                trebleEnabled = props.getProperty("mbt.trebleEnabled")?.toBooleanStrictOrNull() ?: true,
                trebleDb = (props.getProperty("mbt.trebleDb")?.toFloatOrNull() ?: 1.5f).coerceIn(-12f, 12f),
                midEnabled = props.getProperty("mbt.midEnabled")?.toBooleanStrictOrNull() ?: true,
                midDb = (props.getProperty("mbt.midDb")?.toFloatOrNull() ?: 0.0f).coerceIn(-12f, 12f),
                vocalEnabled = props.getProperty("mbt.vocalEnabled")?.toBooleanStrictOrNull() ?: true,
                vocalDb = (props.getProperty("mbt.vocalDb")?.toFloatOrNull() ?: 2.0f).coerceIn(-12f, 12f),
                softClipGuardEnabled = props.getProperty("mbt.softClipGuard")?.toBooleanStrictOrNull() ?: true,
                activePreset = MasterTonePreset.entries.firstOrNull {
                    it.name == props.getProperty("mbt.preset")
                } ?: MasterTonePreset.CAR_SQ
            )
        } else base.masterBassTone

        return base.copy(
            dspMasterEnabled = dspMasterEnabled,
            hasCompletedSpeakerScan = hasCompletedScan,
            visualizerStyle = visualizerStyle,
            selectedChannel = selectedChannel,
            channels = restoredChannels,
            targetCurve = targetCurve,
            sweetSpot = sweetSpot,
            masterGainDb = masterGainDb,
            activeGenre = activeGenre,
            vehicleName = vehicleName,
            compressorBands = restoredComp,
            saturation = restoredSat,
            limiter = restoredLim,
            vocalAutotune = restoredVocal,
            vocalStudio = restoredVocalStudio,
            upscale = restoredUpscale,
            pluginRack = restoredRack,
            masterBassTone = restoredMasterBassTone,
            measurement = base.measurement.copy(
                targetDb = computeTargetCurve(targetCurve),
                detectedSpeakers = restoredChannels.count { it.detected },
                subwooferDetected = restoredChannels.any { it.channel == SpeakerChannel.SUBWOOFER && it.detected }
            )
        )
    }
}
