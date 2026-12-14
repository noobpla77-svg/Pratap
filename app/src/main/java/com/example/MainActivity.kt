package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.audio.MixerPreset
import com.example.ui.SplitToneViewModel
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SeparationStudioScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StemMixerScreen
import com.example.ui.theme.SplitToneTheme

object SplitToneRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val LIBRARY = "library"
    const val STUDIO = "studio"
    const val MIXER = "mixer"
    const val PLAYLISTS = "playlists"
    const val SETTINGS = "settings"
    const val NOW_PLAYING = "now_playing"
}

private data class TopLevelNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val PrimaryNavItems = listOf(
    TopLevelNavItem(SplitToneRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    TopLevelNavItem(SplitToneRoutes.LIBRARY, "Library", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    TopLevelNavItem(SplitToneRoutes.STUDIO, "Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    TopLevelNavItem(SplitToneRoutes.MIXER, "Mixer", Icons.Filled.Tune, Icons.Outlined.Tune),
    TopLevelNavItem(SplitToneRoutes.PLAYLISTS, "Playlists", Icons.Filled.QueueMusic, Icons.Outlined.QueueMusic)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SplitToneApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitToneApp(viewModel: SplitToneViewModel = viewModel()) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val filteredSongs by viewModel.filteredSongs.collectAsStateWithLifecycle()
    val recentSongs by viewModel.recentSongs.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val allStems by viewModel.allStems.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val mixerState by viewModel.mixerState.collectAsStateWithLifecycle()
    val separationState by viewModel.separationState.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val modelDownloadState by viewModel.modelDownloadState.collectAsStateWithLifecycle()
    val libraryTab by viewModel.libraryTab.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val formatFilter by viewModel.formatFilter.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SplitToneRoutes.SPLASH
    val snackbarHostState = remember { SnackbarHostState() }

    val separatedSongIds = remember(allStems) { allStems.map { it.songId }.toSet() }
    val separatedSongs = remember(allSongs, separatedSongIds) {
        allSongs.filter { it.id in separatedSongIds }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAudioFiles(uris)
        }
    }

    val launchAudioPicker = {
        audioPickerLauncher.launch(arrayOf("audio/*"))
    }

    val ensureNotificationPermissionAndPlay: (() -> Unit) -> Unit = { action ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        action()
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val showChrome = currentRoute !in setOf(
        SplitToneRoutes.SPLASH,
        SplitToneRoutes.ONBOARDING,
        SplitToneRoutes.NOW_PLAYING
    )

    SplitToneTheme(darkTheme = settings.isDarkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (showChrome) {
                        TopAppBar(
                            title = {
                                Text(
                                    text = "SplitTone",
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            actions = {
                                IconButton(
                                    onClick = {
                                        viewModel.refreshStorageStats()
                                        navController.navigate(SplitToneRoutes.SETTINGS) {
                                            launchSingleTop = true
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("top_bar_settings_button")
                                ) {
                                    Icon(
                                        imageVector = if (currentRoute == SplitToneRoutes.SETTINGS) {
                                            Icons.Filled.Settings
                                        } else {
                                            Icons.Outlined.Settings
                                        },
                                        contentDescription = "Settings",
                                        tint = if (currentRoute == SplitToneRoutes.SETTINGS) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    if (showChrome && !isWideScreen) {
                        Column {
                            AnimatedVisibility(
                                visible = playerState.currentSong != null && currentRoute != SplitToneRoutes.MIXER,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut()
                            ) {
                                playerState.currentSong?.let { song ->
                                    MiniPlayerBar(
                                        song = song,
                                        activeStemLabel = playerState.activeStemLabel,
                                        isPlaying = playerState.isPlaying,
                                        positionMs = playerState.positionMs,
                                        durationMs = playerState.durationMs,
                                        onTogglePlay = { viewModel.playerController.togglePlayPause() },
                                        onNext = { viewModel.playerController.skipNext() },
                                        onOpenNowPlaying = {
                                            navController.navigate(SplitToneRoutes.NOW_PLAYING)
                                        }
                                    )
                                }
                            }

                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                PrimaryNavItems.forEach { item ->
                                    val selected = currentRoute == item.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(item.route) {
                                                popUpTo(SplitToneRoutes.HOME) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag("nav_item_${item.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showChrome && isWideScreen) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            PrimaryNavItems.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(item.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = SplitToneRoutes.SPLASH
                        ) {
                            composable(SplitToneRoutes.SPLASH) {
                                SplashScreen(
                                    onFinished = {
                                        val nextRoute = if (settings.onboardingCompleted) {
                                            SplitToneRoutes.HOME
                                        } else {
                                            SplitToneRoutes.ONBOARDING
                                        }
                                        navController.navigate(nextRoute) {
                                            popUpTo(SplitToneRoutes.SPLASH) { inclusive = true }
                                        }
                                    }
                                )
                            }

                            composable(SplitToneRoutes.ONBOARDING) {
                                OnboardingScreen(
                                    onFinish = {
                                        viewModel.completeOnboarding()
                                        navController.navigate(SplitToneRoutes.HOME) {
                                            popUpTo(SplitToneRoutes.ONBOARDING) { inclusive = true }
                                        }
                                    }
                                )
                            }

                            composable(SplitToneRoutes.HOME) {
                                HomeScreen(
                                    allSongs = allSongs,
                                    recentSongs = recentSongs,
                                    allStems = allStems,
                                    playlists = playlists,
                                    isImporting = isImporting,
                                    onImportAudio = launchAudioPicker,
                                    onPlaySong = { song ->
                                        ensureNotificationPermissionAndPlay {
                                            viewModel.playSong(song)
                                        }
                                    },
                                    onOpenStudio = { song ->
                                        if (song != null) viewModel.selectSongForStudio(song)
                                        navController.navigate(SplitToneRoutes.STUDIO)
                                    },
                                    onOpenMixer = { song ->
                                        viewModel.openInMixer(song)
                                        navController.navigate(SplitToneRoutes.MIXER)
                                    },
                                    onOpenLibrary = {
                                        navController.navigate(SplitToneRoutes.LIBRARY)
                                    },
                                    onOpenPlaylists = {
                                        navController.navigate(SplitToneRoutes.PLAYLISTS)
                                    }
                                )
                            }

                            composable(SplitToneRoutes.LIBRARY) {
                                LibraryScreen(
                                    songs = filteredSongs,
                                    activeTab = libraryTab,
                                    searchQuery = searchQuery,
                                    sortOption = sortOption,
                                    formatFilter = formatFilter,
                                    playlists = playlists,
                                    separatedSongIds = separatedSongIds,
                                    onTabSelected = viewModel::setLibraryTab,
                                    onSearchChanged = viewModel::setSearchQuery,
                                    onSortChanged = viewModel::setSortOption,
                                    onFormatFilterChanged = viewModel::setFormatFilter,
                                    onImportAudio = launchAudioPicker,
                                    onPlaySong = { song ->
                                        ensureNotificationPermissionAndPlay {
                                            viewModel.playSong(song)
                                        }
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onOpenInStudio = { song ->
                                        viewModel.selectSongForStudio(song)
                                        navController.navigate(SplitToneRoutes.STUDIO)
                                    },
                                    onOpenInMixer = { song ->
                                        viewModel.openInMixer(song)
                                        navController.navigate(SplitToneRoutes.MIXER)
                                    },
                                    onAddSongToPlaylist = viewModel::addSongToPlaylist,
                                    onDeleteSong = viewModel::deleteSong
                                )
                            }

                            composable(SplitToneRoutes.STUDIO) {
                                SeparationStudioScreen(
                                    allSongs = allSongs,
                                    separationState = separationState,
                                    hasCachedOnnxModel = !settings.cachedModelPath.isNullOrBlank(),
                                    onSelectSong = viewModel::selectSongForStudio,
                                    onSelectMode = viewModel::setSeparationMode,
                                    onStartSeparation = viewModel::startSeparation,
                                    onCancelSeparation = viewModel::cancelSeparation,
                                    onPlayStem = { song, stem ->
                                        ensureNotificationPermissionAndPlay {
                                            viewModel.playStem(song, stem)
                                        }
                                    },
                                    onExportStem = viewModel::exportStem,
                                    onOpenInMixer = { song ->
                                        viewModel.openInMixer(song)
                                        navController.navigate(SplitToneRoutes.MIXER)
                                    },
                                    onImportAudio = launchAudioPicker
                                )
                            }

                            composable(SplitToneRoutes.MIXER) {
                                StemMixerScreen(
                                    mixerState = mixerState,
                                    separatedSongs = separatedSongs,
                                    onLoadSong = viewModel::openInMixer,
                                    onTogglePlay = { viewModel.mixerEngine.togglePlayPause() },
                                    onSeekTo = { ms -> viewModel.mixerEngine.seekTo(ms) },
                                    onSetVolume = { id, vol -> viewModel.mixerEngine.setVolume(id, vol) },
                                    onToggleMute = { id -> viewModel.mixerEngine.toggleMute(id) },
                                    onToggleSolo = { id -> viewModel.mixerEngine.toggleSolo(id) },
                                    onApplyPreset = { preset ->
                                        when (preset) {
                                            MixerPreset.FULL_MIX -> viewModel.mixerEngine.applyFullMix()
                                            MixerPreset.KARAOKE -> viewModel.mixerEngine.applyKaraokeMode()
                                            MixerPreset.ACAPELLA -> viewModel.mixerEngine.applyAcapellaMode()
                                            MixerPreset.CUSTOM -> Unit
                                        }
                                    },
                                    onOpenStudio = {
                                        navController.navigate(SplitToneRoutes.STUDIO)
                                    }
                                )
                            }

                            composable(SplitToneRoutes.PLAYLISTS) {
                                PlaylistsScreen(
                                    favorites = favorites,
                                    playlists = playlists,
                                    onCreatePlaylist = viewModel::createPlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist,
                                    onPlaySong = { song, queue ->
                                        ensureNotificationPermissionAndPlay {
                                            viewModel.playSong(song, queue)
                                        }
                                    }
                                )
                            }

                            composable(SplitToneRoutes.SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    storageStats = storageStats,
                                    modelDownloadState = modelDownloadState,
                                    onToggleTheme = viewModel::setDarkTheme,
                                    onSelectQuality = viewModel::setSeparationQuality,
                                    onInspectModelUrl = viewModel::inspectAndPromptModelDownload,
                                    onConfirmModelDownload = viewModel::confirmModelDownload,
                                    onDismissModelPrompt = viewModel::dismissModelDownloadPrompt,
                                    onClearCaches = viewModel::clearAllCaches
                                )
                            }

                            composable(SplitToneRoutes.NOW_PLAYING) {
                                NowPlayingScreen(
                                    playerState = playerState,
                                    onBack = { navController.popBackStack() },
                                    onTogglePlay = { viewModel.playerController.togglePlayPause() },
                                    onSeekTo = { ms -> viewModel.playerController.seekTo(ms) },
                                    onNext = { viewModel.playerController.skipNext() },
                                    onPrevious = { viewModel.playerController.skipPrevious() },
                                    onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                                    onCycleRepeat = { viewModel.playerController.cycleRepeatMode() },
                                    onSetSpeed = { speed -> viewModel.playerController.setPlaybackSpeed(speed) },
                                    onSetSleepTimer = { mins -> viewModel.playerController.setSleepTimerMinutes(mins) },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onOpenStudio = { song ->
                                        viewModel.selectSongForStudio(song)
                                        navController.navigate(SplitToneRoutes.STUDIO) {
                                            popUpTo(SplitToneRoutes.NOW_PLAYING) { inclusive = true }
                                        }
                                    }
                                )
                            }
                        }

                        if (showChrome && isWideScreen && playerState.currentSong != null && currentRoute != SplitToneRoutes.MIXER) {
                            playerState.currentSong?.let { song ->
                                Box(
                                    modifier = Modifier
                                        .align(androidx.compose.ui.Alignment.BottomCenter)
                                        .padding(bottom = 8.dp)
                                ) {
                                    MiniPlayerBar(
                                        song = song,
                                        activeStemLabel = playerState.activeStemLabel,
                                        isPlaying = playerState.isPlaying,
                                        positionMs = playerState.positionMs,
                                        durationMs = playerState.durationMs,
                                        onTogglePlay = { viewModel.playerController.togglePlayPause() },
                                        onNext = { viewModel.playerController.skipNext() },
                                        onOpenNowPlaying = {
                                            navController.navigate(SplitToneRoutes.NOW_PLAYING)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
