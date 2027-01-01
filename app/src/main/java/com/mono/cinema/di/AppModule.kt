package com.mono.cinema.di

import android.content.Context
import androidx.room.Room
import com.mono.cinema.core.database.FavoriteDao
import com.mono.cinema.core.database.InstalledAddonDao
import com.mono.cinema.core.database.MonoDatabase
import com.mono.cinema.core.database.SubtitleProfileDao
import com.mono.cinema.core.database.WatchProgressDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MonoDatabase {
        return Room.databaseBuilder(
            context,
            MonoDatabase::class.java,
            "mono_cinema.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideAddonDao(db: MonoDatabase): InstalledAddonDao = db.installedAddonDao()

    @Provides
    fun provideFavoriteDao(db: MonoDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    fun provideWatchProgressDao(db: MonoDatabase): WatchProgressDao = db.watchProgressDao()

    @Provides
    fun provideSubtitleProfileDao(db: MonoDatabase): SubtitleProfileDao = db.subtitleProfileDao()
}
