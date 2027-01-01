package com.mono.cinema.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mono.cinema.core.model.AppSettings
import com.mono.cinema.core.model.CustomTextOverlay
import com.mono.cinema.core.model.SubtitleStyle
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.monoDataStore: DataStore<Preferences> by preferencesDataStore(name = "mono_settings")

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val settingsKey = stringPreferencesKey("app_settings_json")

    val settingsFlow: Flow<AppSettings> = context.monoDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val raw = prefs[settingsKey]
            if (raw.isNullOrBlank()) {
                AppSettings()
            } else {
                runCatching { json.decodeFromString<AppSettings>(raw) }
                    .getOrDefault(AppSettings())
            }
        }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.monoDataStore.edit { prefs ->
            val current = prefs[settingsKey]?.let {
                runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull()
            } ?: AppSettings()
            prefs[settingsKey] = json.encodeToString(transform(current))
        }
    }

    suspend fun setSettings(settings: AppSettings) {
        context.monoDataStore.edit { prefs ->
            prefs[settingsKey] = json.encodeToString(settings)
        }
    }

    suspend fun updateSubtitleStyle(transform: (SubtitleStyle) -> SubtitleStyle) {
        updateSettings { it.copy(subtitleStyle = transform(it.subtitleStyle)) }
    }

    suspend fun updateCustomOverlay(transform: (CustomTextOverlay) -> CustomTextOverlay) {
        updateSettings { it.copy(customOverlay = transform(it.customOverlay)) }
    }
}
