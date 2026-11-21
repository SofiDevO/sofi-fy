package com.sofi.music.core.database.di

import android.content.Context
import androidx.room.Room
import com.sofi.music.core.database.LibraryDatabase
import com.sofi.music.core.database.dao.LibraryDao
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
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideLibraryDao(db: LibraryDatabase): LibraryDao = db.libraryDao()
}
