package com.sofi.music.core.media

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sofi.music.core.model.PlayableTrack
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Un `.preferences_pb` corrupto (proceso matado a mitad de escritura, p. ej.
 * al reinstalar por adb) hacía crashear la app en cuanto se leía el estado de
 * reproducción. DataStore reemplaza el archivo por preferencias vacías en vez
 * de propagar la CorruptionException.
 */
private val Context.playbackDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "playback_state",
    corruptionHandler = ReplaceFileCorruptionHandler {
        Log.w("SofiDataStore", "playback_state corrupto; se reinicia vacío")
        emptyPreferences()
    },
)

/**
 * Two save shapes (playback-position-persist-restore):
 * - heavy: full queue + position, on lifecycle edges (pause, transition, teardown)
 * - light: id + position only, riding the progress loop every 5 s
 */
@Singleton
class PlaybackPersistence @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val queueKey = stringPreferencesKey("queue_json")
    private val trackIdKey = stringPreferencesKey("last_track_id")
    private val positionKey = longPreferencesKey("last_position_ms")

    suspend fun saveQueue(tracks: List<PlayableTrack>, currentTrackId: String?, positionMs: Long) {
        context.playbackDataStore.edit { prefs ->
            prefs[queueKey] = json.encodeToString(tracks)
            currentTrackId?.let { prefs[trackIdKey] = it }
            positionKey.let { key -> prefs[key] = positionMs.coerceAtLeast(0L) }
        }
    }

    suspend fun savePosition(trackId: String?, positionMs: Long) {
        if (trackId == null) return
        context.playbackDataStore.edit { prefs ->
            prefs[trackIdKey] = trackId
            prefs[positionKey] = positionMs.coerceAtLeast(0L)
        }
    }

    data class SavedSession(val tracks: List<PlayableTrack>, val trackId: String?, val positionMs: Long)

    suspend fun load(): SavedSession? = try {
        val prefs = context.playbackDataStore.data.first()
        val raw = prefs[queueKey] ?: return null
        val tracks = json.decodeFromString<List<PlayableTrack>>(raw).takeIf { it.isNotEmpty() }
            ?: return null
        SavedSession(
            tracks = tracks,
            trackId = prefs[trackIdKey],
            positionMs = prefs[positionKey] ?: 0L,
        )
    } catch (e: Exception) {
        null
    }

    suspend fun clear() {
        context.playbackDataStore.edit { it.clear() }
    }
}
