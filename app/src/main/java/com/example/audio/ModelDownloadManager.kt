package com.example.audio

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data class CheckingSize(val url: String) : ModelDownloadState
    data class AwaitingConfirmation(val url: String, val sizeBytes: Long?) : ModelDownloadState
    data class Downloading(val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : ModelDownloadState
    data class Ready(val filePath: String, val sizeBytes: Long) : ModelDownloadState
    data class Error(val message: String) : ModelDownloadState
}

class ModelDownloadManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _state = MutableStateFlow<ModelDownloadState>(ModelDownloadState.Idle)
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    private val modelsDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    suspend fun inspectModelUrl(url: String) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            _state.value = ModelDownloadState.Error("Please enter a valid http(s) ONNX model URL.")
            return
        }
        _state.value = ModelDownloadState.CheckingSize(trimmed)
        withContext(Dispatchers.IO) {
            try {
                val headReq = Request.Builder().url(trimmed).head().build()
                val contentLength = client.newCall(headReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Server returned HTTP ${resp.code}")
                    }
                    resp.header("Content-Length")?.toLongOrNull()
                }
                _state.value = ModelDownloadState.AwaitingConfirmation(trimmed, contentLength)
            } catch (e: Exception) {
                _state.value = ModelDownloadState.Error(
                    e.message ?: "Could not reach model URL. Check your connection or URL."
                )
            }
        }
    }

    suspend fun downloadAndCacheModel(url: String): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        try {
            val fileName = url.substringAfterLast('/').substringBefore('?')
                .ifBlank { "stem_model.onnx" }
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val targetFile = File(modelsDir, fileName)
            if (targetFile.exists() && targetFile.length() > 1024L) {
                _state.value = ModelDownloadState.Ready(targetFile.absolutePath, targetFile.length())
                return@withContext Result.success(targetFile.absolutePath to targetFile.length())
            }

            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IllegalStateException("Empty response body")
                val totalBytes = body.contentLength().coerceAtLeast(-1L)
                val tempFile = File(modelsDir, "$fileName.part")
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val progress = if (totalBytes > 0) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            _state.value = ModelDownloadState.Downloading(progress, downloaded, totalBytes)
                        }
                    }
                }
                if (targetFile.exists()) targetFile.delete()
                tempFile.renameTo(targetFile)
                val finalSize = targetFile.length()
                _state.value = ModelDownloadState.Ready(targetFile.absolutePath, finalSize)
                Result.success(targetFile.absolutePath to finalSize)
            }
        } catch (e: Exception) {
            _state.value = ModelDownloadState.Error(
                "Model download failed: ${e.message ?: "Unknown network error"}"
            )
            Result.failure(e)
        }
    }

    fun dismissPrompt() {
        _state.value = ModelDownloadState.Idle
    }

    fun clearCachedModels(): Long {
        var freed = 0L
        modelsDir.listFiles()?.forEach { file ->
            freed += file.length()
            file.delete()
        }
        _state.value = ModelDownloadState.Idle
        return freed
    }
}
