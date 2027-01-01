package com.mono.cinema.data.repository

import com.mono.cinema.core.datastore.SettingsDataStore
import com.mono.cinema.core.model.Episode
import com.mono.cinema.core.model.MediaDetail
import com.mono.cinema.core.model.MediaItem
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.network.AddonProtocolClient
import com.mono.cinema.core.network.TmdbClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CatalogRepository @Inject constructor(
    private val addonRepository: AddonRepository,
    private val protocolClient: AddonProtocolClient,
    private val tmdbClient: TmdbClient,
    private val settingsDataStore: SettingsDataStore
) {
    suspend fun getTrending(type: MediaType): Result<List<MediaItem>> {
        val settings = settingsDataStore.getSettings()
        val lang = settings.language.code
        // 1. Prefer real TMDB if user configured an API key
        if (settings.tmdbApiKey.isNotBlank()) {
            val tmdbRes = tmdbClient.getTrending(settings.tmdbApiKey, type, lang)
            if (tmdbRes.isSuccess && !tmdbRes.getOrNull().isNullOrEmpty()) {
                return tmdbRes
            }
        }
        // 2. Fallback to enabled Stremio catalog add-ons (e.g., Cinemeta)
        val catalogAddons = addonRepository.getAllAddons()
            .filter { it.isEnabled && it.supportsCatalog }
        if (catalogAddons.isEmpty()) {
            return Result.success(emptyList())
        }
        val stremioType = if (type == MediaType.MOVIE) "movie" else "series"
        val extra = if (type == MediaType.ANIME) mapOf("genre" to "Animation") else emptyMap()
        for (addon in catalogAddons) {
            val res = protocolClient.fetchCatalog(addon, stremioType, "top", extra)
            if (res.isSuccess && !res.getOrNull().isNullOrEmpty()) {
                val items = res.getOrNull().orEmpty().let { list ->
                    if (type == MediaType.ANIME) list.map { it.copy(type = MediaType.ANIME, isAnime = true) }
                    else list
                }
                return Result.success(items)
            }
        }
        return Result.failure(IllegalStateException("Unable to load catalog. Check your internet connection or add-ons."))
    }

    suspend fun search(query: String, typeFilter: MediaType? = null): Result<List<MediaItem>> = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@coroutineScope Result.success(emptyList())

        val settings = settingsDataStore.getSettings()
        val results = mutableListOf<MediaItem>()
        var lastError: Throwable? = null

        // Real TMDB search if API key is present
        if (settings.tmdbApiKey.isNotBlank()) {
            tmdbClient.search(settings.tmdbApiKey, trimmed, settings.language.code)
                .onSuccess { results.addAll(it) }
                .onFailure { lastError = it }
        }

        // Real Stremio search across enabled catalog add-ons
        val searchAddons = addonRepository.getAllAddons().filter { it.isEnabled && it.supportsCatalog }
        val addonTasks = searchAddons.flatMap { addon ->
            listOf("movie", "series").map { type ->
                async {
                    protocolClient.fetchCatalog(addon, type, "top", mapOf("search" to trimmed))
                }
            }
        }
        addonTasks.awaitAll().forEach { res ->
            res.onSuccess { results.addAll(it) }
                .onFailure { lastError = it }
        }

        val filtered = results
            .distinctBy { it.imdbId ?: it.id }
            .filter { typeFilter == null || it.type == typeFilter || (typeFilter == MediaType.SERIES && it.type == MediaType.ANIME) }

        if (filtered.isEmpty() && lastError != null) {
            Result.failure(lastError!!)
        } else {
            Result.success(filtered)
        }
    }

    suspend fun getDetail(mediaId: String, type: MediaType): Result<MediaDetail> {
        val settings = settingsDataStore.getSettings()
        val lang = settings.language.code

        // 1. If TMDB ID and key available, fetch rich TMDB detail
        if (settings.tmdbApiKey.isNotBlank()) {
            val tmdbId = when {
                mediaId.startsWith("tmdb:") -> mediaId.removePrefix("tmdb:").toIntOrNull()
                mediaId.startsWith("tt") -> tmdbClient.findByImdbId(settings.tmdbApiKey, mediaId, lang).getOrNull()
                else -> null
            }
            if (tmdbId != null) {
                val res = tmdbClient.getDetail(settings.tmdbApiKey, tmdbId, type, lang)
                val detail = res.getOrNull()
                if (detail != null) {
                    // Hydrate Season 1 episodes right away if TV/Anime
                    val hydratedSeasons = if (detail.seasons.isNotEmpty()) {
                        val firstRegular = detail.seasons.firstOrNull { it.seasonNumber >= 1 } ?: detail.seasons.first()
                        val eps = tmdbClient.getSeasonEpisodes(
                            settings.tmdbApiKey, tmdbId, detail.item.imdbId, firstRegular.seasonNumber, lang
                        ).getOrDefault(emptyList())
                        detail.seasons.map { s ->
                            if (s.seasonNumber == firstRegular.seasonNumber) s.copy(episodes = eps) else s
                        }
                    } else detail.seasons
                    return Result.success(detail.copy(seasons = hydratedSeasons))
                }
            }
        }

        // 2. Fallback to enabled Stremio meta add-ons
        val metaAddons = addonRepository.getAllAddons().filter { it.isEnabled && it.supportsMeta }
        val stremioType = if (type == MediaType.MOVIE) "movie" else "series"
        for (addon in metaAddons) {
            val res = protocolClient.fetchMeta(addon, stremioType, mediaId)
            val detail = res.getOrNull()
            if (detail != null) {
                return Result.success(detail)
            }
        }

        return Result.failure(IllegalStateException("Could not load metadata for $mediaId from configured sources."))
    }

    suspend fun getSeasonEpisodes(detail: MediaDetail, seasonNumber: Int): List<Episode> {
        val existing = detail.seasons.firstOrNull { it.seasonNumber == seasonNumber }
        if (existing != null && existing.episodes.isNotEmpty()) return existing.episodes

        val settings = settingsDataStore.getSettings()
        val tmdbId = detail.item.tmdbId
        if (settings.tmdbApiKey.isNotBlank() && tmdbId != null) {
            return tmdbClient.getSeasonEpisodes(
                settings.tmdbApiKey, tmdbId, detail.item.imdbId, seasonNumber, settings.language.code
            ).getOrDefault(emptyList())
        }
        return emptyList()
    }
}
