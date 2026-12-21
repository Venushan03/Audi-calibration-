package com.example.ai

import com.example.model.AiProposedAction
import com.example.model.AiToolCategory
import com.example.model.AiToolPayload
import com.example.model.AudioUpscaleConfig
import com.example.model.InstrumentFocusMode
import com.example.model.LoudnessTarget
import com.example.model.MasterBassToneConfig
import com.example.model.MasterTonePreset
import com.example.model.OversamplingFilterMode
import com.example.model.SignalGeneratorMode
import com.example.model.SpatialEngineMode
import com.example.model.StudioPluginRackConfig
import com.example.model.UpscaleFormat
import com.example.model.VisualizerBarStyle
import com.example.model.VocalStudioConfig
import org.json.JSONObject

object AiFullControlParser {

    fun extractFullAppActions(
        obj: JSONObject,
        currentPluginRack: StudioPluginRackConfig,
        currentVocalStudio: VocalStudioConfig,
        currentUpscale: AudioUpscaleConfig,
        currentMasterBassTone: MasterBassToneConfig,
        currentSampleRateHz: Int,
        currentBufferFrames: Int,
        currentVisualizerStyle: VisualizerBarStyle
    ): List<AiProposedAction> {
        val actions = mutableListOf<AiProposedAction>()

        obj.optJSONObject("pluginRack")?.let { rackObj ->
            val targetLufs = LoudnessTarget.entries.firstOrNull {
                it.name.equals(rackObj.optString("loudnessTarget"), ignoreCase = true)
            } ?: currentPluginRack.loudnessTarget
            val nextRack = currentPluginRack.copy(
                rackEnabled = rackObj.optBoolean("rackEnabled", currentPluginRack.rackEnabled),
                pultecEnabled = rackObj.optBoolean("pultecEnabled", currentPluginRack.pultecEnabled),
                pultecSubBoostDb = rackObj.optDouble("pultecSubBoostDb", currentPluginRack.pultecSubBoostDb.toDouble()).toFloat().coerceIn(0f, 6f),
                pultecTightenDb = rackObj.optDouble("pultecTightenDb", currentPluginRack.pultecTightenDb.toDouble()).toFloat().coerceIn(0f, 5f),
                pultecSilkAirDb = rackObj.optDouble("pultecSilkAirDb", currentPluginRack.pultecSilkAirDb.toDouble()).toFloat().coerceIn(0f, 6f),
                exciterEnabled = rackObj.optBoolean("exciterEnabled", currentPluginRack.exciterEnabled),
                exciterAirPercent = rackObj.optDouble("exciterAirPercent", currentPluginRack.exciterAirPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                exciterSubBodyPercent = rackObj.optDouble("exciterSubBodyPercent", currentPluginRack.exciterSubBodyPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                imagerEnabled = rackObj.optBoolean("imagerEnabled", currentPluginRack.imagerEnabled),
                imagerMonoBassHz = rackObj.optDouble("imagerMonoBassHz", currentPluginRack.imagerMonoBassHz.toDouble()).toFloat().coerceIn(40f, 180f),
                imagerSideWidthPercent = rackObj.optDouble("imagerSideWidthPercent", currentPluginRack.imagerSideWidthPercent.toDouble()).toFloat().coerceIn(70f, 150f),
                imagerMidFocusDb = rackObj.optDouble("imagerMidFocusDb", currentPluginRack.imagerMidFocusDb.toDouble()).toFloat().coerceIn(-3f, 5f),
                transientEnabled = rackObj.optBoolean("transientEnabled", currentPluginRack.transientEnabled),
                transientAttackPercent = rackObj.optDouble("transientAttackPercent", currentPluginRack.transientAttackPercent.toDouble()).toFloat().coerceIn(-30f, 80f),
                transientSustainPercent = rackObj.optDouble("transientSustainPercent", currentPluginRack.transientSustainPercent.toDouble()).toFloat().coerceIn(-30f, 60f),
                clarityMaximizerEnabled = rackObj.optBoolean("clarityMaximizerEnabled", currentPluginRack.clarityMaximizerEnabled),
                deMudCutDb = rackObj.optDouble("deMudCutDb", currentPluginRack.deMudCutDb.toDouble()).toFloat().coerceIn(0f, 6f),
                deHarshCutDb = rackObj.optDouble("deHarshCutDb", currentPluginRack.deHarshCutDb.toDouble()).toFloat().coerceIn(0f, 6f),
                loudnessTarget = targetLufs
            )
            actions.add(
                AiProposedAction(
                    id = "studio_plugin_rack",
                    category = AiToolCategory.STUDIO_PLUGIN_RACK,
                    title = "Calibrate Pro Studio Plugin Rack (5 Plugins)",
                    detailSummary = "Configure Pultec EQP-1A, Aural Exciter, M/S Stereo Imager, Transient Shaper & LUFS Maximizer.",
                    parameterPreview = "Rack ${if (nextRack.rackEnabled) "ON" else "OFF"} · Pultec +${"%.1f".format(nextRack.pultecSubBoostDb)}dB · Width ${nextRack.imagerSideWidthPercent.toInt()}% · ${targetLufs.label}",
                    payload = AiToolPayload.ConfigureStudioPluginRack(nextRack)
                )
            )
        }

        obj.optJSONObject("vocalStudio")?.let { vocObj ->
            val spatial = SpatialEngineMode.entries.firstOrNull {
                it.name.equals(vocObj.optString("spatialMode"), ignoreCase = true)
            } ?: currentVocalStudio.spatialMode
            val focusMode = InstrumentFocusMode.entries.firstOrNull {
                it.name.equals(vocObj.optString("instrumentFocusMode"), ignoreCase = true)
            } ?: currentVocalStudio.instrumentFocusMode
            val nextVoc = currentVocalStudio.copy(
                singerVoiceClarityPercent = vocObj.optDouble("singerVoiceClarityPercent", currentVocalStudio.singerVoiceClarityPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                voicePresenceDb = vocObj.optDouble("voicePresenceDb", currentVocalStudio.voicePresenceDb.toDouble()).toFloat().coerceIn(-6f, 8f),
                voiceWarmthDb = vocObj.optDouble("voiceWarmthDb", currentVocalStudio.voiceWarmthDb.toDouble()).toFloat().coerceIn(-6f, 6f),
                breathDeEssPercent = vocObj.optDouble("breathDeEssPercent", currentVocalStudio.breathDeEssPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                microBeatsClarityPercent = vocObj.optDouble("microBeatsClarityPercent", currentVocalStudio.microBeatsClarityPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                instrumentFocusPercent = vocObj.optDouble("instrumentFocusPercent", currentVocalStudio.instrumentFocusPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                subBeatPunchPercent = vocObj.optDouble("subBeatPunchPercent", currentVocalStudio.subBeatPunchPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                instrumentFocusMode = focusMode,
                spatialMode = spatial,
                musicSpatialWidthPercent = vocObj.optDouble("musicSpatialWidthPercent", currentVocalStudio.musicSpatialWidthPercent.toDouble()).toFloat().coerceIn(70f, 160f),
                voiceSpatialLockPercent = vocObj.optDouble("voiceSpatialLockPercent", currentVocalStudio.voiceSpatialLockPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                chorusSpatialSpreadPercent = vocObj.optDouble("chorusSpatialSpreadPercent", currentVocalStudio.chorusSpatialSpreadPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                cabinImmersionDepthPercent = vocObj.optDouble("cabinImmersionDepthPercent", currentVocalStudio.cabinImmersionDepthPercent.toDouble()).toFloat().coerceIn(0f, 100f)
            )
            actions.add(
                AiProposedAction(
                    id = "vocal_studio_spatial",
                    category = AiToolCategory.VOCAL_STUDIO_SPATIAL,
                    title = "Calibrate Vocal Clarity, Micro-Beats & 3D Spatial",
                    detailSummary = "Tune singer presence, instrument focus, and ${spatial.label} surround immersion.",
                    parameterPreview = "${spatial.badge} · Clarity ${nextVoc.singerVoiceClarityPercent.toInt()}% · Micro-Beats ${nextVoc.microBeatsClarityPercent.toInt()}% · Chorus ${nextVoc.chorusSpatialSpreadPercent.toInt()}%",
                    payload = AiToolPayload.ConfigureVocalStudio(nextVoc)
                )
            )
        }

        obj.optJSONObject("upscale")?.let { upObj ->
            val fmt = UpscaleFormat.entries.firstOrNull {
                it.name.equals(upObj.optString("targetFormat"), ignoreCase = true)
            } ?: currentUpscale.targetFormat
            val filter = OversamplingFilterMode.entries.firstOrNull {
                it.name.equals(upObj.optString("filterMode"), ignoreCase = true)
            } ?: currentUpscale.filterMode
            val nextUp = currentUpscale.copy(
                enabled = upObj.optBoolean("enabled", currentUpscale.enabled),
                targetFormat = fmt,
                filterMode = filter,
                hfRestorePercent = upObj.optDouble("hfRestorePercent", currentUpscale.hfRestorePercent.toDouble()).toFloat().coerceIn(0f, 100f),
                bitDepthExpandPercent = upObj.optDouble("bitDepthExpandPercent", currentUpscale.bitDepthExpandPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                microDetailPercent = upObj.optDouble("microDetailPercent", currentUpscale.microDetailPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                phaseCoherencePercent = upObj.optDouble("phaseCoherencePercent", currentUpscale.phaseCoherencePercent.toDouble()).toFloat().coerceIn(0f, 100f),
                outputGainHeadroomDb = upObj.optDouble("outputGainHeadroomDb", currentUpscale.outputGainHeadroomDb.toDouble()).toFloat().coerceIn(-6f, 3f)
            )
            actions.add(
                AiProposedAction(
                    id = "audio_upscale",
                    category = AiToolCategory.HIRES_UPSCALE,
                    title = "Configure Hi-Res FLAC/WAV Audio Upscaler",
                    detailSummary = "Switch live playback upscaling engine, reconstruction filter, and detail restoration.",
                    parameterPreview = "${if (nextUp.enabled) "ON" else "OFF"} · ${fmt.shortBadge} · ${filter.label} · HF ${nextUp.hfRestorePercent.toInt()}%",
                    payload = AiToolPayload.ConfigureAudioUpscale(nextUp)
                )
            )
        }

        obj.optJSONObject("masterBassTone")?.let { mbtObj ->
            val preset = MasterTonePreset.entries.firstOrNull {
                it.name.equals(mbtObj.optString("activePreset"), ignoreCase = true)
            } ?: currentMasterBassTone.activePreset
            val nextMbt = currentMasterBassTone.copy(
                masterEnabled = mbtObj.optBoolean("masterEnabled", true),
                bassEnabled = mbtObj.optBoolean("bassEnabled", currentMasterBassTone.bassEnabled),
                bassDb = mbtObj.optDouble("bassDb", currentMasterBassTone.bassDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                subBassEnabled = mbtObj.optBoolean("subBassEnabled", currentMasterBassTone.subBassEnabled),
                subBassDb = mbtObj.optDouble("subBassDb", currentMasterBassTone.subBassDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                punchBassEnabled = mbtObj.optBoolean("punchBassEnabled", currentMasterBassTone.punchBassEnabled),
                punchBassDb = mbtObj.optDouble("punchBassDb", currentMasterBassTone.punchBassDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                deepBassEnabled = mbtObj.optBoolean("deepBassEnabled", currentMasterBassTone.deepBassEnabled),
                deepBassDb = mbtObj.optDouble("deepBassDb", currentMasterBassTone.deepBassDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                bassBoosterEnabled = mbtObj.optBoolean("bassBoosterEnabled", currentMasterBassTone.bassBoosterEnabled),
                bassBoosterGainPercent = mbtObj.optDouble("bassBoosterGainPercent", currentMasterBassTone.bassBoosterGainPercent.toDouble()).toFloat().coerceIn(0f, 100f),
                trebleEnabled = mbtObj.optBoolean("trebleEnabled", currentMasterBassTone.trebleEnabled),
                trebleDb = mbtObj.optDouble("trebleDb", currentMasterBassTone.trebleDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                midEnabled = mbtObj.optBoolean("midEnabled", currentMasterBassTone.midEnabled),
                midDb = mbtObj.optDouble("midDb", currentMasterBassTone.midDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                vocalEnabled = mbtObj.optBoolean("vocalEnabled", currentMasterBassTone.vocalEnabled),
                vocalDb = mbtObj.optDouble("vocalDb", currentMasterBassTone.vocalDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                softClipGuardEnabled = mbtObj.optBoolean("softClipGuardEnabled", true),
                activePreset = preset
            )
            actions.add(
                AiProposedAction(
                    id = "master_bass_tone",
                    category = AiToolCategory.MASTER_BASS_TONE,
                    title = "Calibrate Master Bass, Booster Knob & Tone",
                    detailSummary = "Adjust 4-layer Bass/Sub/Punch/Deep bars, Bass Booster gain, Treble/Mid/Vocal & Soft-Clip guard.",
                    parameterPreview = "Sub ${"%+.1f".format(nextMbt.subBassDb)} · Deep ${"%+.1f".format(nextMbt.deepBassDb)} · Boost ${nextMbt.bassBoosterGainPercent.toInt()}% · Voc ${"%+.1f".format(nextMbt.vocalDb)} · Treb ${"%+.1f".format(nextMbt.trebleDb)}",
                    payload = AiToolPayload.ConfigureMasterBassTone(nextMbt)
                )
            )
        }

        obj.optJSONObject("engineControl")?.let { engObj ->
            val sr = engObj.optInt("sampleRateHz", 0).takeIf { it in listOf(44100, 48000, 96000) }
            val buf = engObj.optInt("bufferSizeFrames", 0).takeIf { it in listOf(64, 128, 256, 512) }
            val viz = VisualizerBarStyle.entries.firstOrNull {
                it.name.equals(engObj.optString("visualizerStyle"), ignoreCase = true)
            }
            val sig = SignalGeneratorMode.entries.firstOrNull {
                it.name.equals(engObj.optString("signalMode"), ignoreCase = true)
            }
            val dspPower = if (engObj.has("dspMasterEnabled")) engObj.optBoolean("dspMasterEnabled") else null
            val togglePlay = engObj.optBoolean("triggerPlayPause", false)

            if (sr != null || buf != null || viz != null || sig != null || dspPower != null || togglePlay) {
                val preview = listOfNotNull(
                    sr?.let { "${it / 1000f}kHz" },
                    buf?.let { "${it}f buf" },
                    viz?.let { it.label },
                    sig?.let { "Signal: ${it.label}" },
                    dspPower?.let { if (it) "Engine ON" else "Engine OFF" },
                    if (togglePlay) "Play/Pause" else null
                ).joinToString(" · ")
                actions.add(
                    AiProposedAction(
                        id = "engine_control",
                        category = AiToolCategory.ENGINE_AND_PLAYBACK,
                        title = "Configure DSP Engine, Buffer & Playback",
                        detailSummary = "Tune sample rate, buffer latency, visualizer style, test signal, or app engine state.",
                        parameterPreview = preview.ifBlank { "${currentSampleRateHz / 1000}kHz · ${currentBufferFrames}f · ${currentVisualizerStyle.label}" },
                        payload = AiToolPayload.ConfigureEngineAndApp(
                            dspMasterEnabled = dspPower,
                            sampleRateHz = sr,
                            bufferSizeFrames = buf,
                            visualizerStyle = viz,
                            signalMode = sig,
                            triggerPlayPause = togglePlay
                        )
                    )
                )
            }
        }

        return actions
    }
}
