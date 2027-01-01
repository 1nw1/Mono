package com.mono.cinema.data.repository

import com.mono.cinema.core.database.InstalledAddonDao
import com.mono.cinema.core.database.InstalledAddonEntity
import com.mono.cinema.core.model.AddonManifest
import com.mono.cinema.core.model.InstalledAddon
import com.mono.cinema.core.network.AddonProtocolClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AddonRepository @Inject constructor(
    private val addonDao: InstalledAddonDao,
    private val protocolClient: AddonProtocolClient,
    private val json: Json
) {
    companion object {
        const val OFFICIAL_CINEMETA_URL = "https://v3-cinemeta.strem.io/manifest.json"
    }

    val addonsFlow: Flow<List<InstalledAddon>> = addonDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAllAddons(): List<InstalledAddon> = addonDao.getAll().map { it.toDomain() }

    suspend fun ensureDefaultCatalogAddon() {
        if (addonDao.count() == 0) {
            // Seed official Stremio Cinemeta metadata/catalog addon (no fake data)
            val result = installAddon(OFFICIAL_CINEMETA_URL)
            if (result.isFailure) {
                // If offline at first boot, insert placeholder manifest record so user can refresh when online
                val fallback = InstalledAddonEntity(
                    id = "com.linvo.cinemeta",
                    manifestUrl = OFFICIAL_CINEMETA_URL,
                    baseUrl = "https://v3-cinemeta.strem.io",
                    name = "Cinemeta",
                    description = "Official Stremio movies and series metadata catalog (connect to refresh).",
                    version = "3.0.13",
                    logoUrl = null,
                    isEnabled = true,
                    priority = 0,
                    supportsCatalog = true,
                    supportsMeta = true,
                    supportsStream = false,
                    supportsSubtitles = false,
                    supportsSearch = true,
                    rawManifestJson = "",
                    installedAtMs = System.currentTimeMillis(),
                    lastUpdatedMs = System.currentTimeMillis()
                )
                addonDao.upsert(fallback)
            }
        }
    }

    suspend fun installAddon(rawManifestUrl: String): Result<InstalledAddon> {
        val normalizedUrl = protocolClient.normalizeManifestUrl(rawManifestUrl)
        val baseUrl = protocolClient.extractBaseUrl(normalizedUrl)
        return protocolClient.fetchManifest(normalizedUrl).map { (manifest, rawJson) ->
            val existing = addonDao.getById(manifest.id)
            val priority = existing?.priority ?: addonDao.count()
            val entity = manifest.toEntity(
                manifestUrl = normalizedUrl,
                baseUrl = baseUrl,
                rawJson = rawJson,
                priority = priority,
                isEnabled = existing?.isEnabled ?: true,
                installedAtMs = existing?.installedAtMs ?: System.currentTimeMillis()
            )
            addonDao.upsert(entity)
            entity.toDomain()
        }
    }

    suspend fun updateAddon(addonId: String): Result<InstalledAddon> {
        val existing = addonDao.getById(addonId)
            ?: return Result.failure(IllegalArgumentException("Add-on not found"))
        return installAddon(existing.manifestUrl)
    }

    suspend fun setEnabled(addonId: String, enabled: Boolean) {
        addonDao.setEnabled(addonId, enabled)
    }

    suspend fun deleteAddon(addonId: String) {
        addonDao.deleteById(addonId)
        normalizePriorities()
    }

    suspend fun movePriority(addonId: String, moveUp: Boolean) {
        val list = addonDao.getAll().toMutableList()
        val index = list.indexOfFirst { it.id == addonId }
        if (index == -1) return
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in list.indices) return
        val item = list.removeAt(index)
        list.add(targetIndex, item)
        list.forEachIndexed { idx, entity ->
            addonDao.setPriority(entity.id, idx)
        }
    }

    suspend fun upsertAddon(addon: InstalledAddon) {
        addonDao.upsert(addon.toEntity())
    }

    suspend fun getParsedManifest(addon: InstalledAddon): AddonManifest? {
        if (addon.rawManifestJson.isBlank()) return null
        return protocolClient.parseManifest(addon.rawManifestJson).getOrNull()
    }

    private suspend fun normalizePriorities() {
        addonDao.getAll().forEachIndexed { idx, entity ->
            if (entity.priority != idx) {
                addonDao.setPriority(entity.id, idx)
            }
        }
    }

    private fun AddonManifest.toEntity(
        manifestUrl: String,
        baseUrl: String,
        rawJson: String,
        priority: Int,
        isEnabled: Boolean,
        installedAtMs: Long
    ): InstalledAddonEntity {
        val supportsSearch = catalogs.any { cat ->
            cat.extra.any { it.name.equals("search", true) } ||
                cat.extraSupported.any { it.equals("search", true) }
        }
        return InstalledAddonEntity(
            id = id,
            manifestUrl = manifestUrl,
            baseUrl = baseUrl,
            name = name,
            description = description,
            version = version,
            logoUrl = logo,
            isEnabled = isEnabled,
            priority = priority,
            supportsCatalog = hasResource("catalog") || catalogs.isNotEmpty(),
            supportsMeta = hasResource("meta"),
            supportsStream = hasResource("stream"),
            supportsSubtitles = hasResource("subtitles"),
            supportsSearch = supportsSearch,
            rawManifestJson = rawJson,
            installedAtMs = installedAtMs,
            lastUpdatedMs = System.currentTimeMillis()
        )
    }

    private fun InstalledAddonEntity.toDomain() = InstalledAddon(
        id = id,
        manifestUrl = manifestUrl,
        baseUrl = baseUrl,
        name = name,
        description = description,
        version = version,
        logoUrl = logoUrl,
        isEnabled = isEnabled,
        priority = priority,
        supportsCatalog = supportsCatalog,
        supportsMeta = supportsMeta,
        supportsStream = supportsStream,
        supportsSubtitles = supportsSubtitles,
        supportsSearch = supportsSearch,
        rawManifestJson = rawManifestJson,
        installedAtMs = installedAtMs,
        lastUpdatedMs = lastUpdatedMs
    )

    private fun InstalledAddon.toEntity() = InstalledAddonEntity(
        id = id,
        manifestUrl = manifestUrl,
        baseUrl = baseUrl,
        name = name,
        description = description,
        version = version,
        logoUrl = logoUrl,
        isEnabled = isEnabled,
        priority = priority,
        supportsCatalog = supportsCatalog,
        supportsMeta = supportsMeta,
        supportsStream = supportsStream,
        supportsSubtitles = supportsSubtitles,
        supportsSearch = supportsSearch,
        rawManifestJson = rawManifestJson,
        installedAtMs = installedAtMs,
        lastUpdatedMs = lastUpdatedMs
    )
}
