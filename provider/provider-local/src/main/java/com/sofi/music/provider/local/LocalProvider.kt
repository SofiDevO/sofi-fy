package com.sofi.music.provider.local

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.sofi.music.core.common.Result
import com.sofi.music.core.common.resultOf
import com.sofi.music.core.model.Album
import com.sofi.music.core.model.Artist
import com.sofi.music.core.model.Lyrics
import com.sofi.music.core.model.LyricsSource
import com.sofi.music.core.model.Playlist
import com.sofi.music.core.model.ProviderIds
import com.sofi.music.core.model.ProviderType
import com.sofi.music.core.model.Song
import com.sofi.music.core.model.SyncState
import com.sofi.music.core.model.parseLrc
import com.sofi.music.provider.api.MusicProvider
import com.sofi.music.provider.api.ProviderCredentials
import com.sofi.music.provider.api.SearchResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local library provider.
 *
 * Two sources, in priority order:
 * 1. Folders picked by the user with the system directory picker (SAF tree
 *    URIs, persisted read grants). Every audio file is scanned recursively.
 * 2. MediaStore (the whole device audio library) when no folder was picked,
 *    which keeps the previous behavior for existing installs.
 *
 * Playback resolves to a content:// URI in both cases: no auth, scoped-storage
 * safe. SAF songs keep the URI inside their id so playback works after a
 * restart without rescanning.
 */
@Singleton
class LocalProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : MusicProvider {

    override val type: ProviderType = ProviderType.LOCAL

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Short-lived scan cache: one sync asks for songs, albums and artists in a
     * row and each one walks the tree. Invalidated when folders change.
     */
    @Volatile
    private var cachedScan: Pair<Long, List<Song>>? = null

    /** Bumped whenever the folder set changes, so an in-flight scan can't cache stale songs. */
    @Volatile
    private var configVersion = 0

    // ---------- Picked folders ----------

    fun directories(): List<Uri> =
        prefs.getString(KEY_DIRECTORIES, null)
            ?.split('\n')
            ?.filter { it.isNotBlank() }
            ?.map { Uri.parse(it) }
            .orEmpty()

    /** Persists the tree grant and adds the folder to the local library. */
    fun addDirectory(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val current = directories().map { it.toString() }.toMutableList()
        if (uri.toString() !in current) current += uri.toString()
        prefs.edit().putString(KEY_DIRECTORIES, current.joinToString("\n")).apply()
        invalidate()
    }

    fun removeDirectory(uri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val remaining = directories().filterNot { it == uri }
        prefs.edit().putString(KEY_DIRECTORIES, remaining.joinToString("\n")).apply()
        invalidate()
    }

    fun clearDirectories() {
        directories().forEach { uri ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        prefs.edit().remove(KEY_DIRECTORIES).apply()
        invalidate()
    }

    fun invalidate() {
        cachedScan = null
        configVersion++
    }

    // ---------- MusicProvider ----------

    override suspend fun authenticate(credentials: ProviderCredentials): Result<Unit> =
        Result.Success(Unit)

    override suspend fun validateConnection(): Result<Boolean> = Result.Success(true)

    override suspend fun getSongs(): Result<List<Song>> = resultOf { scannedSongs() }

    override suspend fun getAlbums(): Result<List<Album>> = resultOf {
        scannedSongs().groupBy { it.albumId }.map { (albumId, group) ->
            val first = group.first()
            Album(
                id = albumId ?: ProviderIds.of(ProviderType.LOCAL, "singles"),
                providerId = ProviderIds.LOCAL_PROVIDER_ID,
                name = first.album,
                artist = first.artist,
                artistId = first.artistId,
                songCount = group.size,
                duration = group.sumOf { it.duration },
                year = first.year,
                genre = first.genre,
                coverArtUrl = first.coverArtUrl,
                songs = group.sortedBy { it.trackNumber ?: 0 },
                isFavorite = false,
                rating = null,
                dateAdded = group.mapNotNull { s -> s.dateAdded }.maxOrNull(),
                syncState = SyncState.LOCAL_ONLY,
            )
        }.sortedBy { it.name.lowercase() }
    }

    override suspend fun getArtists(): Result<List<Artist>> = resultOf {
        scannedSongs().groupBy { it.artist }.map { (artistName, group) ->
            Artist(
                id = artistId(artistName),
                providerId = ProviderIds.LOCAL_PROVIDER_ID,
                name = artistName,
                albumCount = group.mapNotNull { it.albumId }.distinct().size,
                songCount = group.size,
                biography = null,
                imageUrl = null,
                coverArtUrl = group.first().coverArtUrl,
                isFavorite = false,
                syncState = SyncState.LOCAL_ONLY,
            )
        }.sortedBy { it.name.lowercase() }
    }

    override suspend fun getAlbum(id: String): Result<Album> = resultOf {
        (getAlbums() as? Result.Success)?.data?.find { it.id == id } ?: error("Album not found")
    }

    override suspend fun getArtist(id: String): Result<Artist> = resultOf {
        (getArtists() as? Result.Success)?.data?.find { it.id == id } ?: error("Artist not found")
    }

    override suspend fun search(query: String): Result<SearchResult> = resultOf {
        val q = query.lowercase()
        val matches = scannedSongs().filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
        SearchResult(songs = matches)
    }

    override suspend fun getPlaylists(): Result<List<Playlist>> = Result.Success(emptyList())
    override suspend fun createPlaylist(name: String): Result<Playlist> =
        Result.Error(UnsupportedOperationException("Local playlists are stored in Room"))
    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>): Result<Unit> =
        Result.Error(UnsupportedOperationException("Local playlists are stored in Room"))
    /** Room is the source of truth for local files; the repository writes first. */
    override suspend fun setFavorite(id: String, favorite: Boolean, kind: MusicProvider.FavoriteKind): Result<Unit> = Result.Success(Unit)

