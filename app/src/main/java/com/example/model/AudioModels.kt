package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SpeakerChannel(
    val shortLabel: String,
    val displayName: String,
    val cabinX: Float,
    val cabinY: Float,
    val defaultDistanceCm: Float,
    val defaultHpfHz: Float,
    val defaultLpfHz: Float
) {
    FRONT_LEFT("FL", "Front Left", 0.24f, 0.26f, 112f, 80f, 20000f),
    FRONT_RIGHT("FR", "Front Right", 0.76f, 0.26f, 146f, 80f, 20000f),
    CENTER("CTR", "Center Dash", 0.50f, 0.16f, 118f, 150f, 18000f),
    REAR_LEFT("RL", "Rear Left", 0.22f, 0.66f, 142f, 90f, 16000f),
    REAR_RIGHT("RR", "Rear Right", 0.78f, 0.66f, 168f, 90f, 16000f),
    SUBWOOFER("SUB", "Subwoofer", 0.50f, 0.86f, 195f, 25f, 80f)
}

enum class FilterType(val label: String) {
    PEAK("PK"),
    LOW_SHELF("LS"),
    HIGH_SHELF("HS")
}

enum class CrossoverSlope(val label: String, val dbPerOct: Int) {
    SLOPE_12DB("12 dB/oct", 12),
    SLOPE_24DB("24 dB/oct LR", 24),
    SLOPE_48DB("48 dB/oct LR", 48)
}

enum class TargetCurveType(val title: String, val subtitle: String) {
    HARMAN_CAR("Harman Car", "+4.5 dB sub shelf, smooth -0.8 dB/oct tilt"),
    FLAT_REFERENCE("Studio Flat", "0 dB neutral mastering target across 20Hz-20kHz"),
    SQ_COMPETITION("SQ Competition", "EMMA/IASCA tonal precision with airy 12kHz lift"),
    BASS_HEAD("SPL / Sub Focus", "+7.5 dB deep 35Hz boost with tight mid-bass control"),
    VOCAL_STUDIO("Vocal Clarity", "Presence lift at 2.5kHz-5kHz with sub-80Hz trim")
}

enum class SaturationMode(val label: String, val description: String) {
    TAPE_WARMTH("Analog Tape", "Smooth 2nd/3rd order compression & warm low-end glue"),
    TRIODE_TUBE("Triode Tube", "Rich even-order harmonics for vocal & acoustic depth"),
    TRANSISTOR_PUNCH("Class-A Punch", "Crisp odd-order transient snap for drums & guitars"),
    SUB_HARMONIC("Sub Synth", "Generates 35-65Hz sub-octave harmonics for small woofers")
}

enum class AudioTransport(val label: String, val isWireless: Boolean) {
    BLUETOOTH_A2DP("Bluetooth A2DP", true),
    BLE_AUDIO("Bluetooth LE Audio", true),
    USB_DAC("USB-C DAC / DSP", false),
    CAR_AUX("3.5mm / Line Out", false),
    USB_MIC("USB Measurement Mic", false),
    PHONE_MIC("Internal Mic Array", false),
    PHONE_SPEAKER("Device Speaker", false)
}

data class ConnectedAudioDevice(
    val id: Int,
    val name: String,
    val transport: AudioTransport,
    val sampleRateHz: Int,
    val channelCount: Int,
    val isActiveOutput: Boolean,
    val isInputCapable: Boolean
)

data class EqBand(
    val index: Int,
    val freqHz: Float,
    val gainDb: Float = 0f,
    val qFactor: Float = 1.4f,
    val filterType: FilterType = FilterType.PEAK,
    val enabled: Boolean = true
)

data class ChannelCalibration(
    val channel: SpeakerChannel,
    val detected: Boolean = true,
    val resonantHz: Float = 65f,
    val distanceCm: Float = channel.defaultDistanceCm,
    val delayMs: Float = 0f,
    val gainDb: Float = 0f,
    val hpfHz: Float = channel.defaultHpfHz,
    val lpfHz: Float = channel.defaultLpfHz,
    val slope: CrossoverSlope = CrossoverSlope.SLOPE_24DB,
    val phaseInverted: Boolean = false,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val eqBands: List<EqBand> = default10BandEq()
)

data class CompressorBand(
    val index: Int,
    val name: String,
    val rangeLabel: String,
    val lowHz: Float,
    val highHz: Float,
    val thresholdDb: Float,
    val ratio: Float,
    val attackMs: Float,
    val releaseMs: Float,
    val makeupDb: Float,
    val gainReductionDb: Float = 0f,
    val bypassed: Boolean = false
)

