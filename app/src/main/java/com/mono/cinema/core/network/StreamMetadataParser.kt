package com.mono.cinema.core.network

data class ParsedStreamMeta(
    val quality: String? = null,
    val hdrTag: String? = null,
    val sizeText: String? = null,
    val sizeBytes: Long? = null,
    val seeders: Int? = null,
    val indexer: String? = null,
    val languageTags: List<String> = emptyList()
)

object StreamMetadataParser {
    private val sizeRegex = Regex("""(\d+(?:\.\d+)?)\s*(GB|MB|TB|GiB|MiB)""", RegexOption.IGNORE_CASE)
    private val seedersRegex = Regex("""(?:👤\s*|seeders?:?\s*|S:\s*)(\d+)""", RegexOption.IGNORE_CASE)
    private val indexerRegex = Regex("""(?:⚙|⚙️)\s*([^\n•|]+)""")

    fun parse(name: String, title: String, filename: String? = null): ParsedStreamMeta {
        val combined = listOfNotNull(name, title, filename).joinToString(" ")

        val quality = when {
            combined.contains("2160p", true) || combined.contains("4K", true) || combined.contains("UHD", true) -> "4K"
            combined.contains("1080p", true) -> "1080p"
            combined.contains("720p", true) -> "720p"
            combined.contains("480p", true) -> "480p"
            combined.contains("360p", true) -> "360p"
            else -> null
        }

        val hdrTag = when {
            combined.contains("Dolby Vision", true) || Regex("""\bDV\b""").containsMatchIn(combined) -> "Dolby Vision"
            combined.contains("HDR10+", true) -> "HDR10+"
            combined.contains("HDR10", true) -> "HDR10"
            combined.contains("HDR", true) -> "HDR"
            else -> null
        }

        val sizeMatch = sizeRegex.find(combined)
        val sizeText = sizeMatch?.let { "${it.groupValues[1]} ${it.groupValues[2].uppercase()}" }
        val sizeBytes = sizeMatch?.let {
            val value = it.groupValues[1].toDoubleOrNull() ?: return@let null
            when (it.groupValues[2].uppercase()) {
                "TB" -> (value * 1024 * 1024 * 1024 * 1024).toLong()
                "GB", "GIB" -> (value * 1024 * 1024 * 1024).toLong()
                "MB", "MIB" -> (value * 1024 * 1024).toLong()
                else -> null
            }
        }

        val seeders = seedersRegex.find(combined)?.groupValues?.get(1)?.toIntOrNull()
        val indexer = indexerRegex.find(title)?.groupValues?.get(1)?.trim()

        val tags = buildList {
            if (combined.contains("Dual-Audio", true) || combined.contains("Dual Audio", true)) add("Dual Audio")
            if (combined.contains("Multi-Subs", true) || combined.contains("Multi Subs", true)) add("Multi Subs")
            if (combined.contains("Dubbed", true)) add("Dubbed")
            if (combined.contains("Arabic", true) || combined.contains("العربية") || combined.contains("ARAB", true)) add("Arabic")
            if (combined.contains("HEVC", true) || combined.contains("x265", true)) add("HEVC")
            if (combined.contains("AV1", true)) add("AV1")
            if (combined.contains("Atmos", true)) add("Atmos")
            if (combined.contains("BluRay", true) || combined.contains("BDRip", true)) add("BluRay")
        }.distinct()

        return ParsedStreamMeta(
            quality = quality,
            hdrTag = hdrTag,
            sizeText = sizeText,
            sizeBytes = sizeBytes,
            seeders = seeders,
            indexer = indexer,
            languageTags = tags
        )
    }

    fun qualityRank(quality: String?): Int = when (quality?.uppercase()) {
        "4K", "2160P" -> 4
        "1080P" -> 3
        "720P" -> 2
        "480P" -> 1
        "360P" -> 0
        else -> -1
    }
}
