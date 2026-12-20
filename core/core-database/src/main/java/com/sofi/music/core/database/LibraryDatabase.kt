package com.sofi.music.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sofi.music.core.database.dao.DownloadDao
import com.sofi.music.core.database.dao.DownloadedPlaylistDao
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.dao.LyricsDao
import com.sofi.music.core.database.dao.PlaylistDao
import com.sofi.music.core.database.entity.AlbumEntity
import com.sofi.music.core.database.entity.ArtistEntity
import com.sofi.music.core.database.entity.DownloadEntity
import com.sofi.music.core.database.entity.DownloadedPlaylistEntity
import com.sofi.music.core.database.entity.LyricsCacheEntity
import com.sofi.music.core.database.entity.PlaylistEntity
import com.sofi.music.core.database.entity.PlaylistSongEntity
import com.sofi.music.core.database.entity.SmartPlaylistEntity
import com.sofi.music.core.database.entity.SongEntity
import com.sofi.music.core.database.entity.SyncQueueEntry
import com.sofi.music.core.database.entity.FollowedArtist

@Database(
    entities = [
        SongEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        FollowedArtist::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        DownloadEntity::class,
        DownloadedPlaylistEntity::class,
        SmartPlaylistEntity::class,
        SyncQueueEntry::class,
        LyricsCacheEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun downloadedPlaylistDao(): DownloadedPlaylistDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun lyricsDao(): LyricsDao

    companion object {
        /** Additive migration — never destroys cached data. */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Phase 2 added downloads
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloads` (
                        `songId` TEXT NOT NULL PRIMARY KEY,
                        `songTitle` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `albumId` TEXT,
                        `albumName` TEXT,
                        `coverArtUrl` TEXT,
                        `format` TEXT NOT NULL,
                        `kind` TEXT NOT NULL DEFAULT 'PERMANENT',
                        `localPath` TEXT NOT NULL,
                        `fileSize` INTEGER NOT NULL,
                        `expectedBytes` INTEGER NOT NULL,
                        `duration` INTEGER NOT NULL,
                        `downloadedBytes` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `error` TEXT,
                        `downloadDate` INTEGER NOT NULL,
                        `lastPlayed` INTEGER
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_status` ON `downloads` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_albumId` ON `downloads` (`albumId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_lastPlayed` ON `downloads` (`lastPlayed`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_kind` ON `downloads` (`kind`)")
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `smart_playlists` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `name` TEXT NOT NULL,
                        `description` TEXT,
                        `rulesJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_playlists_name` ON `smart_playlists` (`name`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_queue` (
                        `id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
                        `operation` TEXT NOT NULL,
                        `payload` TEXT NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `attempts` INTEGER NOT NULL DEFAULT 0,
                        `error` TEXT,
                        `priority` INTEGER NOT NULL DEFAULT 0,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_status` ON `sync_queue` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_operation` ON `sync_queue` (`operation`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_priority_createdAt` ON `sync_queue` (`priority`, `createdAt`)")
            }
        }

        /** P0-28: album overview/description column. */
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `albums` ADD COLUMN `description` TEXT")
            }
        }

        /** v1.1.4: persistent lyrics cache (additive, no existing data touched). */
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lyrics_cache` (
                        `songId` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `syncedLinesJson` TEXT,
                        `source` TEXT NOT NULL,
                        `cachedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`songId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /** v1.1.6 + P1-15: table of followed artists + snapshot of known releases. */
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `followed_artists` (
                        `artistId` TEXT NOT NULL,
                        `providerId` TEXT NOT NULL,
                        `remoteId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `knownAlbumIds` TEXT NOT NULL DEFAULT '',
                        `notifiedAt` INTEGER NOT NULL DEFAULT 0,
                        `isFavorite` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`artistId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_followed_artists_providerId` ON `followed_artists` (`providerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_followed_artists_isFavorite` ON `followed_artists` (`isFavorite`)")
            }
        }

        /**
         * Visual merge: cross-provider identity columns. Backfilled with a
         * lower-case approximation; the next library sync writes the exact
         * normalized keys. Cached rows are replaced by sync, so no data loss.
         */
        val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `songs` ADD COLUMN `mergeKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `songs` SET `mergeKey` = lower(title) || '|' || lower(artist)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_mergeKey` ON `songs` (`mergeKey`)")

                db.execSQL("ALTER TABLE `albums` ADD COLUMN `mergeKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `albums` SET `mergeKey` = lower(name) || '|' || lower(artist)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_mergeKey` ON `albums` (`mergeKey`)")

                db.execSQL("ALTER TABLE `artists` ADD COLUMN `mergeKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `artists` SET `mergeKey` = lower(name)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_artists_mergeKey` ON `artists` (`mergeKey`)")
            }
        }

        val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_playlists` (
                        `playlistId` TEXT NOT NULL PRIMARY KEY,
                        `format` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                // Recover the previous implicit convention: if every song in a
                // playlist had a persistent offline row, keep the playlist live.
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `downloaded_playlists` (`playlistId`, `format`, `createdAt`)
                    SELECT ps.`playlistId`, MIN(d.`format`), MIN(d.`downloadDate`)
                    FROM `playlist_songs` ps
                    INNER JOIN `downloads` d ON d.`songId` = ps.`songId`
                    WHERE d.`kind` = 'PERMANENT'
                      AND d.`status` IN ('COMPLETED', 'PENDING', 'DOWNLOADING', 'PAUSED')
                    GROUP BY ps.`playlistId`
                    HAVING COUNT(DISTINCT ps.`songId`) = (
                        SELECT COUNT(DISTINCT allSongs.`songId`)
                        FROM `playlist_songs` allSongs
                        WHERE allSongs.`playlistId` = ps.`playlistId`
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
