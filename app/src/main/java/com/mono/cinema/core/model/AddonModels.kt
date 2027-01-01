package com.mono.cinema.core.model

import kotlinx.serialization.Serializable

@Serializable
data class AddonCatalogExtra(
    val name: String,
    val isRequired: Boolean = false,
    val options: List<String>? = null
)

@Serializable
data class AddonCatalogDef(
    val type: String,
    val id: String,
    val name: String? = null,
    val extra: List<AddonCatalogExtra> = emptyList(),
    val extraSupported: List<String> = emptyList(),
    val extraRequired: List<String> = emptyList()
)

@Serializable
data class AddonResourceDef(
    val name: String,
    val types: List<String> = emptyList(),
    val idPrefixes: List<String>? = null
)

@Serializable
data class AddonManifest(
    val id: String,
    val version: String,
    val name: String,
    val description: String = "",
    val logo: String? = null,
    val background: String? = null,
    val types: List<String> = emptyList(),
    val resources: List<AddonResourceDef> = emptyList(),
    val catalogs: List<AddonCatalogDef> = emptyList(),
    val idPrefixes: List<String>? = null
) {
    fun hasResource(name: String): Boolean =
        resources.any { it.name.equals(name, ignoreCase = true) }

    fun supportsType(type: String): Boolean =
        types.any { it.equals(type, ignoreCase = true) }

    val capabilityLabels: List<String>
        get() = resources.map { it.name.replaceFirstChar { c -> c.uppercase() } }.distinct()

    val isCompatibleProtocol: Boolean
        get() = id.isNotBlank() && name.isNotBlank() && version.isNotBlank() &&
            (resources.isNotEmpty() || catalogs.isNotEmpty())
}

@Serializable
data class InstalledAddon(
    val id: String,
    val manifestUrl: String,
    val baseUrl: String,
    val name: String,
    val description: String,
    val version: String,
    val logoUrl: String? = null,
    val isEnabled: Boolean = true,
    val priority: Int = 0,
    val supportsCatalog: Boolean = false,
    val supportsMeta: Boolean = false,
    val supportsStream: Boolean = false,
    val supportsSubtitles: Boolean = false,
    val supportsSearch: Boolean = false,
    val rawManifestJson: String = "",
    val installedAtMs: Long = System.currentTimeMillis(),
    val lastUpdatedMs: Long = System.currentTimeMillis()
)
