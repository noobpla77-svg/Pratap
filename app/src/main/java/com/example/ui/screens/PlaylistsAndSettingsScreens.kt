package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.ModelDownloadState
import com.example.data.db.PlaylistWithSongs
import com.example.data.db.SeparationQuality
import com.example.data.db.SongEntity
import com.example.data.prefs.UserSettings
import com.example.data.repo.StorageStats
import com.example.ui.components.GlassCard
import com.example.ui.components.SongArtwork
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.StemBassColor

@Composable
fun PlaylistsScreen(
    favorites: List<SongEntity>,
    playlists: List<PlaylistWithSongs>,
    onCreatePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveSongFromPlaylist: (String, String) -> Unit,
    onPlaySong: (SongEntity, List<SongEntity>) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Playlist Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreatePlaylist(name, desc)
                            showCreateDialog = false
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Playlists", style = MaterialTheme.typography.headlineMedium)
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("playlists_create_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New")
                }
            }
        }

        // Favorites Smart Playlist
        item {
            val expanded = selectedPlaylistId == "FAVORITES"
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                accentGlow = ElectricViolet,
                onClick = {
                    selectedPlaylistId = if (expanded) null else "FAVORITES"
                }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Favorites", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${favorites.size} liked tracks",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (favorites.isNotEmpty()) {
                            TextButton(onClick = { onPlaySong(favorites.first(), favorites) }) {
                                Text("Play All")
                            }
                        }
                    }
                    if (expanded && favorites.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        favorites.forEach { song ->
                            PlaylistTrackMiniRow(
                                song = song,
                                onPlay = { onPlaySong(song, favorites) },
                                onRemove = null
                            )
                        }
                    }
                }
            }
        }

        if (playlists.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("No Custom Playlists Yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Create a playlist and add songs from your Library.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(playlists, key = { it.playlist.id }) { item ->
                val expanded = selectedPlaylistId == item.playlist.id
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    onClick = {
                        selectedPlaylistId = if (expanded) null else item.playlist.id
                    }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.playlist.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${item.songs.size} tracks" + if (item.playlist.description.isNotBlank()) " • ${item.playlist.description}" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (item.songs.isNotEmpty()) {
                                TextButton(onClick = { onPlaySong(item.songs.first(), item.songs) }) {
                                    Text("Play")
                                }
                            }
                            IconButton(
                                onClick = { onDeletePlaylist(item.playlist.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete playlist")
                            }
                        }

                        if (expanded) {
                            Spacer(modifier = Modifier.height(10.dp))
                            if (item.songs.isEmpty()) {
                                Text(
                                    "Empty playlist. Open Library and tap the track menu to add songs.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                item.songs.forEach { song ->
                                    PlaylistTrackMiniRow(
                                        song = song,
                                        onPlay = { onPlaySong(song, item.songs) },
                                        onRemove = { onRemoveSongFromPlaylist(item.playlist.id, song.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(92.dp)) }
    }
}

@Composable
private fun PlaylistTrackMiniRow(
    song: SongEntity,
    onPlay: () -> Unit,
    onRemove: (() -> Unit)?
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        cornerRadius = 14.dp,
        onClick = onPlay
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SongArtwork(song = song, size = 38.dp, cornerRadius = 10.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${song.artist} • ${formatDurationMs(song.durationMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove from playlist")
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    storageStats: StorageStats,
    modelDownloadState: ModelDownloadState,
    onToggleTheme: (Boolean) -> Unit,
    onSelectQuality: (SeparationQuality) -> Unit,
    onInspectModelUrl: (String) -> Unit,
    onConfirmModelDownload: (String) -> Unit,
    onDismissModelPrompt: () -> Unit,
    onClearCaches: () -> Unit
) {
    var modelUrlInput by remember(settings.onnxModelUrl) { mutableStateOf(settings.onnxModelUrl) }

    if (modelDownloadState is ModelDownloadState.AwaitingConfirmation) {
        AlertDialog(
            onDismissRequest = onDismissModelPrompt,
            title = { Text("Confirm ONNX Model Download") },
            text = {
                val sizeLabel = modelDownloadState.sizeBytes?.let { formatBytes(it) } ?: "Unknown size"
                Text(
                    "Download and cache this ONNX stem model locally?\n\nSize: $sizeLabel\nURL: ${modelDownloadState.url}\n\nIt will be stored once on-device."
                )
            },
            confirmButton = {
                Button(onClick = { onConfirmModelDownload(modelDownloadState.url) }) {
                    Text("Download")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissModelPrompt) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }

        // Appearance
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark Studio Theme", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Deep charcoal #0B0B0F with electric violet accents",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.isDarkTheme,
                        onCheckedChange = onToggleTheme,
                        modifier = Modifier.testTag("settings_theme_switch")
                    )
                }
            }
        }

        // Separation Quality
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Separation Quality", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        settings.separationQuality.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeparationQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = settings.separationQuality == quality,
                                onClick = { onSelectQuality(quality) },
                                label = { Text(quality.label) }
                            )
                        }
                    }
                }
            }
        }

        // ONNX Model Manager
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), accentGlow = ElectricViolet) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("ONNX Stem Model Manager", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Paste any compatible quantized INT8 HTDemucs or MDX-Net ONNX model URL. Size is checked before downloading and cached locally.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = modelUrlInput,
                        onValueChange = { modelUrlInput = it },
                        label = { Text("ONNX Model URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    when (modelDownloadState) {
                        is ModelDownloadState.CheckingSize -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Checking model size...", style = MaterialTheme.typography.bodyMedium)
                        }
                        is ModelDownloadState.Downloading -> {
                            LinearProgressIndicator(
                                progress = { modelDownloadState.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Downloading: ${formatBytes(modelDownloadState.downloadedBytes)} / ${
                                    if (modelDownloadState.totalBytes > 0) formatBytes(modelDownloadState.totalBytes) else "?"
                                }",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        is ModelDownloadState.Error -> {
                            Text(
                                text = modelDownloadState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        else -> Unit
                    }

                    if (!settings.cachedModelPath.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StemBassColor, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Model cached locally (${formatBytes(settings.cachedModelSizeBytes)})",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StemBassColor
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    Button(
                        onClick = { onInspectModelUrl(modelUrlInput) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Check Size & Download Model", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Storage & Cache
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("On-Device Storage", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    StorageRow("Imported Audio & Art", formatBytes(storageStats.audioBytes))
                    StorageRow("Separated WAV Stems", formatBytes(storageStats.stemsBytes))
                    StorageRow("Cached ONNX Model", formatBytes(storageStats.modelBytes))
                    Spacer(modifier = Modifier.height(6.dp))
                    StorageRow("Total App Storage", formatBytes(storageStats.totalBytes), bold = true)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onClearCaches,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_cache_button")
                    ) {
                        Text("Clear Stem & Model Cache")
                    }
                }
            }
        }

        // Privacy & About
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = StemBassColor)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("100% On-Device Privacy", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "All audio decoding, stem separation, mixing, and playback run locally on your device. No audio files or metadata ever leave your phone. Free forever — no accounts, no ads, no tracking.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        "SplitTone v1.0 • Native Kotlin & Jetpack Compose",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(92.dp)) }
    }
}

@Composable
private fun StorageRow(label: String, value: String, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}
