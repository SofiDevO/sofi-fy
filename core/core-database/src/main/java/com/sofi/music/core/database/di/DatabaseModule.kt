package com.sofi.music.core.database.di

import android.content.Context
import androidx.room.Room
import com.sofi.music.core.database.LibraryDatabase
import com.sofi.music.core.database.dao.DownloadDao
import com.sofi.music.core.database.dao.DownloadedPlaylistDao
import com.sofi.music.core.database.dao.LibraryDao
import com.sofi.music.core.database.dao.LyricsDao
import com.sofi.music.core.database.dao.PlaylistDao
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LibraryDatabase =
        Room.databaseBuilder(context, LibraryDatabase::class.java, "music_library.db")
            // Additive, hand-written: no destructive fallback pre-release anymore.
            .addMigrations(
                LibraryDatabase.MIGRATION_1_2,
                LibraryDatabase.MIGRATION_2_3,
                LibraryDatabase.MIGRATION_3_4,
                LibraryDatabase.MIGRATION_4_5,
                LibraryDatabase.MIGRATION_5_6,
                LibraryDatabase.MIGRATION_6_7,
                LibraryDatabase.MIGRATION_7_8,
            )
            .build()

    @Provides
    fun provideLibraryDao(db: LibraryDatabase): LibraryDao = db.libraryDao()

    @Provides
    fun provideDownloadDao(db: LibraryDatabase): DownloadDao = db.downloadDao()

    @Provides
    fun provideDownloadedPlaylistDao(db: LibraryDatabase): DownloadedPlaylistDao = db.downloadedPlaylistDao()

    @Provides
    fun providePlaylistDao(db: LibraryDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideLyricsDao(db: LibraryDatabase): LyricsDao = db.lyricsDao()
}
