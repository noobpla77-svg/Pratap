package com.example.data.repo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.audio.AudioCodecHelper
import com.example.data.db.PlaylistDao
import com.example.data.db.PlaylistEntity
import com.example.data.db.PlaylistSongCrossRef
import com.example.data.db.PlaylistWithSongs
import com.example.data.db.SongDao
import com.example.data.db.SongEntity
import com.example.data.db.StemDao
import com.example.data.db.StemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class StorageStats(
    val audioBytes: Long,
    val stemsBytes: Long,
    val modelBytes: Long,
    val totalBytes: Long
)

class MusicRepository(
    private val context: Context,
    private val songDao: SongDao,
    private val stemDao: StemDao,
    private val playlistDao: PlaylistDao
) {
    val allSongs: Flow<List<SongEntity>> = songDao.observeAllSongs()
    val recentSongs: Flow<List<SongEntity>> = songDao.observeRecentSongs()
    val favorites: Flow<List<SongEntity>> = songDao.observeFavorites()
    val allStems: Flow<List<StemEntity>> = stemDao.observeAllStems()
    val playlistsWithSongs: Flow<List<PlaylistWithSongs>> = playlistDao.observePlaylistsWithSongs()

    private val audioDir: File
        get() = File(context.filesDir, "audio").apply { mkdirs() }
    private val artworkDir: File
        get() = File(context.filesDir, "artwork").apply { mkdirs() }
    private val stemsDir: File
        get() = File(context.filesDir, "stems").apply { mkdirs() }
    private val modelsDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    fun observeStemsForSong(songId: String): Flow<List<StemEntity>> =
        stemDao.observeStemsForSong(songId)

    suspend fun getSongById(songId: String): SongEntity? = songDao.getSongById(songId)

    suspend fun getStemsForSong(songId: String): List<StemEntity> = stemDao.getStemsForSong(songId)

    suspend fun importAudioUris(uris: List<Uri>): Result<List<SongEntity>> = withContext(Dispatchers.IO) {
        val imported = mutableListOf<SongEntity>()
        val supportedExts = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus")
        try {
            for (uri in uris) {
                val (displayName, reportedSize) = queryDisplayNameAndSize(uri)
                val ext = displayName.substringAfterLast('.', "").lowercase()
                val mime = context.contentResolver.getType(uri)?.lowercase() ?: ""
                if (ext.isNotBlank() && ext !in supportedExts && !mime.startsWith("audio/")) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Unsupported audio format: $displayName. Supported: MP3, WAV, FLAC, M4A, AAC.")
                    )
                }

                val songId = UUID.randomUUID().toString()
                val safeExt = ext.ifBlank { mimeToExt(mime) }
                val destFile = File(audioDir, "$songId.$safeExt")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 32768)
                    }
                } ?: throw IllegalStateException("Could not read selected file: $displayName")

                val retriever = MediaMetadataRetriever()
                var title = displayName.substringBeforeLast('.').ifBlank { "Untitled Track" }
                var artist = "Unknown Artist"
                var album = "Local Import"
                var durationMs = 0L
                var artworkPath: String? = null
                var dominantColor = 0xFF8B5CF6L

                try {
                    retriever.setDataSource(destFile.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() }?.let { title = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.takeIf { it.isNotBlank() }?.let { artist = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        ?.takeIf { it.isNotBlank() }?.let { album = it }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.let { durationMs = it }

                    val picBytes = retriever.embeddedPicture
                    if (picBytes != null && picBytes.isNotEmpty()) {
                        val bitmap = BitmapFactory.decodeByteArray(picBytes, 0, picBytes.size)
                        if (bitmap != null) {
                            dominantColor = extractDominantColor(bitmap)
                            val artFile = File(artworkDir, "$songId.jpg")
                            FileOutputStream(artFile).use { out ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                            }
                            bitmap.recycle()
                            artworkPath = artFile.absolutePath
                        }
                    }
                } catch (_: Exception) {
                    // Metadata fallback already initialized
                } finally {
                    retriever.release()
                }

                val peaks = AudioCodecHelper.extractWaveformPeaks(destFile.absolutePath, 56)
                val peaksCsv = peaks.joinToString(",") { "%.2f".format(it) }

                val song = SongEntity(
                    id = songId,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    format = safeExt.uppercase(),
                    fileSizeBytes = destFile.length().coerceAtLeast(reportedSize),
                    localFilePath = destFile.absolutePath,
                    artworkPath = artworkPath,
                    dominantColorArgb = dominantColor,
                    waveformPeaksCsv = peaksCsv
                )
                songDao.insertSong(song)
                imported.add(song)
            }
            Result.success(imported)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(songId: String, current: Boolean) {
        songDao.setFavorite(songId, !current)
    }

    suspend fun markPlayed(songId: String) {
        songDao.updateLastPlayed(songId, System.currentTimeMillis())
    }

    suspend fun deleteSong(song: SongEntity) = withContext(Dispatchers.IO) {
        stemDao.getStemsForSong(song.id).forEach { stem ->
            runCatching { File(stem.filePath).delete() }
        }
        runCatching { File(song.localFilePath).delete() }
        song.artworkPath?.let { runCatching { File(it).delete() } }
        songDao.deleteSong(song.id)
    }

    suspend fun saveSeparatedStems(songId: String, stems: List<StemEntity>) = withContext(Dispatchers.IO) {
        val oldStems = stemDao.getStemsForSong(songId)
        val newPaths = stems.map { it.filePath }.toSet()
        oldStems.forEach { old ->
            if (old.filePath !in newPaths) {
                runCatching { File(old.filePath).delete() }
            }
        }
        stemDao.deleteStemsForSong(songId)
        stemDao.insertStems(stems)
    }

    suspend fun createPlaylist(name: String, description: String = "") {
        val playlist = PlaylistEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            description = description.trim()
        )
        playlistDao.insertPlaylist(playlist)
    }

    suspend fun addSongToPlaylist(playlistId: String, songId: String) {
        playlistDao.addSongToPlaylist(PlaylistSongCrossRef(playlistId = playlistId, songId = songId))
    }

    suspend fun removeSongFromPlaylist(playlistId: String, songId: String) {
        playlistDao.removeSongFromPlaylist(playlistId, songId)
    }

    suspend fun deletePlaylist(playlistId: String) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun exportStemToUri(stem: StemEntity, destinationUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val src = File(stem.filePath)
            if (!src.exists()) throw IllegalStateException("Stem audio file not found.")
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                src.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 32768)
                }
            } ?: throw IllegalStateException("Could not open destination for export.")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun computeStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val audioBytes = dirSize(audioDir) + dirSize(artworkDir)
        val stemsBytes = dirSize(stemsDir)
        val modelBytes = dirSize(modelsDir)
        StorageStats(
            audioBytes = audioBytes,
            stemsBytes = stemsBytes,
            modelBytes = modelBytes,
            totalBytes = audioBytes + stemsBytes + modelBytes
        )
    }

    suspend fun clearStemCache() = withContext(Dispatchers.IO) {
        stemsDir.listFiles()?.forEach { it.deleteRecursively() }
        stemDao.deleteAllStems()
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "audio_track"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    private fun mimeToExt(mime: String): String = when {
        mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
        mime.contains("wav") -> "wav"
        mime.contains("flac") -> "flac"
        mime.contains("mp4") || mime.contains("m4a") -> "m4a"
        mime.contains("aac") -> "aac"
        mime.contains("ogg") -> "ogg"
        else -> "mp3"
    }

    private fun extractDominantColor(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 16, 16, true)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        for (x in 0 until 16) {
            for (y in 0 until 16) {
                val pixel = scaled.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                // Favor vibrant pixels over pure black/white
                val saturation = maxOf(r, g, b) - minOf(r, g, b)
                val weight = 1 + saturation / 16
                rSum += r * weight
                gSum += g * weight
                bSum += b * weight
                count += weight
            }
        }
        scaled.recycle()
        if (count == 0L) return 0xFF8B5CF6L
        val r = (rSum / count).toInt().coerceIn(24, 230)
        val g = (gSum / count).toInt().coerceIn(20, 210)
        val b = (bSum / count).toInt().coerceIn(40, 245)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }
}
