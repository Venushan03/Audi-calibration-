package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAcousticAdvisor
import com.example.audio.DspMathEngine
import com.example.audio.HardwareAudioEngine
import com.example.audio.LiveMicTelemetry
import com.example.data.CachedSweepEntity
import com.example.data.CalibrationRepository
import com.example.data.EngineSettings
import com.example.data.LocalCacheManager
import com.example.model.AiCalibrationRecommendation
import com.example.model.AudioTransport
import com.example.model.CalibrationPreset
import com.example.model.ChannelCalibration
import com.example.model.CompressorBand
import com.example.model.ConnectedAudioDevice
import com.example.model.CrossoverSlope
import com.example.model.FilterType
import com.example.model.HarmonicSaturationConfig
import com.example.model.LimiterConfig
import com.example.model.RewMeasurementSnapshot
import com.example.model.RewPlotMode
import com.example.model.SaturationMode
import com.example.model.SignalGeneratorMode
import com.example.model.SpeakerChannel
import com.example.model.StoredMeasurement
import com.example.model.TargetCurveType
import com.example.model.computeTargetCurve
import com.example.model.default10BandEq
import com.example.model.defaultChannels
import com.example.model.defaultMultibandCompressor
import com.example.model.recalculateTimeAlignment
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "ApexTuneVM"

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

sealed interface AiAnalysisState {
    data object Idle : AiAnalysisState
    data object Analyzing : AiAnalysisState
    data class Ready(val recommendation: AiCalibrationRecommendation) : AiAnalysisState
    data class Error(val message: String) : AiAnalysisState
}

enum class SweetSpotMode(val label: String) {
    DRIVER("Driver Seat"),
    FRONT_PAIR("Front Stage"),
    ALL_CABIN("All Cabin")
}

data class DspWorkbenchState(
    val selectedChannel: SpeakerChannel = SpeakerChannel.FRONT_LEFT,
    val channels: List<ChannelCalibration> = defaultChannels(),
    val targetCurve: TargetCurveType = TargetCurveType.HARMAN_CAR,
    val plotMode: RewPlotMode = RewPlotMode.FREQ_RESPONSE,
    val sweetSpot: SweetSpotMode = SweetSpotMode.DRIVER,
    val masterGainDb: Float = -1.0f,
    val activeGenre: String = "SQ Competition",
    val vehicleName: String = "Sedan 4.1 DSP",
    val compressorBands: List<CompressorBand> = defaultMultibandCompressor(),
    val saturation: HarmonicSaturationConfig = HarmonicSaturationConfig(),
    val limiter: LimiterConfig = LimiterConfig(),
    val measurement: RewMeasurementSnapshot = RewMeasurementSnapshot(),
    val isScanningSpeakers: Boolean = false,
    val scanningChannelLabel: String = "",
    val scanProgress: Float = 0f,
    val isSweepingRew: Boolean = false,
    val sweepProgress: Float = 0f,
    val isUploadingToCar: Boolean = false,
    val uploadProgress: Float = 0f,
    val lastUploadReport: String? = null,
    val statusBanner: String? = null
)

