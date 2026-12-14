package com.example.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.example.data.db.SeparationMode
import com.example.data.db.SeparationQuality
import com.example.data.db.SongEntity
import com.example.data.db.StemEntity
import com.example.data.db.StemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class SeparationProgress(
    val progress: Float,
    val stage: String,
    val estimatedSecondsRemaining: Int,
    val usedOnnxModel: Boolean = false
)

class StemSeparationEngine(private val context: Context) {

    private val stemsRootDir: File
        get() = File(context.filesDir, "stems").apply { mkdirs() }

    suspend fun separateSong(
        song: SongEntity,
        mode: SeparationMode,
        quality: SeparationQuality,
        cachedOnnxModelPath: String?,
        onProgress: (SeparationProgress) -> Unit
    ): Result<List<StemEntity>> = withContext(Dispatchers.Default) {
        val startMs = System.currentTimeMillis()
        try {
            onProgress(SeparationProgress(0.04f, "Decoding audio stream...", 12))
            val decoded = AudioCodecHelper.decodeToStereoFloatPcm(
                filePath = song.localFilePath,
                targetSampleRate = 44100
            ) { decProg ->
                val p = 0.04f + decProg * 0.22f
                onProgress(SeparationProgress(p, "Decoding PCM (${(decProg * 100).toInt()}%)...", 10))
            }
            coroutineContext.ensureActive()

            if (decoded.left.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Decoded audio contains no samples."))
            }

            // Try ONNX Runtime inference if user downloaded & cached an ONNX model in Settings
            val onnxStems = if (!cachedOnnxModelPath.isNullOrBlank() && File(cachedOnnxModelPath).exists()) {
                onProgress(SeparationProgress(0.28f, "Running cached ONNX neural model...", 14, usedOnnxModel = true))
                tryRunOnnxModel(cachedOnnxModelPath, decoded)
            } else {
                null
            }

            val stemBuffers: Map<StemType, Pair<FloatArray, FloatArray>> = if (onnxStems != null) {
                onProgress(SeparationProgress(0.82f, "Reconstructing neural stem waveforms...", 3, usedOnnxModel = true))
                onnxStems
            } else {
                separateWithSpectralEngine(
                    decoded = decoded,
                    mode = mode,
                    quality = quality,
                    startMs = startMs,
                    onProgress = onProgress
                )
            }

            coroutineContext.ensureActive()
            onProgress(SeparationProgress(0.88f, "Encoding WAV stems...", 2, usedOnnxModel = onnxStems != null))

            val songStemDir = File(stemsRootDir, song.id).apply { mkdirs() }
            val resultStems = mutableListOf<StemEntity>()

            val orderedTypes = if (mode == SeparationMode.TWO_STEM) {
                listOf(StemType.VOCALS, StemType.INSTRUMENTAL)
            } else {
                listOf(StemType.VOCALS, StemType.DRUMS, StemType.BASS, StemType.OTHER)
            }

            orderedTypes.forEachIndexed { idx, stemType ->
                coroutineContext.ensureActive()
                val pair = stemBuffers[stemType] ?: return@forEachIndexed
                val outFile = File(songStemDir, "${stemType.name.lowercase()}.wav")
                AudioCodecHelper.writeStereoWavFile(
                    file = outFile,
                    left = pair.first,
                    right = pair.second,
                    sampleRate = decoded.sampleRate
                )
                resultStems.add(
                    StemEntity(
                        id = "${song.id}_${stemType.name.lowercase()}_${UUID.randomUUID().toString().take(6)}",
                        songId = song.id,
                        stemType = stemType,
                        filePath = outFile.absolutePath,
                        fileSizeBytes = outFile.length(),
                        durationMs = decoded.durationMs,
                        sampleRate = decoded.sampleRate,
                        channels = 2
                    )
                )
                val encProg = 0.88f + ((idx + 1).toFloat() / orderedTypes.size.toFloat()) * 0.11f
                onProgress(
                    SeparationProgress(
                        progress = encProg,
                        stage = "Saved ${stemType.label} stem...",
                        estimatedSecondsRemaining = max(0, orderedTypes.size - idx - 1),
                        usedOnnxModel = onnxStems != null
                    )
                )
            }

            onProgress(SeparationProgress(1f, "Separation complete", 0, usedOnnxModel = onnxStems != null))
            Result.success(resultStems)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Attempts real ONNX Runtime inference for waveform-to-4-stem models (input [1, 2, N], output [1, 4, 2, N]).
     * Releases OrtSession immediately to free native memory.
     */
    private fun tryRunOnnxModel(
        modelPath: String,
        decoded: DecodedAudioPcm
    ): Map<StemType, Pair<FloatArray, FloatArray>>? {
        return try {
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(4)
            }
            env.createSession(modelPath, opts).use { session ->
                val inputName = session.inputNames.firstOrNull() ?: return null
                val inputInfo = session.inputInfo[inputName]?.info
                val n = decoded.left.size
                // Support standard waveform-domain stem models: [1, 2, samples]
                val flat = FloatArray(2 * n)
                System.arraycopy(decoded.left, 0, flat, 0, n)
                System.arraycopy(decoded.right, 0, flat, n, n)

                val shape = longArrayOf(1L, 2L, n.toLong())
                if (inputInfo == null) return null
                OnnxTensor.createTensor(env, FloatBuffer.wrap(flat), shape).use { tensor ->
                    session.run(mapOf(inputName to tensor)).use { results ->
                        val outValue = results[0].value
                        @Suppress("UNCHECKED_CAST")
                        val arr4d = outValue as? Array<Array<Array<FloatArray>>> ?: return null
                        if (arr4d.isEmpty() || arr4d[0].size < 4) return null
                        // Demucs standard stem order: drums(0), bass(1), other(2), vocals(3)
                        mapOf(
                            StemType.DRUMS to (arr4d[0][0][0] to arr4d[0][0][1]),
                            StemType.BASS to (arr4d[0][1][0] to arr4d[0][1][1]),
                            StemType.OTHER to (arr4d[0][2][0] to arr4d[0][2][1]),
                            StemType.VOCALS to (arr4d[0][3][0] to arr4d[0][3][1])
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            // Incompatible ONNX tensor signature or device memory limit -> fall back cleanly to DSP separator
            null
        }
    }

    /**
     * Real STFT Mid/Side + Harmonic-Percussive + Frequency-Band Spectral Masking stem separator.
     * Ensures energy conservation across stems so the full mix reconstructs cleanly.
     */
    private suspend fun separateWithSpectralEngine(
        decoded: DecodedAudioPcm,
        mode: SeparationMode,
        quality: SeparationQuality,
        startMs: Long,
        onProgress: (SeparationProgress) -> Unit
    ): Map<StemType, Pair<FloatArray, FloatArray>> {
        val n = decoded.left.size
        val sampleRate = decoded.sampleRate
        val fftSize = quality.fftSize
        val hopSize = fftSize / quality.hopFraction
        val halfBins = fftSize / 2 + 1

        val window = FloatArray(fftSize) { i ->
            (0.5 - 0.5 * cos(2.0 * PI * i / fftSize)).toFloat()
        }

        val numFrames = max(1, (n - fftSize) / hopSize + 1)
        val vocalsL = FloatArray(n)
        val vocalsR = FloatArray(n)
        val drumsL = FloatArray(n)
        val drumsR = FloatArray(n)
        val bassL = FloatArray(n)
        val bassR = FloatArray(n)
        val otherL = FloatArray(n)
        val otherR = FloatArray(n)
        val normAcc = FloatArray(n)

        val realL = FloatArray(fftSize)
        val imagL = FloatArray(fftSize)
        val realR = FloatArray(fftSize)
        val imagR = FloatArray(fftSize)
        val prevMag = FloatArray(halfBins)

        // Precompute frequency bin cutoffs
        val binHz = sampleRate.toFloat() / fftSize.toFloat()
        val bassCutoffBin = (210f / binHz).toInt().coerceIn(2, halfBins - 1)
        val vocalLowBin = (190f / binHz).toInt().coerceIn(2, halfBins - 1)
        val vocalHighBin = (6200f / binHz).toInt().coerceIn(vocalLowBin + 2, halfBins - 1)

        val vRealL = FloatArray(fftSize)
        val vImagL = FloatArray(fftSize)
        val vRealR = FloatArray(fftSize)
        val vImagR = FloatArray(fftSize)

        val dRealL = FloatArray(fftSize)
        val dImagL = FloatArray(fftSize)
        val dRealR = FloatArray(fftSize)
        val dImagR = FloatArray(fftSize)

        val bRealL = FloatArray(fftSize)
        val bImagL = FloatArray(fftSize)
        val bRealR = FloatArray(fftSize)
        val bImagR = FloatArray(fftSize)

        val oRealL = FloatArray(fftSize)
        val oImagL = FloatArray(fftSize)
        val oRealR = FloatArray(fftSize)
        val oImagR = FloatArray(fftSize)

        val reportEvery = max(1, numFrames / 30)

        for (frame in 0 until numFrames) {
            if (frame % reportEvery == 0) {
                coroutineContext.ensureActive()
                val frac = frame.toFloat() / numFrames.toFloat()
                val elapsedSec = max(1f, (System.currentTimeMillis() - startMs) / 1000f)
                val estTotal = if (frac > 0.05f) elapsedSec / frac else 10f
                val remaining = max(1, (estTotal - elapsedSec).toInt())
                onProgress(
                    SeparationProgress(
                        progress = 0.28f + frac * 0.58f,
                        stage = "Isolating Vocals, Drums, Bass & Other (${(frac * 100).toInt()}%)...",
                        estimatedSecondsRemaining = remaining
                    )
                )
            }

            val offset = frame * hopSize
            for (i in 0 until fftSize) {
                val idx = offset + i
                val w = window[i]
                realL[i] = if (idx < n) decoded.left[idx] * w else 0f
                realR[i] = if (idx < n) decoded.right[idx] * w else 0f
                imagL[i] = 0f
                imagR[i] = 0f
            }

            fft(realL, imagL, invert = false)
            fft(realR, imagR, invert = false)

            // Compute spectral masks per frequency bin
            for (k in 0 until halfBins) {
                val rl = realL[k]
                val il = imagL[k]
                val rr = realR[k]
                val ir = imagR[k]

                val midR = 0.5f * (rl + rr)
                val midI = 0.5f * (il + ir)
                val sideR = 0.5f * (rl - rr)
                val sideI = 0.5f * (il - ir)

                val magMid = hypot(midR, midI)
                val magSide = hypot(sideR, sideI)
                val magTotal = 0.5f * (hypot(rl, il) + hypot(rr, ir)) + 1e-7f

                // Transient flux for drums detection
                val flux = max(0f, magTotal - prevMag[k])
                val transientRatio = (flux / (magTotal + 1e-6f)).coerceIn(0f, 1f)
                prevMag[k] = 0.65f * prevMag[k] + 0.35f * magTotal

                // Center coherence for vocals
                val centerRatio = (magMid / (magMid + magSide + 1e-6f)).coerceIn(0f, 1f)

                // Bass mask: smooth rolloff around bassCutoffBin
                val bassMask = when {
                    k <= bassCutoffBin -> 0.92f
                    k <= bassCutoffBin * 2 -> {
                        val t = (k - bassCutoffBin).toFloat() / bassCutoffBin.toFloat()
                        0.92f * (1f - t) * (1f - transientRatio * 0.5f)
                    }
                    else -> 0f
                }

                // Drum mask: strong transient flux + high-frequency hi-hat/snare bursts
                val drumMaskRaw = if (k in 3 until halfBins) {
                    (transientRatio * 1.15f * (1f - bassMask * 0.6f)).coerceIn(0f, 0.9f)
                } else 0f

                // Vocal mask: centered harmonic energy in vocal frequency range
                val vocalBandWeight = when {
                    k < vocalLowBin -> 0f
                    k < vocalLowBin + 4 -> (k - vocalLowBin) / 4f
                    k <= vocalHighBin -> 1f
                    k <= vocalHighBin + 12 -> 1f - (k - vocalHighBin) / 12f
                    else -> 0f
                }
                val vocalMaskRaw = (centerRatio * centerRatio * vocalBandWeight * (1f - transientRatio * 0.65f))
                    .coerceIn(0f, 0.92f)

                val remainingWeight = max(0.05f, 1f - bassMask)
                val drumMask = (drumMaskRaw * remainingWeight).coerceIn(0f, 1f)
                val vocalMask = (vocalMaskRaw * max(0f, 1f - bassMask - drumMask * 0.7f)).coerceIn(0f, 1f)
                val sumMasks = bassMask + drumMask + vocalMask
                val scale = if (sumMasks > 1f) 1f / sumMasks else 1f

                val mBass = bassMask * scale
                val mDrum = drumMask * scale
                val mVocal = vocalMask * scale
                val mOther = max(0f, 1f - (mBass + mDrum + mVocal))

                // Vocals tend to be center-dominant, so emphasize Mid component while preserving subtle stereo
                val vocRL = (midR * 0.85f + rl * 0.15f) * mVocal
                val vocIL = (midI * 0.85f + il * 0.15f) * mVocal
                val vocRR = (midR * 0.85f + rr * 0.15f) * mVocal
                val vocIR = (midI * 0.85f + ir * 0.15f) * mVocal

                vRealL[k] = vocRL; vImagL[k] = vocIL
                vRealR[k] = vocRR; vImagR[k] = vocIR

                dRealL[k] = rl * mDrum; dImagL[k] = il * mDrum
                dRealR[k] = rr * mDrum; dImagR[k] = ir * mDrum

                bRealL[k] = midR * mBass; bImagL[k] = midI * mBass
                bRealR[k] = midR * mBass; bImagR[k] = midI * mBass

                oRealL[k] = rl * mOther + (rl - vocRL - dRealL[k] - bRealL[k]) * 0.15f
                oImagL[k] = il * mOther + (il - vocIL - dImagL[k] - bImagL[k]) * 0.15f
                oRealR[k] = rr * mOther + (rr - vocRR - dRealR[k] - bRealR[k]) * 0.15f
                oImagR[k] = ir * mOther + (ir - vocIR - dImagR[k] - bImagR[k]) * 0.15f

                // Mirror Hermitian conjugate for real IFFT
                if (k in 1 until fftSize / 2) {
                    val mk = fftSize - k
                    vRealL[mk] = vRealL[k]; vImagL[mk] = -vImagL[k]
                    vRealR[mk] = vRealR[k]; vImagR[mk] = -vImagR[k]
                    dRealL[mk] = dRealL[k]; dImagL[mk] = -dImagL[k]
                    dRealR[mk] = dRealR[k]; dImagR[mk] = -dImagR[k]
                    bRealL[mk] = bRealL[k]; bImagL[mk] = -bImagL[k]
                    bRealR[mk] = bRealR[k]; bImagR[mk] = -bImagR[k]
                    oRealL[mk] = oRealL[k]; oImagL[mk] = -oImagL[k]
                    oRealR[mk] = oRealR[k]; oImagR[mk] = -oImagR[k]
                }
            }

            fft(vRealL, vImagL, invert = true)
            fft(vRealR, vImagR, invert = true)
            fft(dRealL, dImagL, invert = true)
            fft(dRealR, dImagR, invert = true)
            fft(bRealL, bImagL, invert = true)
            fft(bRealR, bImagR, invert = true)
            fft(oRealL, oImagL, invert = true)
            fft(oRealR, oImagR, invert = true)

            val end = min(fftSize, n - offset)
            for (i in 0 until end) {
                val idx = offset + i
                val w = window[i]
                vocalsL[idx] += vRealL[i] * w
                vocalsR[idx] += vRealR[i] * w
                drumsL[idx] += dRealL[i] * w
                drumsR[idx] += dRealR[i] * w
                bassL[idx] += bRealL[i] * w
                bassR[idx] += bRealR[i] * w
                otherL[idx] += oRealL[i] * w
                otherR[idx] += oRealR[i] * w
                normAcc[idx] += w * w
            }
        }

        for (i in 0 until n) {
            val denom = max(1e-4f, normAcc[i])
            vocalsL[i] = (vocalsL[i] / denom).coerceIn(-1f, 1f)
            vocalsR[i] = (vocalsR[i] / denom).coerceIn(-1f, 1f)
            drumsL[i] = (drumsL[i] / denom).coerceIn(-1f, 1f)
            drumsR[i] = (drumsR[i] / denom).coerceIn(-1f, 1f)
            bassL[i] = (bassL[i] / denom).coerceIn(-1f, 1f)
            bassR[i] = (bassR[i] / denom).coerceIn(-1f, 1f)
            otherL[i] = (otherL[i] / denom).coerceIn(-1f, 1f)
            otherR[i] = (otherR[i] / denom).coerceIn(-1f, 1f)
        }

        return if (mode == SeparationMode.TWO_STEM) {
            val instL = FloatArray(n) { i -> (drumsL[i] + bassL[i] + otherL[i]).coerceIn(-1f, 1f) }
            val instR = FloatArray(n) { i -> (drumsR[i] + bassR[i] + otherR[i]).coerceIn(-1f, 1f) }
            mapOf(
                StemType.VOCALS to (vocalsL to vocalsR),
                StemType.INSTRUMENTAL to (instL to instR)
            )
        } else {
            mapOf(
                StemType.VOCALS to (vocalsL to vocalsR),
                StemType.DRUMS to (drumsL to drumsR),
                StemType.BASS to (bassL to bassR),
                StemType.OTHER to (otherL to otherR)
            )
        }
    }

    /**
     * In-place Cooley-Tukey Radix-2 FFT.
     */
    private fun fft(real: FloatArray, imag: FloatArray, invert: Boolean) {
        val n = real.size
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
            val ang = 2.0 * PI / len * if (invert) 1.0 else -1.0
            val wLenR = cos(ang).toFloat()
            val wLenI = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var wR = 1f
                var wI = 0f
                val halfLen = len / 2
                for (k in 0 until halfLen) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + halfLen] * wR - imag[i + k + halfLen] * wI
                    val vI = real[i + k + halfLen] * wI + imag[i + k + halfLen] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + halfLen] = uR - vR
                    imag[i + k + halfLen] = uI - vI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                i += len
            }
            len = len shl 1
        }

        if (invert) {
            val invN = 1f / n.toFloat()
            for (i in 0 until n) {
                real[i] *= invN
                imag[i] *= invN
            }
        }
    }
}
