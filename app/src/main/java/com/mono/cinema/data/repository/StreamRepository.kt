package com.mono.cinema.data.repository

import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.StreamSource
import com.mono.cinema.core.model.SubtitleTrack
import com.mono.cinema.core.network.AddonProtocolClient
import com.mono.cinema.core.network.StreamMetadataParser
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

data class StreamFetchResult(
    val streams: List<StreamSource>,
    val addonStatuses: Map<String, String>,
    val queriedAddonCount: Int,
    val errorMessages: List<String>
)

@Singleton
class StreamRepository @Inject constructor(
    private val addonRepository: AddonRepository,
    private val protocolClient: AddonProtocolClient
) {
    suspend fun fetchStreams(
        mediaType: MediaType,
        unifiedId: String
    ): StreamFetchResult = coroutineScope {
        val streamAddons = addonRepository.getAllAddons()
            .filter { it.isEnabled && it.supportsStream }
            .sortedBy { it.priority }

        if (streamAddons.isEmpty()) {
            return@coroutineScope StreamFetchResult(
                streams = emptyList(),
                addonStatuses = emptyMap(),
                queriedAddonCount = 0,
                errorMessages = emptyList()
            )
        }

        val stremioType = if (mediaType == MediaType.MOVIE) "movie" else "series"
        val statuses = mutableMapOf<String, String>()
        val errors = mutableListOf<String>()

        val results = streamAddons.map { addon ->
            async {
                val res = protocolClient.fetchStreams(addon, stremioType, unifiedId)
                addon to res
            }
        }.awaitAll()

        val allStreams = mutableListOf<StreamSource>()
        for ((addon, res) in results) {
            res.onSuccess { list ->
                allStreams.addAll(list)
                statuses[addon.name] = "${list.size} streams"
            }.onFailure { err ->
                val msg = err.message ?: "Request failed"
                statuses[addon.name] = "Error: $msg"
                errors.add("${addon.name}: $msg")
            }
        }

        val sorted = allStreams.sortedWith(
            compareByDescending<StreamSource> { it.canPlayInternally }
                .thenByDescending { it.isPlayableDirect }
                .thenByDescending { StreamMetadataParser.qualityRank(it.quality) }
                .thenByDescending { it.seeders ?: -1 }
        )

        StreamFetchResult(
            streams = sorted,
            addonStatuses = statuses,
            queriedAddonCount = streamAddons.size,
            errorMessages = errors
        )
    }

    suspend fun fetchSubtitles(
        mediaType: MediaType,
        unifiedId: String
    ): List<SubtitleTrack> = coroutineScope {
        val subAddons = addonRepository.getAllAddons()
            .filter { it.isEnabled && it.supportsSubtitles }
            .sortedBy { it.priority }

        if (subAddons.isEmpty()) return@coroutineScope emptyList()
        val stremioType = if (mediaType == MediaType.MOVIE) "movie" else "series"

        subAddons.map { addon ->
            async {
                protocolClient.fetchSubtitles(addon, stremioType, unifiedId).getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }
}
