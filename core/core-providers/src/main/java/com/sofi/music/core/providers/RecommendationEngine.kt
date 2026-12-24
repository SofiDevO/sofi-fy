package com.sofi.music.core.providers

import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Song
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.exp
import kotlin.math.ln
import kotlin.random.Random

/**
 * Native taste profile computed purely from the local Room cache (favorites,
 * play counts, ratings, recency, genre/artist/album). No network, no extra
 * storage, no server capability required: works identically for Navidrome,
 * Jellyfin and the local library, online or offline.
 *
 * Songs are ranked by genre + artist + album affinity with a discovery bonus
 * for unheard tracks and diversity caps so one artist or album cannot flood
 * the list. Given [seed], the output is deterministic.
 */
@Singleton
class RecommendationEngine @Inject constructor() {

    fun recommendSongs(
        songs: List<Song>,
        favoriteAlbums: List<Album> = emptyList(),
        favoriteArtists: List<Artist> = emptyList(),
        limit: Int = 25,
        seed: Long = 0L,
    ): List<Song> {
        if (songs.isEmpty() || limit <= 0) return emptyList()
        val now = Instant.now()
        val genreScore = HashMap<String, Double>()
        val artistScore = HashMap<String, Double>()
        val albumScore = HashMap<String, Double>()

        fun add(map: MutableMap<String, Double>, key: String?, value: Double) {
            val normalized = key?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return
            map[normalized] = (map[normalized] ?: 0.0) + value
        }

        for (song in songs) {
            val days = song.lastPlayed?.let { maxOf(0L, ChronoUnit.DAYS.between(it, now)) }
            val recency = if (days == null) 0.0 else 1.4 * exp(-days / 45.0)
            val weight = 0.8 +
                (if (song.isFavorite) 3.0 else 0.0) +
                1.4 * ln(1.0 + song.playCount) +
                0.6 * (song.rating ?: 0) +
                recency
            add(genreScore, song.genre, weight)
            add(artistScore, song.artistId ?: song.artist, weight)
            add(albumScore, song.albumId ?: song.album, weight)
        }
        // Favorite albums and artists amplify their whole cluster.
        for (album in favoriteAlbums) {
            add(artistScore, album.artistId ?: album.artist, 5.0)
            add(albumScore, album.id, 4.0)
            add(genreScore, album.genre, 3.0)
        }
        for (artist in favoriteArtists) {
            add(artistScore, artist.id, 7.0)
        }

        val rng = Random(seed)
        val scored = songs.map { song ->
            val g = genreScore[song.genre?.lowercase()] ?: 0.0
            val a = artistScore[(song.artistId ?: song.artist).lowercase()] ?: 0.0
            val al = albumScore[(song.albumId ?: song.album).lowercase()] ?: 0.0
            val quality = (if (song.isFavorite) 1.2 else 0.0) +
                0.3 * ln(1.0 + song.playCount) + 0.3 * (song.rating ?: 0)
            var score = 0.45 * g + 0.32 * a + 0.13 * al + 0.10 * quality
            val discovery = !song.isFavorite && song.playCount == 0 && song.lastPlayed == null
            if (discovery) score *= 1.20
            // Small deterministic jitter rotates within a taste tier on refresh.
            score *= 0.92 + 0.16 * rng.nextDouble()
            song to score
        }.sortedByDescending { it.second }

        val picked = mutableListOf<Song>()
        val artistCounts = HashMap<String, Int>()
        val albumCounts = HashMap<String, Int>()
        val genreCounts = HashMap<String, Int>()
        for ((song, _) in scored) {
            if (picked.size >= limit) break
            val artistKey = (song.artistId ?: song.artist).lowercase()
            val albumKey = (song.albumId ?: song.album).lowercase()
            val genreKey = song.genre?.lowercase()
            if ((artistCounts[artistKey] ?: 0) >= 3) continue
            if ((albumCounts[albumKey] ?: 0) >= 2) continue
            if (genreKey != null && (genreCounts[genreKey] ?: 0) >= 6) continue
            picked += song
            artistCounts[artistKey] = (artistCounts[artistKey] ?: 0) + 1
            albumCounts[albumKey] = (albumCounts[albumKey] ?: 0) + 1
            if (genreKey != null) genreCounts[genreKey] = (genreCounts[genreKey] ?: 0) + 1
        }
        // Relax diversity caps on small libraries so the section still fills up.
        if (picked.size < limit) {
            val ids = picked.map { it.id }.toSet()
            picked += scored.map { it.first }.filterNot { it.id in ids }.take(limit - picked.size)
        }
        return picked
    }

    /** Albums ranked by the affinity of their songs, favoring discovery. */
    fun recommendAlbums(
        songs: List<Song>,
        albums: List<Album>,
        favoriteAlbums: List<Album> = emptyList(),
        favoriteArtists: List<Artist> = emptyList(),
        limit: Int = 12,
        seed: Long = 0L,
    ): List<Album> {
        if (albums.isEmpty() || limit <= 0) return emptyList()
        val ranked = recommendSongs(
            songs = songs,
            favoriteAlbums = favoriteAlbums,
            favoriteArtists = favoriteArtists,
            limit = songs.size,
            seed = seed,
        )
        val songScore = ranked.reversed().mapIndexed { index, song ->
            (song.albumId ?: song.album).lowercase() to (index + 1).toDouble()
        }.groupingBy { it.first }.fold(0.0) { acc, (_, value) -> acc + value }

        val favoriteAlbumKeys = favoriteAlbums.map { (it.id).lowercase() }.toSet()
        val byKey = albums.associateBy { (it.id).lowercase() }
        val artistCounts = HashMap<String, Int>()
        return songScore.entries
            .mapNotNull { (key, score) ->
                val album = byKey[key] ?: albums.firstOrNull {
                    it.name.equals(key, ignoreCase = true) || it.id.equals(key, ignoreCase = true)
                }
                if (album == null) null else album to score * (if (key in favoriteAlbumKeys) 0.65 else 1.0)
            }
            .sortedByDescending { it.second }
            .mapNotNull { (album, _) ->
                val artistKey = (album.artistId ?: album.artist).lowercase()
                if ((artistCounts[artistKey] ?: 0) >= 2) null
                else {
                    artistCounts[artistKey] = (artistCounts[artistKey] ?: 0) + 1
                    album
                }
            }
            .take(limit)
    }
}
