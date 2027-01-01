package com.mono.cinema.data.repository

import com.mono.cinema.core.datastore.SettingsDataStore
import com.mono.cinema.core.model.FavoriteEntry
import com.mono.cinema.core.model.ImportReport
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.MonoBackup
import com.mono.cinema.core.model.WatchProgress
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataTransferRepository @Inject constructor(
    private val addonRepository: AddonRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsDataStore: SettingsDataStore,
    private val json: Json
) {
    suspend fun exportMonoBackupJson(): String {
        val backup = MonoBackup(
            schemaVersion = 1,
            appName = "Mono",
            exportedAtMs = System.currentTimeMillis(),
            addons = addonRepository.getAllAddons(),
            favorites = libraryRepository.getAllFavorites(),
            watchProgress = libraryRepository.getAllProgress(),
            subtitleProfiles = libraryRepository.getAllSubtitleProfiles(),
            settings = settingsDataStore.getSettings()
        )
        return json.encodeToString(backup)
    }

    suspend fun importMonoBackupJson(rawJson: String): Result<ImportReport> = runCatching {
        val backup = json.decodeFromString<MonoBackup>(rawJson)
        var addonsOk = 0
        backup.addons.forEach { addon ->
            addonRepository.upsertAddon(addon)
            addonsOk++
        }
        libraryRepository.upsertFavorites(backup.favorites)
        libraryRepository.upsertProgress(backup.watchProgress)
        backup.subtitleProfiles.forEach { libraryRepository.saveSubtitleProfile(it) }
        val settingsRestored = backup.settings?.let {
            settingsDataStore.setSettings(it)
            true
        } ?: false

        ImportReport(
            sourceName = "Mono Backup",
            addonsImported = addonsOk,
            favoritesImported = backup.favorites.size,
            progressImported = backup.watchProgress.size,
            profilesImported = backup.subtitleProfiles.size,
            settingsRestored = settingsRestored,
            messages = listOf("Restored successfully from Mono backup (schema v${backup.schemaVersion}).")
        )
    }

    /**
     * Imports Stremio addons from:
     * - Official Stremio addonCollection export JSON (array of objects with transportUrl)
     * - JSON array of manifest URLs
     * - Newline/comma-separated manifest URLs (supports stremio:// and https://)
     */
    suspend fun importFromStremio(rawInput: String): Result<ImportReport> = runCatching {
        val urls = extractManifestUrls(rawInput)
        if (urls.isEmpty()) {
            throw IllegalArgumentException("No valid Stremio manifest URLs found in input.")
        }
        var ok = 0
        var failed = 0
        val messages = mutableListOf<String>()
        urls.distinct().forEach { url ->
            addonRepository.installAddon(url)
                .onSuccess {
                    ok++
                    messages.add("✓ ${it.name} v${it.version}")
                }
                .onFailure {
                    failed++
                    messages.add("✗ $url (${it.message})")
                }
        }
        ImportReport(
            sourceName = "Stremio",
            addonsImported = ok,
            addonsFailed = failed,
            messages = messages
        )
    }

    /**
     * Imports Nuvio-compatible JSON export containing addons, favorites/watchlist,
     * watch progress/history, and optional player/subtitle settings.
     */
    suspend fun importFromNuvio(rawJson: String): Result<ImportReport> = runCatching {
        // If input matches MonoBackup schema directly, use it
        runCatching { json.decodeFromString<MonoBackup>(rawJson) }.getOrNull()?.let {
            return@runCatching importMonoBackupJson(rawJson).getOrThrow().copy(sourceName = "Nuvio")
        }

        val root = json.parseToJsonElement(rawJson).jsonObject
        val messages = mutableListOf<String>()
        var addonsOk = 0
        var addonsFailed = 0

        val addonUrls = mutableListOf<String>()
        listOf("addons", "installedAddons", "sources", "manifestUrls").forEach { key ->
            val el = root[key] ?: return@forEach
            if (el is JsonArray) {
                el.forEach { item ->
                    when (item) {
                        is JsonPrimitive -> item.contentOrNull?.let(addonUrls::add)
                        is JsonObject -> {
                            val url = item["manifestUrl"]?.jsonPrimitive?.contentOrNull
                                ?: item["transportUrl"]?.jsonPrimitive?.contentOrNull
                                ?: item["url"]?.jsonPrimitive?.contentOrNull
                            if (!url.isNullOrBlank()) addonUrls.add(url)
                        }
                        else -> Unit
                    }
                }
            }
        }
        addonUrls.distinct().forEach { url ->
            addonRepository.installAddon(url)
                .onSuccess { addonsOk++ }
                .onFailure {
                    addonsFailed++
                    messages.add("✗ Add-on failed: $url")
                }
        }

        val favorites = mutableListOf<FavoriteEntry>()
        listOf("favorites", "watchlist", "library").forEach { key ->
            val isWatchlist = key == "watchlist"
            val el = root[key] as? JsonArray ?: return@forEach
            el.forEach { item ->
                val obj = item as? JsonObject ?: return@forEach
                val id = obj["mediaId"]?.jsonPrimitive?.contentOrNull
                    ?: obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val title = obj["title"]?.jsonPrimitive?.contentOrNull
                    ?: obj["name"]?.jsonPrimitive?.contentOrNull ?: id
                val typeStr = obj["mediaType"]?.jsonPrimitive?.contentOrNull
                    ?: obj["type"]?.jsonPrimitive?.contentOrNull ?: "movie"
                favorites.add(
                    FavoriteEntry(
                        mediaId = id,
                        mediaType = MediaType.fromStremio(typeStr),
                        title = title,
                        posterUrl = obj["posterUrl"]?.jsonPrimitive?.contentOrNull
                            ?: obj["poster"]?.jsonPrimitive?.contentOrNull,
                        isWatchlist = isWatchlist
                    )
                )
            }
        }
        if (favorites.isNotEmpty()) libraryRepository.upsertFavorites(favorites)

        val progressList = mutableListOf<WatchProgress>()
        listOf("watchProgress", "history", "continueWatching").forEach { key ->
            val el = root[key] as? JsonArray ?: return@forEach
            el.forEach { item ->
                val obj = item as? JsonObject ?: return@forEach
                val id = obj["mediaId"]?.jsonPrimitive?.contentOrNull
                    ?: obj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: id
                val typeStr = obj["mediaType"]?.jsonPrimitive?.contentOrNull
                    ?: obj["type"]?.jsonPrimitive?.contentOrNull ?: "movie"
                progressList.add(
                    WatchProgress(
                        mediaId = id,
                        mediaType = MediaType.fromStremio(typeStr),
                        title = title,
                        episodeId = obj["episodeId"]?.jsonPrimitive?.contentOrNull,
                        positionMs = obj["positionMs"]?.jsonPrimitive?.longOrNull
                            ?: obj["position"]?.jsonPrimitive?.longOrNull ?: 0L,
                        durationMs = obj["durationMs"]?.jsonPrimitive?.longOrNull
                            ?: obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L
                    )
                )
            }
        }
        if (progressList.isNotEmpty()) libraryRepository.upsertProgress(progressList)

        ImportReport(
            sourceName = "Nuvio",
            addonsImported = addonsOk,
            addonsFailed = addonsFailed,
            favoritesImported = favorites.size,
            progressImported = progressList.size,
            messages = messages
        )
    }

    internal fun extractManifestUrls(rawInput: String): List<String> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Try JSON parse first
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            runCatching {
                val el = json.parseToJsonElement(trimmed)
                val found = mutableListOf<String>()
                fun collect(node: kotlinx.serialization.json.JsonElement) {
                    when (node) {
                        is JsonArray -> node.forEach { collect(it) }
                        is JsonObject -> {
                            node["transportUrl"]?.jsonPrimitive?.contentOrNull?.let(found::add)
                            node["manifestUrl"]?.jsonPrimitive?.contentOrNull?.let(found::add)
                            node["addons"]?.let { collect(it) }
                            node["addonCollection"]?.let { collect(it) }
                        }
                        is JsonPrimitive -> {
                            val s = node.contentOrNull.orEmpty()
                            if (s.startsWith("http", true) || s.startsWith("stremio://", true)) {
                                found.add(s)
                            }
                        }
                    }
                }
                collect(el)
                if (found.isNotEmpty()) return found
            }
        }

        // Plain text lines/commas
        return trimmed.split('\n', '\r', ',', ' ', '\t')
            .map { it.trim() }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) || it.startsWith("stremio://", true) }
    }
}
