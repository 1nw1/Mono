package com.mono.cinema.data.repository

import com.mono.cinema.core.database.FavoriteDao
import com.mono.cinema.core.database.FavoriteEntity
import com.mono.cinema.core.database.SubtitleProfileDao
import com.mono.cinema.core.database.SubtitleProfileEntity
import com.mono.cinema.core.database.WatchProgressDao
import com.mono.cinema.core.database.WatchProgressEntity
import com.mono.cinema.core.model.FavoriteEntry
import com.mono.cinema.core.model.MediaItem
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.SubtitleProfile
import com.mono.cinema.core.model.SubtitleStyle
import com.mono.cinema.core.model.WatchProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository @Inject constructor(
    private val favoriteDao: FavoriteDao,
    private val watchProgressDao: WatchProgressDao,
    private val subtitleProfileDao: SubtitleProfileDao,
    private val json: Json
) {
    val favoritesFlow: Flow<List<FavoriteEntry>> =
        favoriteDao.observeFavorites().map { list -> list.map { it.toDomain() } }

    val watchlistFlow: Flow<List<FavoriteEntry>> =
        favoriteDao.observeWatchlist().map { list -> list.map { it.toDomain() } }

    val continueWatchingFlow: Flow<List<WatchProgress>> =
        watchProgressDao.observeContinueWatching().map { list -> list.map { it.toDomain() } }

    val subtitleProfilesFlow: Flow<List<SubtitleProfile>> =
        subtitleProfileDao.observeAll().map { list ->
            list.mapNotNull { entity ->
                runCatching {
                    SubtitleProfile(
                        id = entity.id,
                        name = entity.name,
                        style = json.decodeFromString<SubtitleStyle>(entity.styleJson)
                    )
                }.getOrNull()
            }
        }

    fun observeFavoriteEntry(mediaId: String): Flow<FavoriteEntry?> =
        favoriteDao.observeById(mediaId).map { it?.toDomain() }

    fun observeMediaProgress(mediaId: String): Flow<List<WatchProgress>> =
        watchProgressDao.observeForMedia(mediaId).map { list -> list.map { it.toDomain() } }

    suspend fun toggleFavorite(item: MediaItem, isWatchlist: Boolean, currentlySaved: Boolean) {
        if (currentlySaved) {
            favoriteDao.deleteById(item.id)
        } else {
            favoriteDao.upsert(
                FavoriteEntity(
                    mediaId = item.id,
                    mediaType = item.type.name,
                    title = item.title,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    year = item.year,
                    rating = item.rating,
                    isWatchlist = isWatchlist,
                    addedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun saveWatchProgress(progress: WatchProgress) {
        val completed = progress.durationMs > 0 && progress.positionMs >= (progress.durationMs * 0.92f).toLong()
        watchProgressDao.upsert(
            WatchProgressEntity(
                mediaId = progress.mediaId,
                episodeKey = progress.episodeId.orEmpty(),
                mediaType = progress.mediaType.name,
                title = progress.title,
                posterUrl = progress.posterUrl,
                backdropUrl = progress.backdropUrl,
                episodeId = progress.episodeId,
                seasonNumber = progress.seasonNumber,
                episodeNumber = progress.episodeNumber,
                episodeTitle = progress.episodeTitle,
                positionMs = progress.positionMs,
                durationMs = progress.durationMs,
                lastUpdatedMs = System.currentTimeMillis(),
                isCompleted = completed
            )
        )
    }

    suspend fun getProgress(mediaId: String, episodeId: String?): WatchProgress? {
        return watchProgressDao.get(mediaId, episodeId.orEmpty())?.toDomain()
    }

    suspend fun saveSubtitleProfile(profile: SubtitleProfile) {
        subtitleProfileDao.upsert(
            SubtitleProfileEntity(
                id = profile.id,
                name = profile.name,
                styleJson = json.encodeToString(profile.style)
            )
        )
    }

    suspend fun deleteSubtitleProfile(id: String) {
        subtitleProfileDao.deleteById(id)
    }

    suspend fun getAllFavorites(): List<FavoriteEntry> = favoriteDao.getAll().map { it.toDomain() }
    suspend fun getAllProgress(): List<WatchProgress> = watchProgressDao.getAll().map { it.toDomain() }
    suspend fun getAllSubtitleProfiles(): List<SubtitleProfile> =
        subtitleProfileDao.getAll().mapNotNull { entity ->
            runCatching {
                SubtitleProfile(entity.id, entity.name, json.decodeFromString<SubtitleStyle>(entity.styleJson))
            }.getOrNull()
        }

    suspend fun upsertFavorites(entries: List<FavoriteEntry>) {
        favoriteDao.upsertAll(
            entries.map {
                FavoriteEntity(
                    mediaId = it.mediaId,
                    mediaType = it.mediaType.name,
                    title = it.title,
                    posterUrl = it.posterUrl,
                    backdropUrl = it.backdropUrl,
                    year = it.year,
                    rating = it.rating,
                    isWatchlist = it.isWatchlist,
                    addedAtMs = it.addedAtMs
                )
            }
        )
    }

    suspend fun upsertProgress(entries: List<WatchProgress>) {
        watchProgressDao.upsertAll(
            entries.map {
                WatchProgressEntity(
                    mediaId = it.mediaId,
                    episodeKey = it.episodeId.orEmpty(),
                    mediaType = it.mediaType.name,
                    title = it.title,
                    posterUrl = it.posterUrl,
                    backdropUrl = it.backdropUrl,
                    episodeId = it.episodeId,
                    seasonNumber = it.seasonNumber,
                    episodeNumber = it.episodeNumber,
                    episodeTitle = it.episodeTitle,
                    positionMs = it.positionMs,
                    durationMs = it.durationMs,
                    lastUpdatedMs = it.lastUpdatedMs,
                    isCompleted = it.isCompleted
                )
            }
        )
    }

    private fun FavoriteEntity.toDomain() = FavoriteEntry(
        mediaId = mediaId,
        mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.MOVIE),
        title = title,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        year = year,
        rating = rating,
        isWatchlist = isWatchlist,
        addedAtMs = addedAtMs
    )

    private fun WatchProgressEntity.toDomain() = WatchProgress(
        mediaId = mediaId,
        mediaType = runCatching { MediaType.valueOf(mediaType) }.getOrDefault(MediaType.MOVIE),
        title = title,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        episodeId = episodeId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        episodeTitle = episodeTitle,
        positionMs = positionMs,
        durationMs = durationMs,
        lastUpdatedMs = lastUpdatedMs,
        isCompleted = isCompleted
    )
}
