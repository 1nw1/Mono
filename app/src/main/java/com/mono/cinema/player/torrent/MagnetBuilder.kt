package com.mono.cinema.player.torrent

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object MagnetBuilder {

    val DEFAULT_TRACKERS: List<String> = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://tracker.openbittorrent.com:6969/announce",
        "udp://explodie.org:6969/announce",
        "udp://open.demonii.com:1337/announce",
        "udp://tracker.tiny-vps.com:6969/announce",
        "udp://p4p.arenabg.com:1337/announce",
        "udp://tracker.dler.org:6969/announce",
        "http://tracker.openbittorrent.com:80/announce",
        "http://tracker.opentrackr.org:1337/announce"
    )

    fun extractInfoHash(rawHashOrMagnet: String): String? {
        val trimmed = rawHashOrMagnet.trim()
        if (trimmed.startsWith("magnet:", ignoreCase = true)) {
            val match = Regex("""urn:btih:([a-zA-Z0-9]{32,40})""", RegexOption.IGNORE_CASE).find(trimmed)
            return match?.groupValues?.get(1)?.lowercase()
        }
        val clean = trimmed.lowercase()
        return clean.takeIf { it.matches(Regex("""^[a-f0-9]{40}$|^[a-z2-7]{32}$""")) }
    }

    fun buildMagnetUri(
        infoHashOrMagnet: String,
        displayName: String? = null,
        extraTrackers: List<String> = emptyList()
    ): String {
        val trimmed = infoHashOrMagnet.trim()
        val isMagnet = trimmed.startsWith("magnet:", ignoreCase = true)
        val trackers = (extraTrackers + DEFAULT_TRACKERS)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        return if (isMagnet) {
            val sb = StringBuilder(trimmed)
            for (tr in trackers) {
                val encoded = encode(tr)
                if (!trimmed.contains(tr, ignoreCase = true) && !trimmed.contains(encoded, ignoreCase = true)) {
                    sb.append("&tr=").append(encoded)
                }
            }
            sb.toString()
        } else {
            val hash = trimmed.lowercase()
            val sb = StringBuilder("magnet:?xt=urn:btih:").append(hash)
            if (!displayName.isNullOrBlank()) {
                sb.append("&dn=").append(encode(displayName.take(120)))
            }
            for (tr in trackers) {
                sb.append("&tr=").append(encode(tr))
            }
            sb.toString()
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
