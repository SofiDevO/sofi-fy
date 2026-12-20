package com.sofi.music.core.datastore

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import com.sofi.music.core.model.StreamQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Ver nota de corrupción en `PlaybackPersistence`: mismo patrón en los 3 stores. */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "app_settings",
    corruptionHandler = ReplaceFileCorruptionHandler {
        Log.w("SofiDataStore", "app_settings corrupto; se reinicia vacío")
        emptyPreferences()
    },
)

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

    // ---------- Downloads (UC-04) ----------

    /** Reserved smart-cache size in MB. 0 = cache disabled. */
    suspend fun setCacheLimitMb(mb: Int) {
        context.settingsDataStore.edit { it[cacheLimitKey] = mb }
    }

    fun observeCacheLimitMb(): Flow<Int> =
        context.settingsDataStore.data.map { prefs -> prefs[cacheLimitKey] ?: DEFAULT_CACHE_LIMIT_MB }

    /** Default format offered in the Download Sheet (Opus per product decision). */
    fun observeDefaultDownloadFormat(): Flow<String> =
        context.settingsDataStore.data.map { prefs -> prefs[downloadFormatKey] ?: "OPUS" }

    suspend fun setDefaultDownloadFormat(format: String) {
        context.settingsDataStore.edit { it[downloadFormatKey] = format }
    }

    // ---------- Sharing (UC-08 / Fase 6) ----------

    /**
     * Text format used for shared songs (recommendation text only — never a
     * streaming link, the receiver would have no access).
     */
    fun observeShareTextFormat(): Flow<String> =
        context.settingsDataStore.data.map { prefs -> prefs[shareTextFormatKey] ?: DEFAULT_SHARE_TEXT_FORMAT }

    suspend fun setShareTextFormat(format: String) {
        context.settingsDataStore.edit { it[shareTextFormatKey] = format }
    }

    // ---------- Personalización (UC-09 / Fase 7) ----------

    /** Multiplier applied to glass tint/border opacity (0 = flat, >1 = more glass). */
    fun observeGlassIntensity(): Flow<Float> =
        context.settingsDataStore.data.map { prefs -> prefs[glassIntensityKey] ?: DEFAULT_GLASS_INTENSITY }

    suspend fun setGlassIntensity(value: Float) {
        context.settingsDataStore.edit { it[glassIntensityKey] = value.coerceIn(0f, MAX_GLASS_INTENSITY) }
    }

    /** Stronger glass opacity/borders for legibility (accessibility option). */
    fun observeHighContrast(): Flow<Boolean> =
        context.settingsDataStore.data.map { prefs -> prefs[highContrastKey] ?: false }

    suspend fun setHighContrast(enabled: Boolean) {
        context.settingsDataStore.edit { it[highContrastKey] = enabled }
    }

    /** Background color (ARGB) used while the Custom base theme is selected. */
    fun observeCustomBaseColor(): Flow<Long> =
        context.settingsDataStore.data.map { prefs ->
            prefs[customBaseColorKey] ?: DEFAULT_CUSTOM_BASE_COLOR
        }

    suspend fun setCustomBaseColor(argb: Long) {
        context.settingsDataStore.edit { it[customBaseColorKey] = argb }
    }

    /** Home layout codec (see HomeSectionConfig): order, visibility and style. */
    fun observeHomeSections(): Flow<String> =
        context.settingsDataStore.data.map { prefs -> prefs[homeSectionsKey] ?: "" }

    suspend fun setHomeSections(encoded: String) {
        context.settingsDataStore.edit { it[homeSectionsKey] = encoded }
    }

    private val cacheLimitKey = androidx.datastore.preferences.core.intPreferencesKey("cache_limit_mb")
    private val recentSearchesKey = androidx.datastore.preferences.core.stringPreferencesKey("recent_searches")
    private val maxRecentSearches = 10

    /** P0-59: recent searches, most-recent-first, persisted across restarts. */
    fun observeRecentSearches(): Flow<List<String>> =
        context.settingsDataStore.data.map { prefs ->
            prefs[recentSearchesKey]?.split('\u001F')?.filter { it.isNotBlank() }.orEmpty()
        }

    suspend fun addRecentSearch(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[recentSearchesKey]?.split('\u001F')?.filter { it.isNotBlank() }.orEmpty()
            prefs[recentSearchesKey] = (listOf(q) + current.filter { !it.equals(q, ignoreCase = true) })
                .take(maxRecentSearches)
                .joinToString("\u001F")
        }
    }

    suspend fun removeRecentSearch(query: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[recentSearchesKey]?.split('\u001F')?.filter { it.isNotBlank() }.orEmpty()
            prefs[recentSearchesKey] = current.filter { !it.equals(query, ignoreCase = true) }.joinToString("\u001F")
        }
    }

    suspend fun clearRecentSearches() {
        context.settingsDataStore.edit { it.remove(recentSearchesKey) }
    }
    private val downloadFormatKey = androidx.datastore.preferences.core.stringPreferencesKey("download_format")
    private val shareTextFormatKey = androidx.datastore.preferences.core.stringPreferencesKey("share_text_format")
    private val glassIntensityKey = androidx.datastore.preferences.core.floatPreferencesKey("glass_intensity")
    private val highContrastKey = androidx.datastore.preferences.core.booleanPreferencesKey("high_contrast")
    private val customBaseColorKey = androidx.datastore.preferences.core.longPreferencesKey("custom_base_color")
    private val homeSectionsKey = androidx.datastore.preferences.core.stringPreferencesKey("home_sections")

    /** V1.1-3: global animations switch (UC-09). */
    private val animationsEnabledKey = androidx.datastore.preferences.core.booleanPreferencesKey("animations_enabled")

    fun observeAnimationsEnabled(): Flow<Boolean> =
        context.settingsDataStore.data.map { prefs -> prefs[animationsEnabledKey] ?: true }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[animationsEnabledKey] = enabled }
    }

    /** P1-17: keep playing similar music when the queue ends (radio autoplay). */
    private val radioAutoplayKey = androidx.datastore.preferences.core.booleanPreferencesKey("radio_autoplay")

    fun observeRadioAutoplay(): Flow<Boolean> =
        context.settingsDataStore.data.map { prefs -> prefs[radioAutoplayKey] ?: true }

    suspend fun setRadioAutoplay(enabled: Boolean) {
        context.settingsDataStore.edit { it[radioAutoplayKey] = enabled }
    }

    /** P1-21: streaming quality (downloads keep their own format). */
    private val streamQualityKey = androidx.datastore.preferences.core.stringPreferencesKey("stream_quality")

    fun observeStreamQuality(): Flow<StreamQuality> =
        context.settingsDataStore.data.map { prefs -> StreamQuality.from(prefs[streamQualityKey]) }

    suspend fun setStreamQuality(quality: StreamQuality) {
        context.settingsDataStore.edit { it[streamQualityKey] = quality.name }
    }

    /**
     * Option A: online lyrics lookup (LRCLIB) when no provider has lyrics.
     * Off by default: it sends artist/title to a public service.
     */
    private val onlineLyricsKey = androidx.datastore.preferences.core.booleanPreferencesKey("online_lyrics")

    fun observeOnlineLyricsEnabled(): Flow<Boolean> =
        context.settingsDataStore.data.map { prefs -> prefs[onlineLyricsKey] ?: false }

    suspend fun setOnlineLyricsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[onlineLyricsKey] = enabled }
    }

    /** P1-20: selected library/folder ID; null = all libraries. */
    private val musicFolderIdKey = androidx.datastore.preferences.core.stringPreferencesKey("music_folder_id")

    fun observeMusicFolderId(): Flow<String?> =
        context.settingsDataStore.data.map { prefs -> prefs[musicFolderIdKey] }

    suspend fun setMusicFolderId(folderId: String?) {
        context.settingsDataStore.edit { prefs ->
            if (folderId.isNullOrBlank()) prefs.remove(musicFolderIdKey)
            else prefs[musicFolderIdKey] = folderId
        }
    }

    // ---------- Offline mode (Fase C) ----------

    /**
     * Manual offline switch. The effective state is `manual || !isOnline`, so
     * losing the network filters the UI without ever flipping this preference:
     * content reappears automatically when connectivity returns.
     */
    private val offlineModeKey = androidx.datastore.preferences.core.booleanPreferencesKey("offline_mode")

    fun observeOfflineMode(): Flow<Boolean> =
        context.settingsDataStore.data.map { prefs -> prefs[offlineModeKey] ?: false }

    suspend fun setOfflineMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[offlineModeKey] = enabled }
    }

    companion object {
        /** 2 GB reserved for the smart cache by default. */
        const val DEFAULT_CACHE_LIMIT_MB = 2048

        /** "Title — Artist" by default; album is added with the full format. */
        const val DEFAULT_SHARE_TEXT_FORMAT = "TITLE_ARTIST"

        /** 1.0 = the approved mockup look; 0 removes the glass effect. */
        const val DEFAULT_GLASS_INTENSITY = 1f
        const val MAX_GLASS_INTENSITY = 1.5f

        /** Midnight background; matches BaseTheme.Custom's default. */
        const val DEFAULT_CUSTOM_BASE_COLOR = 0xFF0D1117L
    }
}
