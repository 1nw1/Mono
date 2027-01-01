package com.mono.cinema.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType(val stremioType: String, val tmdbType: String) {
    MOVIE("movie", "movie"),
    SERIES("series", "tv"),
    ANIME("series", "tv");

    companion object {
        fun fromStremio(type: String): MediaType = when (type.lowercase()) {
            "movie" -> MOVIE
            "anime" -> ANIME
            else -> SERIES
        }
    }
}

@Serializable
data class MediaItem(
    val id: String,              // Unified ID (e.g., "tt1234567" or "tmdb:550")
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val type: MediaType,
    val title: String,
    val originalTitle: String? = null,
    val overview: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val year: String? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val sourceAddonId: String? = null,
    val isAnime: Boolean = false
)

@Serializable
data class RatingBadge(
    val source: String,          // IMDb, TMDB, MAL, RT, MC
    val value: String
)

@Serializable
data class CastMember(
    val name: String,
    val character: String = "",
    val profileUrl: String? = null
)

@Serializable
data class Episode(
    val id: String,              // Unified episode ID (e.g., "tt1234567:1:1")
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String = "",
    val stillUrl: String? = null,
    val airDate: String? = null,
    val runtimeMinutes: Int? = null,
    val rating: Double? = null
)

@Serializable
data class Season(
    val seasonNumber: Int,
    val name: String,
    val posterUrl: String? = null,
    val episodes: List<Episode> = emptyList()
)

@Serializable
data class MediaDetail(
    val item: MediaItem,
    val runtimeMinutes: Int? = null,
    val status: String? = null,
    val contentRating: String? = null,
    val country: String? = null,
    val originalLanguage: String? = null,
    val releaseDate: String? = null,
    val writers: List<String> = emptyList(),
    val directors: List<String> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val ratings: List<RatingBadge> = emptyList(),
    val seasons: List<Season> = emptyList(),
    val similar: List<MediaItem> = emptyList(),
    val trailerUrl: String? = null
)

@Serializable
data class StreamSource(
    val id: String,
    val addonId: String,
    val addonName: String,
    val addonLogo: String? = null,
    val title: String,
    val description: String = "",
    val url: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val externalUrl: String? = null,
    val quality: String? = null,         // 4K, 2160p, 1080p, 720p, 480p
    val hdrTag: String? = null,          // HDR, HDR10+, Dolby Vision
    val sizeText: String? = null,        // e.g., "2.4 GB"
    val sizeBytes: Long? = null,
    val seeders: Int? = null,
    val indexer: String? = null,
    val languageTags: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val filename: String? = null,
    val isPlayableDirect: Boolean = false,
    val trackers: List<String> = emptyList()
) {
    val isTorrent: Boolean
        get() = !infoHash.isNullOrBlank() || url?.startsWith("magnet:", ignoreCase = true) == true

    val canPlayInternally: Boolean
        get() = isPlayableDirect || isTorrent
}

@Serializable
data class SubtitleTrack(
    val id: String,
    val url: String,
    val lang: String,
    val label: String,
    val format: String = "srt",          // srt, vtt, ass
    val addonName: String? = null,
    val isLocal: Boolean = false
)

@Serializable
data class WatchProgress(
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val episodeId: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastUpdatedMs: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Serializable
data class ExternalPlayerInfo(
    val packageName: String,
    val appName: String,
    val supportsHeaders: Boolean = false
)
