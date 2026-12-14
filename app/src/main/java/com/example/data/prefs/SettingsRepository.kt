package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.db.SeparationQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "splittone_prefs")

data class UserSettings(
    val isDarkTheme: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val separationQuality: SeparationQuality = SeparationQuality.BALANCED,
    val onnxModelUrl: String = DEFAULT_ONNX_MODEL_URL,
    val cachedModelPath: String? = null,
    val cachedModelSizeBytes: Long = 0L
) {
    companion object {
        const val DEFAULT_ONNX_MODEL_URL =
            "https://huggingface.co/spaces/abidlabs/music-separation/resolve/main/htdemucs_int8.onnx"
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SEPARATION_QUALITY = stringPreferencesKey("separation_quality")
        val ONNX_MODEL_URL = stringPreferencesKey("onnx_model_url")
        val CACHED_MODEL_PATH = stringPreferencesKey("cached_model_path")
        val CACHED_MODEL_SIZE = longPreferencesKey("cached_model_size")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val qualityName = prefs[Keys.SEPARATION_QUALITY] ?: SeparationQuality.BALANCED.name
        val quality = runCatching { SeparationQuality.valueOf(qualityName) }
            .getOrDefault(SeparationQuality.BALANCED)
        UserSettings(
            isDarkTheme = prefs[Keys.IS_DARK_THEME] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            separationQuality = quality,
            onnxModelUrl = prefs[Keys.ONNX_MODEL_URL] ?: UserSettings.DEFAULT_ONNX_MODEL_URL,
            cachedModelPath = prefs[Keys.CACHED_MODEL_PATH],
            cachedModelSizeBytes = prefs[Keys.CACHED_MODEL_SIZE] ?: 0L
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.IS_DARK_THEME] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setSeparationQuality(quality: SeparationQuality) {
        context.dataStore.edit { it[Keys.SEPARATION_QUALITY] = quality.name }
    }

    suspend fun setOnnxModelUrl(url: String) {
        context.dataStore.edit { it[Keys.ONNX_MODEL_URL] = url.trim() }
    }

    suspend fun setCachedModel(path: String?, sizeBytes: Long) {
        context.dataStore.edit {
            if (path == null) {
                it.remove(Keys.CACHED_MODEL_PATH)
                it[Keys.CACHED_MODEL_SIZE] = 0L
            } else {
                it[Keys.CACHED_MODEL_PATH] = path
                it[Keys.CACHED_MODEL_SIZE] = sizeBytes
            }
        }
    }
}
