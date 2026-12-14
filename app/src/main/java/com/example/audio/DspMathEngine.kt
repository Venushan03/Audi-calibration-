package com.example.audio

import com.example.model.ChannelCalibration
import com.example.model.CompressorBand
import com.example.model.CrossoverSlope
import com.example.model.EqBand
import com.example.model.FilterType
import com.example.model.HarmonicSaturationConfig
import com.example.model.RewMeasurementSnapshot
import com.example.model.SaturationMode
import com.example.model.TargetCurveType
import com.example.model.computeTargetCurve
import com.example.model.defaultRtaFrequencies
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object DspMathEngine {

    /**
     * Radix-2 Cooley-Tukey in-place FFT. [n] must be a power of 2.
     */
    fun computeFftBins(pcmSamples: ShortArray, sampleRateHz: Int): List<Float> {
        val n = 2048
        val real = DoubleArray(n)
        val imag = DoubleArray(n)
        val count = minOf(pcmSamples.size, n)
        for (i in 0 until count) {
            val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            real[i] = (pcmSamples[i] / 32768.0) * hann
        }

        // Bit-reversal permutation
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenReal = cos(ang)
            val wLenImag = sin(ang)
            var i = 0
            while (i < n) {
                var wReal = 1.0
                var wImag = 0.0
                for (k in 0 until len / 2) {
                    val uReal = real[i + k]
                    val uImag = imag[i + k]
                    val vReal = real[i + k + len / 2] * wReal - imag[i + k + len / 2] * wImag
                    val vImag = real[i + k + len / 2] * wImag + imag[i + k + len / 2] * wReal
                    real[i + k] = uReal + vReal
                    imag[i + k] = uImag + vImag
                    real[i + k + len / 2] = uReal - vReal
                    imag[i + k + len / 2] = uImag - vImag
                    val nextWReal = wReal * wLenReal - wImag * wLenImag
                    wImag = wReal * wLenImag + wImag * wLenReal
                    wReal = nextWReal
                }
                i += len
            }
            len = len shl 1
        }

        // Map FFT bins to 31 standard 1/3-octave ISO RTA center frequencies
        val rtaFreqs = defaultRtaFrequencies()
        val binHz = sampleRateHz.toDouble() / n.toDouble()
        return rtaFreqs.map { centerHz ->
            val lowHz = centerHz / 1.122
            val highHz = centerHz * 1.122
            val lowBin = (lowHz / binHz).toInt().coerceIn(1, n / 2 - 1)
            val highBin = (highHz / binHz).toInt().coerceIn(lowBin, n / 2 - 1)
            var sumPower = 0.0
            for (b in lowBin..highBin) {
                val mag = sqrt(real[b] * real[b] + imag[b] * imag[b]) / (n / 2.0)
                sumPower += mag * mag
            }
            val rms = sqrt(sumPower / (highBin - lowBin + 1).coerceAtLeast(1))
            val dbFs = (20.0 * log10(rms.coerceAtLeast(1e-6))).toFloat()
            // Shift dBFS to calibrated SPL-relative display range (~25..105 dB)
            (dbFs + 108f).coerceIn(22f, 108f)
        }
    }

    /**
     * Computes frequency response (dB) of a 10-band biquad EQ + crossover at 31 RTA points.
     */
    fun computeChannelTransferDb(
        channel: ChannelCalibration,
        freqsHz: List<Float> = defaultRtaFrequencies(),
        sampleRateHz: Float = 48000f
    ): List<Float> {
        return freqsHz.map { f ->
            var totalDb = channel.gainDb
            for (band in channel.eqBands) {
                if (band.enabled && abs(band.gainDb) > 0.02f) {
                    totalDb += evaluateBiquadMagnitudeDb(band, f, sampleRateHz)
                }
            }
            // High-pass crossover rolloff
            if (channel.hpfHz > 22f && f < channel.hpfHz * 2.5f) {
                val ratio = (channel.hpfHz / f).coerceAtLeast(0.01f)
                if (ratio > 1f) {
                    val octaves = (ln(ratio.toDouble()) / ln(2.0)).toFloat()
                    totalDb -= octaves * channel.slope.dbPerOct
                } else {
                    // Butterworth/LR -3/-6dB knee
                    val knee = 1.0 / (1.0 + (channel.hpfHz / f).toDouble().pow(channel.slope.dbPerOct / 3.0))
                    totalDb += (10.0 * log10(knee.coerceAtLeast(1e-5))).toFloat()
                }
            }
            // Low-pass crossover rolloff
            if (channel.lpfHz < 19500f && f > channel.lpfHz * 0.4f) {
                val knee = 1.0 / (1.0 + (f / channel.lpfHz).toDouble().pow(channel.slope.dbPerOct / 3.0))
                totalDb += (10.0 * log10(knee.coerceAtLeast(1e-5))).toFloat()
            }
            totalDb.coerceIn(-36f, 24f)
        }
    }

    private fun evaluateBiquadMagnitudeDb(band: EqBand, freqHz: Float, fs: Float): Float {
        val f0 = band.freqHz.coerceIn(20f, fs * 0.45f)
        val w0 = 2.0 * PI * f0 / fs
        val w = 2.0 * PI * freqHz.coerceIn(15f, fs * 0.48f) / fs
        val a = 10.0.pow(band.gainDb / 40.0)
        val q = band.qFactor.coerceIn(0.3f, 12f).toDouble()
        val alpha = sin(w0) / (2.0 * q)
        val cosW0 = cos(w0)

        val b0: Double
        val b1: Double
        val b2: Double
        val a0: Double
        val a1: Double
        val a2: Double

        when (band.filterType) {
            FilterType.PEAK -> {
                b0 = 1.0 + alpha * a
                b1 = -2.0 * cosW0
                b2 = 1.0 - alpha * a
                a0 = 1.0 + alpha / a
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha / a
            }
            FilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            FilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
        }

        val cosW = cos(w)
        val sinW = sin(w)
        val cos2W = cos(2.0 * w)
        val sin2W = sin(2.0 * w)

        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)
        val denRe = a0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)

        val magSq = (numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-12)
        return (10.0 * log10(magSq.coerceAtLeast(1e-9))).toFloat()
    }

    /**
     * REW-style Auto-EQ Curve Generator: compares measured cabin response against target curve
     * and calculates regularized inverse parametric EQ corrections.
     */
    fun generateAutoEqBands(
        currentBands: List<EqBand>,
        measurement: RewMeasurementSnapshot,
        targetCurve: TargetCurveType
    ): List<EqBand> {
        val target = computeTargetCurve(targetCurve)
        val freqs = measurement.freqsHz
        val measured = measurement.measuredDb
        if (freqs.isEmpty() || measured.isEmpty()) return currentBands

        return currentBands.map { band ->
            // Find nearest measured bin
            val idx = freqs.indices.minByOrNull { abs(freqs[it] - band.freqHz) } ?: 0
            val delta = target[idx] - measured[idx]
            // Regularize: avoid aggressive deep-null boosting > +6 dB, allow surgical cuts down to -10 dB
            val clampedGain = when {
                delta > 0f -> (delta * 0.72f).coerceIn(0f, 6.0f)
                else -> (delta * 0.88f).coerceIn(-10.0f, 0f)
            }
            val adaptiveQ = when {
                clampedGain < -4.5f -> 2.4f // narrow surgical cut for cabin modal peaks
                abs(clampedGain) < 1.5f -> 1.1f
                else -> 1.5f
            }
            val roundedGain = ((clampedGain * 10f).toInt()) / 10f
            band.copy(gainDb = roundedGain, qFactor = adaptiveQ, enabled = true)
        }
    }

    /**
     * Computes live Gain Reduction (dB) per compressor band from RTA input energy.
     */
    fun updateCompressorTelemetry(
        bands: List<CompressorBand>,
        rtaSplDb: List<Float>,
        freqs: List<Float>
    ): List<CompressorBand> {
        return bands.map { band ->
            if (band.bypassed) {
                band.copy(gainReductionDb = 0f)
            } else {
                val matchingIndices = freqs.indices.filter { freqs[it] in band.lowHz..band.highHz }
                val avgSpl = if (matchingIndices.isNotEmpty()) {
                    matchingIndices.map { rtaSplDb[it] }.average().toFloat()
                } else 68f
                // Convert SPL-relative (~50..95) to dBFS-relative (~-45..0)
                val inputDbfs = (avgSpl - 88f).coerceIn(-48f, 0f)
                val over = (inputDbfs - band.thresholdDb).coerceAtLeast(0f)
                val gr = if (over > 0f) over * (1f - 1f / band.ratio.coerceAtLeast(1f)) else 0f
                band.copy(gainReductionDb = gr.coerceIn(0f, 18f))
            }
        }
    }

    /**
     * Computes 2nd, 3rd, 4th, 5th harmonic relative levels (0..1f) for saturation visualizer.
     */
    fun computeHarmonicProfile(config: HarmonicSaturationConfig): List<Float> {
        if (!config.enabled) return listOf(1f, 0f, 0f, 0f, 0f)
        val drive = (config.drivePercent / 100f).coerceIn(0f, 1f)
        val wet = (config.wetDryPercent / 100f).coerceIn(0f, 1f)
        val even = (config.evenHarmonicMix / 100f) * drive * wet
        val odd = (config.oddHarmonicMix / 100f) * drive * wet
        val modeBoost = when (config.mode) {
            SaturationMode.TAPE_WARMTH -> 1.0f
            SaturationMode.TRIODE_TUBE -> 1.2f
            SaturationMode.TRANSISTOR_PUNCH -> 1.15f
            SaturationMode.SUB_HARMONIC -> 1.25f
        }
        return listOf(
            1.0f, // Fundamental
            (even * 0.72f * modeBoost).coerceIn(0f, 0.92f), // 2nd
            (odd * 0.64f * modeBoost).coerceIn(0f, 0.85f),  // 3rd
            (even * 0.28f * modeBoost).coerceIn(0f, 0.55f), // 4th
            (odd * 0.22f * modeBoost).coerceIn(0f, 0.45f)   // 5th
        )
    }

    /**
     * Generates REW/MiniDSP compatible car DSP export payload for upload/flash.
     */
    fun buildHeadUnitUploadPayload(
        deviceName: String,
        channels: List<ChannelCalibration>,
        compressor: List<CompressorBand>,
        saturation: HarmonicSaturationConfig
    ): String = buildString {
        appendLine("# ApexTune DSP Car Calibration Package")
        appendLine("# Target Device: $deviceName")
        appendLine("# Format: REW Generic Biquad + Time Alignment + Dynamics")
        appendLine()
        channels.filter { it.detected }.forEach { ch ->
            appendLine("[CHANNEL ${ch.channel.shortLabel} - ${ch.channel.displayName}]")
            appendLine("Gain_dB=${ch.gainDb} Delay_ms=${ch.delayMs} Dist_cm=${ch.distanceCm} Polarity=${if (ch.phaseInverted) 180 else 0}")
            appendLine("HPF=${ch.hpfHz}Hz LPF=${ch.lpfHz}Hz Slope=${ch.slope.label}")
            ch.eqBands.filter { it.enabled && abs(it.gainDb) > 0.05f }.forEach { b ->
                appendLine("Filter ${b.index + 1}: ON ${b.filterType.label} Fc ${b.freqHz} Hz Gain ${b.gainDb} dB Q ${b.qFactor}")
            }
            appendLine()
        }
        appendLine("[MULTIBAND_COMPRESSOR]")
        compressor.forEach { c ->
            appendLine("${c.name} (${c.rangeLabel}): Thresh=${c.thresholdDb}dB Ratio=${c.ratio}:1 Atk=${c.attackMs}ms Rel=${c.releaseMs}ms Makeup=${c.makeupDb}dB")
        }
        appendLine()
        appendLine("[HARMONIC_SATURATION]")
        appendLine("Enabled=${saturation.enabled} Mode=${saturation.mode.name} Drive=${saturation.drivePercent}% Even=${saturation.evenHarmonicMix}% Odd=${saturation.oddHarmonicMix}%")
    }

    /**
     * Autocorrelation fundamental frequency detector for 75Hz-750Hz vocal range.
     */
    fun estimateVocalPitchHz(pcmSamples: ShortArray, sampleRateHz: Int): Float {
        if (pcmSamples.size < 512) return 0f
        var rmsSum = 0.0
        val count = minOf(pcmSamples.size, 1024)
        for (i in 0 until count) {
            val s = pcmSamples[i] / 32768.0
            rmsSum += s * s
        }
        val rms = sqrt(rmsSum / count)
        if (rms < 0.015) return 0f

        val minLag = (sampleRateHz / 750).coerceAtLeast(16)
        val maxLag = (sampleRateHz / 75).coerceAtMost(count / 2)
        var bestLag = 0
        var bestCorr = 0.0
        for (lag in minLag..maxLag) {
            var corr = 0.0
            for (i in 0 until (count - lag)) {
                corr += (pcmSamples[i] / 32768.0) * (pcmSamples[i + lag] / 32768.0)
            }
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        return if (bestLag > 0) (sampleRateHz.toFloat() / bestLag).coerceIn(75f, 750f) else 0f
    }

    /**
     * Quantizes an incoming pitch frequency to the nearest allowed musical note in [scale] anchored at [key].
     */
    fun quantizePitchToScale(
        freqHz: Float,
        key: com.example.model.MusicalNote,
        scale: com.example.model.VocalScale,
        flexTunePercent: Float
    ): Pair<Float, String> {
        if (freqHz <= 20f) return 0f to "--"
        val midiFloat = 69.0 + 12.0 * (ln(freqHz / 440.0) / ln(2.0))
        val nearestInt = kotlin.math.round(midiFloat).toInt()

        var bestMidi = nearestInt
        var minSemitoneDist = 999.0
        for (candidate in (nearestInt - 6)..(nearestInt + 6)) {
            val relSemitone = ((candidate % 12) + 12 - key.semitone) % 12
            if (relSemitone in scale.intervals) {
                val dist = abs(midiFloat - candidate)
                if (dist < minSemitoneDist) {
                    minSemitoneDist = dist
                    bestMidi = candidate
                }
            }
        }

        val correctionStrength = (1f - (flexTunePercent / 180f)).coerceIn(0.35f, 1.0f)
        val targetMidi = midiFloat + (bestMidi - midiFloat) * correctionStrength
        val outHz = (440.0 * 2.0.pow((targetMidi - 69.0) / 12.0)).toFloat()

        val noteNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        val noteName = noteNames[((bestMidi % 12) + 12) % 12]
        val octave = (bestMidi / 12) - 1
        val centsOff = kotlin.math.round((midiFloat - bestMidi) * 100.0).toInt()
        val centsSign = if (centsOff >= 0) "+$centsOff" else "$centsOff"
        return outHz to "$noteName$octave ($centsSign c)"
    }
}
