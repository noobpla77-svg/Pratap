package com.example.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class DecodedAudioPcm(
    val left: FloatArray,
    val right: FloatArray,
    val sampleRate: Int,
    val durationMs: Long
)

object AudioCodecHelper {

    fun decodeToStereoFloatPcm(
        filePath: String,
        targetSampleRate: Int = 44100,
        onProgress: (Float) -> Unit = {}
    ): DecodedAudioPcm {
        val extractor = MediaExtractor()
        extractor.setDataSource(filePath)
        var audioTrackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val trackFormat = extractor.getTrackFormat(i)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                audioTrackIndex = i
                format = trackFormat
                break
            }
        }
        if (audioTrackIndex == -1 || format == null) {
            extractor.release()
            throw IllegalArgumentException("No supported audio track found in file.")
        }

        extractor.selectTrack(audioTrackIndex)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
            format.getLong(MediaFormat.KEY_DURATION)
        } else {
            0L
        }
        var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val leftSamples = ArrayList<Float>(sampleRate * 30)
        val rightSamples = ArrayList<Float>(sampleRate * 30)

        val bufferInfo = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inBuffer = codec.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(inBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            codec.queueInputBuffer(inIndex, 0, sampleSize, pts, 0)
                            if (durationUs > 0) {
                                onProgress((pts.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.99f))
                            }
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = codec.outputFormat
                        if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuffer = codec.getOutputBuffer(outIndex)
                        if (outBuffer != null && bufferInfo.size > 0) {
                            outBuffer.position(bufferInfo.offset)
                            outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val shorts = ShortArray(shortBuf.remaining())
                            shortBuf.get(shorts)

                            if (channelCount <= 1) {
                                for (s in shorts) {
                                    val v = s / 32768f
                                    leftSamples.add(v)
                                    rightSamples.add(v)
                                }
                            } else {
                                var idx = 0
                                while (idx + channelCount - 1 < shorts.size) {
                                    leftSamples.add(shorts[idx] / 32768f)
                                    rightSamples.add(shorts[idx + 1] / 32768f)
                                    idx += channelCount
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            codec.stop()
            codec.release()
            extractor.release()
        }

        val rawLeft = leftSamples.toFloatArray()
        val rawRight = rightSamples.toFloatArray()

        val (finalLeft, finalRight, finalRate) = if (sampleRate != targetSampleRate && rawLeft.isNotEmpty()) {
            resampleLinear(rawLeft, rawRight, sampleRate, targetSampleRate)
        } else {
            Triple(rawLeft, rawRight, sampleRate)
        }

        val computedDurationMs = if (finalRate > 0) {
            (finalLeft.size * 1000L) / finalRate
        } else {
            durationUs / 1000L
        }

        onProgress(1f)
        return DecodedAudioPcm(
            left = finalLeft,
            right = finalRight,
            sampleRate = finalRate,
            durationMs = computedDurationMs
        )
    }

    private fun resampleLinear(
        left: FloatArray,
        right: FloatArray,
        srcRate: Int,
        dstRate: Int
    ): Triple<FloatArray, FloatArray, Int> {
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = max(1, (left.size / ratio).toInt())
        val outL = FloatArray(outLen)
        val outR = FloatArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, left.size - 1)
            val idx1 = min(idx0 + 1, left.size - 1)
            val frac = (srcPos - idx0).toFloat()
            outL[i] = left[idx0] + (left[idx1] - left[idx0]) * frac
            outR[i] = right[idx0] + (right[idx1] - right[idx0]) * frac
        }
        return Triple(outL, outR, dstRate)
    }

    fun writeStereoWavFile(
        file: File,
        left: FloatArray,
        right: FloatArray,
        sampleRate: Int = 44100
    ) {
        val sampleCount = min(left.size, right.size)
        val dataBytes = sampleCount * 4L // 2 channels * 16-bit
        BufferedOutputStream(FileOutputStream(file), 32768).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt((36L + dataBytes).toInt())
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16) // PCM chunk size
            header.putShort(1) // PCM format
            header.putShort(2) // Stereo
            header.putInt(sampleRate)
            header.putInt(sampleRate * 4) // Byte rate
            header.putShort(4) // Block align
            header.putShort(16) // Bits per sample
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataBytes.toInt())
            out.write(header.array())

            val chunkSize = 4096
            val byteBuf = ByteBuffer.allocate(chunkSize * 4).order(ByteOrder.LITTLE_ENDIAN)
            var i = 0
            while (i < sampleCount) {
                byteBuf.clear()
                val end = min(i + chunkSize, sampleCount)
                for (j in i until end) {
                    val l = (left[j].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    val r = (right[j].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    byteBuf.putShort(l)
                    byteBuf.putShort(r)
                }
                out.write(byteBuf.array(), 0, (end - i) * 4)
                i = end
            }
        }
    }

    fun readWavToStereoShorts(file: File): Pair<Int, ShortArray> {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(44)
            raf.readFully(header)
            val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val sampleRate = bb.getInt(24)
            val dataSize = (file.length() - 44L).coerceAtLeast(0L).toInt()
            val bytes = ByteArray(dataSize)
            FileInputStream(file).use { fis ->
                fis.skip(44L)
                var offset = 0
                while (offset < dataSize) {
                    val read = fis.read(bytes, offset, dataSize - offset)
                    if (read <= 0) break
                    offset += read
                }
            }
            val shorts = ShortArray(dataSize / 2)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
            return sampleRate to shorts
        }
    }

    fun extractWaveformPeaks(filePath: String, bucketCount: Int = 64): List<Float> {
        return try {
            val file = File(filePath)
            // Fast byte-level energy scan for quick waveform visualization without decoding entire file into heap
            val length = file.length()
            if (length <= 0L) return List(bucketCount) { 0.35f }
            val peaks = FloatArray(bucketCount)
            val step = max(1L, length / bucketCount)
            val sampleWindow = ByteArray(512)
            RandomAccessFile(file, "r").use { raf ->
                for (b in 0 until bucketCount) {
                    val pos = min(length - 1, b * step)
                    raf.seek(pos)
                    val read = raf.read(sampleWindow)
                    var sum = 0f
                    if (read > 0) {
                        for (i in 0 until read) {
                            sum += abs((sampleWindow[i].toInt() and 0xFF) - 128) / 128f
                        }
                        peaks[b] = (sum / read).coerceIn(0.15f, 1f)
                    } else {
                        peaks[b] = 0.25f
                    }
                }
            }
            val maxPeak = peaks.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
            peaks.map { (it / maxPeak).coerceIn(0.18f, 1f) }
        } catch (_: Exception) {
            List(bucketCount) { 0.3f }
        }
    }
}
