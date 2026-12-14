package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.PlaylistWithSongs
import com.example.data.db.SongEntity
import com.example.data.db.StemEntity
import com.example.ui.LibraryTab
import com.example.ui.SongSortOption
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.GlassCard
import com.example.ui.components.SongArtwork
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.StemDrumsColor

@Composable
fun HomeScreen(
    allSongs: List<SongEntity>,
    recentSongs: List<SongEntity>,
    allStems: List<StemEntity>,
    playlists: List<PlaylistWithSongs>,
    isImporting: Boolean,
    onImportAudio: () -> Unit,
    onPlaySong: (SongEntity) -> Unit,
    onOpenStudio: (SongEntity?) -> Unit,
    onOpenMixer: (SongEntity) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenPlaylists: () -> Unit
) {
    val separatedSongIds = remember(allStems) { allStems.map { it.songId }.toSet() }
    val separatedSongs = remember(allSongs, separatedSongIds) {
        allSongs.filter { it.id in separatedSongIds }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SplitTone",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "On-device audio & stem studio",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onImportAudio,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("home_import_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import", fontWeight = FontWeight.SemiBold)
                }
            }
            if (isImporting) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        // Featured "Separate a Song" Hero Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_separate_hero_card"),
                cornerRadius = 24.dp,
                accentGlow = ElectricViolet,
                onClick = { onOpenStudio(allSongs.firstOrNull()) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(186.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_studio_1797236277901),
                        contentDescription = "Separation Studio hero artwork",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x660B0B0F),
                                        Color(0xE60B0B0F)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ElectricViolet.copy(alpha = 0.28f))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "STEM SEPARATION STUDIO",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                        Column {
                            Text(
                                text = "Separate a Song",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Extract Vocals, Drums, Bass & Other locally on your device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                    }
                }
            }
        }

        if (allSongs.isEmpty()) {
            item {
                EmptyLibraryState(
                    title = "No Audio Imported Yet",
                    subtitle = "Import MP3, WAV, FLAC, M4A, or AAC files from your device to play, split into stems, and mix.",
                    actionLabel = "Import Local Audio",
                    onAction = onImportAudio
                )
            }
        } else {
            // Recent / Latest Tracks
            item {
                val displayRecent = if (recentSongs.isNotEmpty()) recentSongs else allSongs.take(8)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (recentSongs.isNotEmpty()) "Recently Played" else "Recently Added",
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = onOpenLibrary) {
                        Text("View All")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(displayRecent, key = { it.id }) { song ->
                        GlassCard(
                            modifier = Modifier
                                .width(156.dp)
                                .testTag("home_recent_song_${song.id}"),
                            cornerRadius = 18.dp,
                            accentGlow = Color(song.dominantColorArgb),
                            onClick = { onPlaySong(song) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                SongArtwork(song = song, size = 132.dp, cornerRadius = 14.dp)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Ready to Mix Stems
            if (separatedSongs.isNotEmpty()) {
                item {
                    Text(
                        text = "Ready for Stem Mixer",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        separatedSongs.take(4).forEach { song ->
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 18.dp,
                                accentGlow = StemDrumsColor,
                                onClick = { onOpenMixer(song) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SongArtwork(song = song, size = 48.dp, cornerRadius = 12.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Stems ready • Tap to open console",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = StemDrumsColor
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.Tune,
                                        contentDescription = "Open mixer",
                                        tint = StemDrumsColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Playlists Preview
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Playlists", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onOpenPlaylists) {
                        Text("Manage")
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (playlists.isEmpty()) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenPlaylists
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QueueMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Create your first custom playlist",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(playlists, key = { it.playlist.id }) { item ->
                            GlassCard(
                                modifier = Modifier.width(164.dp),
                                onClick = onOpenPlaylists
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Icon(
                                        imageVector = Icons.Filled.QueueMusic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = item.playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.songs.size} tracks",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
fun LibraryScreen(
    songs: List<SongEntity>,
    activeTab: LibraryTab,
    searchQuery: String,
    sortOption: SongSortOption,
    formatFilter: String,
    playlists: List<PlaylistWithSongs>,
    separatedSongIds: Set<String>,
    onTabSelected: (LibraryTab) -> Unit,
    onSearchChanged: (String) -> Unit,
    onSortChanged: (SongSortOption) -> Unit,
    onFormatFilterChanged: (String) -> Unit,
    onImportAudio: () -> Unit,
    onPlaySong: (SongEntity) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onOpenInStudio: (SongEntity) -> Unit,
    onOpenInMixer: (SongEntity) -> Unit,
    onAddSongToPlaylist: (String, String) -> Unit,
    onDeleteSong: (SongEntity) -> Unit
) {
    var playlistTargetSong by remember { mutableStateOf<SongEntity?>(null) }

    playlistTargetSong?.let { song ->
        AddToPlaylistDialog(
            song = song,
            playlists = playlists,
            onSelectPlaylist = { playlistId -> onAddSongToPlaylist(playlistId, song.id) },
            onDismiss = { playlistTargetSong = null }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Library", style = MaterialTheme.typography.headlineMedium)
            Button(
                onClick = onImportAudio,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("library_import_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Audio")
            }
        }

        TabRow(
            selectedTabIndex = activeTab.ordinal,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            LibraryTab.entries.forEach { tab ->
                Tab(
                    selected = activeTab == tab,
                    onClick = { onTabSelected(tab) },
                    text = { Text(tab.label) },
                    modifier = Modifier.testTag("library_tab_${tab.name.lowercase()}")
                )
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChanged,
            placeholder = { Text("Search tracks, artists, albums...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChanged("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("library_search_input")
        )

        if (activeTab == LibraryTab.SONGS) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SongSortOption.entries) { opt ->
                    FilterChip(
                        selected = sortOption == opt,
                        onClick = { onSortChanged(opt) },
                        label = { Text("Sort: ${opt.label}") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        )
                    )
                }
                val formats = listOf("ALL", "MP3", "WAV", "FLAC", "M4A", "AAC")
                items(formats) { fmt ->
                    FilterChip(
                        selected = formatFilter == fmt,
                        onClick = { onFormatFilterChanged(fmt) },
                        label = { Text(if (fmt == "ALL") "All Formats" else fmt) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (songs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyLibraryState(
                    title = if (searchQuery.isBlank()) "Your Library is Empty" else "No Matching Tracks",
                    subtitle = if (searchQuery.isBlank()) {
                        "Tap Add Audio to import MP3, WAV, FLAC, M4A, or AAC files."
                    } else {
                        "Try clearing your search or format filter."
                    },
                    actionLabel = "Import Audio Files",
                    onAction = onImportAudio
                )
            }
        } else {
            when (activeTab) {
                LibraryTab.SONGS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(songs, key = { it.id }) { song ->
                            SongRowCard(
                                song = song,
                                hasStems = song.id in separatedSongIds,
                                onPlay = { onPlaySong(song) },
                                onToggleFavorite = { onToggleFavorite(song) },
                                onSeparate = { onOpenInStudio(song) },
                                onMix = { onOpenInMixer(song) },
                                onAddToPlaylist = { playlistTargetSong = song },
                                onDelete = { onDeleteSong(song) }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(92.dp)) }
                    }
                }
                LibraryTab.ALBUMS -> {
                    val albums = remember(songs) { songs.groupBy { it.album }.entries.toList() }
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(albums, key = { it.key }) { (album, albumSongs) ->
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { albumSongs.firstOrNull()?.let(onPlaySong) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Album, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(album, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${albumSongs.size} tracks • ${albumSongs.firstOrNull()?.artist ?: ""}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(92.dp)) }
                    }
                }
                LibraryTab.ARTISTS -> {
                    val artists = remember(songs) { songs.groupBy { it.artist }.entries.toList() }
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(artists, key = { it.key }) { (artist, artistSongs) ->
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { artistSongs.firstOrNull()?.let(onPlaySong) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(artist, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${artistSongs.size} tracks",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(92.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
fun SongRowCard(
    song: SongEntity,
    hasStems: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSeparate: () -> Unit,
    onMix: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("song_card_${song.id}"),
        cornerRadius = 18.dp,
        onClick = onPlay
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SongArtwork(song = song, size = 52.dp, cornerRadius = 12.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${song.artist} • ${formatDurationMs(song.durationMs)} • ${song.format}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hasStems) {
                    Text(
                        text = "Stems ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = StemDrumsColor
                    )
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (song.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (song.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Track options"
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Separate Stems") },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onSeparate()
                        }
                    )
                    if (hasStems) {
                        DropdownMenuItem(
                            text = { Text("Open in Stem Mixer") },
                            leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onMix()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Add to Playlist") },
                        leadingIcon = { Icon(Icons.Filled.QueueMusic, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onAddToPlaylist()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Track") },
                        leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}
