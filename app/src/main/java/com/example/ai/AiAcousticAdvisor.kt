package com.example.ai

import android.util.Log
import com.example.model.AiCalibrationRecommendation
import com.example.model.ChannelCalibration
import com.example.model.ConnectedAudioDevice
import com.example.model.RecommendedEqPoint
import com.example.model.RewMeasurementSnapshot
import com.google.firebase.Firebase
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiAcousticAdvisor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

    private val systemPrompt = content {
        text(
            "You are a master mobile electronics & REW (Room EQ Wizard) automotive acoustic engineer. " +
                "Analyze connected car head-unit telemetry, speaker detection counts, cabin noise floor, and 1/3-octave SPL spectrum. " +
                "Provide actionable, mathematically sound DSP calibration recommendations (parametric EQ cuts for cabin boundary peaks, " +
                "Linkwitz-Riley crossovers, speed-of-sound time alignment, multi-band compression to overcome road noise, and subtle harmonic saturation)."
        )
    }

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

    suspend fun analyzeCarSystem(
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
            appendLine("Provide 10 recommendedEqOffsets aligned near [31.5, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000] Hz.")
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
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
