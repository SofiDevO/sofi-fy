package com.sofi.music.core.database.mapper

import com.sofi.music.core.database.entity.AlbumEntity
import com.sofi.music.core.database.entity.ArtistEntity
import com.sofi.music.core.database.entity.PlaylistEntity
import com.sofi.music.core.database.entity.SongEntity
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SyncState
import java.time.Instant

fun SongEntity.toDomain() = Song(
    id = id,
    providerId = providerId,
    title = title,
    artist = artist,
    artistId = artistId,
    album = album,
    albumId = albumId,
    trackNumber = trackNumber,
    discNumber = discNumber,
    duration = duration,
    year = year,
    genre = genre,
    bitrate = bitrate,
    sampleRate = sampleRate,
    size = size,
    coverArtUrl = coverArtUrl,
    path = localPath,
    isFavorite = isFavorite,
    playCount = playCount,
    rating = rating,
    lastPlayed = lastPlayed?.let { Instant.ofEpochMilli(it) },
    dateAdded = dateAdded?.let { Instant.ofEpochMilli(it) },
    syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.SYNCED),
)

fun Song.toEntity(remoteId: String) = SongEntity(
    id = id,
    providerId = providerId,
    remoteId = remoteId,
    title = title,
    artist = artist,
    artistId = artistId,
    album = album,
    albumId = albumId,
    trackNumber = trackNumber,
    discNumber = discNumber,
    duration = duration,
    year = year,
    genre = genre,
    bitrate = bitrate,
    sampleRate = sampleRate,
    size = size,
    coverArtUrl = coverArtUrl,
    localPath = path,
    isFavorite = isFavorite,
    playCount = playCount,
    rating = rating,
    lastPlayed = lastPlayed?.toEpochMilli(),
    dateAdded = dateAdded?.toEpochMilli(),
    syncState = syncState.name,
)

fun AlbumEntity.toDomain() = Album(
    id = id,
    providerId = providerId,
    name = name,
    artist = artist,
    artistId = artistId,
    songCount = songCount,
    duration = duration,
    year = year,
    genre = genre,
    coverArtUrl = coverArtUrl,
    songs = emptyList(),
    isFavorite = isFavorite,
    rating = rating,
    dateAdded = dateAdded?.let { Instant.ofEpochMilli(it) },
    syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.SYNCED),
)

fun Album.toEntity(remoteId: String) = AlbumEntity(
    id = id,
    providerId = providerId,
    remoteId = remoteId,
    name = name,
    artist = artist,
    artistId = artistId,
    songCount = songCount,
    duration = duration,
    year = year,
    genre = genre,
    coverArtUrl = coverArtUrl,
    isFavorite = isFavorite,
    rating = rating,
    dateAdded = dateAdded?.toEpochMilli(),
    syncState = syncState.name,
)

fun ArtistEntity.toDomain() = Artist(
    id = id,
    providerId = providerId,
    name = name,
    albumCount = albumCount,
    songCount = songCount,
    biography = biography,
    imageUrl = imageUrl,
    coverArtUrl = coverArtUrl,
    albums = emptyList(),
    isFavorite = isFavorite,
    syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.SYNCED),
)

fun Artist.toEntity(remoteId: String) = ArtistEntity(
    id = id,
    providerId = providerId,
    remoteId = remoteId,
    name = name,
    albumCount = albumCount,
    songCount = songCount,
    biography = biography,
    imageUrl = imageUrl,
    coverArtUrl = coverArtUrl,
    isFavorite = isFavorite,
    syncState = syncState.name,
)

fun PlaylistEntity.toDomain(songs: List<Song> = emptyList()) = Playlist(
    id = id,
    providerId = providerId,
    name = name,
    description = description,
    songCount = songCount,
    duration = duration,
    coverArtUrl = coverArtUrl,
    songs = songs,
    isLocalOnly = isLocalOnly,
    syncState = runCatching { SyncState.valueOf(syncState) }.getOrDefault(SyncState.SYNCED),
)

fun Playlist.toEntity(remoteId: String?) = PlaylistEntity(
    id = id,
    providerId = providerId,
    remoteId = remoteId,
    name = name,
    description = description,
    songCount = songCount,
    duration = duration,
    coverArtUrl = coverArtUrl,
    isLocalOnly = isLocalOnly,
    syncState = syncState.name,
    createdAt = System.currentTimeMillis(),
    updatedAt = System.currentTimeMillis(),
)

/** Extract the provider remote id from a composite id like "NAVIDROME_abc123" */
fun String.remotePart(): String = substringAfter('_')
