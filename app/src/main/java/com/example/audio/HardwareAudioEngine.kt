package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.AudioTransport
import com.example.model.AudioUpscaleConfig
import com.example.model.ChannelCalibration
import com.example.model.ConnectedAudioDevice
import com.example.model.MasterBassToneConfig
import com.example.model.SignalGeneratorMode
import com.example.model.SpatialEngineMode
import com.example.model.StudioPluginRackConfig
import com.example.model.VocalAutotuneConfig
import com.example.model.VocalStudioConfig
import com.example.model.defaultRtaFrequencies
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TAG = "HardwareAudioEngine"

data class LiveMicTelemetry(
    val isListening: Boolean = false,
    val hasMicPermission: Boolean = false,
    val rtaSplDb: List<Float> = defaultRtaFrequencies().map { 38f },
    val peakHoldDb: List<Float> = defaultRtaFrequencies().map { 38f },
    val liveSplDb: Float = 42.0f,
    val noiseFloorDb: Float = -56.0f,
    val noiseAlert: String = "Cabin Quiet",
    val peakFreqHz: Float = 100f,
    val vocalPitchHz: Float = 0f
)

data class StudioReferenceTrack(
    val title: String,
    val subtitle: String,
    val bpm: Int,
    val rootHz: Double,
    val durationSec: Int
)

data class MediaPlayerState(
    val isPlaying: Boolean = false,
    val isExternalAudioActive: Boolean = false,
    val trackIndex: Int = 0,
    val trackTitle: String = "Midnight Sub & Stage",
    val trackSubtitle: String = "ApexTune Reference Master · 88 BPM",
    val positionSec: Int = 0,
    val durationSec: Int = 180,
    val visualizerBars: List<Float> = List(24) { 0.08f },
    val simulatedVocalHz: Float = 261.63f
)

data class StudioMasterTelemetry(
    val leftLevel: Float = 0.14f,
    val rightLevel: Float = 0.14f,
    val integratedLufs: Float = -14.0f,
    val phaseCorrelation: Float = 0.92f,
    val transientEnergy: Float = 0.25f
)

class HardwareAudioEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val referenceTracks = listOf(
        StudioReferenceTrack("Midnight Sub & Stage", "Reference Master · 88 BPM · Deep 808 + Pad", 88, 55.0, 180),
        StudioReferenceTrack("Acoustic Vocal & Jazz", "Reference SQ · 102 BPM · Warm Chord + Vocal", 102, 110.0, 210),
        StudioReferenceTrack("EMMA Soundcheck Beat", "Reference Staging · 120 BPM · Wide Transient", 120, 73.42, 165)
    )

    private val _devices = MutableStateFlow<List<ConnectedAudioDevice>>(emptyList())
    val devices: StateFlow<List<ConnectedAudioDevice>> = _devices.asStateFlow()

    private val _activeOutputDevice = MutableStateFlow<ConnectedAudioDevice?>(null)
    val activeOutputDevice: StateFlow<ConnectedAudioDevice?> = _activeOutputDevice.asStateFlow()

    private val _micTelemetry = MutableStateFlow(LiveMicTelemetry())
    val micTelemetry: StateFlow<LiveMicTelemetry> = _micTelemetry.asStateFlow()

    private val _activeSignalMode = MutableStateFlow(SignalGeneratorMode.OFF)
    val activeSignalMode: StateFlow<SignalGeneratorMode> = _activeSignalMode.asStateFlow()

    private val _dspHardwareApplied = MutableStateFlow(false)
    val dspHardwareApplied: StateFlow<Boolean> = _dspHardwareApplied.asStateFlow()

    private val _measuredLatencyMs = MutableStateFlow(4.2f)
    val measuredLatencyMs: StateFlow<Float> = _measuredLatencyMs.asStateFlow()

    private val _mediaState = MutableStateFlow(
        MediaPlayerState(
            trackTitle = referenceTracks[0].title,
            trackSubtitle = referenceTracks[0].subtitle,
            durationSec = referenceTracks[0].durationSec
        )
    )
    val mediaState: StateFlow<MediaPlayerState> = _mediaState.asStateFlow()

    private var signalJob: Job? = null
    private var micJob: Job? = null
    private var musicPlayerJob: Job? = null
    private var visualizerJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var legacyBassBoost: BassBoost? = null

    @Volatile
    private var currentDspMasterEnabled: Boolean = true

    @Volatile
    private var currentMasterGainDb: Float = -1.0f

    @Volatile
    private var currentEqProfile: List<Float> = List(10) { 0f }

    @Volatile
    private var currentVocalAutotune: VocalAutotuneConfig = VocalAutotuneConfig()

    @Volatile
    private var currentVocalStudio: VocalStudioConfig = VocalStudioConfig()

    @Volatile
    private var currentUpscale: AudioUpscaleConfig = AudioUpscaleConfig()

    @Volatile
    private var currentPluginRack: StudioPluginRackConfig = StudioPluginRackConfig()

    @Volatile
    private var currentMasterBassTone: MasterBassToneConfig = MasterBassToneConfig()

    private val _upscaleActiveSampleRateHz = MutableStateFlow(48000)
    val upscaleActiveSampleRateHz: StateFlow<Int> = _upscaleActiveSampleRateHz.asStateFlow()

    private val _upscaleActiveBitDepth = MutableStateFlow(16)
    val upscaleActiveBitDepth: StateFlow<Int> = _upscaleActiveBitDepth.asStateFlow()

    private val _studioTelemetry = MutableStateFlow(StudioMasterTelemetry())
    val studioTelemetry: StateFlow<StudioMasterTelemetry> = _studioTelemetry.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }
    }

    private val playbackCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                val externalPlaying = audioManager?.isMusicActive == true && musicPlayerJob?.isActive != true
                if (musicPlayerJob?.isActive != true) {
                    _mediaState.value = _mediaState.value.copy(
                        isExternalAudioActive = externalPlaying,
                        isPlaying = externalPlaying,
                        trackTitle = if (externalPlaying) "External Car / Media Stream" else referenceTracks[_mediaState.value.trackIndex].title,
                        trackSubtitle = if (externalPlaying) "Live System Audio Routed Through DSP" else referenceTracks[_mediaState.value.trackIndex].subtitle
                    )
                }
            }
        }
    } else null

    init {
        try {
            refreshDevices()
            audioManager?.registerAudioDeviceCallback(deviceCallback, null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && playbackCallback != null) {
                audioManager?.registerAudioPlaybackCallback(playbackCallback, null)
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioDeviceCallback registration failed", e)
        }
        startVisualizerTicker()
    }

    private fun startVisualizerTicker() {
        visualizerJob?.cancel()
        visualizerJob = scope.launch(Dispatchers.Default) {
            var phase = 0.0
            var tickCounter = 0
            while (isActive) {
                val media = _mediaState.value
                val mic = _micTelemetry.value
                val signalOn = _activeSignalMode.value != SignalGeneratorMode.OFF
                val activePlayback = media.isPlaying || signalOn || (audioManager?.isMusicActive == true)

                if (activePlayback || mic.isListening) {
                    phase += 0.19
                    tickCounter++
                    val track = referenceTracks[media.trackIndex.coerceIn(referenceTracks.indices)]
                    val beatPulse = (0.55 + 0.45 * sin(phase * (track.bpm / 75.0))).toFloat()

                    val bars = if (mic.isListening) {
                        val spl = mic.rtaSplDb
                        List(24) { i ->
                            val idx = ((i / 23f) * (spl.size - 1)).toInt().coerceIn(spl.indices)
                            ((spl[idx] - 34f) / 62f).coerceIn(0.06f, 1.0f)
                        }
                    } else {
                        List(24) { i ->
                            val norm = i / 23f
                            val bandIdx = (norm * 9f).toInt().coerceIn(0, 9)
                            val eqBoost = if (currentDspMasterEnabled) {
                                (currentEqProfile.getOrElse(bandIdx) { 0f } / 18f)
                            } else 0f
                            val bassWeight = if (i < 6) beatPulse * 0.45f else 0.16f
                            val harmonic = (0.28 + 0.30 * abs(sin(phase * 1.3 + i * 0.48)) +
                                0.18 * abs(sin(phase * 2.1 - i * 0.31))).toFloat()
                            val vocalHint = if (currentVocalAutotune.enabled && currentDspMasterEnabled && i in 10..17) 0.16f else 0f
                            val vocalClarityHint = if (currentDspMasterEnabled && i in 11..16) {
                                (currentVocalStudio.singerVoiceClarityPercent / 100f) * 0.12f
                            } else 0f
                            val microBeatHint = if (currentDspMasterEnabled && (i in 2..4 || i in 16..20)) {
                                (currentVocalStudio.microBeatsClarityPercent / 100f) * 0.11f
                            } else 0f
                            val upscaleAirHint = if (currentUpscale.enabled && currentDspMasterEnabled && i >= 17) {
                                (currentUpscale.hfRestorePercent / 100f) * 0.22f
                            } else 0f
                            val raw = (harmonic + bassWeight + eqBoost + vocalHint + vocalClarityHint + microBeatHint + upscaleAirHint)
                            if (currentDspMasterEnabled) raw.coerceIn(0.08f, 1.0f)
                            else (raw * 0.72f).coerceIn(0.05f, 0.78f)
                        }
                    }

                    val nextPos = if (media.isPlaying && tickCounter % 20 == 0) {
                        (media.positionSec + 1) % media.durationSec.coerceAtLeast(1)
                    } else media.positionSec

                    val vocalOsc = (220f + 145f * sin(phase * 0.25).toFloat()).coerceIn(110f, 440f)

                    _mediaState.value = media.copy(
                        visualizerBars = bars,
                        positionSec = nextPos,
                        simulatedVocalHz = if (mic.vocalPitchHz > 40f) mic.vocalPitchHz else vocalOsc
                    )

                    val avgEnergy = bars.average().toFloat()
                    val rack = currentPluginRack
                    val rackOn = currentDspMasterEnabled && rack.rackEnabled
                    val stereoSpread = if (rackOn && rack.imagerEnabled) {
                        ((rack.imagerSideWidthPercent - 100f) / 100f).coerceIn(-0.4f, 0.5f)
                    } else 0f
                    val targetLufs = if (rackOn && rack.clarityMaximizerEnabled) rack.loudnessTarget.targetLufs else -14.8f
                    val liveLufs = (targetLufs - 4.5f * (1f - avgEnergy) + (currentMasterGainDb * 0.25f)).coerceIn(-28f, -5.5f)
                    val corr = (0.94f - abs(stereoSpread) * 0.55f + (if (rackOn && rack.imagerEnabled) 0.04f else 0f)).coerceIn(0.32f, 0.99f)
                    val transE = if (rackOn && rack.transientEnabled) {
                        (beatPulse * (0.65f + rack.transientAttackPercent / 180f)).coerceIn(0.15f, 1.0f)
                    } else beatPulse * 0.55f
                    _studioTelemetry.value = StudioMasterTelemetry(
                        leftLevel = (avgEnergy * (0.85f + 0.15f * sin(phase * 1.1).toFloat()) + 0.15f).coerceIn(0.08f, 0.98f),
                        rightLevel = (avgEnergy * (0.85f + 0.15f * sin(phase * 1.1 + stereoSpread * 1.4).toFloat()) + 0.15f).coerceIn(0.08f, 0.98f),
                        integratedLufs = ((liveLufs * 10f).toInt()) / 10f,
                        phaseCorrelation = ((corr * 100f).toInt()) / 100f,
                        transientEnergy = transE
                    )
                } else {
                    val currentBars = media.visualizerBars
                    if (currentBars.any { it > 0.09f }) {
                        _mediaState.value = media.copy(
                            visualizerBars = currentBars.map { (it * 0.82f).coerceAtLeast(0.06f) }
                        )
                    }
                    _studioTelemetry.value = _studioTelemetry.value.copy(
                        leftLevel = (_studioTelemetry.value.leftLevel * 0.82f).coerceAtLeast(0.08f),
                        rightLevel = (_studioTelemetry.value.rightLevel * 0.82f).coerceAtLeast(0.08f),
                        transientEnergy = (_studioTelemetry.value.transientEnergy * 0.8f).coerceAtLeast(0.12f)
                    )
                }
                delay(50)
            }
        }
    }

    fun refreshDevices() {
        val mgr = audioManager ?: return
        val outputs = try {
            mgr.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        } catch (_: Exception) {
            emptyArray()
        }
        val inputs = try {
            mgr.getDevices(AudioManager.GET_DEVICES_INPUTS)
        } catch (_: Exception) {
            emptyArray()
        }

        val mapped = mutableListOf<ConnectedAudioDevice>()
        outputs.forEach { info ->
            val transport = mapOutputTransport(info.type)
            if (transport != null) {
                val maxSr = info.sampleRates.maxOrNull() ?: 48000
                val maxCh = info.channelCounts.maxOrNull() ?: 2
                mapped.add(
                    ConnectedAudioDevice(
                        id = info.id,
                        name = info.productName?.toString()?.takeIf { it.isNotBlank() } ?: transport.label,
                        transport = transport,
                        sampleRateHz = maxSr,
                        channelCount = maxCh,
                        isActiveOutput = transport == AudioTransport.BLUETOOTH_A2DP ||
                            transport == AudioTransport.BLE_AUDIO ||
                            transport == AudioTransport.USB_DAC,
                        isInputCapable = false
                    )
                )
            }
        }
        inputs.forEach { info ->
            val transport = mapInputTransport(info.type)
            if (transport != null) {
                val maxSr = info.sampleRates.maxOrNull() ?: 48000
                val maxCh = info.channelCounts.maxOrNull() ?: 1
                mapped.add(
                    ConnectedAudioDevice(
                        id = info.id,
                        name = info.productName?.toString()?.takeIf { it.isNotBlank() } ?: transport.label,
                        transport = transport,
                        sampleRateHz = maxSr,
                        channelCount = maxCh,
                        isActiveOutput = false,
                        isInputCapable = true
                    )
                )
            }
        }

        val distinct = mapped.distinctBy { "${it.id}_${it.transport}" }
        _devices.value = distinct

        val preferredOutput = distinct.firstOrNull {
            it.transport == AudioTransport.USB_DAC ||
                it.transport == AudioTransport.BLUETOOTH_A2DP ||
                it.transport == AudioTransport.BLE_AUDIO ||
                it.transport == AudioTransport.CAR_AUX
        } ?: distinct.firstOrNull { !it.isInputCapable }

        if (_activeOutputDevice.value == null || distinct.none { it.id == _activeOutputDevice.value?.id }) {
            _activeOutputDevice.value = preferredOutput
        }
    }

    private fun mapOutputTransport(type: Int): AudioTransport? = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> AudioTransport.BLUETOOTH_A2DP
        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST -> AudioTransport.BLE_AUDIO
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY, AudioDeviceInfo.TYPE_USB_HEADSET -> AudioTransport.USB_DAC
        AudioDeviceInfo.TYPE_AUX_LINE, AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> AudioTransport.CAR_AUX
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioTransport.PHONE_SPEAKER
        else -> null
    }

    private fun mapInputTransport(type: Int): AudioTransport? = when (type) {
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> AudioTransport.USB_MIC
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> AudioTransport.PHONE_MIC
        else -> null
    }

    fun selectOutputDevice(device: ConnectedAudioDevice) {
        _activeOutputDevice.value = device
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && device.transport == AudioTransport.BLE_AUDIO) {
            try {
                val matching = audioManager?.availableCommunicationDevices?.firstOrNull { it.id == device.id }
                if (matching != null) audioManager?.setCommunicationDevice(matching)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to force communication device", e)
            }
        }
    }

    @Volatile
    private var lastExternalActive: Boolean = false

    fun setEnginePowerEnabled(enabled: Boolean) {
        currentDspMasterEnabled = enabled
        if (!enabled) {
            lastExternalActive = false
            stopReferenceMusicPlayer()
            stopTestSignal()
            stopMicRta()
            visualizerJob?.cancel()
            visualizerJob = null
            _dspHardwareApplied.value = false
            try {
                dynamicsProcessing?.enabled = false
                legacyEqualizer?.enabled = false
                legacyBassBoost?.enabled = false
            } catch (_: Exception) {
            }
            val track = referenceTracks[_mediaState.value.trackIndex.coerceIn(referenceTracks.indices)]
            _mediaState.value = _mediaState.value.copy(
                isPlaying = false,
                isExternalAudioActive = false,
                trackTitle = track.title,
                trackSubtitle = track.subtitle,
                visualizerBars = List(24) { 0.06f }
            )
        } else {
            if (visualizerJob?.isActive != true) {
                startVisualizerTicker()
            }
        }
    }

    fun toggleMediaPlayPause(sampleRateHz: Int = 48000, bufferFrames: Int = 256) {
        if (!currentDspMasterEnabled) return
        val currentlyPlaying = _mediaState.value.isPlaying
        val externalActive = audioManager?.isMusicActive == true && musicPlayerJob?.isActive != true

        if (currentlyPlaying || externalActive) {
            lastExternalActive = externalActive
            stopReferenceMusicPlayer()
            if (externalActive) {
                dispatchHardwareKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
                scope.launch {
                    delay(180)
                    if (audioManager?.isMusicActive == true) {
                        dispatchHardwareKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    }
                }
            }
            val track = referenceTracks[_mediaState.value.trackIndex.coerceIn(referenceTracks.indices)]
            _mediaState.value = _mediaState.value.copy(
                isPlaying = false,
                isExternalAudioActive = false,
                trackTitle = track.title,
                trackSubtitle = track.subtitle
            )
        } else {
            stopTestSignal()
            val track = referenceTracks[_mediaState.value.trackIndex.coerceIn(referenceTracks.indices)]
            if (lastExternalActive) {
                dispatchHardwareKey(KeyEvent.KEYCODE_MEDIA_PLAY)
                scope.launch {
                    delay(220)
                    if (audioManager?.isMusicActive == true) {
                        _mediaState.value = _mediaState.value.copy(
                            isPlaying = true,
                            isExternalAudioActive = true,
                            trackTitle = "External Car / Media Stream",
                            trackSubtitle = "Live System Audio Routed Through DSP"
                        )
                    } else {
                        lastExternalActive = false
                        _mediaState.value = _mediaState.value.copy(
                            isPlaying = true,
                            isExternalAudioActive = false,
                            trackTitle = track.title,
                            trackSubtitle = track.subtitle,
                            durationSec = track.durationSec
                        )
                        startReferenceMusicPlayer(track, sampleRateHz, bufferFrames)
                    }
                }
            } else {
                _mediaState.value = _mediaState.value.copy(
                    isPlaying = true,
                    isExternalAudioActive = false,
                    trackTitle = track.title,
                    trackSubtitle = track.subtitle,
                    durationSec = track.durationSec
                )
                startReferenceMusicPlayer(track, sampleRateHz, bufferFrames)
            }
        }
    }

    fun nextMediaTrack(sampleRateHz: Int = 48000, bufferFrames: Int = 256) {
        val nextIdx = (_mediaState.value.trackIndex + 1) % referenceTracks.size
        val track = referenceTracks[nextIdx]
        val wasPlaying = _mediaState.value.isPlaying
        if (_mediaState.value.isExternalAudioActive) {
            dispatchHardwareKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }
        _mediaState.value = _mediaState.value.copy(
            trackIndex = nextIdx,
            trackTitle = track.title,
            trackSubtitle = track.subtitle,
            positionSec = 0,
            durationSec = track.durationSec
        )
        if (wasPlaying && !_mediaState.value.isExternalAudioActive) {
            startReferenceMusicPlayer(track, sampleRateHz, bufferFrames)
        }
    }

    fun previousMediaTrack(sampleRateHz: Int = 48000, bufferFrames: Int = 256) {
        val prevIdx = (_mediaState.value.trackIndex - 1 + referenceTracks.size) % referenceTracks.size
        val track = referenceTracks[prevIdx]
        val wasPlaying = _mediaState.value.isPlaying
        if (_mediaState.value.isExternalAudioActive) {
            dispatchHardwareKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
        _mediaState.value = _mediaState.value.copy(
            trackIndex = prevIdx,
            trackTitle = track.title,
            trackSubtitle = track.subtitle,
            positionSec = 0,
            durationSec = track.durationSec
        )
        if (wasPlaying && !_mediaState.value.isExternalAudioActive) {
            startReferenceMusicPlayer(track, sampleRateHz, bufferFrames)
        }
    }

    fun refreshActivePlayerForUpscale(sampleRateHz: Int = 48000, bufferFrames: Int = 256) {
        val media = _mediaState.value
        if (media.isPlaying && !media.isExternalAudioActive && currentDspMasterEnabled) {
            val track = referenceTracks[media.trackIndex.coerceIn(referenceTracks.indices)]
            startReferenceMusicPlayer(track, sampleRateHz, bufferFrames)
        }
    }

    private fun buildBestAudioTrack(
        preferredRateHz: Int,
        preferFloatPcm: Boolean,
        bufferFrames: Int
    ): Triple<AudioTrack, Int, Boolean>? {
        val candidateRates = if (preferFloatPcm) {
            listOf(preferredRateHz.coerceIn(48000, 192000), 96000, 48000, 44100).distinct()
        } else {
            listOf(preferredRateHz.coerceIn(44100, 96000), 48000, 44100).distinct()
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        for (rate in candidateRates) {
            val encodings = if (preferFloatPcm) {
                listOf(AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_16BIT)
            } else {
                listOf(AudioFormat.ENCODING_PCM_16BIT)
            }
            for (enc in encodings) {
                val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, enc)
                if (minBuf <= 0) continue
                val frameBytes = if (enc == AudioFormat.ENCODING_PCM_FLOAT) 8 else 4
                val targetBuf = maxOf(minBuf, bufferFrames * frameBytes * 2)
                val format = AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setEncoding(enc)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
                val builder = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(targetBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                }
                val track = runCatching { builder.build() }.getOrNull()
                if (track != null && track.state == AudioTrack.STATE_INITIALIZED) {
                    return Triple(track, rate, enc == AudioFormat.ENCODING_PCM_FLOAT)
                }
            }
        }
        return null
    }

    private fun startReferenceMusicPlayer(track: StudioReferenceTrack, sampleRateHz: Int, bufferFrames: Int) {
        musicPlayerJob?.cancel()
        musicPlayerJob = scope.launch(Dispatchers.Default) {
            val up = currentUpscale
            val desiredRate = if (up.enabled) up.targetFormat.targetSampleRateHz else sampleRateHz
            val built = buildBestAudioTrack(
                preferredRateHz = desiredRate,
                preferFloatPcm = up.enabled,
                bufferFrames = bufferFrames
            ) ?: return@launch

            val trackOut = built.first
            val activeSr = built.second
            val usingFloat = built.third
            _upscaleActiveSampleRateHz.value = activeSr
            _upscaleActiveBitDepth.value = if (up.enabled && usingFloat) up.targetFormat.targetBitDepth else if (up.enabled) 24 else 16

            audioTrack = trackOut
            trackOut.play()

            val shortChunk = ShortArray(1024)
            val floatChunk = FloatArray(1024)
            var t = 0.0
            val dt = 1.0 / activeSr
            val beatFreq = track.bpm / 60.0

            while (isActive && _mediaState.value.isPlaying) {
                val bypass = !currentDspMasterEnabled
                val headroomGain = if (!bypass && currentUpscale.enabled) {
                    Math.pow(10.0, currentUpscale.outputGainHeadroomDb / 20.0)
                } else 1.0
                val rack = currentPluginRack
                val rackActive = !bypass && rack.rackEnabled
                val lufsBoost = if (rackActive && rack.clarityMaximizerEnabled) {
                    ((rack.loudnessTarget.targetLufs + 14f) * 0.25).coerceIn(-1.0, 2.0)
                } else 0.0
                val gainScale = if (bypass) 0.55 else (0.55 * Math.pow(10.0, (currentMasterGainDb + lufsBoost) / 20.0) * headroomGain).coerceIn(0.15, 0.96)
                val vocalMod = currentVocalAutotune
                val vStudio = currentVocalStudio
                val upCfg = currentUpscale

                val imagerWidth = if (rackActive && rack.imagerEnabled) (rack.imagerSideWidthPercent / 100.0) else 1.0
                val widthScale = if (!bypass) ((vStudio.musicSpatialWidthPercent / 100.0) * imagerWidth).coerceIn(0.55, 1.65) else 1.0
                val chorusSpread = if (!bypass) (vStudio.chorusSpatialSpreadPercent / 100.0) * 0.25 else 0.0
                val voiceLockGain = if (!bypass) 0.85 + (vStudio.singerVoiceClarityPercent / 100.0) * 0.45 else 1.0
                val microBeatGain = if (!bypass) 0.85 + (vStudio.microBeatsClarityPercent / 100.0) * 0.45 else 1.0
                val transientPunch = if (rackActive && rack.transientEnabled) (1.0 + rack.transientAttackPercent / 150.0).coerceIn(0.65, 1.65) else 1.0
                val pultecSubScale = if (rackActive && rack.pultecEnabled) (1.0 + rack.pultecSubBoostDb * 0.06) else 1.0
                val exciterAir = if (rackActive && rack.exciterEnabled) (rack.exciterAirPercent / 100.0) * 0.08 else 0.0
                val mbt = currentMasterBassTone
                val mbtOn = !bypass && mbt.masterEnabled
                val mbtBoost = if (mbtOn && mbt.bassBoosterEnabled) 1.0 + (mbt.bassBoosterGainPercent / 100.0) * 0.65 else 1.0
                val mbtSubScale = if (mbtOn && mbt.subBassEnabled) Math.pow(10.0, mbt.subBassDb / 24.0) else 1.0
                val mbtDeepScale = if (mbtOn && mbt.deepBassEnabled) Math.pow(10.0, mbt.deepBassDb / 24.0) else 1.0
                val mbtPunchScale = if (mbtOn && mbt.punchBassEnabled) Math.pow(10.0, mbt.punchBassDb / 22.0) else 1.0
                val mbtBassScale = if (mbtOn && mbt.bassEnabled) Math.pow(10.0, mbt.bassDb / 24.0) else 1.0
                val mbtMidScale = if (mbtOn && mbt.midEnabled) Math.pow(10.0, mbt.midDb / 22.0) else 1.0
                val mbtVocalScale = if (mbtOn && mbt.vocalEnabled) Math.pow(10.0, mbt.vocalDb / 20.0) else 1.0
                val mbtTrebleScale = if (mbtOn && mbt.trebleEnabled) Math.pow(10.0, mbt.trebleDb / 20.0) else 1.0
                val hfAirFactor = (if (!bypass && upCfg.enabled) (upCfg.hfRestorePercent / 100.0) * 0.14 else 0.0) + exciterAir +
                    (if (mbtOn && mbt.trebleEnabled) (mbt.trebleDb.coerceAtLeast(0f) / 12f) * 0.11 else 0.0)

                for (i in shortChunk.indices step 2) {
                    val beatPhase = (t * beatFreq) % 1.0
                    val kickEnv = if (beatPhase < 0.22) kotlin.math.exp(-beatPhase * 16.0) else 0.0
                    val kickFreq = 45.0 + 75.0 * kotlin.math.exp(-beatPhase * 28.0)
                    val kick = sin(2.0 * PI * kickFreq * t) * kickEnv * 0.44 * microBeatGain * transientPunch * mbtPunchScale * mbtBassScale * (1.0 + (mbtBoost - 1.0) * 0.45)

                    val subBass = sin(2.0 * PI * track.rootHz * t) * 0.22 * pultecSubScale * mbtSubScale * mbtDeepScale * mbtBoost
                    val chordBaseL = (sin(2.0 * PI * (track.rootHz * 4.0) * t) +
                        0.7 * sin(2.0 * PI * (track.rootHz * 5.0) * t)) * 0.13 * mbtMidScale
                    val chordBaseR = (sin(2.0 * PI * (track.rootHz * 4.01) * t) +
                        0.7 * sin(2.0 * PI * (track.rootHz * 6.0) * t)) * 0.13 * mbtMidScale

                    val midChord = (chordBaseL + chordBaseR) * 0.5
                    val sideChord = (chordBaseL - chordBaseR) * 0.5 * widthScale +
                        sin(2.0 * PI * (track.rootHz * 7.5) * t) * chorusSpread * 0.06
                    val chordL = midChord + sideChord
                    val chordR = midChord - sideChord

                    val formantShiftRatio = if (!bypass && vocalMod.enabled) {
                        Math.pow(2.0, vocalMod.formantShiftSemitones / 12.0)
                    } else 1.0
                    val vocalBase = track.rootHz * 4.0 * formantShiftRatio
                    val vocalVoice = if (!bypass && vocalMod.enabled) {
                        (sin(2.0 * PI * vocalBase * t) + 0.35 * sin(2.0 * PI * vocalBase * 2.0 * t)) * 0.11 * voiceLockGain * mbtVocalScale
                    } else {
                        sin(2.0 * PI * (track.rootHz * 4.0) * t) * 0.05 * voiceLockGain * mbtVocalScale
                    }

                    val hiResAir = if (hfAirFactor > 0.0) {
                        (sin(2.0 * PI * (track.rootHz * 16.0) * t) +
                            0.45 * sin(2.0 * PI * (track.rootHz * 24.0) * t)) * hfAirFactor * 0.25 * mbtTrebleScale
                    } else 0.0

                    val rawL = (kick + subBass + chordL + vocalVoice + hiResAir) * gainScale
                    val rawR = (kick + subBass + chordR + vocalVoice + hiResAir) * gainScale
                    val sL = if (mbtOn && mbt.softClipGuardEnabled) kotlin.math.tanh(rawL * 1.05).coerceIn(-0.94, 0.94) else rawL.coerceIn(-0.94, 0.94)
                    val sR = if (mbtOn && mbt.softClipGuardEnabled) kotlin.math.tanh(rawR * 1.05).coerceIn(-0.94, 0.94) else rawR.coerceIn(-0.94, 0.94)
                    if (usingFloat) {
                        floatChunk[i] = sL.toFloat()
                        floatChunk[i + 1] = sR.toFloat()
                    } else {
                        shortChunk[i] = (sL * Short.MAX_VALUE).toInt().toShort()
                        shortChunk[i + 1] = (sR * Short.MAX_VALUE).toInt().toShort()
                    }
                    t += dt
                }
                if (usingFloat) {
                    trackOut.write(floatChunk, 0, floatChunk.size, AudioTrack.WRITE_BLOCKING)
                } else {
                    trackOut.write(shortChunk, 0, shortChunk.size)
                }
            }
            try {
                trackOut.stop()
                trackOut.release()
            } catch (_: Exception) {
            }
            if (audioTrack === trackOut) audioTrack = null
        }
    }

    private fun stopReferenceMusicPlayer() {
        musicPlayerJob?.cancel()
        musicPlayerJob = null
    }

    private fun dispatchHardwareKey(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        audioManager?.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager?.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    fun sendMediaTransportKey(keyCode: Int) {
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            toggleMediaPlayPause()
        } else if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
            nextMediaTrack()
        } else if (keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
            previousMediaTrack()
        } else {
            dispatchHardwareKey(keyCode)
        }
    }

    fun adjustHeadUnitVolume(raise: Boolean) {
        audioManager?.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
    }

    fun updateLatencyEstimate(bufferFrames: Int, sampleRateHz: Int) {
        val frameMs = (bufferFrames.toFloat() / sampleRateHz.coerceAtLeast(44100)) * 1000f
        val transportOverhead = when (_activeOutputDevice.value?.transport) {
            AudioTransport.USB_DAC -> 1.8f
            AudioTransport.CAR_AUX -> 1.2f
            AudioTransport.BLE_AUDIO -> 18.0f
            AudioTransport.BLUETOOTH_A2DP -> 34.0f
            else -> 2.5f
        }
        _measuredLatencyMs.value = ((frameMs * 2f + transportOverhead) * 10f).toInt() / 10f
    }

    fun applyLiveDspToSession(
        dspMasterEnabled: Boolean,
        masterGainDb: Float,
        activeChannel: ChannelCalibration,
        subBoostDb: Float,
        vocalAutotune: VocalAutotuneConfig = VocalAutotuneConfig(),
        vocalStudio: VocalStudioConfig = VocalStudioConfig(),
        upscale: AudioUpscaleConfig = AudioUpscaleConfig(),
        pluginRack: StudioPluginRackConfig = StudioPluginRackConfig(),
        masterBassTone: MasterBassToneConfig = MasterBassToneConfig()
    ) {
        currentDspMasterEnabled = dspMasterEnabled
        currentMasterGainDb = masterGainDb
        currentVocalAutotune = vocalAutotune
        currentVocalStudio = vocalStudio
        currentUpscale = upscale
        currentPluginRack = pluginRack
        currentMasterBassTone = masterBassTone
        currentEqProfile = activeChannel.eqBands.map { it.gainDb }

        val sessionId = audioTrack?.audioSessionId ?: 0
        try {
            if (!dspMasterEnabled) {
                dynamicsProcessing?.enabled = false
                legacyEqualizer?.enabled = false
                legacyBassBoost?.enabled = false
                _dspHardwareApplied.value = false
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                if (dynamicsProcessing == null) {
                    val config = DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        2,
                        true,
                        10,
                        true,
                        4,
                        true,
                        10,
                        true
                    ).build()
                    dynamicsProcessing = DynamicsProcessing(0, sessionId, config).apply {
                        enabled = true
                    }
                }
                dynamicsProcessing?.let { dp ->
                    dp.enabled = true
                    val effectiveInputGain = (masterGainDb + if (upscale.enabled) upscale.outputGainHeadroomDb else 0f).coerceIn(-18f, 12f)
                    dp.setInputGainAllChannelsTo(effectiveInputGain)
                    val rackActive = pluginRack.rackEnabled
                    activeChannel.eqBands.take(10).forEachIndexed { idx, band ->
                        val vocalDeEssOffset = if (vocalAutotune.enabled && band.freqHz in 3800f..8500f) {
                            -(vocalAutotune.deEsserDb * 0.25f)
                        } else 0f
                        val vocalAirOffset = if (vocalAutotune.enabled && band.freqHz >= 10000f) {
                            vocalAutotune.vocalAirGainDb * 0.45f
                        } else 0f

                        val singerClarityOffset = when {
                            band.freqHz in 1800f..4500f -> (vocalStudio.singerVoiceClarityPercent - 50f) * 0.04f + (vocalStudio.voicePresenceDb * 0.35f)
                            band.freqHz in 125f..250f -> vocalStudio.voiceWarmthDb * 0.35f - ((vocalStudio.voiceSpatialLockPercent - 50f) * 0.015f)
                            band.freqHz in 5500f..8500f -> -((vocalStudio.breathDeEssPercent - 50f) * 0.03f)
                            else -> 0f
                        }
                        val microBeatOffset = when {
                            band.freqHz in 50f..90f -> (vocalStudio.subBeatPunchPercent - 50f) * 0.04f
                            band.freqHz in 3500f..8500f -> (vocalStudio.microBeatsClarityPercent - 50f) * 0.035f
                            band.freqHz in 800f..2000f -> (vocalStudio.instrumentFocusPercent - 50f) * 0.025f
                            else -> 0f
                        }
                        val spatialBoomOffset = when (vocalStudio.spatialMode) {
                            SpatialEngineMode.DOLBY_DIGITAL -> if (band.freqHz in 2000f..4000f) 0.9f else if (band.freqHz <= 80f) 0.8f else 0f
                            SpatialEngineMode.AURO_3D -> if (band.freqHz >= 8000f) 1.4f else 0f
                            SpatialEngineMode.DTS_X -> if (band.freqHz <= 100f || band.freqHz >= 6000f) 1.1f else 0f
                            SpatialEngineMode.CONCERT_3D -> if (band.freqHz in 350f..1500f || band.freqHz >= 10000f) 0.8f else 0f
                            SpatialEngineMode.STEREO_PURE -> 0f
                        }
                        val upscaleOffset = if (upscale.enabled) {
                            when {
                                band.freqHz >= 12000f -> (upscale.hfRestorePercent / 100f) * 3.2f
                                band.freqHz in 6000f..10000f -> (upscale.microDetailPercent / 100f) * 1.8f
                                band.freqHz <= 65f -> (upscale.bitDepthExpandPercent / 100f) * 1.1f
                                else -> 0f
                            }
                        } else 0f

                        val pluginRackOffset = if (rackActive) {
                            val pultec = if (pluginRack.pultecEnabled) when {
                                band.freqHz <= 65f -> pluginRack.pultecSubBoostDb * 0.65f
                                band.freqHz in 110f..180f -> -(pluginRack.pultecTightenDb * 0.55f)
                                band.freqHz >= 12000f -> pluginRack.pultecSilkAirDb * 0.55f
                                else -> 0f
                            } else 0f
                            val exciter = if (pluginRack.exciterEnabled) when {
                                band.freqHz >= 7500f -> (pluginRack.exciterAirPercent / 100f) * 2.1f
                                band.freqHz in 55f..100f -> (pluginRack.exciterSubBodyPercent / 100f) * 1.5f
                                else -> 0f
                            } else 0f
                            val imagerMid = if (pluginRack.imagerEnabled && band.freqHz in 900f..2500f) {
                                pluginRack.imagerMidFocusDb * 0.5f
                            } else 0f
                            val transient = if (pluginRack.transientEnabled && (band.freqHz in 50f..80f || band.freqHz in 3500f..6500f)) {
                                (pluginRack.transientAttackPercent / 100f) * 1.9f
                            } else 0f
                            val clarityMax = if (pluginRack.clarityMaximizerEnabled) when {
                                band.freqHz in 220f..420f -> -(pluginRack.deMudCutDb * 0.65f)
                                band.freqHz in 2800f..4500f -> -(pluginRack.deHarshCutDb * 0.55f)
                                else -> 0f
                            } else 0f
                            pultec + exciter + imagerMid + transient + clarityMax
                        } else 0f

                        val mbtOffset = if (masterBassTone.masterEnabled) {
                            val boosterDb = if (masterBassTone.bassBoosterEnabled) {
                                (masterBassTone.bassBoosterGainPercent / 100f) * 4.5f
                            } else 0f
                            when {
                                band.freqHz <= 40f -> (if (masterBassTone.deepBassEnabled) masterBassTone.deepBassDb * 0.85f else 0f) + boosterDb * 0.85f
                                band.freqHz in 45f..70f -> (if (masterBassTone.subBassEnabled) masterBassTone.subBassDb * 0.85f else 0f) + boosterDb * 0.90f
                                band.freqHz in 75f..115f -> (if (masterBassTone.bassEnabled) masterBassTone.bassDb * 0.85f else 0f) + boosterDb * 0.70f
                                band.freqHz in 120f..220f -> (if (masterBassTone.punchBassEnabled) masterBassTone.punchBassDb * 0.80f else 0f) +
                                    (if (masterBassTone.bassEnabled) masterBassTone.bassDb * 0.25f else 0f)
                                band.freqHz in 400f..1500f -> if (masterBassTone.midEnabled) masterBassTone.midDb * 0.80f else 0f
                                band.freqHz in 1800f..4500f -> if (masterBassTone.vocalEnabled) masterBassTone.vocalDb * 0.80f else 0f
                                band.freqHz >= 7000f -> if (masterBassTone.trebleEnabled) masterBassTone.trebleDb * 0.85f else 0f
                                else -> 0f
                            }
                        } else 0f

                        val effectiveGain = (
                            band.gainDb + vocalDeEssOffset + vocalAirOffset +
                                singerClarityOffset + microBeatOffset + spatialBoomOffset +
                                upscaleOffset + pluginRackOffset + mbtOffset
                            ).coerceIn(-15f, 15f)
                        val eqBand = DynamicsProcessing.EqBand(
                            band.enabled,
                            band.freqHz,
                            effectiveGain
                        )
                        dp.setPostEqBandAllChannelsTo(idx, eqBand)
                    }
                    _dspHardwareApplied.value = true
                }
            } else {
                if (legacyEqualizer == null) {
                    legacyEqualizer = Equalizer(0, sessionId).apply { enabled = true }
                }
                legacyEqualizer?.let { eq ->
                    eq.enabled = true
                    val numBands = eq.numberOfBands.toInt()
                    val minLv = eq.bandLevelRange[0]
                    val maxLv = eq.bandLevelRange[1]
                    for (i in 0 until numBands) {
                        val bandGain = activeChannel.eqBands.getOrNull(i)?.gainDb ?: 0f
                        val millibels = (bandGain * 100f).toInt().coerceIn(minLv.toInt(), maxLv.toInt())
                        eq.setBandLevel(i.toShort(), millibels.toShort())
                    }
                }
                if (legacyBassBoost == null) {
                    legacyBassBoost = BassBoost(0, sessionId).apply { enabled = true }
                }
                legacyBassBoost?.enabled = true
                val boostStrength = subBoostDb + if (masterBassTone.masterEnabled && masterBassTone.bassBoosterEnabled) {
                    (masterBassTone.bassBoosterGainPercent / 10f)
                } else 0f
                legacyBassBoost?.setStrength((boostStrength.coerceIn(0f, 10f) * 100f).toInt().toShort())
                _dspHardwareApplied.value = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Hardware DSP session effect unavailable on this device: ${e.message}")
            _dspHardwareApplied.value = false
        }
    }

    fun startTestSignal(mode: SignalGeneratorMode, sampleRateHz: Int = 48000, bufferFrames: Int = 256) {
        if (!currentDspMasterEnabled && mode != SignalGeneratorMode.OFF) return
        stopTestSignal()
        if (mode != SignalGeneratorMode.OFF) {
            stopReferenceMusicPlayer()
            _mediaState.value = _mediaState.value.copy(isPlaying = false)
        }
        _activeSignalMode.value = mode
        if (mode == SignalGeneratorMode.OFF) return

        signalJob = scope.launch(Dispatchers.Default) {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRateHz,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val targetBuf = maxOf(minBuf, bufferFrames * 4)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(sampleRateHz)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()

            val builder = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(targetBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            val track = builder.build()
            audioTrack = track
            track.play()

            val chunk = ShortArray(1024)
            var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
            var phase = 0.0
            var sweepTime = 0.0
            val sweepDurationSec = 4.0

            while (isActive && _activeSignalMode.value == mode) {
                for (i in chunk.indices step 2) {
                    val sample = when (mode) {
                        SignalGeneratorMode.PINK_NOISE -> {
                            val white = Random.nextDouble(-1.0, 1.0)
                            b0 = 0.99765 * b0 + white * 0.0990460
                            b1 = 0.96300 * b1 + white * 0.2965164
                            b2 = 0.57000 * b2 + white * 1.0526913
                            ((b0 + b1 + b2 + white * 0.1848) * 0.12).coerceIn(-0.9, 0.9)
                        }
                        SignalGeneratorMode.LOG_SWEEP -> {
                            val fStart = 20.0
                            val fEnd = 20000.0
                            val k = ln(fEnd / fStart) / sweepDurationSec
                            val instFreq = fStart * kotlin.math.exp(k * sweepTime)
                            phase += 2.0 * PI * instFreq / sampleRateHz
                            sweepTime += 1.0 / sampleRateHz
                            if (sweepTime >= sweepDurationSec) sweepTime = 0.0
                            sin(phase) * 0.35
                        }
                        SignalGeneratorMode.IMPULSE_CHIRP -> {
                            val pos = (sweepTime * sampleRateHz).toInt() % (sampleRateHz / 2)
                            sweepTime += 1.0 / sampleRateHz
                            if (pos < 8) 0.75 * sin(2.0 * PI * pos / 8.0) else 0.0
                        }
                        SignalGeneratorMode.SUB_TONE_45 -> {
                            phase += 2.0 * PI * 45.0 / sampleRateHz
                            sin(phase) * 0.42
                        }
                        SignalGeneratorMode.OFF -> 0.0
                    }
                    val pcm = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    chunk[i] = pcm
                    chunk[i + 1] = pcm
                }
                track.write(chunk, 0, chunk.size)
            }
            try {
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
            if (audioTrack === track) audioTrack = null
        }
    }

    fun stopTestSignal() {
        _activeSignalMode.value = SignalGeneratorMode.OFF
        signalJob?.cancel()
        signalJob = null
    }

    fun startMicRta() {
        if (!currentDspMasterEnabled) return
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            _micTelemetry.value = _micTelemetry.value.copy(
                hasMicPermission = false,
                isListening = false,
                noiseAlert = "Mic permission required for RTA"
            )
            return
        }
        if (micJob?.isActive == true) return
        _micTelemetry.value = _micTelemetry.value.copy(hasMicPermission = true, isListening = true)

        micJob = scope.launch(Dispatchers.Default) {
            val sr = 48000
            val bufSize = maxOf(
                AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT),
                4096
            )
            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.UNPROCESSED,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
            }

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                _micTelemetry.value = _micTelemetry.value.copy(
                    isListening = false,
                    noiseAlert = "Audio input unavailable"
                )
                return@launch
            }

            recorder.startRecording()
            val buffer = ShortArray(2048)
            var peakHold = defaultRtaFrequencies().map { 30f }

            while (isActive) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val norm = buffer[i] / 32768.0
                        sumSq += norm * norm
                    }
                    val rms = sqrt(sumSq / read).coerceAtLeast(1e-6)
                    val dbfs = (20.0 * log10(rms)).toFloat()
                    val splApprox = (dbfs + 104f).coerceIn(28f, 115f)
                    val bins = DspMathEngine.computeFftBins(buffer, sr)
                    val vocalHz = DspMathEngine.estimateVocalPitchHz(buffer, sr)
                    peakHold = bins.mapIndexed { idx, v -> maxOf(v, peakHold[idx] - 0.35f) }
                    val maxIdx = bins.indices.maxByOrNull { bins[it] } ?: 7
                    val peakHz = defaultRtaFrequencies()[maxIdx]
                    val alert = when {
                        dbfs > -22f -> "High Cabin Spl / Clipping Risk"
                        peakHz < 130f && dbfs > -42f -> "Road / Engine Drone @ ${peakHz.toInt()}Hz"
                        dbfs > -48f -> "HVAC / Ambient Noise Detected"
                        else -> "Quiet Cabin Floor (${dbfs.toInt()} dBFS)"
                    }
                    _micTelemetry.value = LiveMicTelemetry(
                        isListening = true,
                        hasMicPermission = true,
                        rtaSplDb = bins,
                        peakHoldDb = peakHold,
                        liveSplDb = (splApprox * 10f).toInt() / 10f,
                        noiseFloorDb = (dbfs * 10f).toInt() / 10f,
                        noiseAlert = alert,
                        peakFreqHz = peakHz,
                        vocalPitchHz = vocalHz
                    )
                }
                delay(45)
            }
            try {
                recorder.stop()
                recorder.release()
            } catch (_: Exception) {
            }
        }
    }

    fun stopMicRta() {
        micJob?.cancel()
        micJob = null
        _micTelemetry.value = _micTelemetry.value.copy(isListening = false, vocalPitchHz = 0f)
    }

    fun release() {
        visualizerJob?.cancel()
        stopReferenceMusicPlayer()
        stopTestSignal()
        stopMicRta()
        try {
            audioManager?.unregisterAudioDeviceCallback(deviceCallback)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && playbackCallback != null) {
                audioManager?.unregisterAudioPlaybackCallback(playbackCallback)
            }
            dynamicsProcessing?.release()
            legacyEqualizer?.release()
            legacyBassBoost?.release()
        } catch (_: Exception) {
        }
    }
}