data class HarmonicSaturationConfig(
    val enabled: Boolean = true,
    val mode: SaturationMode = SaturationMode.TAPE_WARMTH,
    val drivePercent: Float = 24f,
    val evenHarmonicMix: Float = 62f,
    val oddHarmonicMix: Float = 38f,
    val subHarmonicBoostDb: Float = 2.0f,
    val wetDryPercent: Float = 45f
)

data class LimiterConfig(
    val enabled: Boolean = true,
    val ceilingDb: Float = -0.3f,
    val lookaheadMs: Float = 3.5f,
    val stereoWidthPercent: Float = 108f
)

enum class RewPlotMode(val label: String) {
    FREQ_RESPONSE("SPL + Auto-EQ"),
    WATERFALL("Waterfall RT60"),
    PHASE_DELAY("Phase / Group"),
    IMPULSE("Impulse")
}

enum class VisualizerBarStyle(val label: String) {
    LED_BARS("LED Bars"),
    MIRROR_WAVE("Mirror Wave"),
    RACK_VU("Rack VU"),
    WAVE_RIBBON("Wave Ribbon")
}

enum class MusicalNote(val label: String, val semitone: Int) {
    C("C", 0),
    CS("C#", 1),
    D("D", 2),
    DS("D#", 3),
    E("E", 4),
    F("F", 5),
    FS("F#", 6),
    G("G", 7),
    GS("G#", 8),
    A("A", 9),
    AS("A#", 10),
    B("B", 11)
}

enum class VocalScale(val label: String, val intervals: List<Int>) {
    CHROMATIC("Chromatic", listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)),
    MAJOR("Major", listOf(0, 2, 4, 5, 7, 9, 11)),
    MINOR("Natural Minor", listOf(0, 2, 3, 5, 7, 8, 10)),
    PENTATONIC("Pentatonic", listOf(0, 2, 4, 7, 9)),
    DORIAN("Dorian / Raga", listOf(0, 2, 3, 5, 7, 9, 10))
}

data class VocalAutotuneConfig(
    val enabled: Boolean = false,
    val presetName: String = "Studio Natural",
    val keyNote: MusicalNote = MusicalNote.C,
    val scale: VocalScale = VocalScale.MAJOR,
    val retuneSpeedMs: Float = 22f,
    val humanizePercent: Float = 45f,
    val flexTunePercent: Float = 35f,
    val formantShiftSemitones: Float = 0f,
    val deEsserDb: Float = 6.5f,
    val vocalAirGainDb: Float = 2.5f
)

enum class SpatialEngineMode(val label: String, val badge: String, val subtitle: String) {
    STEREO_PURE("Pure Stereo", "2.0", "Uncolored audiophile L/R imaging"),
    DOLBY_DIGITAL("Dolby Digital", "AC-3 5.1", "Cinema center vocal lock & enveloping rear surround"),
    AURO_3D("Auro-3D", "3D Height", "Vertical cabin height layer & realistic overhead bloom"),
    DTS_X("DTS:X Pro", "DTS:X", "Pinpoint 360° instrument focus & deep LFE authority"),
    CONCERT_3D("Cabin 3D", "HD-3D", "Expansive live concert depth for music, voice & chorus")
}

enum class InstrumentFocusMode(val label: String) {
    BALANCED("Balanced Mix"),
    MICRO_BEATS("Micro-Beats"),
    ACOUSTIC_STRINGS("Acoustic & Keys"),
    LIVE_PERCUSSION("Percussion Snap")
}

data class VocalStudioConfig(
    val singerVoiceClarityPercent: Float = 68f,
    val voicePresenceDb: Float = 3.0f,
    val voiceWarmthDb: Float = 1.2f,
    val breathDeEssPercent: Float = 52f,
    val microBeatsClarityPercent: Float = 72f,
    val instrumentFocusPercent: Float = 64f,
    val subBeatPunchPercent: Float = 58f,
    val instrumentFocusMode: InstrumentFocusMode = InstrumentFocusMode.MICRO_BEATS,
    val spatialMode: SpatialEngineMode = SpatialEngineMode.DOLBY_DIGITAL,
    val musicSpatialWidthPercent: Float = 118f,
    val voiceSpatialLockPercent: Float = 82f,
    val chorusSpatialSpreadPercent: Float = 76f,
    val cabinImmersionDepthPercent: Float = 70f
)

