package com.example

import android.app.Application
import com.example.audio.ModelDownloadManager
import com.example.audio.PlayerController
import com.example.audio.StemMixerEngine
import com.example.audio.StemSeparationEngine
import com.example.data.db.SplitToneDatabase
import com.example.data.prefs.SettingsRepository
import com.example.data.repo.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SplitToneApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: SplitToneDatabase by lazy { SplitToneDatabase.getInstance(this) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            context = this,
            songDao = database.songDao(),
            stemDao = database.stemDao(),
            playlistDao = database.playlistDao()
        )
    }
    val modelDownloadManager: ModelDownloadManager by lazy { ModelDownloadManager(this) }
    val stemSeparationEngine: StemSeparationEngine by lazy { StemSeparationEngine(this) }
    val stemMixerEngine: StemMixerEngine by lazy { StemMixerEngine() }
    val playerController: PlayerController by lazy {
        PlayerController(this) { song ->
            appScope.launch { musicRepository.markPlayed(song.id) }
        }
    }
}
