package com.sofi.music.core.providers

import com.sofi.music.core.database.entity.AlbumEntity
import com.sofi.music.core.database.entity.ArtistEntity
import com.sofi.music.core.database.entity.SongEntity
import com.sofi.music.core.database.mapper.toDomain
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.MergeIdentity
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song

/**
 * Pure visual-merge helpers: every copy stays in Room, while the UI receives
 * one entry per logical item with `copyIds` pointing at the other copies.
 */
internal object LibraryMerge {

    /**
     * Groups by mergeKey and, for songs, splits by duration so a studio and a
     * live version with the same title never collapse into one row.
     */
    private fun <T> clusterByDuration(items: List<T>, duration: (T) -> Long): List<List<T>> {
        val clusters = mutableListOf<MutableList<T>>()
        items.sortedBy(duration).forEach { item ->
            val itemDuration = duration(item)
            val target = clusters.firstOrNull { cluster ->
                cluster.all { MergeIdentity.durationCompatible(duration(it), itemDuration) }
            }
            if (target != null) target += item else clusters += mutableListOf(item)
        }
        return clusters
    }

    fun mergeSongs(entities: List<SongEntity>): List<Song> =
        mergeDomainSongs(entities.map { it.toDomain() })

    /** Same merge over already-mapped songs (search mixes local + server). */
    fun mergeDomainSongs(songs: List<Song>): List<Song> =
        songs.groupBy { MergeIdentity.songKey(it.title, it.artist) }
            .flatMap { (_, group) -> clusterByDuration(group) { it.duration } }
            .map { cluster ->
                val representative = cluster.maxByOrNull { songScore(it) } ?: cluster.first()
                val allIds = cluster.flatMap { listOf(it.id) + it.copyIds }
                representative.copy(
                    copyIds = allIds.filter { it != representative.id }.distinct(),
                )
            }
            // The same song id can reach here twice with disagreeing metadata
            // (local row vs server copy → different merge groups). Lazy lists
            // key by id, so duplicates crash with "Key was already used".
            .distinctBy { it.id }

    private fun songScore(song: Song): Int =
        (if (!song.coverArtUrl.isNullOrBlank()) 4 else 0) +
            (if (song.artistId != null) 2 else 0) +
            (if (song.providerId == ProviderType.LOCAL.name) 0 else 1) +
            minOf(song.playCount, 5)

    fun mergeDomainAlbums(albums: List<Album>): List<Album> =
        albums.groupBy { MergeIdentity.albumKey(it.name, it.artist) }
            .values.flatMap { group -> clusterAcrossProviders(group) { it.providerId } }
            .map { group ->
                val representative = group.maxByOrNull {
                    (if (!it.coverArtUrl.isNullOrBlank()) 4 else 0) +
                        (if (it.artistId != null) 2 else 0) +
                        minOf(it.songCount, 5)
                } ?: group.first()
                val allIds = group.flatMap { listOf(it.id) + it.copyIds }
                representative.copy(copyIds = allIds.filter { it != representative.id }.distinct())
            }
            // Lazy lists key by id: never hand them two entries with the same id.
            .distinctBy { it.id }

    fun mergeDomainArtists(artists: List<Artist>): List<Artist> =
        artists.groupBy { MergeIdentity.artistKey(it.name) }.values.map { group ->
            val representative = group.maxByOrNull {
                (if (!it.coverArtUrl.isNullOrBlank() || !it.imageUrl.isNullOrBlank()) 4 else 0) +
                    minOf(it.songCount, 5)
            } ?: group.first()
            val allIds = group.flatMap { listOf(it.id) + it.copyIds }
            representative.copy(copyIds = allIds.filter { it != representative.id }.distinct())
        }
            .distinctBy { it.id }

    fun mergeAlbums(entities: List<AlbumEntity>): List<Album> =
        entities.groupBy { it.mergeKey.ifBlank { it.id } }
            .values.flatMap { group -> clusterAcrossProviders(group) { it.providerId } }
            .map { group ->
                val representative = group.maxByOrNull { albumScore(it) } ?: group.first()
                representative.toDomain().copy(
                    copyIds = group.map { it.id }.filter { it != representative.id },
                )
            }
            .distinctBy { it.id }

    /**
     * Splits items sharing a merge key so no cluster holds two copies from the
     * same provider. A provider's own catalog is authoritative: if a server
     * lists an album and its special edition separately, they must stay apart.
     * Only copies from different providers are merged.
     */
    private fun <T> clusterAcrossProviders(items: List<T>, provider: (T) -> String): List<List<T>> {
        val clusters = mutableListOf<MutableList<T>>()
        items.forEach { item ->
            val target = clusters.firstOrNull { cluster ->
                cluster.none { provider(it) == provider(item) }
            }
            if (target != null) target += item else clusters += mutableListOf(item)
        }
        return clusters
    }

    /**
     * Copies that belong to the same visual album as [albumId]: the merge
     * cluster that contains it. Same-provider albums sharing a merge key (an
     * album and its special edition) are excluded; cross-provider copies of
     * the same album are still included.
     */
    fun albumCluster(allCopies: List<AlbumEntity>, albumId: String): List<AlbumEntity> =
        clusterAcrossProviders(allCopies) { it.providerId }
            .firstOrNull { cluster -> cluster.any { it.id == albumId } }
            ?: allCopies.filter { it.id == albumId }

    private fun albumScore(album: AlbumEntity): Int =
        (if (!album.coverArtUrl.isNullOrBlank()) 4 else 0) +
            (if (album.artistId != null) 2 else 0) +
            (if (album.providerId == ProviderType.LOCAL.name) 0 else 1) +
            minOf(album.songCount, 5)

    fun mergeArtists(entities: List<ArtistEntity>): List<Artist> =
        entities.groupBy { it.mergeKey.ifBlank { it.id } }.values.map { group ->
            val representative = group.maxByOrNull { artistScore(it) } ?: group.first()
            representative.toDomain().copy(
                copyIds = group.map { it.id }.filter { it != representative.id },
            )
        }

    private fun artistScore(artist: ArtistEntity): Int =
        (if (!artist.coverArtUrl.isNullOrBlank() || !artist.imageUrl.isNullOrBlank()) 4 else 0) +
            (if (artist.providerId == ProviderType.LOCAL.name) 0 else 1) +
            minOf(artist.songCount, 5)
}