enum class UpscaleFormat(
    val label: String,
    val shortBadge: String,
    val targetSampleRateHz: Int,
    val targetBitDepth: Int,
    val bitrateLabel: String
) {
    FLAC_24_96("FLAC 24-bit / 96 kHz", "FLAC 96k", 96000, 24, "4,608 kbps Lossless"),
    FLAC_24_192("FLAC 24-bit / 192 kHz", "FLAC 192k", 192000, 24, "9,216 kbps Master"),
    WAV_32_192("WAV 32-bit / 192 kHz", "WAV 32F", 192000, 32, "12,288 kbps Studio PCM"),
    WAV_32_384("WAV 32-bit / 384 kHz DXD", "WAV 384k", 384000, 32, "24,576 kbps Ultra-Master")
}

enum class OversamplingFilterMode(val label: String, val subtitle: String) {
    LINEAR_PHASE("Linear Phase", "Zero phase shift across full spectrum"),
    SINC_128("Sinc-128 Ultra", "Steep brickwall anti-imaging reconstruction"),
    APODIZING("Apodizing Warm", "Eliminates pre-ringing on crisp transients")
}

data class AudioUpscaleConfig(
    val enabled: Boolean = false,
    val targetFormat: UpscaleFormat = UpscaleFormat.FLAC_24_192,
    val filterMode: OversamplingFilterMode = OversamplingFilterMode.SINC_128,
    val hfRestorePercent: Float = 78f,
    val bitDepthExpandPercent: Float = 84f,
    val microDetailPercent: Float = 74f,
    val phaseCoherencePercent: Float = 80f,
    val outputGainHeadroomDb: Float = 0.0f
)

enum class LoudnessTarget(val label: String, val targetLufs: Float) {
    AUDIOPHILE_16("-16 LUFS SQ", -16f),
    STREAMING_14("-14 LUFS Stream", -14f),
    CAR_CLUB_11("-11 LUFS Car", -11f),
    COMPETITION_9("-9 LUFS SPL", -9f)
}

data class StudioPluginRackConfig(
    val rackEnabled: Boolean = true,
    val pultecEnabled: Boolean = true,
    val pultecSubBoostDb: Float = 2.4f,
    val pultecTightenDb: Float = 1.6f,
    val pultecSilkAirDb: Float = 2.2f,
    val exciterEnabled: Boolean = true,
    val exciterAirPercent: Float = 54f,
    val exciterSubBodyPercent: Float = 48f,
    val imagerEnabled: Boolean = true,
    val imagerMonoBassHz: Float = 95f,
    val imagerSideWidthPercent: Float = 116f,
    val imagerMidFocusDb: Float = 1.0f,
    val transientEnabled: Boolean = true,
    val transientAttackPercent: Float = 38f,
    val transientSustainPercent: Float = 14f,
    val clarityMaximizerEnabled: Boolean = true,
    val deMudCutDb: Float = 2.2f,
    val deHarshCutDb: Float = 1.5f,
    val loudnessTarget: LoudnessTarget = LoudnessTarget.CAR_CLUB_11
)

enum class MasterTonePreset(val label: String) {
    FLAT("Flat"),
    DEEP_CLUB("Deep Club"),
    SPL_BASS("SPL Bass"),
    CRYSTAL_VOCAL("Crystal Vocal"),
    CAR_SQ("Car SQ"),
    CINEMA_PUNCH("Cinema Punch")
}

data class MasterBassToneConfig(
    val masterEnabled: Boolean = true,
    val bassEnabled: Boolean = true,
    val bassDb: Float = 2.0f,
    val subBassEnabled: Boolean = true,
    val subBassDb: Float = 3.0f,
    val punchBassEnabled: Boolean = true,
    val punchBassDb: Float = 1.5f,
    val deepBassEnabled: Boolean = true,
    val deepBassDb: Float = 2.5f,
    val bassBoosterEnabled: Boolean = true,
    val bassBoosterGainPercent: Float = 40f,
    val trebleEnabled: Boolean = true,
    val trebleDb: Float = 1.5f,
    val midEnabled: Boolean = true,
    val midDb: Float = 0.0f,
    val vocalEnabled: Boolean = true,
    val vocalDb: Float = 2.0f,
    val softClipGuardEnabled: Boolean = true,
    val activePreset: MasterTonePreset = MasterTonePreset.CAR_SQ
)