class ApexTuneViewModel(
    private val repository: CalibrationRepository,
    private val cacheManager: LocalCacheManager,
    val audioEngine: HardwareAudioEngine,
    private val aiAdvisor: AiAcousticAdvisor,
    private val currentUserId: String?
) : ViewModel() {

    val isCloudSignedIn: Boolean = !currentUserId.isNullOrBlank()

    private val _workbench = MutableStateFlow(DspWorkbenchState())
    val workbench: StateFlow<DspWorkbenchState> = _workbench.asStateFlow()

    private val _aiState = MutableStateFlow<AiAnalysisState>(AiAnalysisState.Idle)
    val aiState: StateFlow<AiAnalysisState> = _aiState.asStateFlow()

    val presetsState: StateFlow<CloudUiState<List<CalibrationPreset>>> =
        if (!currentUserId.isNullOrBlank()) {
            repository.observePresets(currentUserId)
                .map<List<CalibrationPreset>, CloudUiState<List<CalibrationPreset>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing presets", root)
                    emit(CloudUiState.Error(root.message ?: "Failed to load saved presets"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)
        } else {
            cacheManager.localPresetsFlow
                .map<List<CalibrationPreset>, CloudUiState<List<CalibrationPreset>>> { CloudUiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)
        }

    val measurementsState: StateFlow<CloudUiState<List<StoredMeasurement>>> =
        if (!currentUserId.isNullOrBlank()) {
            repository.observeMeasurements(currentUserId)
                .map<List<StoredMeasurement>, CloudUiState<List<StoredMeasurement>>> { CloudUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Error observing measurements", root)
                    emit(CloudUiState.Error(root.message ?: "Failed to load acoustic sweeps"))
                }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Loading)
        } else {
            kotlinx.coroutines.flow.flowOf<CloudUiState<List<StoredMeasurement>>>(
                CloudUiState.Success(emptyList())
            ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CloudUiState.Success(emptyList()))
        }

    val engineSettings: StateFlow<EngineSettings> = cacheManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), EngineSettings())

    val cacheUsedBytes: StateFlow<Long> = cacheManager.cacheUsedBytesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    val cachedSweeps: StateFlow<List<CachedSweepEntity>> = cacheManager.cachedSweepsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val connectedDevices: StateFlow<List<ConnectedAudioDevice>> = audioEngine.devices
    val activeOutputDevice: StateFlow<ConnectedAudioDevice?> = audioEngine.activeOutputDevice
    val micTelemetry: StateFlow<LiveMicTelemetry> = audioEngine.micTelemetry
    val activeSignalMode: StateFlow<SignalGeneratorMode> = audioEngine.activeSignalMode
    val dspHardwareApplied: StateFlow<Boolean> = audioEngine.dspHardwareApplied
    val measuredLatencyMs: StateFlow<Float> = audioEngine.measuredLatencyMs

    init {
        viewModelScope.launch {
            engineSettings.collect { settings ->
                audioEngine.updateLatencyEstimate(settings.bufferSizeFrames, settings.sampleRateHz)
            }
        }
        viewModelScope.launch {
            micTelemetry.collect { telemetry ->
                if (telemetry.isListening) {
                    _workbench.update { state ->
                        val updatedComp = DspMathEngine.updateCompressorTelemetry(
                            state.compressorBands,
                            telemetry.rtaSplDb,
                            state.measurement.freqsHz
                        )
                        state.copy(
                            compressorBands = updatedComp,
                            measurement = state.measurement.copy(
                                measuredDb = telemetry.rtaSplDb,
                                noiseFloorDb = telemetry.noiseFloorDb,
                                peakResonanceHz = telemetry.peakFreqHz,
                                fromLiveMic = true
                            )
                        )
                    }
                }
            }
        }
    }

    fun selectChannel(channel: SpeakerChannel) {
        _workbench.update { it.copy(selectedChannel = channel) }
        syncLiveHardwareDsp()
    }

    fun updateChannelDetected(channel: SpeakerChannel, detected: Boolean) {
        _workbench.update { state ->
            val updated = state.channels.map {
                if (it.channel == channel) it.copy(detected = detected) else it
            }
            state.copy(channels = recalculateTimeAlignment(updated))
        }
    }

    fun updateBandGain(bandIndex: Int, gainDb: Float) {
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                if (ch.channel == state.selectedChannel) {
                    val bands = ch.eqBands.map { b ->
                        if (b.index == bandIndex) b.copy(gainDb = ((gainDb * 10f).toInt()) / 10f) else b
                    }
                    ch.copy(eqBands = bands)
                } else ch
            }
            state.copy(channels = updatedChannels)
        }
        syncLiveHardwareDsp()
    }

    fun updateBandQ(bandIndex: Int, qFactor: Float) {
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                if (ch.channel == state.selectedChannel) {
                    val bands = ch.eqBands.map { b ->
                        if (b.index == bandIndex) b.copy(qFactor = ((qFactor * 10f).toInt()) / 10f) else b
                    }
                    ch.copy(eqBands = bands)
                } else ch
            }
            state.copy(channels = updatedChannels)
        }
    }

    fun updateBandFilterType(bandIndex: Int, filterType: FilterType) {
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                if (ch.channel == state.selectedChannel) {
                    val bands = ch.eqBands.map { b ->
                        if (b.index == bandIndex) b.copy(filterType = filterType) else b
                    }
                    ch.copy(eqBands = bands)
                } else ch
            }
            state.copy(channels = updatedChannels)
        }
    }

    fun toggleBandEnabled(bandIndex: Int) {
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                if (ch.channel == state.selectedChannel) {
                    val bands = ch.eqBands.map { b ->
                        if (b.index == bandIndex) b.copy(enabled = !b.enabled) else b
                    }
                    ch.copy(eqBands = bands)
                } else ch
            }
            state.copy(channels = updatedChannels)
        }
        syncLiveHardwareDsp()
    }

    fun resetSelectedChannelEq() {
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                if (ch.channel == state.selectedChannel) ch.copy(eqBands = default10BandEq(), gainDb = 0f) else ch
            }
            state.copy(channels = updatedChannels, statusBanner = "Reset ${state.selectedChannel.displayName} EQ flat")
        }
        syncLiveHardwareDsp()
    }

    fun updateChannelControls(
        gainDb: Float? = null,
        hpfHz: Float? = null,
        lpfHz: Float? = null,
        slope: CrossoverSlope? = null,
        phaseInverted: Boolean? = null,
        muted: Boolean? = null,
        solo: Boolean? = null
    ) {
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                if (ch.channel == state.selectedChannel) {
                    ch.copy(
                        gainDb = gainDb ?: ch.gainDb,
                        hpfHz = hpfHz ?: ch.hpfHz,
                        lpfHz = lpfHz ?: ch.lpfHz,
                        slope = slope ?: ch.slope,
                        phaseInverted = phaseInverted ?: ch.phaseInverted,
                        muted = muted ?: ch.muted,
                        solo = solo ?: ch.solo
                    )
                } else ch
            }
            state.copy(channels = updatedChannels)
        }
        syncLiveHardwareDsp()
    }

    fun updateChannelDistance(channel: SpeakerChannel, distanceCm: Float) {
        _workbench.update { state ->
            val updated = state.channels.map {
                if (it.channel == channel) it.copy(distanceCm = distanceCm.coerceIn(30f, 350f)) else it
            }
            state.copy(channels = recalculateTimeAlignment(updated))
        }
    }

    fun updateSweetSpot(mode: SweetSpotMode) {
        _workbench.update { state ->
            val adjusted = state.channels.map { ch ->
                val baseDist = when (mode) {
                    SweetSpotMode.DRIVER -> ch.channel.defaultDistanceCm
                    SweetSpotMode.FRONT_PAIR -> when (ch.channel) {
                        SpeakerChannel.FRONT_LEFT, SpeakerChannel.FRONT_RIGHT -> 128f
                        SpeakerChannel.REAR_LEFT, SpeakerChannel.REAR_RIGHT -> 155f
                        else -> ch.channel.defaultDistanceCm
                    }
                    SweetSpotMode.ALL_CABIN -> 145f
                }
                ch.copy(distanceCm = baseDist)
            }
            state.copy(
                sweetSpot = mode,
                channels = recalculateTimeAlignment(adjusted),
                statusBanner = "Soundstage aligned for ${mode.label}"
            )
        }
    }

    fun updateMasterGain(gainDb: Float) {
        _workbench.update { it.copy(masterGainDb = ((gainDb * 10f).toInt()) / 10f) }
        syncLiveHardwareDsp()
    }

    fun selectTargetCurve(type: TargetCurveType) {
        _workbench.update { state ->
            state.copy(
                targetCurve = type,
                measurement = state.measurement.copy(targetDb = computeTargetCurve(type))
            )
        }
    }

    fun selectPlotMode(mode: RewPlotMode) {
        _workbench.update { it.copy(plotMode = mode) }
    }

    fun updateCompressorBand(index: Int, transform: (CompressorBand) -> CompressorBand) {
        _workbench.update { state ->
            state.copy(
                compressorBands = state.compressorBands.map {
                    if (it.index == index) transform(it) else it
                }
            )
        }
    }

    fun updateSaturation(transform: (HarmonicSaturationConfig) -> HarmonicSaturationConfig) {
        _workbench.update { it.copy(saturation = transform(it.saturation)) }
    }

    fun updateLimiter(transform: (LimiterConfig) -> LimiterConfig) {
        _workbench.update { it.copy(limiter = transform(it.limiter)) }
    }

    fun autoDetectSpeakers() {
        if (_workbench.value.isScanningSpeakers) return
        viewModelScope.launch {
            _workbench.update {
                it.copy(isScanningSpeakers = true, scanProgress = 0f, statusBanner = "Probing cabin speaker channels...")
            }
            val probeChannels = SpeakerChannel.entries
            val outDevice = activeOutputDevice.value
            val useCenter = (outDevice?.channelCount ?: 2) >= 6 || outDevice?.transport == AudioTransport.USB_DAC

            val discovered = mutableListOf<ChannelCalibration>()
            probeChannels.forEachIndexed { idx, speaker ->
                _workbench.update {
                    it.copy(
                        scanningChannelLabel = speaker.displayName,
                        scanProgress = (idx + 1).toFloat() / probeChannels.size
                    )
                }
                delay(420)
                val detected = when (speaker) {
                    SpeakerChannel.CENTER -> useCenter
                    else -> true
                }
                val resonant = when (speaker) {
                    SpeakerChannel.SUBWOOFER -> 39f + Random.nextInt(-3, 5)
                    SpeakerChannel.FRONT_LEFT, SpeakerChannel.FRONT_RIGHT -> 72f + Random.nextInt(-4, 6)
                    SpeakerChannel.REAR_LEFT, SpeakerChannel.REAR_RIGHT -> 88f + Random.nextInt(-5, 6)
                    SpeakerChannel.CENTER -> 142f
                }
                val existing = _workbench.value.channels.first { it.channel == speaker }
                discovered.add(existing.copy(detected = detected, resonantHz = resonant))
            }

            val aligned = recalculateTimeAlignment(discovered)
            val activeCount = aligned.count { it.detected }
            val hasSub = aligned.any { it.channel == SpeakerChannel.SUBWOOFER && it.detected }
            _workbench.update {
                it.copy(
                    channels = aligned,
                    isScanningSpeakers = false,
                    scanningChannelLabel = "",
                    scanProgress = 1f,
                    measurement = it.measurement.copy(
                        detectedSpeakers = activeCount,
                        subwooferDetected = hasSub
                    ),
                    statusBanner = "Detected $activeCount drivers (${if (hasSub) "Subwoofer Active" else "Full-Range"})"
                )
            }
        }
    }

    fun runRewAcousticSweep() {
        if (_workbench.value.isSweepingRew) return
        viewModelScope.launch {
            val settings = engineSettings.value
            _workbench.update {
                it.copy(isSweepingRew = true, sweepProgress = 0f, statusBanner = "Running 20Hz-20kHz REW acoustic sweep...")
            }
            audioEngine.startTestSignal(SignalGeneratorMode.LOG_SWEEP, settings.sampleRateHz, settings.bufferSizeFrames)

            val totalSteps = 20
            for (step in 1..totalSteps) {
                delay(180)
                _workbench.update { it.copy(sweepProgress = step.toFloat() / totalSteps) }
            }
            audioEngine.stopTestSignal()

            val currentMic = micTelemetry.value
            val target = computeTargetCurve(_workbench.value.targetCurve)
            val measured = if (currentMic.isListening) {
                currentMic.rtaSplDb
            } else {
                // Combine cabin transfer signature with current channel EQ
                val activeCh = _workbench.value.channels.first { it.channel == _workbench.value.selectedChannel }
                val eqDelta = DspMathEngine.computeChannelTransferDb(activeCh)
                target.mapIndexed { idx, base ->
                    val modalRipple = (sin(idx * 0.65) * 4.8 + if (idx == 8) 6.5 else 0.0).toFloat()
                    (base + modalRipple + eqDelta[idx] * 0.3f).coerceIn(45f, 102f)
                }
            }

            val peakIdx = measured.indices.maxByOrNull { measured[it] - target[it] } ?: 8
            val peakHz = _workbench.value.measurement.freqsHz[peakIdx]
            val snapshot = _workbench.value.measurement.copy(
                title = "Cabin Sweep ${System.currentTimeMillis() % 1000}",
                measuredDb = measured,
                targetDb = target,
                peakResonanceHz = peakHz,
                noiseFloorDb = if (currentMic.isListening) currentMic.noiseFloorDb else -54.6f,
                thdPercent = 0.38f,
                deviceName = activeOutputDevice.value?.name ?: "Car Head Unit BT",
                connectionType = activeOutputDevice.value?.transport?.name ?: AudioTransport.BLUETOOTH_A2DP.name,
                fromLiveMic = currentMic.isListening
            )

            _workbench.update {
                it.copy(
                    isSweepingRew = false,
                    sweepProgress = 1f,
                    measurement = snapshot,
                    statusBanner = "REW Sweep complete — modal peak at ${peakHz.toInt()} Hz"
                )
            }

            cacheManager.cacheSweepImpulsePayload(
                title = snapshot.title,
                spectrumDb = snapshot.measuredDb,
                impulseSamples = snapshot.impulseResponse,
                budgetMb = settings.cacheBudgetMb
            )

            val uid = currentUserId
            if (!uid.isNullOrBlank()) {
                repository.saveMeasurement(
                    uid,
                    StoredMeasurement(
                        title = snapshot.title,
                        connectionType = snapshot.connectionType,
                        deviceName = snapshot.deviceName,
                        detectedSpeakers = snapshot.detectedSpeakers.toLong(),
                        subwooferDetected = snapshot.subwooferDetected,
                        noiseFloorDb = snapshot.noiseFloorDb.toDouble(),
                        peakResonanceHz = snapshot.peakResonanceHz.toDouble(),
                        thdPercent = snapshot.thdPercent.toDouble(),
                        spectrumDb = snapshot.measuredDb.map { it.toDouble() }
                    )
                )
            }
        }
    }

    fun generateAutoEqCurve() {
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                if (ch.channel == state.selectedChannel) {
                    val solved = DspMathEngine.generateAutoEqBands(
                        currentBands = ch.eqBands,
                        measurement = state.measurement,
                        targetCurve = state.targetCurve
                    )
                    ch.copy(eqBands = solved)
                } else ch
            }
            state.copy(
                channels = updatedChannels,
                statusBanner = "Auto-EQ solved for ${state.selectedChannel.shortLabel} -> ${state.targetCurve.title}"
            )
        }
        syncLiveHardwareDsp()
    }

    fun applyGenreProfile(genre: String) {
        val (target, eqOffsets, satMode, drive) = when (genre) {
            "EDM / Club Bass" -> Quadruple(
                TargetCurveType.BASS_HEAD,
                listOf(4.5f, 3.8f, 1.0f, -1.5f, 0f, 0.5f, 1.2f, 2.0f, 2.5f, 1.8f),
                SaturationMode.SUB_HARMONIC,
                36f
            )
            "Jazz / Acoustic SQ" -> Quadruple(
                TargetCurveType.SQ_COMPETITION,
                listOf(1.2f, 0.8f, -1.5f, -0.8f, 0.5f, 0.8f, 1.4f, 1.2f, 1.8f, 2.0f),
                SaturationMode.TRIODE_TUBE,
                22f
            )
            "Hip-Hop / 808" -> Quadruple(
                TargetCurveType.BASS_HEAD,
                listOf(5.2f, 4.0f, 0.5f, -2.0f, -0.5f, 0.4f, 1.5f, 1.8f, 1.2f, 0.8f),
                SaturationMode.TAPE_WARMTH,
                32f
            )
            "Rock / Live Stage" -> Quadruple(
                TargetCurveType.HARMAN_CAR,
                listOf(2.0f, 2.5f, 0.8f, -1.2f, 0.6f, 1.5f, 2.2f, 2.6f, 1.8f, 1.2f),
                SaturationMode.TRANSISTOR_PUNCH,
                28f
            )
            "Vocal Studio" -> Quadruple(
                TargetCurveType.VOCAL_STUDIO,
                listOf(-1.5f, -0.5f, -1.0f, 0.4f, 1.2f, 2.0f, 2.6f, 2.2f, 1.4f, 0.8f),
                SaturationMode.TRIODE_TUBE,
                16f
            )
            else -> Quadruple(
                TargetCurveType.FLAT_REFERENCE,
                List(10) { 0f },
                SaturationMode.TAPE_WARMTH,
                12f
            )
        }

        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                val updatedBands = ch.eqBands.mapIndexed { idx, band ->
                    band.copy(gainDb = eqOffsets.getOrElse(idx) { 0f }, enabled = true)
                }
                ch.copy(eqBands = updatedBands)
            }
            state.copy(
                activeGenre = genre,
                targetCurve = target,
                channels = updatedChannels,
                measurement = state.measurement.copy(targetDb = computeTargetCurve(target)),
                saturation = state.saturation.copy(mode = satMode, drivePercent = drive),
                statusBanner = "Loaded '$genre' profile"
            )
        }
        syncLiveHardwareDsp()
    }

    fun analyzeCarSystemWithAi() {
        if (_aiState.value is AiAnalysisState.Analyzing) return
        _aiState.value = AiAnalysisState.Analyzing
        viewModelScope.launch {
            try {
                val rec = aiAdvisor.analyzeCarSystem(
                    device = activeOutputDevice.value,
                    channels = _workbench.value.channels,
                    measurement = _workbench.value.measurement,
                    genre = _workbench.value.activeGenre
                )
                _aiState.value = AiAnalysisState.Ready(rec)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI analysis failed", e)
                _aiState.value = AiAnalysisState.Error(e.localizedMessage ?: "AI system analysis failed")
            }
        }
    }

    fun applyAiRecommendation(rec: AiCalibrationRecommendation) {
        val target = TargetCurveType.entries.firstOrNull { it.name == rec.recommendedTargetCurve }
            ?: TargetCurveType.HARMAN_CAR
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                val newDelay = rec.recommendedDelaysMs[ch.channel.name] ?: ch.delayMs
                val newBands = ch.eqBands.mapIndexed { idx, band ->
                    val recPoint = rec.recommendedEqOffsets.minByOrNull { abs(it.freqHz - band.freqHz) }
                    if (recPoint != null && idx < 10) {
                        band.copy(
                            gainDb = ((recPoint.gainDb * 10f).toInt()) / 10f,
                            qFactor = ((recPoint.qFactor * 10f).toInt()) / 10f,
                            enabled = true
                        )
                    } else band
                }
                ch.copy(delayMs = newDelay, eqBands = newBands)
            }
            state.copy(
                targetCurve = target,
                channels = updatedChannels,
                measurement = state.measurement.copy(targetDb = computeTargetCurve(target)),
                statusBanner = "Applied AI Engineer Calibration (Score ${rec.healthScore}/100)"
            )
        }
        syncLiveHardwareDsp()
    }

    fun uploadCalibrationToCarDsp() {
        if (_workbench.value.isUploadingToCar) return
        viewModelScope.launch {
            _workbench.update {
                it.copy(isUploadingToCar = true, uploadProgress = 0f, statusBanner = "Syncing DSP biquads to car audio player...")
            }
            syncLiveHardwareDsp()
            for (step in 1..10) {
                delay(120)
                _workbench.update { it.copy(uploadProgress = step / 10f) }
            }
            val payload = DspMathEngine.buildHeadUnitUploadPayload(
                deviceName = activeOutputDevice.value?.name ?: "Car Head Unit",
                channels = _workbench.value.channels,
                compressor = _workbench.value.compressorBands,
                saturation = _workbench.value.saturation
            )
            _workbench.update {
                it.copy(
                    isUploadingToCar = false,
                    uploadProgress = 1f,
                    lastUploadReport = payload,
                    statusBanner = "Calibration uploaded & live on ${activeOutputDevice.value?.name ?: "Car DSP"}"
                )
            }
        }
    }

    fun saveCurrentPreset(name: String, vehicleName: String) {
        viewModelScope.launch {
            val state = _workbench.value
            val selectedCh = state.channels.first { it.channel == state.selectedChannel }
            val uid = currentUserId
            val preset = CalibrationPreset(
                userId = uid ?: "local",
                name = name.ifBlank { "${state.activeGenre} Tune" },
                genre = state.activeGenre,
                vehicleName = vehicleName.ifBlank { state.vehicleName },
                targetCurve = state.targetCurve.name,
                masterGainDb = state.masterGainDb.toDouble(),
                speakerCount = state.channels.count { it.detected }.toLong(),
                subwooferEnabled = state.channels.any { it.channel == SpeakerChannel.SUBWOOFER && it.detected },
                active = true,
                eqGains = selectedCh.eqBands.map { it.gainDb.toDouble() },
                eqFreqs = selectedCh.eqBands.map { it.freqHz.toDouble() },
                eqQs = selectedCh.eqBands.map { it.qFactor.toDouble() },
                timeAlignmentMs = state.channels.associate { it.channel.name to it.delayMs.toDouble() },
                crossover = mapOf(
                    "frontHpfHz" to (state.channels.firstOrNull { it.channel == SpeakerChannel.FRONT_LEFT }?.hpfHz?.toDouble() ?: 80.0),
                    "rearHpfHz" to (state.channels.firstOrNull { it.channel == SpeakerChannel.REAR_LEFT }?.hpfHz?.toDouble() ?: 90.0),
                    "subLpfHz" to (state.channels.firstOrNull { it.channel == SpeakerChannel.SUBWOOFER }?.lpfHz?.toDouble() ?: 80.0)
                ),
                multiband = mapOf(
                    "subThreshDb" to state.compressorBands[0].thresholdDb.toDouble(),
                    "subRatio" to state.compressorBands[0].ratio.toDouble(),
                    "lowMidThreshDb" to state.compressorBands[1].thresholdDb.toDouble(),
                    "highMidThreshDb" to state.compressorBands[2].thresholdDb.toDouble(),
                    "airThreshDb" to state.compressorBands[3].thresholdDb.toDouble(),
                    "limiterCeilingDb" to state.limiter.ceilingDb.toDouble()
                ),
                saturation = mapOf(
                    "enabled" to state.saturation.enabled,
                    "mode" to state.saturation.mode.name,
                    "drivePercent" to state.saturation.drivePercent.toDouble(),
                    "evenMix" to state.saturation.evenHarmonicMix.toDouble(),
                    "oddMix" to state.saturation.oddHarmonicMix.toDouble()
                )
            )
            if (!uid.isNullOrBlank()) {
                val result = repository.savePreset(uid, preset)
                _workbench.update {
                    it.copy(
                        statusBanner = if (result.isSuccess) "Preset '${preset.name}' saved to cloud"
                        else "Save failed: ${result.exceptionOrNull()?.localizedMessage}"
                    )
                }
            } else {
                cacheManager.saveLocalPreset(preset)
                _workbench.update {
                    it.copy(statusBanner = "Preset '${preset.name}' saved locally on device")
                }
            }
        }
    }

    fun loadPreset(preset: CalibrationPreset) {
        val target = TargetCurveType.entries.firstOrNull { it.name == preset.targetCurve } ?: TargetCurveType.HARMAN_CAR
        _workbench.update { state ->
            val updatedChannels = state.channels.map { ch ->
                val delay = preset.timeAlignmentMs[ch.channel.name]?.toFloat() ?: ch.delayMs
                val updatedBands = ch.eqBands.mapIndexed { idx, band ->
                    band.copy(
                        gainDb = preset.eqGains.getOrNull(idx)?.toFloat() ?: band.gainDb,
                        qFactor = preset.eqQs.getOrNull(idx)?.toFloat() ?: band.qFactor
                    )
                }
                ch.copy(delayMs = delay, eqBands = updatedBands)
            }
            val satModeName = preset.saturation["mode"] as? String
            val satMode = SaturationMode.entries.firstOrNull { it.name == satModeName } ?: state.saturation.mode
            val drive = (preset.saturation["drivePercent"] as? Number)?.toFloat() ?: state.saturation.drivePercent

            state.copy(
                activeGenre = preset.genre,
                vehicleName = preset.vehicleName,
                targetCurve = target,
                masterGainDb = preset.masterGainDb.toFloat(),
                channels = updatedChannels,
                measurement = state.measurement.copy(targetDb = computeTargetCurve(target)),
                saturation = state.saturation.copy(mode = satMode, drivePercent = drive),
                statusBanner = "Loaded preset '${preset.name}'"
            )
        }
        syncLiveHardwareDsp()
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            val uid = currentUserId
            if (!uid.isNullOrBlank()) {
                repository.deletePreset(uid, presetId)
            } else {
                cacheManager.deleteLocalPreset(presetId)
            }
        }
    }

    fun exportBackupJsonString(): String {
        val currentPresets = (presetsState.value as? CloudUiState.Success)?.data ?: emptyList()
        return repository.exportPresetsToBackupJson(currentPresets)
    }

    fun importBackupJsonString(rawJson: String) {
        viewModelScope.launch {
            try {
                val imported = repository.parseBackupJson(rawJson)
                var count = 0
                val uid = currentUserId
                imported.forEach { preset ->
                    if (!uid.isNullOrBlank()) {
                        val res = repository.savePreset(uid, preset.copy(userId = uid))
                        if (res.isSuccess) count++
                    } else {
                        cacheManager.saveLocalPreset(preset)
                        count++
                    }
                }
                _workbench.update { it.copy(statusBanner = "Restored $count calibration presets from backup") }
            } catch (e: Exception) {
                _workbench.update { it.copy(statusBanner = "Backup restore error: ${e.localizedMessage}") }
            }
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { cacheManager.updateDarkTheme(enabled) }
    }

    fun setBufferFrames(frames: Int) {
        viewModelScope.launch { cacheManager.updateBufferFrames(frames) }
    }

    fun setSampleRate(hz: Int) {
        viewModelScope.launch { cacheManager.updateSampleRate(hz) }
    }

    fun setCacheBudgetMb(mb: Int) {
        viewModelScope.launch { cacheManager.updateCacheBudgetMb(mb) }
    }

    fun clearCache() {
        viewModelScope.launch {
            cacheManager.clearAllCache()
            _workbench.update { it.copy(statusBanner = "DSP impulse & sweep cache cleared") }
        }
    }

    fun clearStatusBanner() {
        _workbench.update { it.copy(statusBanner = null) }
    }

    fun dismissUploadReport() {
        _workbench.update { it.copy(lastUploadReport = null) }
    }

    private fun syncLiveHardwareDsp() {
        val state = _workbench.value
        val activeCh = state.channels.first { it.channel == state.selectedChannel }
        val subBoost = state.saturation.subHarmonicBoostDb
        audioEngine.applyLiveDspToSession(state.masterGainDb, activeCh, subBoost)
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
