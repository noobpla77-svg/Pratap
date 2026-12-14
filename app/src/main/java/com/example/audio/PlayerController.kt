package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.db.SongEntity
import com.example.data.db.StemEntity
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class RepeatModeState {
    OFF, ALL, ONE
}

data class PlayerUiState(
    val currentSong: SongEntity? = null,
    val activeStemLabel: String? = null,
    val queue: List<SongEntity> = emptyList(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int? = null
)

class PlayerController(
    private val context: Context,
    private val onSongStarted: (SongEntity) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var sleepTimerJob: Job? = null

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = mediaController ?: return
            _state.update {
                it.copy(
                    durationMs = ctrl.duration.coerceAtLeast(it.currentSong?.durationMs ?: 0L),
                    positionMs = ctrl.currentPosition.coerceAtLeast(0L)
                )
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val mediaId = mediaItem?.mediaId ?: return
            val matched = _state.value.queue.firstOrNull { it.id == mediaId }
            if (matched != null) {
                _state.update {
                    it.copy(
                        currentSong = matched,
                        activeStemLabel = null,
                        durationMs = matched.durationMs
                    )
                }
                onSongStarted(matched)
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            mediaController = controller
            controller.addListener(playerListener)
            startPositionPolling()
        }, MoreExecutors.directExecutor())
    }

    private fun startPositionPolling() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.update { it.copy(positionMs = pos, durationMs = dur) }
                }
                delay(250L)
            }
        }
    }

    fun playSong(song: SongEntity, queue: List<SongEntity>) {
        val ctrl = mediaController ?: return
        val effectiveQueue = if (queue.any { it.id == song.id }) queue else listOf(song)
        val startIndex = effectiveQueue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        val items = effectiveQueue.map { buildMediaItem(it) }

        ctrl.setMediaItems(items, startIndex, 0L)
        ctrl.prepare()
        ctrl.setPlaybackSpeed(_state.value.playbackSpeed)
        ctrl.play()

        _state.update {
            it.copy(
                currentSong = song,
                activeStemLabel = null,
                queue = effectiveQueue,
                durationMs = song.durationMs,
                positionMs = 0L,
                isPlaying = true
            )
        }
        onSongStarted(song)
    }

    fun playSingleStem(song: SongEntity, stem: StemEntity) {
        val ctrl = mediaController ?: return
        val metadata = MediaMetadata.Builder()
            .setTitle("${song.title} (${stem.stemType.label})")
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .apply {
                song.artworkPath?.let { path ->
                    setArtworkUri(Uri.fromFile(File(path)))
                }
            }
            .build()
        val item = MediaItem.Builder()
            .setMediaId(stem.id)
            .setUri(Uri.fromFile(File(stem.filePath)))
            .setMediaMetadata(metadata)
            .build()

        ctrl.setMediaItem(item)
        ctrl.prepare()
        ctrl.setPlaybackSpeed(_state.value.playbackSpeed)
        ctrl.play()

        _state.update {
            it.copy(
                currentSong = song,
                activeStemLabel = stem.stemType.label,
                durationMs = stem.durationMs,
                positionMs = 0L,
                isPlaying = true
            )
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    fun pause() {
        mediaController?.pause()
    }

    fun seekTo(positionMs: Long) {
        val ctrl = mediaController ?: return
        ctrl.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val ctrl = mediaController ?: return
        if (ctrl.hasNextMediaItem()) {
            ctrl.seekToNextMediaItem()
        } else if (ctrl.mediaItemCount > 0) {
            ctrl.seekTo(0, 0L)
        }
    }

    fun skipPrevious() {
        val ctrl = mediaController ?: return
        if (ctrl.currentPosition > 3000L) {
            ctrl.seekTo(0L)
        } else if (ctrl.hasPreviousMediaItem()) {
            ctrl.seekToPreviousMediaItem()
        }
    }

    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        val next = !_state.value.shuffleEnabled
        ctrl.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val ctrl = mediaController ?: return
        val next = when (_state.value.repeatMode) {
            RepeatModeState.OFF -> RepeatModeState.ALL
            RepeatModeState.ALL -> RepeatModeState.ONE
            RepeatModeState.ONE -> RepeatModeState.OFF
        }
        ctrl.repeatMode = when (next) {
            RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
            RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
            RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
        }
        _state.update { it.copy(repeatMode = next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerRemainingSec = null) }
            return
        }
        var remaining = minutes * 60
        _state.update { it.copy(sleepTimerRemainingSec = remaining) }
        sleepTimerJob = scope.launch {
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining -= 1
                _state.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (remaining <= 0) {
                mediaController?.pause()
                _state.update { it.copy(sleepTimerRemainingSec = null) }
            }
        }
    }

    private fun buildMediaItem(song: SongEntity): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .apply {
                song.artworkPath?.let { path ->
                    setArtworkUri(Uri.fromFile(File(path)))
                }
            }
            .build()
        return MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(Uri.fromFile(File(song.localFilePath)))
            .setMediaMetadata(metadata)
            .build()
    }

    fun release() {
        positionJob?.cancel()
        sleepTimerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