enum class SignalGeneratorMode(val label: String) {
    OFF("Off"),
    PINK_NOISE("Pink Noise"),
    LOG_SWEEP("20-20k Sweep"),
    IMPULSE_CHIRP("Impulse Ping"),
    SUB_TONE_45("45Hz Sub Sine")
}

data class RewMeasurementSnapshot(
    val id: String = "",
    val title: String = "Cabin Sweep #1",
    val freqsHz: List<Float> = defaultRtaFrequencies(),
    val measuredDb: List<Float> = defaultCabinResponseDb(),
    val targetDb: List<Float> = computeTargetCurve(TargetCurveType.HARMAN_CAR),
    val phaseDeg: List<Float> = defaultPhaseDeg(),
    val rt60DecayMs: List<Float> = defaultRt60Ms(),
    val impulseResponse: List<Float> = defaultImpulseSamples(),
    val noiseFloorDb: Float = -54.2f,
    val peakResonanceHz: Float = 125f,
    val thdPercent: Float = 0.42f,
    val detectedSpeakers: Int = 5,
    val subwooferDetected: Boolean = true,
    val deviceName: String = "Car Head Unit BT",
    val connectionType: String = AudioTransport.BLUETOOTH_A2DP.name,
    val fromLiveMic: Boolean = false
)

data class RecommendedEqPoint(
    val freqHz: Float,
    val gainDb: Float,
    val qFactor: Float
)

data class AiCalibrationRecommendation(
    val healthScore: Int,
    val diagnosisSummary: String,
    val recommendedTargetCurve: String,
    val speakerStrategy: String,
    val crossoverAdvice: String,
    val timeAlignmentNotes: String,
    val compressorAdvice: String,
    val saturationAdvice: String,
    val recommendedEqOffsets: List<RecommendedEqPoint>,
    val recommendedDelaysMs: Map<String, Float>
)

