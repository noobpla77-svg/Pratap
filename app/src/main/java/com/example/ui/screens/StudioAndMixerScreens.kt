package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.MixerPreset
import com.example.audio.StemChannelState
import com.example.audio.StemMixerUiState
import com.example.data.db.SeparationMode
import com.example.data.db.SongEntity
import com.example.data.db.StemEntity
import com.example.ui.SeparationUiState
import com.example.ui.components.CircularSeparationRing
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.GlassCard
import com.example.ui.components.SongArtwork
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDurationMs
import com.example.ui.components.stemColor
import com.example.ui.theme.ElectricViolet

@Composable
fun SeparationStudioScreen(
    allSongs: List<SongEntity>,
    separationState: SeparationUiState,
    hasCachedOnnxModel: Boolean,
    onSelectSong: (SongEntity) -> Unit,
    onSelectMode: (SeparationMode) -> Unit,
    onStartSeparation: () -> Unit,
    onCancelSeparation: () -> Unit,
    onPlayStem: (SongEntity, StemEntity) -> Unit,
    onExportStem: (StemEntity, android.net.Uri) -> Unit,
    onOpenInMixer: (SongEntity) -> Unit,
    onImportAudio: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var pendingExportStem by remember { mutableStateOf<StemEntity?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri ->
        val stem = pendingExportStem
        pendingExportStem = null
        if (uri != null && stem != null) {
            onExportStem(stem, uri)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text("Separation Studio", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = if (hasCachedOnnxModel) {
                        "ONNX neural model cached • On-device worker"
                    } else {
                        "Spectral harmonic/percussive DSP • On-device worker"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (allSongs.isEmpty()) {
            item {
                EmptyLibraryState(
                    title = "No Tracks to Separate",
                    subtitle = "Import a song from your device to split Vocals, Drums, Bass, and Other stems.",
                    actionLabel = "Import Audio",
                    onAction = onImportAudio
                )
            }
        } else {
            // Song Picker Carousel
            item {
                Text("1. Select Track", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(allSongs, key = { it.id }) { song ->
                        val selected = separationState.selectedSong?.id == song.id
                        GlassCard(
                            modifier = Modifier
                                .width(196.dp)
                                .testTag("studio_select_song_${song.id}"),
                            cornerRadius = 16.dp,
                            accentGlow = if (selected) ElectricViolet else null,
                            onClick = { if (!separationState.isSeparating) onSelectSong(song) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SongArtwork(song = song, size = 44.dp, cornerRadius = 10.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = formatDurationMs(song.durationMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Mode Selection
            item {
                Text("2. Stem Configuration", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SeparationMode.entries.forEach { mode ->
                        val selected = separationState.mode == mode
                        GlassCard(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_mode_${mode.name.lowercase()}"),
                            cornerRadius = 16.dp,
                            accentGlow = if (selected) ElectricViolet else null,
                            onClick = { if (!separationState.isSeparating) onSelectMode(mode) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "${mode.stemCount}-Stem",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (mode == SeparationMode.TWO_STEM) "Vocals + Instrumental" else "Vocals, Drums, Bass, Other",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Active Progress or Action Button
            item {
                val activeSong = separationState.selectedSong ?: allSongs.first()
                if (separationState.isSeparating) {
                    val prog = separationState.progress
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 24.dp,
                        accentGlow = ElectricViolet
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularSeparationRing(
                                progress = prog?.progress ?: 0f,
                                stage = prog?.stage ?: "Processing...",
                                etaSec = prog?.estimatedSecondsRemaining ?: 0,
                                usedOnnx = prog?.usedOnnxModel ?: false
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = onCancelSeparation,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (separationState.selectedSong == null) onSelectSong(activeSong)
                            onStartSeparation()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("studio_start_separation_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Separate \"${activeSong.title}\"",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                separationState.errorMessage?.let { err ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Completed Stems
            if (separationState.completedStems.isNotEmpty() && separationState.selectedSong != null) {
                val song = separationState.selectedSong
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Separated Stems", style = MaterialTheme.typography.titleLarge)
                        Button(
                            onClick = { onOpenInMixer(song) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.testTag("studio_open_mixer_button")
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Mixer", color = MaterialTheme.colorScheme.onSecondary)
                        }
                    }
                }

                items(separationState.completedStems, key = { it.id }) { stem ->
                    val color = stemColor(stem.stemType)
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        accentGlow = color
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(color.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = color)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stem.stemType.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = color
                                )
                                Text(
                                    text = "WAV • ${formatBytes(stem.fileSizeBytes)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onPlayStem(song, stem) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Play ${stem.stemType.label} stem"
                                )
                            }
                            IconButton(
                                onClick = {
                                    pendingExportStem = stem
                                    val safeName = "${song.title}_${stem.stemType.label}.wav"
                                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                    exportLauncher.launch(safeName)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Export ${stem.stemType.label} WAV"
                                )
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
fun StemMixerScreen(
    mixerState: StemMixerUiState,
    separatedSongs: List<SongEntity>,
    onLoadSong: (SongEntity) -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSetVolume: (String, Float) -> Unit,
    onToggleMute: (String) -> Unit,
    onToggleSolo: (String) -> Unit,
    onApplyPreset: (MixerPreset) -> Unit,
    onOpenStudio: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Stem Mixer", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Sample-accurate synchronized multi-track console",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (separatedSongs.isEmpty()) {
            item {
                EmptyLibraryState(
                    title = "No Separated Stems Yet",
                    subtitle = "Split a track in Separation Studio first, then mix Vocals, Drums, Bass, and Other here in real time.",
                    actionLabel = "Go to Separation Studio",
                    onAction = onOpenStudio
                )
            }
        } else {
            // Song selector for mixer
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(separatedSongs, key = { it.id }) { song ->
                        val active = mixerState.song?.id == song.id
                        FilterChip(
                            selected = active,
                            onClick = { onLoadSong(song) },
                            label = { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            if (mixerState.isLoading) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text("Loading synchronized stem buffers...", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            } else if (mixerState.channels.isNotEmpty()) {
                // Preset Mode Bar: Full Mix, Karaoke, Acapella
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetButton(
                            label = "Full Mix",
                            selected = mixerState.activePreset == MixerPreset.FULL_MIX,
                            onClick = { onApplyPreset(MixerPreset.FULL_MIX) },
                            modifier = Modifier.weight(1f)
                        )
                        PresetButton(
                            label = "Karaoke",
                            selected = mixerState.activePreset == MixerPreset.KARAOKE,
                            onClick = { onApplyPreset(MixerPreset.KARAOKE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mixer_karaoke_button")
                        )
                        PresetButton(
                            label = "Acapella",
                            selected = mixerState.activePreset == MixerPreset.ACAPELLA,
                            onClick = { onApplyPreset(MixerPreset.ACAPELLA) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mixer_acapella_button")
                        )
                    }
                }

                // Master Transport Card
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        accentGlow = ElectricViolet
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onTogglePlay()
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("mixer_play_pause_button")
                                    ) {
                                        Icon(
                                            imageVector = if (mixerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (mixerState.isPlaying) "Pause mix" else "Play mix",
                                            tint = Color.White
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mixerState.song?.title ?: "",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatDurationMs(mixerState.positionMs)} / ${formatDurationMs(mixerState.durationMs)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            val dur = mixerState.durationMs.coerceAtLeast(1L)
                            Slider(
                                value = (mixerState.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                                onValueChange = { frac -> onSeekTo((frac * dur).toLong()) }
                            )
                        }
                    }
                }

                // Stem Channel Strips
                items(mixerState.channels, key = { it.stem.id }) { channel ->
                    StemChannelCard(
                        channel = channel,
                        onVolumeChange = { v -> onSetVolume(channel.stem.id, v) },
                        onToggleMute = { onToggleMute(channel.stem.id) },
                        onToggleSolo = { onToggleSolo(channel.stem.id) }
                    )
                }
            } else {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { separatedSongs.firstOrNull()?.let(onLoadSong) }
                    ) {
                        Text(
                            text = "Tap a track above to load its stems into the mixer.",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(92.dp)) }
    }
}

@Composable
private fun PresetButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 14.dp,
        accentGlow = if (selected) ElectricViolet else null,
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun StemChannelCard(
    channel: StemChannelState,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit
) {
    val color = stemColor(channel.stem.stemType)
    val haptic = LocalHapticFeedback.current

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        accentGlow = if (channel.isSoloed) color else null
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = channel.stem.stemType.label,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(channel.volume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = color
                )
                Spacer(modifier = Modifier.width(10.dp))
                // Mute Button (48dp touch target)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (channel.isMuted) MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleMute()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "M",
                        fontWeight = FontWeight.Bold,
                        color = if (channel.isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                // Solo Button (48dp touch target)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (channel.isSoloed) color.copy(alpha = 0.28f)
                            else MaterialTheme.colorScheme.surface
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSolo()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "S",
                        fontWeight = FontWeight.Bold,
                        color = if (channel.isSoloed) color else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Slider(
                value = channel.volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1.5f,
                colors = SliderDefaults.colors(
                    thumbColor = color,
                    activeTrackColor = color
                )
            )
            LinearProgressIndicator(
                progress = { channel.level.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = color,
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            )
        }
    }
}
