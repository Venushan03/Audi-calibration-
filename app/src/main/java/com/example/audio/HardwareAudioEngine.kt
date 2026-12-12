package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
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
import com.example.model.ChannelCalibration
import com.example.model.ConnectedAudioDevice
import com.example.model.SignalGeneratorMode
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
    val peakFreqHz: Float = 100f
)

class HardwareAudioEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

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

    private var signalJob: Job? = null
    private var micJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var legacyBassBoost: BassBoost? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }
    }

    init {
        try {
            refreshDevices()
            audioManager?.registerAudioDeviceCallback(deviceCallback, null)
        } catch (e: Exception) {
            Log.w(TAG, "AudioDeviceCallback registration failed", e)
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

    fun sendMediaTransportKey(keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        audioManager?.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager?.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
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
        masterGainDb: Float,
        activeChannel: ChannelCalibration,
        subBoostDb: Float
    ) {
        val sessionId = audioTrack?.audioSessionId ?: 0
        try {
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
                    dp.setInputGainAllChannelsTo(masterGainDb.coerceIn(-18f, 12f))
                    activeChannel.eqBands.take(10).forEachIndexed { idx, band ->
                        val eqBand = DynamicsProcessing.EqBand(
                            band.enabled,
                            band.freqHz,
                            band.gainDb.coerceIn(-15f, 15f)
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
                legacyBassBoost?.setStrength((subBoostDb.coerceIn(0f, 10f) * 100f).toInt().toShort())
                _dspHardwareApplied.value = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Hardware DSP session effect unavailable on this device: ${e.message}")
            _dspHardwareApplied.value = false
        }
    }

    fun startTestSignal(mode: SignalGeneratorMode, sampleRateHz: Int = 48000, bufferFrames: Int = 256) {
        stopTestSignal()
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
            audioTrack = null
        }
    }

    fun stopTestSignal() {
        _activeSignalMode.value = SignalGeneratorMode.OFF
        signalJob?.cancel()
        signalJob = null
    }

    fun startMicRta() {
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
                        peakFreqHz = peakHz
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
        _micTelemetry.value = _micTelemetry.value.copy(isListening = false)
    }

    fun release() {
        stopTestSignal()
        stopMicRta()
        try {
            audioManager?.unregisterAudioDeviceCallback(deviceCallback)
            dynamicsProcessing?.release()
            legacyEqualizer?.release()
            legacyBassBoost?.release()
        } catch (_: Exception) {
        }
    }
}