@Keep
@IgnoreExtraProperties
data class CalibrationPreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "OEM Stage Reference",
    val genre: String = "Reference Flat",
    val vehicleName: String = "Sedan 4.1 Cabin",
    val targetCurve: String = TargetCurveType.HARMAN_CAR.name,
    val masterGainDb: Double = 0.0,
    val speakerCount: Long = 5L,
    val subwooferEnabled: Boolean = true,
    val active: Boolean = false,
    val eqGains: List<Double> = List(10) { 0.0 },
    val eqFreqs: List<Double> = default10BandEq().map { it.freqHz.toDouble() },
    val eqQs: List<Double> = default10BandEq().map { it.qFactor.toDouble() },
    val timeAlignmentMs: Map<String, Double> = emptyMap(),
    val crossover: Map<String, Double> = emptyMap(),
    val multiband: Map<String, Double> = emptyMap(),
    val saturation: Map<String, Any> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoredMeasurement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Cabin Acoustic Sweep",
    val connectionType: String = AudioTransport.BLUETOOTH_A2DP.name,
    val deviceName: String = "Car Audio Head Unit",
    val detectedSpeakers: Long = 5L,
    val subwooferDetected: Boolean = true,
    val noiseFloorDb: Double = -54.0,
    val peakResonanceHz: Double = 125.0,
    val thdPercent: Double = 0.45,
    val spectrumDb: List<Double> = emptyList(),
    val aiSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun default10BandEq(): List<EqBand> {
    val freqs = listOf(31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    return freqs.mapIndexed { idx, freq ->
        EqBand(
            index = idx,
            freqHz = freq,
            gainDb = 0f,
            qFactor = if (idx == 0 || idx == 9) 0.9f else 1.4f,
            filterType = when (idx) {
                0 -> FilterType.LOW_SHELF
                9 -> FilterType.HIGH_SHELF
                else -> FilterType.PEAK
            }
        )
    }
}

fun defaultChannels(): List<ChannelCalibration> {
    val raw = listOf(
        ChannelCalibration(SpeakerChannel.FRONT_LEFT, detected = true, resonantHz = 74f, distanceCm = 112f),
        ChannelCalibration(SpeakerChannel.FRONT_RIGHT, detected = true, resonantHz = 76f, distanceCm = 146f),
        ChannelCalibration(SpeakerChannel.CENTER, detected = false, resonantHz = 140f, distanceCm = 118f),
        ChannelCalibration(SpeakerChannel.REAR_LEFT, detected = true, resonantHz = 88f, distanceCm = 142f),
        ChannelCalibration(SpeakerChannel.REAR_RIGHT, detected = true, resonantHz = 90f, distanceCm = 168f),
        ChannelCalibration(SpeakerChannel.SUBWOOFER, detected = true, resonantHz = 41f, distanceCm = 195f)
    )
    return recalculateTimeAlignment(raw)
}

fun recalculateTimeAlignment(channels: List<ChannelCalibration>): List<ChannelCalibration> {
    val active = channels.filter { it.detected }
    val maxDist = active.maxOfOrNull { it.distanceCm } ?: 195f
    // Speed of sound in 22C cabin air = 344.4 m/s => 34.44 cm/ms
    val cmPerMs = 34.44f
    return channels.map { ch ->
        if (!ch.detected) ch.copy(delayMs = 0f)
        else {
            val deltaCm = (maxDist - ch.distanceCm).coerceAtLeast(0f)
            val delay = ((deltaCm / cmPerMs) * 100f).toInt() / 100f
            ch.copy(delayMs = delay)
        }
    }
}

fun defaultMultibandCompressor(): List<CompressorBand> = listOf(
    CompressorBand(0, "Sub", "20-90Hz", 20f, 90f, -14f, 3.2f, 18f, 140f, 1.5f),
    CompressorBand(1, "Low-Mid", "90-350Hz", 90f, 350f, -16f, 2.5f, 12f, 110f, 0.8f),
    CompressorBand(2, "High-Mid", "350-4kHz", 350f, 4000f, -18f, 2.2f, 8f, 90f, 0.5f),
    CompressorBand(3, "Air", "4k-20kHz", 4000f, 20000f, -15f, 2.8f, 4f, 75f, 1.0f)
)

fun defaultRtaFrequencies(): List<Float> = listOf(
    20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f,
    200f, 250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f,
    2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
)

fun defaultCabinResponseDb(): List<Float> = listOf(
    64f, 68f, 73f, 77f, 79f, 75f, 72f, 76f, 81f, 74f,
    69f, 71f, 73f, 72f, 70f, 71f, 72f, 73f, 71f, 69f,
    72f, 75f, 74f, 71f, 69f, 68f, 66f, 65f, 63f, 60f, 57f
)

fun computeTargetCurve(type: TargetCurveType): List<Float> {
    val freqs = defaultRtaFrequencies()
    return freqs.map { f ->
        val octavesFrom1k = kotlin.math.ln((f / 1000f).toDouble()) / kotlin.math.ln(2.0)
        when (type) {
            TargetCurveType.HARMAN_CAR -> {
                val bassShelf = if (f < 120f) 4.5f * (1f - (f - 20f) / 110f).coerceIn(0f, 1f) else 0f
                val tilt = (-0.75 * octavesFrom1k).toFloat()
                72f + bassShelf + tilt
            }
            TargetCurveType.FLAT_REFERENCE -> 72f
            TargetCurveType.SQ_COMPETITION -> {
                val bass = if (f < 100f) 3.0f * (1f - (f - 20f) / 90f).coerceIn(0f, 1f) else 0f
                val air = if (f > 8000f) 1.8f else 0f
                72f + bass + (-0.4 * octavesFrom1k).toFloat() + air
            }
            TargetCurveType.BASS_HEAD -> {
                val sub = if (f < 110f) 7.5f * (1f - (f - 20f) / 100f).coerceIn(0f, 1f) else 0f
                72f + sub + (-0.5 * octavesFrom1k).toFloat()
            }
            TargetCurveType.VOCAL_STUDIO -> {
                val presence = if (f in 1800f..5500f) 2.8f else 0f
                val subCut = if (f < 60f) -2.5f else 0f
                72f + presence + subCut
            }
        }
    }
}

fun defaultPhaseDeg(): List<Float> = List(31) { idx ->
    val x = idx / 30f
    (kotlin.math.sin(x * Math.PI * 3.0) * 65.0 - x * 45.0).toFloat().coerceIn(-180f, 180f)
}

fun defaultRt60Ms(): List<Float> = List(31) { idx ->
    val f = defaultRtaFrequencies()[idx]
    (420f - 240f * (kotlin.math.ln((f / 20f).toDouble()) / kotlin.math.ln(1000.0)).toFloat())
        .coerceIn(110f, 480f)
}

fun defaultImpulseSamples(): List<Float> = List(64) { idx ->
    when {
        idx < 6 -> 0.02f * kotlin.math.sin(idx.toDouble()).toFloat()
        idx == 6 -> 1.0f
        else -> {
            val decay = kotlin.math.exp(-(idx - 6) * 0.16).toFloat()
            decay * kotlin.math.cos((idx - 6) * 0.85).toFloat()
        }
    }
}
