package com.sofi.music.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sofi.music.core.database.dao.DownloadDao
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.entity.AlbumEntity
import com.sofi.music.core.database.entity.ArtistEntity
import com.sofi.music.core.database.entity.DownloadEntity
import com.sofi.music.core.database.entity.PlaylistEntity
import com.sofi.music.core.database.entity.PlaylistSongEntity
import com.sofi.music.core.database.entity.SongEntity

@Database(
    entities = [
        SongEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        DownloadEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        /** Additive migration — never destroys cached data. */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
    }
}
