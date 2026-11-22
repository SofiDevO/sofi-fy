package com.sofi.music.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore("app_settings")

/**
 * User preferences (UC-09): base theme name, view options.
 * The theme enum mapping lives in the UI layer to keep this module framework-light.
 */
@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val baseThemeKey = stringPreferencesKey("base_theme")

    suspend fun setBaseThemeName(name: String) {
        context.settingsDataStore.edit { it[baseThemeKey] = name }
    }

    fun observeBaseThemeName(): Flow<String> =
        context.settingsDataStore.data.map { prefs ->
            prefs[baseThemeKey] ?: "Midnight"
        }

    suspend fun setNormalizeVolume(enabled: Boolean) {
        context.settingsDataStore.edit { it[normalizeKey] = enabled }
    }

    fun observeNormalizeVolume(): Flow<Boolean> =
        context.settingsDataStore.data.map { prefs -> prefs[normalizeKey] ?: true }

    private val normalizeKey = androidx.datastore.preferences.core.booleanPreferencesKey("normalize_volume")
}