    override suspend fun getFavoriteIds(): Result<MusicProvider.FavoriteIds?> = Result.Success(null)
    override suspend fun setRating(id: String, rating: Int): Result<Unit> = Result.Success(Unit)

    /**
     * Lyrics for local files: an `.lrc` sidecar with the same base name next
     * to the audio file (no tag-parser dependency, works through SAF).
     */
    override suspend fun getLyrics(songId: String): Result<Lyrics> = resultOf {
        val lrcUri = lrcUriFor(songId) ?: error("No .lrc file for $songId")
        val raw = context.contentResolver.openInputStream(lrcUri)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: error("Cannot read $lrcUri")
        parseLrc(songId, raw, LyricsSource.EMBEDDED)
    }

    /** Local playback: content:// URI readable with the persisted grant. */
    override suspend fun getStreamUrl(songId: String): Result<String> = resultOf {
        if (songId.startsWith(SAF_PREFIX)) {
            uriOfSafId(songId)?.toString() ?: error("Invalid local song id: $songId")
        } else {
            val mediaId = ProviderIds.remote(songId, ProviderType.LOCAL).toLongOrNull()
                ?: error("Invalid local song id: $songId")
            android.content.ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                mediaId,
            ).toString()
        }
    }

    // ---------- Sidecar lyrics ----------

    /** Finds `<audio base name>.lrc` next to the file (SAF tree or MediaStore). */
    private fun lrcUriFor(songId: String): Uri? {
        if (songId.startsWith(SAF_PREFIX)) {
            val uri = uriOfSafId(songId) ?: return null
            val segments = uri.pathSegments
            val authority = uri.authority ?: return null
            if (segments.size < 4 || segments[0] != "tree" || segments[2] != "document") return null
            val treeUri = DocumentsContract.buildTreeDocumentUri(authority, segments[1])
            val documentId = segments[3]
            val parentId = documentId.substringBeforeLast('/')
            val baseName = documentId.substringAfterLast('/').substringBeforeLast('.').lowercase()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(1) ?: continue
                    if (name.equals("$baseName.lrc", ignoreCase = true)) {
                        return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(0))
                    }
                }
            }
            return null
        }
        val mediaId = ProviderIds.remote(songId, ProviderType.LOCAL).toLongOrNull() ?: return null
        context.contentResolver.query(
            android.content.ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId),
            arrayOf(MediaStore.Audio.Media.DATA),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val audio = File(cursor.getString(0) ?: return null)
                val lrc = File(audio.parentFile, audio.nameWithoutExtension + ".lrc")
                if (lrc.exists()) return Uri.fromFile(lrc)
            }
        }
        return null
    }

    // ---------- Scanning ----------

    @Synchronized
    private fun scannedSongs(): List<Song> {
        val now = System.currentTimeMillis()
        cachedScan?.let { (at, songs) ->
            if (now - at < CACHE_TTL_MS) return songs
        }
        val version = configVersion
        val directories = directories()
        val songs = if (directories.isEmpty()) {
            // Legacy mode: without the runtime audio grant just show nothing.
            try {
                scanMediaStore()
            } catch (_: SecurityException) {
                emptyList()
            }
        } else {
            directories.flatMap(::scanTree)
        }.distinctBy { it.id }
        // A folder added/removed while scanning leaves the result stale: skip
        // the cache so the next sync rescans with the new configuration.
        if (version == configVersion) cachedScan = now to songs
        return songs
    }

    /**
     * Recursive walk of a picked folder. Each directory is one cursor query;
     * subdirectories are queued (no recursion depth limit).
     */
    private fun scanTree(treeUri: Uri): List<Song> {
        val resolver = context.contentResolver
        val songs = mutableListOf<Song>()
        val pending = ArrayDeque<Pair<String, String>>()
        val rootName = DocumentsContract.getTreeDocumentId(treeUri)
            .substringAfterLast(':')
            .substringAfterLast('/')
            .ifBlank { "Almacenamiento" }
        pending.add(DocumentsContract.getTreeDocumentId(treeUri) to rootName)
        while (pending.isNotEmpty()) {
            val (directoryId, directoryName) = pending.removeFirst()
            val childrenUri =
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, directoryId)
            resolver.query(childrenUri, CHILD_PROJECTION, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modifiedCol =
                    cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                // Read the directory once: the folder image (cover.jpg…) is the
                // fallback artwork for its songs.
                val children = mutableListOf<SafChild>()
                while (cursor.moveToNext()) {
                    val documentId = cursor.getString(idCol) ?: continue
                    val name = cursor.getString(nameCol) ?: continue
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    children += SafChild(
                        documentId = documentId,
                        name = name,
                        mime = mime,
                        size = if (sizeCol >= 0) cursor.getLong(sizeCol) else null,
                        lastModified = if (modifiedCol >= 0) cursor.getLong(modifiedCol) else null,
                    )
                }
                val images = children.filter { it.mime?.startsWith("image/") == true }
                val folderArt = (
                    images.firstOrNull { it.name.lowercase() in FOLDER_ART_NAMES }
                        ?: images.firstOrNull()
                    )?.let { DocumentsContract.buildDocumentUriUsingTree(treeUri, it.documentId) }

                children.forEach { child ->
                    when {
                        child.mime == DocumentsContract.Document.MIME_TYPE_DIR ->
                            pending.add(child.documentId to child.name)
                        isAudio(child.name, child.mime) -> songs += readSafSong(
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.documentId),
                            displayName = child.name,
                            size = child.size,
                            lastModified = child.lastModified,
                            folderArt = folderArt,
                            folderName = directoryName,
                        )
                    }
                }
            }
        }
        return songs
    }

    private fun readSafSong(
        uri: Uri,
        displayName: String,
        size: Long?,
        lastModified: Long?,
        folderArt: Uri? = null,
        folderName: String? = null,
    ): Song {
        var title = displayName.substringBeforeLast('.')
        var artist = UNKNOWN_ARTIST
        var album = UNKNOWN_ALBUM
        var duration = 0L
        var track: Int? = null
        var disc: Int? = null
        var year: Int? = null
        var genre: String? = null
        var coverArt: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            fun meta(key: Int): String? =
                retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }

            meta(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { title = it }
            meta(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { artist = it }
            meta(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { album = it }
            duration = meta(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            track = meta(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.substringBefore('/')?.toIntOrNull()
            disc = meta(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                ?.substringBefore('/')?.toIntOrNull()
            year = meta(MediaMetadataRetriever.METADATA_KEY_YEAR)?.toIntOrNull()
            genre = meta(MediaMetadataRetriever.METADATA_KEY_GENRE)
            coverArt = saveEmbeddedArt(retriever.embeddedPicture, artist, album)
        } catch (_: Exception) {
            // Unreadable/unsupported file: still listed with its file name.
        } finally {
            runCatching { retriever.release() }
        }

        // Offline fallbacks when the file has no (or partial) tags: the usual
        // "Artist - Title" file name and the containing folder as album.
        val stem = displayName.substringBeforeLast('.')
        if (artist == UNKNOWN_ARTIST) {
            val parts = stem.split(" - ", limit = 2)
            if (parts.size == 2) {
                artist = parts[0].trim().ifBlank { UNKNOWN_ARTIST }
                if (title == stem) title = parts[1].trim()
            }
        }
        if (album == UNKNOWN_ALBUM && !folderName.isNullOrBlank()) album = folderName

        return Song(
            id = safId(uri),
            providerId = ProviderIds.LOCAL_PROVIDER_ID,
            title = title,
            artist = artist,
            artistId = artistId(artist),
            album = album,
            albumId = albumId(artist, album),
            trackNumber = track?.takeIf { it > 0 },
            discNumber = disc?.takeIf { it > 0 },
            duration = duration,
            year = year?.takeIf { it > 0 },
            genre = genre,
            bitrate = null,
            sampleRate = null,
            size = size,
            // Embedded tag art wins; otherwise the folder image (cover.jpg…).
            coverArtUrl = coverArt ?: folderArt?.toString(),
            path = uri.toString(),
            isFavorite = false,
            playCount = 0,
            rating = null,
            lastPlayed = null,
            dateAdded = lastModified?.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it) },
            syncState = SyncState.LOCAL_ONLY,
        )
    }

    /** Album art from the audio tags, stored once per album in app storage. */
    private fun saveEmbeddedArt(bytes: ByteArray?, artist: String, album: String): String? {
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching {
            val directory = File(context.filesDir, "local_cover_art").apply { mkdirs() }
            val file = File(directory, "${stableKey("$artist|$album")}.img")
            if (!file.exists()) file.writeBytes(bytes)
            Uri.fromFile(file).toString()
        }.getOrNull()
    }

    /** Previous behavior: the whole device library when no folder was picked. */
    private fun scanMediaStore(): List<Song> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        // GENRE/BITRATE columns only exist from API 30; minSdk is 29.
        val supportsApi30 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.YEAR)
            if (supportsApi30) {
                add(MediaStore.Audio.Media.GENRE)
                add(MediaStore.Audio.Media.BITRATE)
            }
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.DATE_ADDED)
        }.toTypedArray()
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val songs = mutableListOf<Song>()

        context.contentResolver.query(collection, projection, selection, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val genreCol = if (supportsApi30) cursor.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
            val bitrateCol = if (supportsApi30) cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE) else -1
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val rawTrack = cursor.getInt(trackCol)
                val year = cursor.getInt(yearCol)
                val artist = cursor.getString(artistCol)
                    .takeUnless { it == "<unknown>" } ?: UNKNOWN_ARTIST
                songs += Song(
                    id = ProviderIds.of(ProviderType.LOCAL, id.toString()),
                    providerId = ProviderIds.LOCAL_PROVIDER_ID,
                    title = cursor.getString(titleCol),
                    artist = artist,
                    artistId = artistId(artist),
                    album = cursor.getString(albumCol) ?: "",
                    albumId = ProviderIds.of(ProviderType.LOCAL, "ALBUM_MS_$albumId"),
                    trackNumber = if (rawTrack > 1000) rawTrack % 1000 else rawTrack.takeIf { it > 0 },
                    discNumber = if (rawTrack > 1000) rawTrack / 1000 else null,
                    duration = cursor.getLong(durationCol),
                    year = year.takeIf { it > 0 },
                    genre = if (genreCol >= 0) cursor.getString(genreCol) else null,
                    bitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol).takeIf { it > 0 } else null,
                    sampleRate = null, // not exposed by MediaStore
                    size = cursor.getLong(sizeCol),
                    coverArtUrl = "content://media/external/audio/albumart/$albumId",
                    path = cursor.getString(dataCol),
                    isFavorite = false,
                    playCount = 0,
                    rating = null,
                    lastPlayed = null,
                    dateAdded = Instant.ofEpochSecond(cursor.getLong(dateAddedCol)),
                    syncState = SyncState.LOCAL_ONLY,
                )
            }
        }
        return songs
    }

    // ---------- Ids ----------

    private fun artistId(name: String) =
        ProviderIds.of(ProviderType.LOCAL, "ARTIST_SAF_${stableKey(name)}")

    private fun albumId(artist: String, album: String) =
        ProviderIds.of(ProviderType.LOCAL, "ALBUM_SAF_${stableKey("$artist|$album")}")

    /** String.hashCode is specified by the JDK contract: stable across restarts. */
    private fun stableKey(value: String): String =
        Integer.toHexString(value.hashCode())

    private fun safId(uri: Uri): String =
        SAF_PREFIX + android.util.Base64.encodeToString(
            uri.toString().toByteArray(Charsets.UTF_8),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
        )

    private fun uriOfSafId(id: String): Uri? = runCatching {
        val encoded = id.removePrefix(SAF_PREFIX)
        val decoded = android.util.Base64.decode(
            encoded,
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
        )
        Uri.parse(String(decoded, Charsets.UTF_8))
    }.getOrNull()

    private fun isAudio(name: String, mime: String?): Boolean =
        mime?.startsWith("audio/") == true ||
            name.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS

    /** One directory entry read from a SAF cursor. */
    private data class SafChild(
        val documentId: String,
        val name: String,
        val mime: String?,
        val size: Long?,
        val lastModified: Long?,
    )

    companion object {
        private const val PREFS_NAME = "local_library"
        private const val KEY_DIRECTORIES = "directories"
        private const val CACHE_TTL_MS = 15_000L
        private val SAF_PREFIX = ProviderIds.prefix(ProviderType.LOCAL) + "SAF_"
        private const val UNKNOWN_ARTIST = "Desconocido"
        private const val UNKNOWN_ALBUM = "Sin álbum"

        private val CHILD_PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        private val AUDIO_EXTENSIONS = setOf(
            "mp3", "flac", "m4a", "aac", "ogg", "oga", "opus", "wav", "wma", "m4b", "alac", "aiff", "aif", "mp4",
        )

        /** Conventional folder artwork names, in priority order. */
        private val FOLDER_ART_NAMES = setOf(
            "cover.jpg", "cover.jpeg", "cover.png", "folder.jpg", "folder.jpeg",
            "folder.png", "front.jpg", "front.jpeg", "front.png", "album.jpg", "album.png",
        )
    }
}
