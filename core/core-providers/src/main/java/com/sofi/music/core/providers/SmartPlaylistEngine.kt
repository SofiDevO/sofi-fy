package com.sofi.music.core.providers

import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.dao.PlaylistDao
import com.sofi.music.core.database.entity.SmartPlaylistEntity
import com.sofi.music.core.database.mapper.toDomain
import com.sofi.music.core.model.RuleCombinator
import com.sofi.music.core.model.SmartField
import com.sofi.music.core.model.SmartOperator
import com.sofi.music.core.model.SmartPlaylist
import com.sofi.music.core.model.SmartRule
import com.sofi.music.core.model.SmartRuleSet
import com.sofi.music.core.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local-only smart playlists. Rules are evaluated against the Room
 * cache and recomputed on every library change, so listening stats (rating,
 * play count, last played) update the view automatically. Nothing is sent to
 * a server: these are views, not rows in `playlists`.
 */
@Singleton
class SmartPlaylistEngine @Inject constructor(
    private val libraryDao: LibraryDao,
    private val playlistDao: PlaylistDao,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeSmartPlaylists(): Flow<List<SmartPlaylist>> = combine(
        playlistDao.observeSmartPlaylists(),
        libraryDao.observeSongs(null),
    ) { entities, songRows ->
        val songs = songRows.map { it.toDomain() }
        entities.map { it.toDomain(songs) }
    }

    fun observeSmartPlaylist(id: String): Flow<SmartPlaylist?> = combine(
        playlistDao.observeSmartPlaylists(),
        libraryDao.observeSongs(null),
    ) { entities, songRows ->
        val songs = songRows.map { it.toDomain() }
        entities.firstOrNull { it.id == id }?.toDomain(songs)
    }

    suspend fun evaluate(rules: SmartRuleSet): List<Song> = withContext(Dispatchers.Default) {
        val songs = libraryDao.getAllSongs().map { it.toDomain() }
        applyRules(songs, rules, System.currentTimeMillis())
    }

    suspend fun createSmartPlaylist(
        name: String,
        description: String? = null,
        rules: SmartRuleSet,
    ): SmartPlaylist = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entity = SmartPlaylistEntity(
            id = "SP_${UUID.randomUUID()}",
            name = name,
            description = description,
            rulesJson = json.encodeToString(rules),
            createdAt = now,
            updatedAt = now,
        )
        playlistDao.upsertSmartPlaylist(entity)
        entity.toDomain(emptyList())
    }

    suspend fun updateSmartPlaylist(
        id: String,
        name: String? = null,
        description: String? = null,
        rules: SmartRuleSet? = null,
    ) = withContext(Dispatchers.IO) {
        val entity = playlistDao.getSmartPlaylist(id) ?: return@withContext
        playlistDao.upsertSmartPlaylist(
            entity.copy(
                name = name ?: entity.name,
                description = description ?: entity.description,
                rulesJson = rules?.let { json.encodeToString(it) } ?: entity.rulesJson,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteSmartPlaylist(id: String) = withContext(Dispatchers.IO) {
        playlistDao.deleteSmartPlaylist(id)
    }

    // ---------- Internals ----------

    private fun SmartPlaylistEntity.toDomain(songs: List<Song>): SmartPlaylist {
        val rules = runCatching { json.decodeFromString<SmartRuleSet>(rulesJson) }
            .getOrDefault(SmartRuleSet())
        return SmartPlaylist(
            id = id,
            name = name,
            description = description,
            rules = rules,
            songs = applyRules(songs, rules, System.currentTimeMillis()),
        )
    }

    private fun applyRules(songs: List<Song>, rules: SmartRuleSet, now: Long): List<Song> {
        if (rules.rules.isEmpty()) return songs
        return songs.filter { song ->
            val results = rules.rules.map { matches(song, it, now) }
            when (rules.combinator) {
                RuleCombinator.AND -> results.all { it }
                RuleCombinator.OR -> results.any { it }
            }
        }
    }

    private fun matches(song: Song, rule: SmartRule, now: Long): Boolean {
        return when (rule.field) {
            SmartField.RATING -> compareInt(song.rating ?: 0, rule)
            SmartField.FAVORITE -> {
                val wantFavorite = rule.value.toBooleanStrictOrNull() ?: (rule.value == "1")
                song.isFavorite == wantFavorite
            }
            SmartField.PLAY_COUNT -> compareInt(song.playCount, rule)
            SmartField.LAST_PLAYED_DAYS -> {
                // Blank value used to default to 0 days, which matched almost
                // every song (fail-open). An incomplete rule must not match.
                val days = rule.value.toLongOrNull() ?: return false
                if (rule.op != SmartOperator.NOT_PLAYED_SINCE) return false
                val cutoff = now - days * 86_400_000L
                val last = song.lastPlayed
                last == null || last.toEpochMilli() < cutoff
            }
            SmartField.DATE_ADDED_DAYS -> {
                val days = rule.value.toLongOrNull() ?: return false
                if (rule.op != SmartOperator.ADDED_WITHIN) return false
                val cutoff = now - days * 86_400_000L
                val added = song.dateAdded
                added != null && added.toEpochMilli() >= cutoff
            }
            SmartField.GENRE -> matchesText(song.genre, rule)
            SmartField.YEAR -> matchesText(song.year?.toString(), rule)
            SmartField.ARTIST -> matchesText(song.artist, rule)
        }
    }

    private fun compareInt(value: Int, rule: SmartRule): Boolean {
        val target = rule.value.toIntOrNull() ?: return false
        return when (rule.op) {
            SmartOperator.GTE -> value >= target
            SmartOperator.LTE -> value <= target
            SmartOperator.EQ -> value == target
            else -> false
        }
    }

    private fun matchesText(value: String?, rule: SmartRule): Boolean {
        if (value == null) return false
        return when (rule.op) {
            SmartOperator.IN -> rule.values.any { it.equals(value, ignoreCase = true) }
            SmartOperator.EQ -> rule.value.equals(value, ignoreCase = true)
            else -> false
        }
    }
}
