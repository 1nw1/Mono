package com.mono.cinema.core.network

import com.mono.cinema.core.model.AddonCatalogDef
import com.mono.cinema.core.model.AddonCatalogExtra
import com.mono.cinema.core.model.AddonManifest
import com.mono.cinema.core.model.AddonResourceDef
import com.mono.cinema.core.model.Episode
import com.mono.cinema.core.model.InstalledAddon
import com.mono.cinema.core.model.MediaDetail
import com.mono.cinema.core.model.MediaItem
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.RatingBadge
import com.mono.cinema.core.model.Season
import com.mono.cinema.core.model.StreamSource
import com.mono.cinema.core.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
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
class AddonProtocolClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    fun normalizeManifestUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val withScheme = when {
            trimmed.startsWith("stremio://", ignoreCase = true) ->
                "https://" + trimmed.removePrefix("stremio://").removePrefix("STREMIO://")
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) ->
                trimmed
            else -> "https://$trimmed"
        }
        return if (withScheme.endsWith("/manifest.json", ignoreCase = true)) {
            withScheme
        } else {
            withScheme.trimEnd('/') + "/manifest.json"
        }
    }

    fun extractBaseUrl(manifestUrl: String): String {
        return manifestUrl.removeSuffix("/manifest.json").trimEnd('/')
    }

    fun parseManifest(rawJson: String): Result<AddonManifest> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val id = root["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val version = root["version"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val name = root["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val description = root["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val logo = root["logo"]?.jsonPrimitive?.contentOrNull
        val background = root["background"]?.jsonPrimitive?.contentOrNull
        val types = root["types"]?.asStringList().orEmpty()
        val idPrefixes = root["idPrefixes"]?.asStringList()

        val resources = root["resources"]?.let { el ->
            if (el is JsonArray) {
                el.mapNotNull { item ->
                    when (item) {
                        is JsonPrimitive -> item.contentOrNull?.let { AddonResourceDef(name = it) }
                        is JsonObject -> {
                            val rName = item["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                            AddonResourceDef(
                                name = rName,
                                types = item["types"]?.asStringList().orEmpty(),
                                idPrefixes = item["idPrefixes"]?.asStringList()
                            )
                        }
                        else -> null
                    }
                }
            } else emptyList()
        }.orEmpty()

        val catalogs = root["catalogs"]?.let { el ->
            if (el is JsonArray) {
                el.mapNotNull { item ->
                    val obj = item as? JsonObject ?: return@mapNotNull null
                    val cType = obj["type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val cId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val extras = obj["extra"]?.let { exEl ->
                        if (exEl is JsonArray) {
                            exEl.mapNotNull { exItem ->
                                val exObj = exItem as? JsonObject ?: return@mapNotNull null
                                val exName = exObj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                                AddonCatalogExtra(
                                    name = exName,
                                    isRequired = exObj["isRequired"]?.jsonPrimitive?.booleanOrNull ?: false,
                                    options = exObj["options"]?.asStringList()
                                )
                            }
                        } else emptyList()
                    }.orEmpty()
                    AddonCatalogDef(
                        type = cType,
                        id = cId,
                        name = obj["name"]?.jsonPrimitive?.contentOrNull,
                        extra = extras,
                        extraSupported = obj["extraSupported"]?.asStringList().orEmpty(),
                        extraRequired = obj["extraRequired"]?.asStringList().orEmpty()
                    )
                }
            } else emptyList()
        }.orEmpty()

        val manifest = AddonManifest(
            id = id,
            version = version,
            name = name,
            description = description,
            logo = logo,
            background = background,
            types = types,
            resources = resources,
            catalogs = catalogs,
            idPrefixes = idPrefixes
        )
        require(manifest.isCompatibleProtocol) {
            "Incompatible Stremio add-on manifest (missing id, name, version, or resources)."
        }
        manifest
    }

    suspend fun fetchManifest(rawUrl: String): Result<Pair<AddonManifest, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = normalizeManifestUrl(rawUrl)
            val body = httpGet(url)
            val manifest = parseManifest(body).getOrThrow()
            manifest to body
        }
    }

    suspend fun fetchCatalog(
        addon: InstalledAddon,
        type: String,
        catalogId: String,
        extraParams: Map<String, String> = emptyMap()
    ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedExtras = if (extraParams.isEmpty()) "" else {
                "/" + extraParams.entries.joinToString("&") { (k, v) ->
                    "$k=${URLEncoder.encode(v, "UTF-8")}"
                }
            }
            val url = "${addon.baseUrl}/catalog/$type/$catalogId$encodedExtras.json"
            val body = httpGet(url)
            val root = json.parseToJsonElement(body).jsonObject
            val metas = root["metas"]?.jsonArray ?: return@runCatching emptyList()
            metas.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                parseMetaSummary(obj, addon.id)
            }
        }
    }

    suspend fun fetchMeta(
        addon: InstalledAddon,
        type: String,
        id: String
    ): Result<MediaDetail?> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(id, "UTF-8")
            val url = "${addon.baseUrl}/meta/$type/$encodedId.json"
            val body = httpGet(url)
            val root = json.parseToJsonElement(body).jsonObject
            val meta = root["meta"] as? JsonObject ?: return@runCatching null
            parseMetaDetail(meta, addon.id)
        }
    }

    suspend fun fetchStreams(
        addon: InstalledAddon,
        type: String,
        id: String
    ): Result<List<StreamSource>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(id, "UTF-8")
            val url = "${addon.baseUrl}/stream/$type/$encodedId.json"
            val body = httpGet(url)
            val root = json.parseToJsonElement(body).jsonObject
            val streams = root["streams"]?.jsonArray ?: return@runCatching emptyList()
            streams.mapIndexedNotNull { idx, el ->
                val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                parseStream(obj, addon, idx)
            }
        }
    }

    suspend fun fetchSubtitles(
        addon: InstalledAddon,
        type: String,
        id: String
    ): Result<List<SubtitleTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(id, "UTF-8")
            val url = "${addon.baseUrl}/subtitles/$type/$encodedId.json"
            val body = httpGet(url)
            val root = json.parseToJsonElement(body).jsonObject
            val subs = root["subtitles"]?.jsonArray ?: return@runCatching emptyList()
            subs.mapIndexedNotNull { idx, el ->
                val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                val subUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
                val lang = obj["lang"]?.jsonPrimitive?.contentOrNull ?: "und"
                val idVal = obj["id"]?.jsonPrimitive?.contentOrNull ?: "${addon.id}_$idx"
                val ext = when {
                    subUrl.contains(".vtt", true) -> "vtt"
                    subUrl.contains(".ass", true) || subUrl.contains(".ssa", true) -> "ass"
                    else -> "srt"
                }
                SubtitleTrack(
                    id = idVal,
                    url = subUrl,
                    lang = lang,
                    label = "${lang.uppercase()} • ${addon.name}",
                    format = ext,
                    addonName = addon.name
                )
            }
        }
    }

    private fun parseMetaSummary(obj: JsonObject, addonId: String): MediaItem? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return null
        val typeStr = obj["type"]?.jsonPrimitive?.contentOrNull ?: "movie"
        val genres = obj["genres"]?.asStringList() ?: obj["genre"]?.asStringList().orEmpty()
        val isAnime = typeStr.equals("anime", true) ||
            genres.any { it.equals("Anime", true) } ||
            id.startsWith("kitsu:") || id.startsWith("mal:")
        val imdbRating = obj["imdbRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
        val year = obj["releaseInfo"]?.jsonPrimitive?.contentOrNull
            ?: obj["year"]?.jsonPrimitive?.contentOrNull
        return MediaItem(
            id = id,
            imdbId = id.takeIf { it.startsWith("tt") },
            type = if (isAnime) MediaType.ANIME else MediaType.fromStremio(typeStr),
            title = name,
            overview = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            posterUrl = obj["poster"]?.jsonPrimitive?.contentOrNull,
            backdropUrl = obj["background"]?.jsonPrimitive?.contentOrNull,
            logoUrl = obj["logo"]?.jsonPrimitive?.contentOrNull,
            year = year,
            rating = imdbRating,
            genres = genres,
            sourceAddonId = addonId,
            isAnime = isAnime
        )
    }

    private fun parseMetaDetail(obj: JsonObject, addonId: String): MediaDetail? {
        val summary = parseMetaSummary(obj, addonId) ?: return null
        val runtimeStr = obj["runtime"]?.jsonPrimitive?.contentOrNull
        val runtimeMinutes = runtimeStr?.filter { it.isDigit() }?.toIntOrNull()
        val directors = obj["director"]?.asStringList().orEmpty()
        val writers = obj["writer"]?.asStringList().orEmpty()
        val castNames = obj["cast"]?.asStringList().orEmpty()
        val country = obj["country"]?.jsonPrimitive?.contentOrNull
        val language = obj["language"]?.jsonPrimitive?.contentOrNull
        val status = obj["status"]?.jsonPrimitive?.contentOrNull
        val awards = obj["awards"]?.jsonPrimitive?.contentOrNull

        val videos = obj["videos"]?.jsonArray?.mapNotNull { el ->
            val v = el as? JsonObject ?: return@mapNotNull null
            val vId = v["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val season = v["season"]?.jsonPrimitive?.intOrNull ?: 1
            val epNum = v["episode"]?.jsonPrimitive?.intOrNull ?: v["number"]?.jsonPrimitive?.intOrNull ?: 1
            Episode(
                id = vId,
                seasonNumber = season,
                episodeNumber = epNum,
                title = v["title"]?.jsonPrimitive?.contentOrNull
                    ?: v["name"]?.jsonPrimitive?.contentOrNull
                    ?: "Episode $epNum",
                overview = v["overview"]?.jsonPrimitive?.contentOrNull
                    ?: v["description"]?.jsonPrimitive?.contentOrNull
                    .orEmpty(),
                stillUrl = v["thumbnail"]?.jsonPrimitive?.contentOrNull,
                airDate = v["released"]?.jsonPrimitive?.contentOrNull?.take(10),
                runtimeMinutes = runtimeMinutes
            )
        }.orEmpty()

        val seasons = videos.groupBy { it.seasonNumber }
            .toSortedMap()
            .map { (num, eps) ->
                Season(
                    seasonNumber = num,
                    name = if (num == 0) "Specials" else "Season $num",
                    posterUrl = summary.posterUrl,
                    episodes = eps.sortedBy { it.episodeNumber }
                )
            }

        val badges = buildList {
            summary.rating?.let { add(RatingBadge("IMDb", String.format("%.1f", it))) }
            if (!awards.isNullOrBlank()) add(RatingBadge("Awards", awards.take(18)))
        }

        return MediaDetail(
            item = summary,
            runtimeMinutes = runtimeMinutes,
            status = status,
            country = country,
            originalLanguage = language,
            releaseDate = obj["released"]?.jsonPrimitive?.contentOrNull?.take(10) ?: summary.year,
            writers = writers,
            directors = directors,
            cast = castNames.map { com.mono.cinema.core.model.CastMember(name = it) },
            ratings = badges,
            seasons = seasons
        )
    }

    private fun parseStream(obj: JsonObject, addon: InstalledAddon, index: Int): StreamSource? {
        val url = obj["url"]?.jsonPrimitive?.contentOrNull
        val infoHash = obj["infoHash"]?.jsonPrimitive?.contentOrNull
        val externalUrl = obj["externalUrl"]?.jsonPrimitive?.contentOrNull
        if (url.isNullOrBlank() && infoHash.isNullOrBlank() && externalUrl.isNullOrBlank()) {
            return null
        }

        val nameField = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val titleField = obj["title"]?.jsonPrimitive?.contentOrNull
            ?: obj["description"]?.jsonPrimitive?.contentOrNull
            .orEmpty()
        val fileIdx = obj["fileIdx"]?.jsonPrimitive?.intOrNull

        val hints = obj["behaviorHints"] as? JsonObject
        val filename = hints?.get("filename")?.jsonPrimitive?.contentOrNull
        val headers = (hints?.get("proxyHeaders") as? JsonObject)
            ?.get("request")
            ?.let { it as? JsonObject }
            ?.entries
            ?.mapNotNull { (k, v) -> v.jsonPrimitive.contentOrNull?.let { k to it } }
            ?.toMap()
            .orEmpty()

        val trackers = obj["sources"]?.asStringList()
            .orEmpty()
            .mapNotNull { entry ->
                val trimmed = entry.trim()
                when {
                    trimmed.startsWith("tracker:", ignoreCase = true) ->
                        trimmed.substringAfter(':').trim().takeIf { it.isNotBlank() }
                    trimmed.startsWith("udp://", ignoreCase = true) ||
                        trimmed.startsWith("http://", ignoreCase = true) ||
                        trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                    else -> null
                }
            }
            .distinct()

        val parsed = StreamMetadataParser.parse(name = nameField, title = titleField, filename = filename)
        val isDirect = !url.isNullOrBlank() && (
            url.startsWith("http://", true) || url.startsWith("https://", true)
        )

        return StreamSource(
            id = "${addon.id}_${infoHash ?: url?.hashCode() ?: index}_$index",
            addonId = addon.id,
            addonName = addon.name,
            addonLogo = addon.logoUrl,
            title = if (nameField.isNotBlank()) nameField.replace("\n", " ") else addon.name,
            description = titleField,
            url = url,
            infoHash = infoHash,
            fileIdx = fileIdx,
            externalUrl = externalUrl,
            quality = parsed.quality,
            hdrTag = parsed.hdrTag,
            sizeText = parsed.sizeText,
            sizeBytes = parsed.sizeBytes,
            seeders = parsed.seeders,
            indexer = parsed.indexer,
            languageTags = parsed.languageTags,
            headers = headers,
            filename = filename,
            isPlayableDirect = isDirect,
            trackers = trackers
        )
    }

    private fun httpGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Mono-Android/1.0")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${response.message}")
            }
            return response.body?.string()
                ?: throw IllegalStateException("Empty response body from server")
        }
    }

    private fun JsonElement.asStringList(): List<String> = when (this) {
        is JsonArray -> mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        is JsonPrimitive -> contentOrNull?.let { listOf(it) }.orEmpty()
        else -> emptyList()
    }
}
