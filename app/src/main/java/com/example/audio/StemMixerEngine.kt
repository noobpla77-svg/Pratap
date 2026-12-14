package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.db.SongEntity
import com.example.data.db.StemEntity
import com.example.data.db.StemType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.min

data class StemChannelState(
    val stem: StemEntity,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val isSoloed: Boolean = false,
    val level: Float = 0f
)

enum class MixerPreset {
    CUSTOM, FULL_MIX, KARAOKE, ACAPELLA
}

data class StemMixerUiState(
    val song: SongEntity? = null,
    val channels: List<StemChannelState> = emptyList(),
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val activePreset: MixerPreset = MixerPreset.FULL_MIX
)

class StemMixerEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    private var audioTrack: AudioTrack? = null

    private var pcmBuffers: List<ShortArray> = emptyList()
    private var sampleRate: Int = 44100
    private var totalFrames: Int = 0
    @Volatile
    private var currentFrame: Int = 0

    private val _state = MutableStateFlow(StemMixerUiState())
    val state: StateFlow<StemMixerUiState> = _state.asStateFlow()

    suspend fun loadStems(song: SongEntity, stems: List<StemEntity>) {
        stop()
        _state.value = StemMixerUiState(song = song, isLoading = true, durationMs = song.durationMs)
        val loaded = withContext(Dispatchers.IO) {
            val buffers = mutableListOf<ShortArray>()
            var rate = 44100
            var minShorts = Int.MAX_VALUE
            stems.forEach { stem ->
                val f = File(stem.filePath)
                if (f.exists()) {
                    val (sr, shorts) = AudioCodecHelper.readWavToStereoShorts(f)
                    rate = sr
                    buffers.add(shorts)
                    minShorts = min(minShorts, shorts.size)
                }
            }
            Triple(rate, buffers, if (minShorts == Int.MAX_VALUE) 0 else minShorts / 2)
        }

        sampleRate = loaded.first
        pcmBuffers = loaded.second
        totalFrames = loaded.third
        currentFrame = 0

        val channels = stems.take(pcmBuffers.size).map { StemChannelState(stem = it) }
        val durationMs = if (sampleRate > 0) (totalFrames * 1000L) / sampleRate else song.durationMs

        _state.value = StemMixerUiState(
            song = song,
            channels = channels,
            isLoading = false,
            isPlaying = false,
            positionMs = 0L,
            durationMs = durationMs,
            activePreset = MixerPreset.FULL_MIX
        )
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        if (pcmBuffers.isEmpty() || totalFrames <= 0) return
        if (_state.value.isPlaying) return
        if (currentFrame >= totalFrames - 1) {
            currentFrame = 0
        }

        _state.update { it.copy(isPlaying = true) }
        playJob = scope.launch {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack = track
            track.play()

            val chunkFrames = 1024
            val mixOut = ShortArray(chunkFrames * 2)

            try {
                while (isActive && currentFrame < totalFrames) {
                    val framesLeft = min(chunkFrames, totalFrames - currentFrame)
                    val snapshot = _state.value.channels
                    val anySolo = snapshot.any { it.isSoloed }
                    val gains = FloatArray(snapshot.size) { idx ->
                        val ch = snapshot[idx]
                        when {
                            ch.isMuted -> 0f
                            anySolo && !ch.isSoloed -> 0f
                            else -> ch.volume
                        }
                    }

                    val channelPeaks = FloatArray(snapshot.size)
                    val startShortIdx = currentFrame * 2

                    for (f in 0 until framesLeft) {
                        val sIdx = startShortIdx + f * 2
                        var sumL = 0f
                        var sumR = 0f
                        for (c in pcmBuffers.indices) {
                            val g = gains[c]
                            if (g > 0.001f) {
                                val buf = pcmBuffers[c]
                                val l = buf[sIdx] * g
                                val r = buf[sIdx + 1] * g
                                sumL += l
                                sumR += r
                                val peak = maxOf(abs(l), abs(r)) / 32768f
                                if (peak > channelPeaks[c]) channelPeaks[c] = peak
                            }
                        }
                        mixOut[f * 2] = sumL.coerceIn(-32768f, 32767f).toInt().toShort()
                        mixOut[f * 2 + 1] = sumR.coerceIn(-32768f, 32767f).toInt().toShort()
                    }

                    track.write(mixOut, 0, framesLeft * 2)
                    currentFrame += framesLeft

                    val posMs = if (sampleRate > 0) (currentFrame * 1000L) / sampleRate else 0L
                    _state.update { current ->
                        current.copy(
                            positionMs = posMs,
                            channels = current.channels.mapIndexed { i, ch ->
                                val target = channelPeaks.getOrElse(i) { 0f }.coerceIn(0f, 1f)
                                ch.copy(level = ch.level * 0.45f + target * 0.55f)
                            }
                        )
                    }
                }
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
                audioTrack = null
                if (currentFrame >= totalFrames) {
                    currentFrame = 0
                }
                _state.update { current ->
                    current.copy(
                        isPlaying = false,
                        positionMs = if (sampleRate > 0) (currentFrame * 1000L) / sampleRate else 0L,
                        channels = current.channels.map { it.copy(level = 0f) }
                    )
                }
            }
        }
    }

    fun pause() {
        playJob?.cancel()
        playJob = null
        _state.update { current ->
            current.copy(
                isPlaying = false,
                channels = current.channels.map { it.copy(level = 0f) }
            )
        }
    }

    fun stop() {
        pause()
        currentFrame = 0
        _state.update { it.copy(positionMs = 0L) }
    }

    fun seekTo(positionMs: Long) {
        if (sampleRate <= 0 || totalFrames <= 0) return
        val targetFrame = ((positionMs * sampleRate) / 1000L).toInt().coerceIn(0, totalFrames - 1)
        currentFrame = targetFrame
        _state.update { it.copy(positionMs = positionMs.coerceIn(0L, it.durationMs)) }
    }

    fun setVolume(stemId: String, volume: Float) {
        _state.update { current ->
            current.copy(
                activePreset = MixerPreset.CUSTOM,
                channels = current.channels.map {
                    if (it.stem.id == stemId) it.copy(volume = volume.coerceIn(0f, 1.5f)) else it
                }
            )
        }
    }

    fun toggleMute(stemId: String) {
        _state.update { current ->
            current.copy(
                activePreset = MixerPreset.CUSTOM,
                channels = current.channels.map {
                    if (it.stem.id == stemId) it.copy(isMuted = !it.isMuted) else it
                }
            )
        }
    }

    fun toggleSolo(stemId: String) {
        _state.update { current ->
            current.copy(
                activePreset = MixerPreset.CUSTOM,
                channels = current.channels.map {
                    if (it.stem.id == stemId) it.copy(isSoloed = !it.isSoloed) else it
                }
            )
        }
    }

    fun applyFullMix() {
        _state.update { current ->
            current.copy(
                activePreset = MixerPreset.FULL_MIX,
                channels = current.channels.map {
                    it.copy(volume = 1.0f, isMuted = false, isSoloed = false)
                }
            )
        }
    }

    fun applyKaraokeMode() {
        _state.update { current ->
            current.copy(
                activePreset = MixerPreset.KARAOKE,
                channels = current.channels.map {
                    val isVocal = it.stem.stemType == StemType.VOCALS
                    it.copy(volume = 1.0f, isMuted = isVocal, isSoloed = false)
                }
            )
        }
    }

    fun applyAcapellaMode() {
        _state.update { current ->
            current.copy(
                activePreset = MixerPreset.ACAPELLA,
                channels = current.channels.map {
                    val isVocal = it.stem.stemType == StemType.VOCALS
                    it.copy(volume = 1.0f, isMuted = false, isSoloed = isVocal)
                }
            )
        }
    }

    fun release() {
        stop()
        pcmBuffers = emptyList()
        totalFrames = 0
    }
}
