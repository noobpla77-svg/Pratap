package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class StemType(val label: String) {
    VOCALS("Vocals"),
    DRUMS("Drums"),
    BASS("Bass"),
    OTHER("Other"),
    INSTRUMENTAL("Instrumental")
}

enum class SeparationMode(val label: String, val stemCount: Int) {
    TWO_STEM("2-Stem (Vocals + Instrumental)", 2),
    FOUR_STEM("4-Stem (Vocals, Drums, Bass, Other)", 4)
}

enum class SeparationQuality(val label: String, val fftSize: Int, val hopFraction: Int, val description: String) {
    FAST("Fast", 1024, 2, "Quick separation for fast previews"),
    BALANCED("Balanced", 2048, 4, "Recommended quality and speed"),
    HIGH("High", 4096, 4, "Highest spectral precision")
}

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val format: String,
    val fileSizeBytes: Long,
    val localFilePath: String,
    val artworkPath: String?,
    val dominantColorArgb: Long,
    val waveformPeaksCsv: String,
    val isFavorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = 0L
)

@Entity(
    tableName = "stems",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("songId")]
)
data class StemEntity(
    @PrimaryKey val id: String,
    val songId: String,
    val stemType: StemType,
    val filePath: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val sampleRate: Int,
    val channels: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "songId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("songId")]
)
data class PlaylistSongCrossRef(
    val playlistId: String,
    val songId: String,
    val addedAt: Long = System.currentTimeMillis()
)
