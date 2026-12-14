package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SplitToneApplication
import com.example.audio.ModelDownloadState
import com.example.audio.PlayerUiState
import com.example.audio.SeparationProgress
import com.example.audio.StemMixerUiState
import com.example.data.db.PlaylistWithSongs
import com.example.data.db.SeparationMode
import com.example.data.db.SeparationQuality
import com.example.data.db.SongEntity
import com.example.data.db.StemEntity
import com.example.data.prefs.UserSettings
import com.example.data.repo.StorageStats
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists")
}

enum class SongSortOption(val label: String) {
    DATE_ADDED("Recent"),
    TITLE("Title"),
    ARTIST("Artist"),
    DURATION("Duration")
}

data class SeparationUiState(
    val selectedSong: SongEntity? = null,
    val mode: SeparationMode = SeparationMode.FOUR_STEM,
    val isSeparating: Boolean = false,
    val progress: SeparationProgress? = null,
    val completedStems: List<StemEntity> = emptyList(),
    val errorMessage: String? = null
)

class SplitToneViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SplitToneApplication
    private val musicRepo = app.musicRepository
    private val settingsRepo = app.settingsRepository
    private val downloadMgr = app.modelDownloadManager
    private val separationEngine = app.stemSeparationEngine
    val playerController = app.playerController
    val mixerEngine = app.stemMixerEngine

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserSettings()
    )

    val allSongs: StateFlow<List<SongEntity>> = musicRepo.allSongs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val recentSongs: StateFlow<List<SongEntity>> = musicRepo.recentSongs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val favorites: StateFlow<List<SongEntity>> = musicRepo.favorites.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val playlists: StateFlow<List<PlaylistWithSongs>> = musicRepo.playlistsWithSongs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allStems: StateFlow<List<StemEntity>> = musicRepo.allStems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val playerState: StateFlow<PlayerUiState> = playerController.state
    val mixerState: StateFlow<StemMixerUiState> = mixerEngine.state
    val modelDownloadState: StateFlow<ModelDownloadState> = downloadMgr.state

    // Library filters
    private val _libraryTab = MutableStateFlow(LibraryTab.SONGS)
    val libraryTab: StateFlow<LibraryTab> = _libraryTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(SongSortOption.DATE_ADDED)
    val sortOption: StateFlow<SongSortOption> = _sortOption.asStateFlow()

    private val _formatFilter = MutableStateFlow("ALL")
    val formatFilter: StateFlow<String> = _formatFilter.asStateFlow()

    val filteredSongs: StateFlow<List<SongEntity>> = combine(
        allSongs,
        _searchQuery,
        _sortOption,
        _formatFilter
    ) { songs, query, sort, format ->
        val q = query.trim().lowercase()
        val filtered = songs.filter { song ->
            val matchesQuery = q.isEmpty() ||
                song.title.lowercase().contains(q) ||
                song.artist.lowercase().contains(q) ||
                song.album.lowercase().contains(q)
            val matchesFormat = format == "ALL" || song.format.equals(format, ignoreCase = true)
            matchesQuery && matchesFormat
        }
        when (sort) {
            SongSortOption.DATE_ADDED -> filtered.sortedByDescending { it.addedAt }
            SongSortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SongSortOption.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            SongSortOption.DURATION -> filtered.sortedByDescending { it.durationMs }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Studio state
    private val _separationState = MutableStateFlow(SeparationUiState())
    val separationState: StateFlow<SeparationUiState> = _separationState.asStateFlow()
    private var separationJob: Job? = null

    // Storage stats
    private val _storageStats = MutableStateFlow(StorageStats(0, 0, 0, 0))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    init {
        playerController.connect()
        refreshStorageStats()
    }

    fun setLibraryTab(tab: LibraryTab) {
        _libraryTab.value = tab
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOption(option: SongSortOption) {
        _sortOption.value = option
    }

    fun setFormatFilter(format: String) {
        _formatFilter.value = format
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImporting.value = true
            val result = musicRepo.importAudioUris(uris)
            _isImporting.value = false
            result.onSuccess { imported ->
                refreshStorageStats()
                val msg = if (imported.size == 1) {
                    "Imported \"${imported.first().title}\""
                } else {
                    "Imported ${imported.size} tracks"
                }
                _snackbarEvents.tryEmit(msg)
                if (_separationState.value.selectedSong == null && imported.isNotEmpty()) {
                    selectSongForStudio(imported.first())
                }
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Failed to import selected audio file.")
            }
        }
    }

    fun playSong(song: SongEntity, queue: List<SongEntity> = filteredSongs.value.ifEmpty { allSongs.value }) {
        mixerEngine.pause()
        playerController.playSong(song, queue)
    }

    fun playStem(song: SongEntity, stem: StemEntity) {
        mixerEngine.pause()
        playerController.playSingleStem(song, stem)
    }

    fun toggleFavorite(song: SongEntity) {
        viewModelScope.launch {
            musicRepo.toggleFavorite(song.id, song.isFavorite)
        }
    }

    fun deleteSong(song: SongEntity) {
        viewModelScope.launch {
            if (playerState.value.currentSong?.id == song.id) {
                playerController.pause()
            }
            if (mixerState.value.song?.id == song.id) {
                mixerEngine.stop()
            }
            musicRepo.deleteSong(song)
            refreshStorageStats()
            _snackbarEvents.tryEmit("Removed \"${song.title}\"")
        }
    }

    fun selectSongForStudio(song: SongEntity) {
        viewModelScope.launch {
            val existingStems = musicRepo.getStemsForSong(song.id)
            _separationState.update {
                it.copy(
                    selectedSong = song,
                    completedStems = existingStems,
                    errorMessage = null
                )
            }
        }
    }

    fun setSeparationMode(mode: SeparationMode) {
        _separationState.update { it.copy(mode = mode) }
    }

    fun startSeparation() {
        val song = _separationState.value.selectedSong ?: return
        if (_separationState.value.isSeparating) return
        val mode = _separationState.value.mode
        val quality = settings.value.separationQuality
        val modelPath = settings.value.cachedModelPath

        separationJob?.cancel()
        separationJob = viewModelScope.launch {
            _separationState.update {
                it.copy(
                    isSeparating = true,
                    errorMessage = null,
                    progress = SeparationProgress(0.02f, "Initializing studio worker...", 10)
                )
            }
            val res = separationEngine.separateSong(
                song = song,
                mode = mode,
                quality = quality,
                cachedOnnxModelPath = modelPath
            ) { prog ->
                _separationState.update { it.copy(progress = prog) }
            }

            res.onSuccess { stems ->
                musicRepo.saveSeparatedStems(song.id, stems)
                refreshStorageStats()
                _separationState.update {
                    it.copy(
                        isSeparating = false,
                        completedStems = stems,
                        progress = null
                    )
                }
                _snackbarEvents.tryEmit("Separated ${stems.size} stems for \"${song.title}\"")
            }.onFailure { err ->
                _separationState.update {
                    it.copy(
                        isSeparating = false,
                        progress = null,
                        errorMessage = err.message ?: "Stem separation interrupted."
                    )
                }
            }
        }
    }

    fun cancelSeparation() {
        separationJob?.cancel()
        separationJob = null
        _separationState.update {
            it.copy(isSeparating = false, progress = null)
        }
        _snackbarEvents.tryEmit("Stem separation cancelled.")
    }

    fun openInMixer(song: SongEntity) {
        viewModelScope.launch {
            val stems = musicRepo.getStemsForSong(song.id)
            if (stems.isEmpty()) {
                _snackbarEvents.tryEmit("Separate stems first in Separation Studio.")
                return@launch
            }
            playerController.pause()
            mixerEngine.loadStems(song, stems)
        }
    }

    fun exportStem(stem: StemEntity, destinationUri: Uri) {
        viewModelScope.launch {
            val res = musicRepo.exportStemToUri(stem, destinationUri)
            res.onSuccess {
                _snackbarEvents.tryEmit("Exported ${stem.stemType.label} WAV")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Export failed")
            }
        }
    }

    fun createPlaylist(name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            musicRepo.createPlaylist(name, description)
            _snackbarEvents.tryEmit("Created playlist \"$name\"")
        }
    }

    fun addSongToPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            musicRepo.addSongToPlaylist(playlistId, songId)
            _snackbarEvents.tryEmit("Added track to playlist")
        }
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            musicRepo.removeSongFromPlaylist(playlistId, songId)
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            musicRepo.deletePlaylist(playlistId)
            _snackbarEvents.tryEmit("Playlist deleted")
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepo.setOnboardingCompleted(true)
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDarkTheme(enabled) }
    }

    fun setSeparationQuality(quality: SeparationQuality) {
        viewModelScope.launch { settingsRepo.setSeparationQuality(quality) }
    }

    fun setOnnxModelUrl(url: String) {
        viewModelScope.launch { settingsRepo.setOnnxModelUrl(url) }
    }

    fun inspectAndPromptModelDownload(url: String) {
        viewModelScope.launch {
            settingsRepo.setOnnxModelUrl(url)
            downloadMgr.inspectModelUrl(url)
        }
    }

    fun confirmModelDownload(url: String) {
        viewModelScope.launch {
            val res = downloadMgr.downloadAndCacheModel(url)
            res.onSuccess { (path, size) ->
                settingsRepo.setCachedModel(path, size)
                refreshStorageStats()
                _snackbarEvents.tryEmit("ONNX model cached locally.")
            }
        }
    }

    fun dismissModelDownloadPrompt() {
        downloadMgr.dismissPrompt()
    }

    fun clearAllCaches() {
        viewModelScope.launch {
            mixerEngine.stop()
            musicRepo.clearStemCache()
            downloadMgr.clearCachedModels()
            settingsRepo.setCachedModel(null, 0L)
            refreshStorageStats()
            _separationState.update { it.copy(completedStems = emptyList()) }
            _snackbarEvents.tryEmit("Cleared stem and model caches.")
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = musicRepo.computeStorageStats()
        }
    }

    override fun onCleared() {
        separationJob?.cancel()
        mixerEngine.release()
        playerController.release()
        super.onCleared()
    }
}
