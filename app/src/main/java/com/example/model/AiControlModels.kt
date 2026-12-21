package com.example.model

import com.example.viewmodel.SweetSpotMode

enum class AiToolCategory(val label: String) {
    HARDWARE_DISCOVERY("Device & Speaker Detection"),
    ACOUSTIC_MEASUREMENT("Mic RTA & REW Sweep"),
    PER_SPEAKER_EQ("Per-Speaker Parametric EQ"),
    CROSSOVER_PHASE("Crossovers, Slopes & Phase"),
    TIME_ALIGNMENT("Soundstage Time Alignment"),
    MASTERING_DYNAMICS("Multi-Band Comp & Saturation"),
    STUDIO_PLUGIN_RACK("Rack: 5 Pro Studio Plugins"),
    VOCAL_STUDIO_SPATIAL("Vocal Clarity, Micro-Beats & 3D"),
    VOCAL_AUTOTUNE("Vocal Autotune & Formant"),
    HIRES_UPSCALE("Hi-Res FLAC/WAV Upscaler"),
    MASTER_BASS_TONE("Master Bass, Booster & Tone"),
    ENGINE_AND_PLAYBACK("Engine, Buffer, Visualizer & Signal"),
    DSP_AND_VAULT("Car DSP Upload & Preset Save")
}

sealed interface AiToolPayload {
    data object ScanAudioDevices : AiToolPayload
    data object AutoDetectSpeakers : AiToolPayload
    data object StartMicRta : AiToolPayload
    data object RunRewSweep : AiToolPayload

    data class SetTargetAndGenre(
        val targetCurve: TargetCurveType,
        val genre: String,
        val masterGainDb: Float
    ) : AiToolPayload

    data class SetSweetSpotAndTimeAlignment(
        val sweetSpot: SweetSpotMode,
        val distancesCm: Map<SpeakerChannel, Float>
    ) : AiToolPayload

    data class CalibrateSpeakerEq(
        val channel: SpeakerChannel,
        val eqBands: List<EqBand>
    ) : AiToolPayload

    data class SetCrossoverAndPhase(
        val channel: SpeakerChannel,
        val hpfHz: Float,
        val lpfHz: Float,
        val slope: CrossoverSlope,
        val phaseInverted: Boolean,
        val trimGainDb: Float
    ) : AiToolPayload

    data class ConfigureMultibandCompressor(
        val bands: List<CompressorBand>
    ) : AiToolPayload

    data class ConfigureSaturationAndLimiter(
        val saturation: HarmonicSaturationConfig,
        val limiter: LimiterConfig
    ) : AiToolPayload

    data class ConfigureStudioPluginRack(
        val pluginRack: StudioPluginRackConfig
    ) : AiToolPayload

    data class ConfigureVocalStudio(
        val vocalStudio: VocalStudioConfig
    ) : AiToolPayload

    data class ConfigureVocalAutotune(
        val vocalAutotune: VocalAutotuneConfig
    ) : AiToolPayload

    data class ConfigureAudioUpscale(
        val upscale: AudioUpscaleConfig
    ) : AiToolPayload

    data class ConfigureMasterBassTone(
        val masterBassTone: MasterBassToneConfig
    ) : AiToolPayload

    data class ConfigureEngineAndApp(
        val dspMasterEnabled: Boolean? = null,
        val sampleRateHz: Int? = null,
        val bufferSizeFrames: Int? = null,
        val visualizerStyle: VisualizerBarStyle? = null,
        val signalMode: SignalGeneratorMode? = null,
        val triggerPlayPause: Boolean = false
    ) : AiToolPayload

    data object UploadToCarDsp : AiToolPayload

    data class SaveCalibratedPreset(
        val name: String,
        val vehicleName: String
    ) : AiToolPayload
}

data class AiProposedAction(
    val id: String,
    val category: AiToolCategory,
    val title: String,
    val detailSummary: String,
    val parameterPreview: String,
    val approved: Boolean = true,
    val payload: AiToolPayload
)

data class AiExecutionPlan(
    val planId: String,
    val modelUsed: String,
    val userPrompt: String,
    val deviceTelemetrySummary: String,
    val engineerDiagnosis: String,
    val healthScore: Int,
    val actions: List<AiProposedAction>
)

data class AiConsoleLogEntry(
    val id: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val role: String,
    val title: String,
    val message: String
)
