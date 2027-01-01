package com.mono.cinema.core.model

import kotlinx.serialization.Serializable

@Serializable
data class FavoriteEntry(
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val year: String? = null,
    val rating: Double? = null,
    val isWatchlist: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class MonoBackup(
    val schemaVersion: Int = 1,
    val appName: String = "Mono",
    val exportedAtMs: Long = System.currentTimeMillis(),
    val addons: List<InstalledAddon> = emptyList(),
    val favorites: List<FavoriteEntry> = emptyList(),
    val watchProgress: List<WatchProgress> = emptyList(),
    val subtitleProfiles: List<SubtitleProfile> = emptyList(),
    val settings: AppSettings? = null
)

@Serializable
data class ImportReport(
    val sourceName: String,
    val addonsImported: Int = 0,
    val addonsFailed: Int = 0,
    val favoritesImported: Int = 0,
    val progressImported: Int = 0,
    val profilesImported: Int = 0,
    val settingsRestored: Boolean = false,
    val messages: List<String> = emptyList()
)
