package com.marktime.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.marktime.core.model.SceneMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "marktime_settings")

data class AppSettings(
    val selectedFilterId: String = "original",
    val defaultSceneMode: SceneMode = SceneMode.LIFE,
    val selectedWatermarkId: String = "",
    val workProjectName: String = "",
    val jpegQuality: Int = 96,
)

class SettingsRepository(context: Context) {
    private val appContext = context.applicationContext

    private val preferences: Flow<Preferences> = appContext.settingsDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    val selectedFilterId: Flow<String> = preferences.map {
        it[Keys.selectedFilterId] ?: DEFAULT_FILTER_ID
    }

    val defaultSceneMode: Flow<SceneMode> = preferences.map {
        val raw = it[Keys.defaultSceneMode] ?: SceneMode.LIFE.name
        runCatching { SceneMode.valueOf(raw) }.getOrDefault(SceneMode.LIFE)
    }

    val selectedWatermarkId: Flow<String> = preferences.map {
        it[Keys.selectedWatermarkId] ?: ""
    }

    val workProjectName: Flow<String> = preferences.map {
        it[Keys.workProjectName] ?: ""
    }

    val jpegQuality: Flow<Int> = preferences.map {
        (it[Keys.jpegQuality] ?: DEFAULT_JPEG_QUALITY).coerceIn(60, 100)
    }

    /** Snapshot flow containing every user preference in one object. */
    val settings: Flow<AppSettings> = preferences.map { prefs ->
        AppSettings(
            selectedFilterId = prefs[Keys.selectedFilterId] ?: DEFAULT_FILTER_ID,
            defaultSceneMode = runCatching {
                SceneMode.valueOf(prefs[Keys.defaultSceneMode] ?: SceneMode.LIFE.name)
            }.getOrDefault(SceneMode.LIFE),
            selectedWatermarkId = prefs[Keys.selectedWatermarkId] ?: "",
            workProjectName = prefs[Keys.workProjectName] ?: "",
            jpegQuality = (prefs[Keys.jpegQuality] ?: DEFAULT_JPEG_QUALITY).coerceIn(60, 100),
        )
    }

    suspend fun setSelectedFilterId(value: String) {
        appContext.settingsDataStore.edit { it[Keys.selectedFilterId] = value }
    }

    suspend fun setDefaultSceneMode(value: SceneMode) {
        appContext.settingsDataStore.edit { it[Keys.defaultSceneMode] = value.name }
    }

    suspend fun setSelectedWatermarkId(value: String) {
        appContext.settingsDataStore.edit { it[Keys.selectedWatermarkId] = value }
    }

    suspend fun setWorkProjectName(value: String) {
        appContext.settingsDataStore.edit { it[Keys.workProjectName] = value }
    }

    suspend fun setJpegQuality(value: Int) {
        appContext.settingsDataStore.edit { it[Keys.jpegQuality] = value.coerceIn(60, 100) }
    }

    private object Keys {
        val selectedFilterId = stringPreferencesKey("selected_filter_id")
        val defaultSceneMode = stringPreferencesKey("default_scene_mode")
        val selectedWatermarkId = stringPreferencesKey("selected_watermark_id")
        val workProjectName = stringPreferencesKey("work_project_name")
        val jpegQuality = intPreferencesKey("jpeg_quality")
    }

    private companion object {
        const val DEFAULT_FILTER_ID = "original"
        const val DEFAULT_JPEG_QUALITY = 96
    }
}