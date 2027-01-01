package com.mono.cinema.core.network

import com.mono.cinema.core.model.CastMember
import com.mono.cinema.core.model.Episode
import com.mono.cinema.core.model.MediaDetail
import com.mono.cinema.core.model.MediaItem
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.RatingBadge
import com.mono.cinema.core.model.Season
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TmdbClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    private val baseUrl = "https://api.themoviedb.org/3"
    private val imageBase = "https://image.tmdb.org/t/p"

    suspend fun getTrending(
        apiKey: String,
        type: MediaType,
        language: String = "ar"
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank()) return@runCatching emptyList()
            val url = if (type == MediaType.ANIME) {
                "$baseUrl/discover/tv?api_key=$apiKey&language=$language&with_genres=16&with_original_language=ja&sort_by=popularity.desc"
            } else {
                "$baseUrl/trending/${type.tmdbType}/week?api_key=$apiKey&language=$language"
            }
            val root = getJson(url)
            root["results"]?.jsonArray?.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                parseMediaItem(obj, type)
            }.orEmpty()
        }
    }

    suspend fun search(
        apiKey: String,
        query: String,
        language: String = "ar"
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank() || query.isBlank()) return@runCatching emptyList()
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "$baseUrl/search/multi?api_key=$apiKey&language=$language&query=$encoded"
            val root = getJson(url)
            root["results"]?.jsonArray?.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val mediaTypeStr = obj["media_type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val type = when (mediaTypeStr) {
                    "movie" -> MediaType.MOVIE
                    "tv" -> {
                        val origLang = obj["original_language"]?.jsonPrimitive?.contentOrNull
                        val genreIds = obj["genre_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
                        if (origLang == "ja" && genreIds.contains(16)) MediaType.ANIME else MediaType.SERIES
                    }
                    else -> return@mapNotNull null
                }
                parseMediaItem(obj, type)
            }.orEmpty()
        }
    }

    suspend fun getDetail(
        apiKey: String,
        tmdbId: Int,
        type: MediaType,
        language: String = "ar"
    ): Result<MediaDetail?> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank()) return@runCatching null
            val tmdbType = type.tmdbType
            val url = "$baseUrl/$tmdbType/$tmdbId?api_key=$apiKey&language=$language&append_to_response=credits,external_ids,similar"
            val root = getJson(url)
            val imdbId = (root["external_ids"] as? JsonObject)?.get("imdb_id")?.jsonPrimitive?.contentOrNull
            val genres = root["genres"]?.jsonArray?.mapNotNull {
                (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
            }.orEmpty()

            val title = root["title"]?.jsonPrimitive?.contentOrNull
                ?: root["name"]?.jsonPrimitive?.contentOrNull ?: ""
            val releaseDate = root["release_date"]?.jsonPrimitive?.contentOrNull
                ?: root["first_air_date"]?.jsonPrimitive?.contentOrNull
            val voteAvg = root["vote_average"]?.jsonPrimitive?.doubleOrNull
            val poster = root["poster_path"]?.jsonPrimitive?.contentOrNull?.let { "$imageBase/w500$it" }
            val backdrop = root["backdrop_path"]?.jsonPrimitive?.contentOrNull?.let { "$imageBase/w1280$it" }

            val unifiedId = imdbId ?: "tmdb:$tmdbId"
            val item = MediaItem(
                id = unifiedId,
                imdbId = imdbId,
                tmdbId = tmdbId,
                type = type,
                title = title,
                originalTitle = root["original_title"]?.jsonPrimitive?.contentOrNull
                    ?: root["original_name"]?.jsonPrimitive?.contentOrNull,
                overview = root["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                posterUrl = poster,
                backdropUrl = backdrop,
                year = releaseDate?.take(4),
                rating = voteAvg,
                genres = genres,
                isAnime = type == MediaType.ANIME
            )

            val credits = root["credits"] as? JsonObject
            val cast = credits?.get("cast")?.jsonArray?.take(15)?.mapNotNull { el ->
                val c = el as? JsonObject ?: return@mapNotNull null
                val name = c["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                CastMember(
                    name = name,
                    character = c["character"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    profileUrl = c["profile_path"]?.jsonPrimitive?.contentOrNull?.let { "$imageBase/w185$it" }
                )
            }.orEmpty()

            val crew = credits?.get("crew")?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
            val directors = crew.filter { it["job"]?.jsonPrimitive?.contentOrNull == "Director" }
                .mapNotNull { it["name"]?.jsonPrimitive?.contentOrNull }
                .distinct()
            val writers = crew.filter {
                val job = it["job"]?.jsonPrimitive?.contentOrNull
                job == "Writer" || job == "Screenplay"
            }.mapNotNull { it["name"]?.jsonPrimitive?.contentOrNull }.distinct()

            val runtime = root["runtime"]?.jsonPrimitive?.intOrNull
                ?: root["episode_run_time"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.intOrNull

            val seasons = if (tmdbType == "tv") {
                root["seasons"]?.jsonArray?.mapNotNull { el ->
                    val s = el as? JsonObject ?: return@mapNotNull null
                    val sNum = s["season_number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    Season(
                        seasonNumber = sNum,
                        name = s["name"]?.jsonPrimitive?.contentOrNull ?: "Season $sNum",
                        posterUrl = s["poster_path"]?.jsonPrimitive?.contentOrNull?.let { "$imageBase/w342$it" }
                    )
                }.orEmpty()
            } else emptyList()

            val similar = (root["similar"] as? JsonObject)?.get("results")?.jsonArray?.take(12)?.mapNotNull { el ->
                val s = el as? JsonObject ?: return@mapNotNull null
                parseMediaItem(s, type)
            }.orEmpty()

            val ratings = buildList {
                voteAvg?.let { add(RatingBadge("TMDB", String.format("%.1f", it))) }
            }

            val countries = root["origin_country"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }?.joinToString(", ")
                ?: root["production_countries"]?.jsonArray?.mapNotNull {
                    (it as? JsonObject)?.get("iso_3166_1")?.jsonPrimitive?.contentOrNull
                }?.joinToString(", ")

            MediaDetail(
                item = item,
                runtimeMinutes = runtime,
                status = root["status"]?.jsonPrimitive?.contentOrNull,
                country = countries,
                originalLanguage = root["original_language"]?.jsonPrimitive?.contentOrNull?.uppercase(),
                releaseDate = releaseDate,
                writers = writers,
                directors = directors,
                cast = cast,
                ratings = ratings,
                seasons = seasons,
                similar = similar
            )
        }
    }

    suspend fun getSeasonEpisodes(
        apiKey: String,
        tmdbId: Int,
        imdbId: String?,
        seasonNumber: Int,
        language: String = "ar"
    ): Result<List<Episode>> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank()) return@runCatching emptyList()
            val url = "$baseUrl/tv/$tmdbId/season/$seasonNumber?api_key=$apiKey&language=$language"
            val root = getJson(url)
            val baseId = imdbId ?: "tmdb:$tmdbId"
            root["episodes"]?.jsonArray?.mapNotNull { el ->
                val e = el as? JsonObject ?: return@mapNotNull null
                val epNum = e["episode_number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                Episode(
                    id = "$baseId:$seasonNumber:$epNum",
                    seasonNumber = seasonNumber,
                    episodeNumber = epNum,
                    title = e["name"]?.jsonPrimitive?.contentOrNull ?: "Episode $epNum",
                    overview = e["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    stillUrl = e["still_path"]?.jsonPrimitive?.contentOrNull?.let { "$imageBase/w500$it" },
                    airDate = e["air_date"]?.jsonPrimitive?.contentOrNull,
                    runtimeMinutes = e["runtime"]?.jsonPrimitive?.intOrNull,
                    rating = e["vote_average"]?.jsonPrimitive?.doubleOrNull
                )
            }.orEmpty()
        }
    }

    suspend fun findByImdbId(
        apiKey: String,
        imdbId: String,
        language: String = "ar"
    ): Result<Int?> = withContext(Dispatchers.IO) {
        runCatching {
            if (apiKey.isBlank() || !imdbId.startsWith("tt")) return@runCatching null
            val url = "$baseUrl/find/$imdbId?api_key=$apiKey&external_source=imdb_id&language=$language"
            val root = getJson(url)
            val movieHit = root["movie_results"]?.jsonArray?.firstOrNull() as? JsonObject
            val tvHit = root["tv_results"]?.jsonArray?.firstOrNull() as? JsonObject
            (movieHit ?: tvHit)?.get("id")?.jsonPrimitive?.intOrNull
        }
    }

    private fun parseMediaItem(obj: JsonObject, type: MediaType): MediaItem? {
        val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull
            ?: obj["name"]?.jsonPrimitive?.contentOrNull ?: return null
        val date = obj["release_date"]?.jsonPrimitive?.contentOrNull
            ?: obj["first_air_date"]?.jsonPrimitive?.contentOrNull
        return MediaItem(
            id = "tmdb:$id",
            tmdbId = id,
            type = type,
            title = title,
            originalTitle = obj["original_title"]?.jsonPrimitive?.contentOrNull
                ?: obj["original_name"]?.jsonPrimitive?.contentOrNull,
            overview = obj["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            posterUrl = obj["poster_path"]?.jsonPrimitive?.contentOrNull?.let { "$imageBase/w500$it" },
            backdropUrl = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull?.let { "$imageBase/w1280$it" },
            year = date?.take(4),
            rating = obj["vote_average"]?.jsonPrimitive?.doubleOrNull,
            isAnime = type == MediaType.ANIME
        )
    }

    private fun getJson(url: String): JsonObject {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("TMDB HTTP ${resp.code}: ${resp.message}")
            }
            val body = resp.body?.string() ?: throw IllegalStateException("Empty TMDB response")
            return json.parseToJsonElement(body).jsonObject
        }
    }
}
