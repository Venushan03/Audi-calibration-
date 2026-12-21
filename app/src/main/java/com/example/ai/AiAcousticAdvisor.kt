package com.example.ai

import android.content.Context
import android.util.Log
import com.example.model.AiCalibrationRecommendation
import com.example.model.AiExecutionPlan
import com.example.model.AiProposedAction
import com.example.model.AiToolCategory
import com.example.model.AiToolPayload
import com.example.model.AudioUpscaleConfig
import com.example.model.ChannelCalibration
import com.example.model.CompressorBand
import com.example.model.ConnectedAudioDevice
import com.example.model.CrossoverSlope
import com.example.model.HarmonicSaturationConfig
import com.example.model.LimiterConfig
import com.example.model.MasterBassToneConfig
import com.example.model.MusicalNote
import com.example.model.RecommendedEqPoint
import com.example.model.RewMeasurementSnapshot
import com.example.model.SaturationMode
import com.example.model.SpeakerChannel
import com.example.model.StudioPluginRackConfig
import com.example.model.TargetCurveType
import com.example.model.VisualizerBarStyle
import com.example.model.VocalAutotuneConfig
import com.example.model.VocalScale
import com.example.model.VocalStudioConfig
import com.example.model.default10BandEq
import com.example.model.defaultMultibandCompressor
import com.example.viewmodel.SweetSpotMode
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private const val TAG = "AiAcousticAdvisor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class AiAcousticAdvisor {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "healthScore" to Schema.integer("Acoustic balance score 0-100"),
            "diagnosisSummary" to Schema.string("Concise diagnostic summary of car cabin acoustics"),
            "recommendedTargetCurve" to Schema.string("One of HARMAN_CAR, FLAT_REFERENCE, SQ_COMPETITION, BASS_HEAD, VOCAL_STUDIO"),
            "speakerStrategy" to Schema.string("Speaker topology and level staging recommendations"),
            "crossoverAdvice" to Schema.string("HPF/LPF crossover frequencies and Linkwitz-Riley slope advice"),
            "timeAlignmentNotes" to Schema.string("Time alignment soundstage center-image notes"),
            "compressorAdvice" to Schema.string("Multi-band compressor threshold and ratio advice for car noise floor"),
            "saturationAdvice" to Schema.string("Harmonic saturation mode and drive advice"),
            "recommendedEqOffsets" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "freqHz" to Schema.double("Center frequency in Hz (31.5 to 16000)"),
                        "gainDb" to Schema.double("Gain offset in dB (-10.0 to 6.0)"),
                        "qFactor" to Schema.double("Filter Q factor (0.7 to 4.0)")
                    )
                ),
                description = "Recommended 10-band parametric EQ adjustments"
            ),
            "frontLeftDelayMs" to Schema.double("Recommended FL delay ms"),
            "frontRightDelayMs" to Schema.double("Recommended FR delay ms"),
            "rearLeftDelayMs" to Schema.double("Recommended RL delay ms"),
            "rearRightDelayMs" to Schema.double("Recommended RR delay ms"),
            "subwooferDelayMs" to Schema.double("Recommended Sub delay ms")
        )
    )

    private val systemPromptText =
        "You are a championship EMMA/IASCA master automotive audio & REW acoustic engineer with FULL APP CONTROL permission. " +
            "You can inspect connected Bluetooth/USB head-unit hardware specs, speaker topology, cabin noise floor, " +
            "and 1/3-octave SPL spectrum, and control EVERY option and setting across the entire app: " +
            "Stage (device scan, speaker detect, visualizer style, DSP engine ON/OFF, playback), " +
            "EQ (per-speaker 10-band parametric EQ, Q bandwidth, Linkwitz-Riley crossovers, phase polarity, time alignment), " +
            "REW Lab (mic RTA, 20Hz-20kHz log sweep, target curve), " +
            "Rack (4-band compressor, harmonic saturation, limiter, Pultec EQP-1A, Aural Exciter, M/S Stereo Imager, Transient Shaper, De-Mud & LUFS Maximizer), " +
            "Vocal (singer clarity, presence, warmth, de-ess, micro-beats clarity, instrument focus, sub-beat punch, Dolby Digital/Auro-3D/DTS:X/Cabin 3D spatial, vocal autotune & formant), " +
            "Upscale (live FLAC/WAV 24/32-bit 96-384kHz upscaler, reconstruction filter, HF restore, bit-depth expand, micro-detail, phase coherence, headroom), " +
            "Master (4-layer Bass/Subwoofer/Punch/Deep bars + ON/OFF, rotary Bass Volume Gain Booster knob + ON/OFF, Soft-Clip protector, Treble/Mid/Vocal bars + ON/OFF, presets), " +
            "and Engine (sample rate, buffer frames, test signal, car DSP upload, preset save)."

    private val systemPrompt = content { text(systemPromptText) }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun testApiKey(apiKey: String, preferredModel: String): Result<String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a Gemini API key first."))
        }
        return try {
            val (usedModel, _) = callGeminiRestWithFailover(
                apiKey = cleanKey,
                preferredModel = preferredModel.ifBlank { "gemini-3.8-flash-lite" },
                systemInstruction = "Respond strictly with JSON {\"status\":\"ok\"}.",
                userPrompt = "Ping",
                expectJson = true,
                maxTokens = 256
            )
            Result.success("Connected cleanly using $usedModel")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun callGeminiRestWithFailover(
        apiKey: String,
        preferredModel: String,
        systemInstruction: String,
        userPrompt: String,
        expectJson: Boolean = true,
        maxTokens: Int = 8192
    ): Pair<String, String> {
        val candidates = listOf(
            preferredModel.ifBlank { "gemini-3.8-flash-lite" },
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite"
        ).distinct()

        var lastError: Exception? = null
        for ((index, model) in candidates.withIndex()) {
            currentCoroutineContext().ensureActive()
            try {
                val timeoutMs = if (index == 0) PRIMARY_TIMEOUT_MS else FALLBACK_TIMEOUT_MS
                val text = withTimeout(timeoutMs) {
                    executeRestCall(apiKey, model, systemInstruction, userPrompt, expectJson, maxTokens)
                }
                return model to text
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "REST model $model timed out; trying fallback", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiHttpException) {
                lastError = e
                // Only fail over on 404 (model ID unavailable for tier) or transient 429/503/504
                val retryable = e.statusCode == 404 || e.statusCode == 429 || e.statusCode >= 500
                if (!retryable) throw e
                Log.w(TAG, "REST model $model failed (${e.statusCode}); trying fallback")
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "REST model $model error; trying fallback", e)
            }
        }
        throw lastError ?: IllegalStateException("Gemini API request failed.")
    }

    private suspend fun executeRestCall(
        apiKey: String,
        model: String,
        systemInstruction: String,
        userPrompt: String,
        expectJson: Boolean,
        maxTokens: Int
    ): String = withContext(Dispatchers.IO) {
        val endpoint = URL("$GEMINI_API_BASE/$model:generateContent")
        val conn = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        val bodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", maxTokens)
                put("temperature", 0.25)
                if (expectJson) {
                    put("responseMimeType", "application/json")
                }
            })
        }

        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(bodyJson.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val responseText = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }

            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(responseText).optJSONObject("error")?.optString("message")
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP $code from Gemini API"
                throw GeminiHttpException(code, errMsg)
            }

            val root = JSONObject(responseText)
            val candidates = root.optJSONArray("candidates")
                ?: throw IllegalStateException("Gemini returned no candidates.")
            if (candidates.length() == 0) {
                throw IllegalStateException("Gemini returned empty candidate list.")
            }
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("Gemini returned empty response parts.")

            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (!part.optBoolean("thought", false)) {
                    sb.append(part.optString("text", ""))
                }
            }
            val raw = sb.toString().trim()
            if (raw.isBlank()) throw IllegalStateException("Gemini returned blank text.")
            stripOptionalCodeFence(raw)
        } finally {
            conn.disconnect()
        }
    }

    private fun stripOptionalCodeFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        val lastFence = trimmed.lastIndexOf("```")
        if (firstNewline > 0 && lastFence > firstNewline) {
            return trimmed.substring(firstNewline + 1, lastFence).trim()
        }
        return trimmed
    }

    suspend fun planFullCarEngineeringControl(
        context: Context,
        apiKey: String,
        preferredModel: String,
        userGoal: String,
        devices: List<ConnectedAudioDevice>,
        activeDevice: ConnectedAudioDevice?,
        channels: List<ChannelCalibration>,
        measurement: RewMeasurementSnapshot,
        currentCompressor: List<CompressorBand>,
        currentSaturation: HarmonicSaturationConfig,
        currentLimiter: LimiterConfig,
        currentPluginRack: StudioPluginRackConfig = StudioPluginRackConfig(),
        currentVocalStudio: VocalStudioConfig = VocalStudioConfig(),
        currentVocalAutotune: VocalAutotuneConfig = VocalAutotuneConfig(),
        currentUpscale: AudioUpscaleConfig = AudioUpscaleConfig(),
        currentMasterBassTone: MasterBassToneConfig = MasterBassToneConfig(),
        currentGenre: String,
        currentSweetSpot: SweetSpotMode,
        latencyMs: Float,
        dspLive: Boolean,
        sampleRateHz: Int = 48000,
        bufferFrames: Int = 128,
        visualizerStyle: VisualizerBarStyle = VisualizerBarStyle.LED_BARS,
        fullAppControlEnabled: Boolean = true
    ): AiExecutionPlan {
        val deviceListSummary = if (devices.isEmpty()) {
            "No external audio endpoint reported yet (Internal Audio Ready)"
        } else {
            devices.joinToString(" | ") { d ->
                "${d.name} [${d.transport.label}, ${d.sampleRateHz}Hz, ${d.channelCount}ch, ${if (d.isInputCapable) "INPUT" else "OUTPUT"}]"
            }
        }
        val activeSummary = activeDevice?.let {
            "${it.name} (${it.transport.label}, ${it.sampleRateHz}Hz, ${it.channelCount}ch)"
        } ?: "Default System Output"

        val detectedChannels = channels.filter { it.detected }
        val spectrumPairs = measurement.freqsHz.zip(measurement.measuredDb)
            .joinToString(", ") { (f, db) -> "${f.toInt()}Hz:${"%.1f".format(db)}dB" }

        val prompt = buildString {
            appendLine("USER REQUEST: $userGoal")
            appendLine()
            appendLine("DETECTED HARDWARE TELEMETRY:")
            appendLine("- Active Output: $activeSummary | Pipeline Latency: ${latencyMs}ms | Live DynamicsProcessing DSP: $dspLive")
            appendLine("- All Enumerated Audio Devices: $deviceListSummary")
            appendLine("- Active Genre: $currentGenre | Sweet Spot: ${currentSweetSpot.name} | Target Curve: ${measurement.deviceName}")
            appendLine("- Cabin Noise Floor: ${measurement.noiseFloorDb} dBFS | Primary Resonance Peak: ${measurement.peakResonanceHz} Hz | THD: ${measurement.thdPercent}%")
            appendLine("- Active Speakers (${detectedChannels.size}): " + channels.joinToString(" | ") { ch ->
                "${ch.channel.name}(active=${ch.detected}, dist=${ch.distanceCm}cm, delay=${ch.delayMs}ms, Fs=${ch.resonantHz}Hz, hpf=${ch.hpfHz}, lpf=${ch.lpfHz}, slope=${ch.slope.dbPerOct}dB, trim=${ch.gainDb}dB)"
            })
            appendLine("- Measured 31-band SPL Spectrum: [$spectrumPairs]")
            appendLine("- Current Multiband Comp: " + currentCompressor.joinToString { "${it.name}(T=${it.thresholdDb}, R=${it.ratio})" })
            appendLine("- Current Saturation: mode=${currentSaturation.mode.name}, drive=${currentSaturation.drivePercent}%, subBoost=${currentSaturation.subHarmonicBoostDb}dB | Limiter=${currentLimiter.ceilingDb}dBTP")
            appendLine("- Current Rack Plugins: enabled=${currentPluginRack.rackEnabled}, pultec=${currentPluginRack.pultecEnabled}(sub=${currentPluginRack.pultecSubBoostDb}, air=${currentPluginRack.pultecSilkAirDb}), exciter=${currentPluginRack.exciterEnabled}(air=${currentPluginRack.exciterAirPercent}%), imager=${currentPluginRack.imagerEnabled}(mono=${currentPluginRack.imagerMonoBassHz}Hz, width=${currentPluginRack.imagerSideWidthPercent}%), transient=${currentPluginRack.transientEnabled}(atk=${currentPluginRack.transientAttackPercent}%), lufs=${currentPluginRack.loudnessTarget.name}")
            appendLine("- Current Vocal Studio: clarity=${currentVocalStudio.singerVoiceClarityPercent}%, microBeats=${currentVocalStudio.microBeatsClarityPercent}%, focus=${currentVocalStudio.instrumentFocusMode.name}, spatial=${currentVocalStudio.spatialMode.name}, width=${currentVocalStudio.musicSpatialWidthPercent}%, voiceLock=${currentVocalStudio.voiceSpatialLockPercent}%, chorus=${currentVocalStudio.chorusSpatialSpreadPercent}%")
            appendLine("- Current Vocal Autotune: enabled=${currentVocalAutotune.enabled}, key=${currentVocalAutotune.keyNote.name}, scale=${currentVocalAutotune.scale.name}, retune=${currentVocalAutotune.retuneSpeedMs}ms")
            appendLine("- Current Hi-Res Upscale: enabled=${currentUpscale.enabled}, format=${currentUpscale.targetFormat.name}, filter=${currentUpscale.filterMode.name}, hfRestore=${currentUpscale.hfRestorePercent}%")
            appendLine("- Current Master Bass & Tone: master=${currentMasterBassTone.masterEnabled}, bass=${currentMasterBassTone.bassDb}dB, sub=${currentMasterBassTone.subBassDb}dB, punch=${currentMasterBassTone.punchBassDb}dB, deep=${currentMasterBassTone.deepBassDb}dB, booster=${currentMasterBassTone.bassBoosterGainPercent}%, treble=${currentMasterBassTone.trebleDb}dB, mid=${currentMasterBassTone.midDb}dB, vocal=${currentMasterBassTone.vocalDb}dB, softClip=${currentMasterBassTone.softClipGuardEnabled}")
            appendLine("- Current Engine: sampleRate=${sampleRateHz}Hz, buffer=${bufferFrames}f, visualizer=${visualizerStyle.name}, fullAppControl=$fullAppControlEnabled")
            appendLine()
            appendLine("Respond strictly with a single JSON object matching this exact structure:")
            appendLine("""
{
  "healthScore": 84,
  "deviceTelemetrySummary": "Short hardware & acoustic readout summary",
  "engineerDiagnosis": "Detailed championship car audio engineer diagnosis and calibration strategy",
  "runHardwareScan": true,
  "runSpeakerDetect": true,
  "runMicRta": false,
  "runRewSweep": true,
  "targetCurve": "HARMAN_CAR|FLAT_REFERENCE|SQ_COMPETITION|BASS_HEAD|VOCAL_STUDIO",
  "genre": "SQ Competition",
  "masterGainDb": -1.0,
  "sweetSpot": "DRIVER|FRONT_PAIR|ALL_CABIN",
  "speakerCalibrations": [
    {
      "channel": "FRONT_LEFT",
      "distanceCm": 112.0,
      "trimGainDb": 0.0,
      "hpfHz": 80.0,
      "lpfHz": 20000.0,
      "slopeDbPerOct": 24,
      "phaseInverted": false,
      "eqGains": [0.5, -1.5, -4.5, -1.0, 0.5, 0.0, 1.2, 0.8, 1.5, 1.0],
      "eqQs": [0.9, 1.6, 2.4, 1.4, 1.4, 1.2, 1.5, 1.6, 1.4, 0.9]
    }
  ],
  "compressorBands": [
    {"index": 0, "thresholdDb": -14.0, "ratio": 3.2, "attackMs": 18.0, "releaseMs": 140.0, "makeupDb": 1.5},
    {"index": 1, "thresholdDb": -16.0, "ratio": 2.5, "attackMs": 12.0, "releaseMs": 110.0, "makeupDb": 0.8},
    {"index": 2, "thresholdDb": -18.0, "ratio": 2.2, "attackMs": 8.0, "releaseMs": 90.0, "makeupDb": 0.5},
    {"index": 3, "thresholdDb": -15.0, "ratio": 2.8, "attackMs": 4.0, "releaseMs": 75.0, "makeupDb": 1.0}
  ],
  "saturation": {
    "enabled": true,
    "mode": "TAPE_WARMTH|TRIODE_TUBE|TRANSISTOR_PUNCH|SUB_HARMONIC",
    "drivePercent": 24.0,
    "evenHarmonicMix": 64.0,
    "oddHarmonicMix": 36.0,
    "subHarmonicBoostDb": 2.0
  },
  "limiter": {
    "enabled": true,
    "ceilingDb": -0.3,
    "stereoWidthPercent": 110.0
  },
  "vocalAutotune": {
    "enabled": false,
    "keyNote": "C|CS|D|DS|E|F|FS|G|GS|A|AS|B",
    "scale": "CHROMATIC|MAJOR|MINOR|PENTATONIC|DORIAN",
    "retuneSpeedMs": 22.0,
    "humanizePercent": 45.0,
    "flexTunePercent": 35.0,
    "formantShiftSemitones": 0.0,
    "deEsserDb": 6.5,
    "vocalAirGainDb": 2.5
  },
  "pluginRack": {
    "rackEnabled": true,
    "pultecEnabled": true, "pultecSubBoostDb": 2.8, "pultecTightenDb": 1.8, "pultecSilkAirDb": 2.4,
    "exciterEnabled": true, "exciterAirPercent": 58.0, "exciterSubBodyPercent": 52.0,
    "imagerEnabled": true, "imagerMonoBassHz": 95.0, "imagerSideWidthPercent": 118.0, "imagerMidFocusDb": 1.2,
    "transientEnabled": true, "transientAttackPercent": 42.0, "transientSustainPercent": 16.0,
    "clarityMaximizerEnabled": true, "deMudCutDb": 2.4, "deHarshCutDb": 1.6,
    "loudnessTarget": "AUDIOPHILE_16|STREAMING_14|CAR_CLUB_11|COMPETITION_9"
  },
  "vocalStudio": {
    "singerVoiceClarityPercent": 74.0, "voicePresenceDb": 3.2, "voiceWarmthDb": 1.4, "breathDeEssPercent": 54.0,
    "microBeatsClarityPercent": 76.0, "instrumentFocusPercent": 68.0, "subBeatPunchPercent": 62.0,
    "instrumentFocusMode": "BALANCED|MICRO_BEATS|ACOUSTIC_STRINGS|LIVE_PERCUSSION",
    "spatialMode": "STEREO_PURE|DOLBY_DIGITAL|AURO_3D|DTS_X|CONCERT_3D",
    "musicSpatialWidthPercent": 122.0, "voiceSpatialLockPercent": 86.0, "chorusSpatialSpreadPercent": 80.0, "cabinImmersionDepthPercent": 74.0
  },
  "upscale": {
    "enabled": true,
    "targetFormat": "FLAC_24_96|FLAC_24_192|WAV_32_192|WAV_32_384",
    "filterMode": "LINEAR_PHASE|SINC_128|APODIZING",
    "hfRestorePercent": 80.0, "bitDepthExpandPercent": 85.0, "microDetailPercent": 76.0, "phaseCoherencePercent": 82.0, "outputGainHeadroomDb": -0.5
  },
  "masterBassTone": {
    "masterEnabled": true,
    "bassEnabled": true, "bassDb": 2.5,
    "subBassEnabled": true, "subBassDb": 3.5,
    "punchBassEnabled": true, "punchBassDb": 2.0,
    "deepBassEnabled": true, "deepBassDb": 3.0,
    "bassBoosterEnabled": true, "bassBoosterGainPercent": 45.0,
    "trebleEnabled": true, "trebleDb": 2.0,
    "midEnabled": true, "midDb": 0.5,
    "vocalEnabled": true, "vocalDb": 2.5,
    "softClipGuardEnabled": true,
    "activePreset": "FLAT|DEEP_CLUB|SPL_BASS|CRYSTAL_VOCAL|CAR_SQ|CINEMA_PUNCH"
  },
  "engineControl": {
    "dspMasterEnabled": true,
    "sampleRateHz": 48000,
    "bufferSizeFrames": 128,
    "visualizerStyle": "LED_BARS|MIRROR_WAVE|RACK_VU|WAVE_RIBBON",
    "signalMode": "OFF|PINK_NOISE|LOG_SWEEP|IMPULSE_CHIRP|SUB_TONE_45",
    "triggerPlayPause": false
  },
  "uploadToCarDsp": true,
  "savePresetName": "Gemini Pro Car Tune"
}
Include speakerCalibrations entries for FRONT_LEFT, FRONT_RIGHT, REAR_LEFT, REAR_RIGHT, and SUBWOOFER (and CENTER if active). eqGains and eqQs must each have exactly 10 values for [31.5, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000] Hz.
            """.trimIndent())
        }

        val (modelUsed, jsonText) = invokeGeminiPrompt(
            context = context,
            apiKey = apiKey,
            preferredModel = preferredModel,
            systemInstruction = systemPromptText,
            userPrompt = prompt,
            maxTokens = 8192
        )

        return parseExecutionPlan(
            modelUsed = modelUsed,
            userGoal = userGoal,
            defaultDeviceSummary = activeSummary,
            currentChannels = channels,
            currentCompressor = currentCompressor,
            currentSaturation = currentSaturation,
            currentLimiter = currentLimiter,
            currentPluginRack = currentPluginRack,
            currentVocalStudio = currentVocalStudio,
            currentUpscale = currentUpscale,
            currentMasterBassTone = currentMasterBassTone,
            currentSampleRateHz = sampleRateHz,
            currentBufferFrames = bufferFrames,
            currentVisualizerStyle = visualizerStyle,
            fullAppControlEnabled = fullAppControlEnabled,
            jsonText = jsonText
        )
    }

    private suspend fun invokeGeminiPrompt(
        context: Context,
        apiKey: String,
        preferredModel: String,
        systemInstruction: String,
        userPrompt: String,
        maxTokens: Int
    ): Pair<String, String> {
        val cleanKey = apiKey.trim()
        if (cleanKey.isNotBlank()) {
            return callGeminiRestWithFailover(
                apiKey = cleanKey,
                preferredModel = preferredModel,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt,
                expectJson = true,
                maxTokens = maxTokens
            )
        }

        if (FirebaseApp.getApps(context).isEmpty()) {
            throw IllegalStateException(
                "Gemini API Key not configured. Open Settings (gear icon) and enter your Google Gemini API key."
            )
        }

        val text = runWithFallback { _ ->
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-4-hydrogen",
                systemInstruction = content { text(systemInstruction) },
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    maxOutputTokens = maxTokens
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                }
            )
            val buffer = StringBuilder()
            model.generateContentStream(userPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        if (text.isBlank()) throw IllegalStateException("AI acoustic engine returned an empty response.")
        return "gemini-4-hydrogen (Firebase AI)" to stripOptionalCodeFence(text)
    }

    private fun parseExecutionPlan(
        modelUsed: String,
        userGoal: String,
        defaultDeviceSummary: String,
        currentChannels: List<ChannelCalibration>,
        currentCompressor: List<CompressorBand>,
        currentSaturation: HarmonicSaturationConfig,
        currentLimiter: LimiterConfig,
        currentPluginRack: StudioPluginRackConfig,
        currentVocalStudio: VocalStudioConfig,
        currentUpscale: AudioUpscaleConfig,
        currentMasterBassTone: MasterBassToneConfig,
        currentSampleRateHz: Int,
        currentBufferFrames: Int,
        currentVisualizerStyle: VisualizerBarStyle,
        fullAppControlEnabled: Boolean,
        jsonText: String
    ): AiExecutionPlan {
        val obj = JSONObject(jsonText)
        val actions = mutableListOf<AiProposedAction>()

        if (obj.optBoolean("runHardwareScan", false)) {
            actions.add(
                AiProposedAction(
                    id = "scan_devices",
                    category = AiToolCategory.HARDWARE_DISCOVERY,
                    title = "Scan & Refresh Audio Hardware",
                    detailSummary = "Inspect connected Bluetooth A2DP/BLE, USB-C DAC, and Aux endpoints.",
                    parameterPreview = "Target: $defaultDeviceSummary",
                    payload = AiToolPayload.ScanAudioDevices
                )
            )
        }

        if (obj.optBoolean("runSpeakerDetect", false)) {
            actions.add(
                AiProposedAction(
                    id = "auto_detect_speakers",
                    category = AiToolCategory.HARDWARE_DISCOVERY,
                    title = "Auto-Detect Cabin Speakers & Subwoofer",
                    detailSummary = "Probe driver channels and acoustic resonance Fs across cabin.",
                    parameterPreview = "Probe FL, FR, CTR, RL, RR, SUB",
                    payload = AiToolPayload.AutoDetectSpeakers
                )
            )
        }

        if (obj.optBoolean("runMicRta", false)) {
            actions.add(
                AiProposedAction(
                    id = "start_mic_rta",
                    category = AiToolCategory.ACOUSTIC_MEASUREMENT,
                    title = "Activate Live Mic RTA & Noise Monitor",
                    detailSummary = "Capture real-time 31-band FFT spectrum and cabin noise floor.",
                    parameterPreview = "48kHz UNPROCESSED Mic -> 31-band FFT",
                    payload = AiToolPayload.StartMicRta
                )
            )
        }

        if (obj.optBoolean("runRewSweep", false)) {
            actions.add(
                AiProposedAction(
                    id = "run_rew_sweep",
                    category = AiToolCategory.ACOUSTIC_MEASUREMENT,
                    title = "Run 20Hz-20kHz REW Acoustic Sweep",
                    detailSummary = "Measure cabin transfer curve, modal peaks, phase, and RT60 decay.",
                    parameterPreview = "20Hz-20kHz Log Chirp + Impulse Cache",
                    payload = AiToolPayload.RunRewSweep
                )
            )
        }

        val targetCurve = TargetCurveType.entries.firstOrNull {
            it.name.equals(obj.optString("targetCurve"), ignoreCase = true)
        } ?: TargetCurveType.HARMAN_CAR
        val genre = obj.optString("genre", "SQ Competition").ifBlank { "SQ Competition" }
        val masterGainDb = obj.optDouble("masterGainDb", -1.0).toFloat().coerceIn(-12f, 6f)

        actions.add(
            AiProposedAction(
                id = "set_target_genre",
                category = AiToolCategory.DSP_AND_VAULT,
                title = "Apply House Target Curve & Master Gain",
                detailSummary = "Switch REW target reference and calibrate master preamp headroom.",
                parameterPreview = "${targetCurve.title} · $genre · Preamp ${"%.1f".format(masterGainDb)} dB",
                payload = AiToolPayload.SetTargetAndGenre(targetCurve, genre, masterGainDb)
            )
        )

        val sweetSpot = SweetSpotMode.entries.firstOrNull {
            it.name.equals(obj.optString("sweetSpot"), ignoreCase = true)
        } ?: SweetSpotMode.DRIVER

        val distanceMap = mutableMapOf<SpeakerChannel, Float>()
        val spArr = obj.optJSONArray("speakerCalibrations")
        if (spArr != null) {
            for (i in 0 until spArr.length()) {
                val sp = spArr.getJSONObject(i)
                val ch = SpeakerChannel.entries.firstOrNull {
                    it.name.equals(sp.optString("channel"), ignoreCase = true)
                } ?: continue
                val existing = currentChannels.firstOrNull { it.channel == ch }

                val dist = sp.optDouble("distanceCm", (existing?.distanceCm ?: ch.defaultDistanceCm).toDouble())
                    .toFloat().coerceIn(40f, 320f)
                distanceMap[ch] = dist

                val gainsArr = sp.optJSONArray("eqGains")
                val qsArr = sp.optJSONArray("eqQs")
                val templateBands = existing?.eqBands ?: default10BandEq()
                val newBands = templateBands.mapIndexed { idx, band ->
                    val g = gainsArr?.optDouble(idx, band.gainDb.toDouble())?.toFloat()?.coerceIn(-12f, 12f)
                        ?: band.gainDb
                    val q = qsArr?.optDouble(idx, band.qFactor.toDouble())?.toFloat()?.coerceIn(0.5f, 8.0f)
                        ?: band.qFactor
                    band.copy(
                        gainDb = ((g * 10f).toInt()) / 10f,
                        qFactor = ((q * 10f).toInt()) / 10f,
                        enabled = true
                    )
                }
                val eqPreview = newBands
                    .filter { kotlin.math.abs(it.gainDb) >= 0.4f }
                    .take(5)
                    .joinToString(", ") { b ->
                        val f = if (b.freqHz >= 1000f) "${(b.freqHz / 1000f).toInt()}k" else "${b.freqHz.toInt()}"
                        "${f}Hz ${if (b.gainDb >= 0) "+" else ""}${"%.1f".format(b.gainDb)}dB"
                    }.ifBlank { "Precision flat reference" }

                actions.add(
                    AiProposedAction(
                        id = "eq_${ch.name.lowercase()}",
                        category = AiToolCategory.PER_SPEAKER_EQ,
                        title = "Calibrate ${ch.displayName} 10-Band EQ",
                        detailSummary = "Independent parametric EQ & Q tuning for ${ch.displayName}.",
                        parameterPreview = eqPreview,
                        payload = AiToolPayload.CalibrateSpeakerEq(ch, newBands)
                    )
                )

                val hpf = sp.optDouble("hpfHz", (existing?.hpfHz ?: ch.defaultHpfHz).toDouble())
                    .toFloat().coerceIn(20f, 500f)
                val lpf = sp.optDouble("lpfHz", (existing?.lpfHz ?: ch.defaultLpfHz).toDouble())
                    .toFloat().coerceIn(45f, 20000f)
                val slopeInt = sp.optInt("slopeDbPerOct", 24)
                val slope = when {
                    slopeInt >= 48 -> CrossoverSlope.SLOPE_48DB
                    slopeInt >= 24 -> CrossoverSlope.SLOPE_24DB
                    else -> CrossoverSlope.SLOPE_12DB
                }
                val phaseInv = sp.optBoolean("phaseInverted", existing?.phaseInverted ?: false)
                val trim = sp.optDouble("trimGainDb", (existing?.gainDb ?: 0f).toDouble())
                    .toFloat().coerceIn(-18f, 12f)

                actions.add(
                    AiProposedAction(
                        id = "xover_${ch.name.lowercase()}",
                        category = AiToolCategory.CROSSOVER_PHASE,
                        title = "Set ${ch.shortLabel} Crossover, Slope & Phase",
                        detailSummary = "Configure active bandpass filters, polarity, and channel level trim.",
                        parameterPreview = "HPF ${hpf.toInt()}Hz · LPF ${if (lpf >= 19500f) "Bypass" else "${lpf.toInt()}Hz"} · ${slope.label} · ${if (phaseInv) "180°" else "0°"} · Trim ${"%.1f".format(trim)}dB",
                        payload = AiToolPayload.SetCrossoverAndPhase(ch, hpf, lpf, slope, phaseInv, trim)
                    )
                )
            }
        }

        if (distanceMap.isNotEmpty()) {
            val taPreview = distanceMap.entries.joinToString(", ") { (ch, cm) -> "${ch.shortLabel}:${cm.toInt()}cm" }
            actions.add(
                AiProposedAction(
                    id = "time_alignment",
                    category = AiToolCategory.TIME_ALIGNMENT,
                    title = "Align Soundstage & Speed-of-Sound Delays",
                    detailSummary = "Focus acoustic center image at ${sweetSpot.label}.",
                    parameterPreview = taPreview,
                    payload = AiToolPayload.SetSweetSpotAndTimeAlignment(sweetSpot, distanceMap)
                )
            )
        }

        val compArr = obj.optJSONArray("compressorBands")
        if (compArr != null && compArr.length() > 0) {
            val baseComp = currentCompressor.ifEmpty { defaultMultibandCompressor() }.toMutableList()
            for (i in 0 until minOf(compArr.length(), baseComp.size)) {
                val cObj = compArr.getJSONObject(i)
                val idx = cObj.optInt("index", i).coerceIn(0, baseComp.lastIndex)
                val orig = baseComp[idx]
                baseComp[idx] = orig.copy(
                    thresholdDb = cObj.optDouble("thresholdDb", orig.thresholdDb.toDouble()).toFloat().coerceIn(-36f, -2f),
                    ratio = cObj.optDouble("ratio", orig.ratio.toDouble()).toFloat().coerceIn(1f, 12f),
                    attackMs = cObj.optDouble("attackMs", orig.attackMs.toDouble()).toFloat().coerceIn(1f, 80f),
                    releaseMs = cObj.optDouble("releaseMs", orig.releaseMs.toDouble()).toFloat().coerceIn(20f, 300f),
                    makeupDb = cObj.optDouble("makeupDb", orig.makeupDb.toDouble()).toFloat().coerceIn(0f, 6f),
                    bypassed = false
                )
            }
            actions.add(
                AiProposedAction(
                    id = "multiband_comp",
                    category = AiToolCategory.MASTERING_DYNAMICS,
                    title = "Tune 4-Band Multi-Band Compressor",
                    detailSummary = "Control cabin road-noise masking and punch across Sub, Low-Mid, High-Mid, and Air.",
                    parameterPreview = baseComp.joinToString(" | ") { "${it.name}:${it.thresholdDb.toInt()}dB/${"%.1f".format(it.ratio)}:1" },
                    payload = AiToolPayload.ConfigureMultibandCompressor(baseComp)
                )
            )
        }

        val satObj = obj.optJSONObject("saturation")
        val limObj = obj.optJSONObject("limiter")
        if (satObj != null || limObj != null) {
            val satMode = SaturationMode.entries.firstOrNull {
                it.name.equals(satObj?.optString("mode"), ignoreCase = true)
            } ?: currentSaturation.mode
            val newSat = currentSaturation.copy(
                enabled = satObj?.optBoolean("enabled", currentSaturation.enabled) ?: currentSaturation.enabled,
                mode = satMode,
                drivePercent = (satObj?.optDouble("drivePercent", currentSaturation.drivePercent.toDouble())?.toFloat()
                    ?: currentSaturation.drivePercent).coerceIn(0f, 100f),
                evenHarmonicMix = (satObj?.optDouble("evenHarmonicMix", currentSaturation.evenHarmonicMix.toDouble())?.toFloat()
                    ?: currentSaturation.evenHarmonicMix).coerceIn(0f, 100f),
                oddHarmonicMix = (satObj?.optDouble("oddHarmonicMix", currentSaturation.oddHarmonicMix.toDouble())?.toFloat()
                    ?: currentSaturation.oddHarmonicMix).coerceIn(0f, 100f),
                subHarmonicBoostDb = (satObj?.optDouble("subHarmonicBoostDb", currentSaturation.subHarmonicBoostDb.toDouble())?.toFloat()
                    ?: currentSaturation.subHarmonicBoostDb).coerceIn(0f, 8f)
            )
            val newLim = currentLimiter.copy(
                enabled = limObj?.optBoolean("enabled", currentLimiter.enabled) ?: currentLimiter.enabled,
                ceilingDb = (limObj?.optDouble("ceilingDb", currentLimiter.ceilingDb.toDouble())?.toFloat()
                    ?: currentLimiter.ceilingDb).coerceIn(-3.0f, -0.1f),
                stereoWidthPercent = (limObj?.optDouble("stereoWidthPercent", currentLimiter.stereoWidthPercent.toDouble())?.toFloat()
                    ?: currentLimiter.stereoWidthPercent).coerceIn(75f, 145f)
            )
            actions.add(
                AiProposedAction(
                    id = "saturation_limiter",
                    category = AiToolCategory.MASTERING_DYNAMICS,
                    title = "Configure Harmonic Saturation & Limiter",
                    detailSummary = "Apply ${newSat.mode.label} warmth, stereo M-S width, and true-peak safety ceiling.",
                    parameterPreview = "${newSat.mode.label} ${newSat.drivePercent.toInt()}% · Ceiling ${"%.1f".format(newLim.ceilingDb)}dBTP · Width ${newLim.stereoWidthPercent.toInt()}%",
                    payload = AiToolPayload.ConfigureSaturationAndLimiter(newSat, newLim)
                )
            )
        }

        val vocObj = obj.optJSONObject("vocalAutotune")
        if (vocObj != null && (fullAppControlEnabled || vocObj.optBoolean("enabled", false) || userGoal.contains("vocal", ignoreCase = true) || userGoal.contains("autotune", ignoreCase = true))) {
            val key = MusicalNote.entries.firstOrNull {
                it.name.equals(vocObj.optString("keyNote"), ignoreCase = true) ||
                    it.label.equals(vocObj.optString("keyNote"), ignoreCase = true)
            } ?: MusicalNote.C
            val scale = VocalScale.entries.firstOrNull {
                it.name.equals(vocObj.optString("scale"), ignoreCase = true)
            } ?: VocalScale.MAJOR
            val cfg = VocalAutotuneConfig(
                enabled = vocObj.optBoolean("enabled", true),
                presetName = "AI Pro Vocal",
                keyNote = key,
                scale = scale,
                retuneSpeedMs = vocObj.optDouble("retuneSpeedMs", 20.0).toFloat().coerceIn(0f, 100f),
                humanizePercent = vocObj.optDouble("humanizePercent", 40.0).toFloat().coerceIn(0f, 100f),
                flexTunePercent = vocObj.optDouble("flexTunePercent", 30.0).toFloat().coerceIn(0f, 100f),
                formantShiftSemitones = vocObj.optDouble("formantShiftSemitones", 0.0).toFloat().coerceIn(-12f, 12f),
                deEsserDb = vocObj.optDouble("deEsserDb", 6.5).toFloat().coerceIn(0f, 18f),
                vocalAirGainDb = vocObj.optDouble("vocalAirGainDb", 2.5).toFloat().coerceIn(-6f, 8f)
            )
            actions.add(
                AiProposedAction(
                    id = "vocal_autotune",
                    category = AiToolCategory.VOCAL_AUTOTUNE,
                    title = "Calibrate Pro Vocal Autotune & Formant",
                    detailSummary = "Lock pitch to ${key.label} ${scale.label} with de-esser and vocal air polish.",
                    parameterPreview = "Retune ${cfg.retuneSpeedMs.toInt()}ms · Humanize ${cfg.humanizePercent.toInt()}% · Air +${"%.1f".format(cfg.vocalAirGainDb)}dB",
                    payload = AiToolPayload.ConfigureVocalAutotune(cfg)
                )
            )
        }

        if (fullAppControlEnabled) {
            actions.addAll(
                AiFullControlParser.extractFullAppActions(
                    obj = obj,
                    currentPluginRack = currentPluginRack,
                    currentVocalStudio = currentVocalStudio,
                    currentUpscale = currentUpscale,
                    currentMasterBassTone = currentMasterBassTone,
                    currentSampleRateHz = currentSampleRateHz,
                    currentBufferFrames = currentBufferFrames,
                    currentVisualizerStyle = currentVisualizerStyle
                )
            )
        }

        if (obj.optBoolean("uploadToCarDsp", true)) {
            actions.add(
                AiProposedAction(
                    id = "upload_car_dsp",
                    category = AiToolCategory.DSP_AND_VAULT,
                    title = "Apply Live DynamicsProcessing & Car DSP Sync",
                    detailSummary = "Push biquad filters and gain staging to the active Bluetooth/USB audio stream.",
                    parameterPreview = "Live Android DynamicsProcessing + Car Head-Unit Export",
                    payload = AiToolPayload.UploadToCarDsp
                )
            )
        }

        val presetName = obj.optString("savePresetName", "").trim()
        if (presetName.isNotBlank()) {
            actions.add(
                AiProposedAction(
                    id = "save_preset",
                    category = AiToolCategory.DSP_AND_VAULT,
                    title = "Save Calibrated Profile '$presetName'",
                    detailSummary = "Store full EQ, crossovers, time alignment, and mastering chain in Vault.",
                    parameterPreview = "Preset: $presetName",
                    payload = AiToolPayload.SaveCalibratedPreset(
                        name = presetName.take(60),
                        vehicleName = defaultDeviceSummary.take(48)
                    )
                )
            )
        }

        return AiExecutionPlan(
            planId = UUID.randomUUID().toString(),
            modelUsed = modelUsed,
            userPrompt = userGoal,
            deviceTelemetrySummary = obj.optString("deviceTelemetrySummary", defaultDeviceSummary),
            engineerDiagnosis = obj.optString("engineerDiagnosis", "Car cabin acoustic calibration plan generated."),
            healthScore = obj.optInt("healthScore", 82).coerceIn(0, 100),
            actions = actions
        )
    }

    suspend fun analyzeCarSystem(
        context: Context,
        apiKey: String,
        preferredModel: String,
        device: ConnectedAudioDevice?,
        channels: List<ChannelCalibration>,
        measurement: RewMeasurementSnapshot,
        genre: String
    ): AiCalibrationRecommendation {
        val detectedChannels = channels.filter { it.detected }
        val spectrumPairs = measurement.freqsHz.zip(measurement.measuredDb)
            .joinToString(", ") { (f, db) -> "${f.toInt()}Hz:${"%.1f".format(db)}dB" }

        val prompt = buildString {
            appendLine("Analyze this connected car audio system and output optimal DSP calibration:")
            appendLine("Head Unit / Output: ${device?.name ?: measurement.deviceName} (${device?.transport?.label ?: measurement.connectionType}, ${device?.sampleRateHz ?: 48000}Hz)")
            appendLine("Target Genre: $genre")
            appendLine("Detected Drivers (${detectedChannels.size}): ${detectedChannels.joinToString { "${it.channel.shortLabel} (dist=${it.distanceCm}cm, Fs=${it.resonantHz}Hz)" }}")
            appendLine("Cabin Noise Floor: ${measurement.noiseFloorDb} dBFS | Primary Resonance Peak: ${measurement.peakResonanceHz} Hz | THD: ${measurement.thdPercent}%")
            appendLine("Measured 1/3-Octave SPL Spectrum: [$spectrumPairs]")
            appendLine("Provide JSON with healthScore, diagnosisSummary, recommendedTargetCurve, speakerStrategy, crossoverAdvice, timeAlignmentNotes, compressorAdvice, saturationAdvice, recommendedEqOffsets (10 items near 31.5..16000Hz), frontLeftDelayMs, frontRightDelayMs, rearLeftDelayMs, rearRightDelayMs, subwooferDelayMs.")
        }

        val jsonText = if (apiKey.isNotBlank()) {
            callGeminiRestWithFailover(
                apiKey = apiKey.trim(),
                preferredModel = preferredModel,
                systemInstruction = systemPromptText,
                userPrompt = prompt,
                expectJson = true,
                maxTokens = 4096
            ).second
        } else {
            if (FirebaseApp.getApps(context).isEmpty()) {
                throw IllegalStateException("Enter your Gemini API key in Settings (gear icon) to analyze the car audio system.")
            }
            runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI acoustic engine returned an empty calibration report.")
        }

        val obj = JSONObject(jsonText)
        val eqArr = obj.optJSONArray("recommendedEqOffsets")
        val eqList = mutableListOf<RecommendedEqPoint>()
        if (eqArr != null) {
            for (i in 0 until eqArr.length()) {
                val item = eqArr.getJSONObject(i)
                eqList.add(
                    RecommendedEqPoint(
                        freqHz = item.optDouble("freqHz", 1000.0).toFloat(),
                        gainDb = item.optDouble("gainDb", 0.0).toFloat().coerceIn(-12f, 8f),
                        qFactor = item.optDouble("qFactor", 1.4).toFloat().coerceIn(0.4f, 6f)
                    )
                )
            }
        }

        return AiCalibrationRecommendation(
            healthScore = obj.optInt("healthScore", 78).coerceIn(0, 100),
            diagnosisSummary = obj.optString("diagnosisSummary", "Cabin response analyzed."),
            recommendedTargetCurve = obj.optString("recommendedTargetCurve", "HARMAN_CAR"),
            speakerStrategy = obj.optString("speakerStrategy", ""),
            crossoverAdvice = obj.optString("crossoverAdvice", ""),
            timeAlignmentNotes = obj.optString("timeAlignmentNotes", ""),
            compressorAdvice = obj.optString("compressorAdvice", ""),
            saturationAdvice = obj.optString("saturationAdvice", ""),
            recommendedEqOffsets = eqList,
            recommendedDelaysMs = mapOf(
                "FRONT_LEFT" to obj.optDouble("frontLeftDelayMs", 2.4).toFloat().coerceIn(0f, 20f),
                "FRONT_RIGHT" to obj.optDouble("frontRightDelayMs", 1.4).toFloat().coerceIn(0f, 20f),
                "REAR_LEFT" to obj.optDouble("rearLeftDelayMs", 1.5).toFloat().coerceIn(0f, 20f),
                "REAR_RIGHT" to obj.optDouble("rearRightDelayMs", 0.8).toFloat().coerceIn(0f, 20f),
                "SUBWOOFER" to obj.optDouble("subwooferDelayMs", 0.0).toFloat().coerceIn(0f, 20f)
            )
        )
    }
}

class GeminiHttpException(val statusCode: Int, message: String) : Exception(message)
