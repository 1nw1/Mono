package com.mono.cinema

import com.mono.cinema.core.model.FavoriteEntry
import com.mono.cinema.core.model.MediaType
import com.mono.cinema.core.model.MonoBackup
import com.mono.cinema.core.model.SubtitleProfile
import com.mono.cinema.core.model.SubtitleStyle
import com.mono.cinema.core.network.AddonProtocolClient
import com.mono.cinema.core.network.StreamMetadataParser
import com.mono.cinema.player.SubtitleParser
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonoUnitTests {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val protocolClient = AddonProtocolClient(OkHttpClient(), json)

    @Test
    fun testNormalizeStremioManifestUrl() {
        assertEquals(
            "https://torrentio.strem.fun/manifest.json",
            protocolClient.normalizeManifestUrl("stremio://torrentio.strem.fun/manifest.json")
        )
        assertEquals(
            "https://v3-cinemeta.strem.io/manifest.json",
            protocolClient.normalizeManifestUrl("https://v3-cinemeta.strem.io")
        )
    }

    @Test
    fun testParseStremioManifest() {
        val raw = """
            {
              "id": "com.example.streams",
              "version": "1.2.0",
              "name": "Example Streams",
              "description": "Provides real streams",
              "types": ["movie", "series"],
              "resources": ["stream", {"name": "subtitles", "types": ["movie"]}],
              "catalogs": []
            }
        """.trimIndent()
        val res = protocolClient.parseManifest(raw)
        assertTrue(res.isSuccess)
        val manifest = res.getOrThrow()
        assertEquals("com.example.streams", manifest.id)
        assertEquals("1.2.0", manifest.version)
        assertTrue(manifest.hasResource("stream"))
        assertTrue(manifest.hasResource("subtitles"))
        assertTrue(manifest.isCompatibleProtocol)
    }

    @Test
    fun testStreamMetadataParserExtractsQualityHdrSizeSeedersAndTags() {
        val parsed = StreamMetadataParser.parse(
            name = "Torrentio\n4K HDR10+",
            title = "Black.Clover.2017.S01E01.2160p.BluRay.HEVC.Dual-Audio.Multi-Subs\n👤 199 💾 2.45 GB ⚙️ NyaaSi"
        )
        assertEquals("4K", parsed.quality)
        assertEquals("HDR10+", parsed.hdrTag)
        assertEquals("2.45 GB", parsed.sizeText)
        assertEquals(199, parsed.seeders)
        assertTrue(parsed.languageTags.contains("Dual Audio"))
        assertTrue(parsed.languageTags.contains("Multi Subs"))
        assertTrue(parsed.languageTags.contains("HEVC"))
        assertTrue(parsed.languageTags.contains("BluRay"))
    }

    @Test
    fun testSubtitleParserSrtAndDelayLookup() {
        val srt = """
            1
            00:00:01,000 --> 00:00:04,000
            مرحبا بكم في مونو

            2
            00:00:05,000 --> 00:00:08,000
            Welcome to Mono
        """.trimIndent()

        val cues = SubtitleParser.parse(srt, "srt")
        assertEquals(2, cues.size)
        assertEquals("مرحبا بكم في مونو", cues[0].text)

        // At 2000ms with 0 delay -> cue 1
        assertEquals("مرحبا بكم في مونو", SubtitleParser.findActiveCue(cues, 2000L, 0L)?.text)
        // At 2000ms with +1500ms delay -> target is 500ms -> no cue yet
        assertNull(SubtitleParser.findActiveCue(cues, 2000L, 1500L))
        // At 6000ms with 0 delay -> cue 2
        assertEquals("Welcome to Mono", SubtitleParser.findActiveCue(cues, 6000L, 0L)?.text)
    }

    @Test
    fun testSubtitleParserAss() {
        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.00,0:00:05.50,Default,,0,0,0,,{\i1}Line One\NLine Two
        """.trimIndent()
        val cues = SubtitleParser.parse(ass, "ass")
        assertEquals(1, cues.size)
        assertEquals("Line One\nLine Two", cues[0].text)
        assertNotNull(SubtitleParser.findActiveCue(cues, 3000L, 0L))
    }

    @Test
    fun testMonoBackupRoundtrip() {
        val original = MonoBackup(
            favorites = listOf(
                FavoriteEntry(mediaId = "tt1234567", mediaType = MediaType.MOVIE, title = "Inception")
            ),
            subtitleProfiles = listOf(
                SubtitleProfile(id = "p1", name = "Arabic Cinema", style = SubtitleStyle(fontSizeSp = 24f))
            )
        )
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<MonoBackup>(encoded)
        assertEquals(1, decoded.favorites.size)
        assertEquals("Inception", decoded.favorites[0].title)
        assertEquals(24f, decoded.subtitleProfiles[0].style.fontSizeSp, 0.01f)
    }

    @Test
    fun testMagnetBuilderNormalizesHashAndTrackers() {
        val hash = "A687CB351385A11FB00000000000000000000001"
        val extracted = com.mono.cinema.player.torrent.MagnetBuilder.extractInfoHash(hash)
        assertEquals(hash.lowercase(), extracted)

        val magnet = com.mono.cinema.player.torrent.MagnetBuilder.buildMagnetUri(
            infoHashOrMagnet = hash,
            displayName = "Black Clover S02E13",
            extraTrackers = listOf("udp://custom.tracker:6969/announce")
        )
        assertTrue(magnet.startsWith("magnet:?xt=urn:btih:${hash.lowercase()}"))
        assertTrue(magnet.contains("custom.tracker"))
        assertTrue(magnet.contains("tracker.opentrackr.org"))
        assertEquals(hash.lowercase(), com.mono.cinema.player.torrent.MagnetBuilder.extractInfoHash(magnet))
    }

    @Test
    fun testLocalTorrentHttpServerRangeParsing() {
        val total = 10_000L
        val openEnd = com.mono.cinema.player.torrent.LocalTorrentHttpServer.parseRangeHeader("bytes=500-", total)
        assertNotNull(openEnd)
        assertEquals(500L, openEnd?.start)
        assertEquals(9_999L, openEnd?.end)

        val bounded = com.mono.cinema.player.torrent.LocalTorrentHttpServer.parseRangeHeader("bytes=100-199", total)
        assertNotNull(bounded)
        assertEquals(100L, bounded?.start)
        assertEquals(199L, bounded?.end)
        assertEquals(100L, bounded?.length)

        val suffix = com.mono.cinema.player.torrent.LocalTorrentHttpServer.parseRangeHeader("bytes=-250", total)
        assertNotNull(suffix)
        assertEquals(9_750L, suffix?.start)
        assertEquals(9_999L, suffix?.end)

        val invalid = com.mono.cinema.player.torrent.LocalTorrentHttpServer.parseRangeHeader("bytes=20000-", total)
        assertNull(invalid)
    }

    @Test
    fun testStreamSourceTorrentFlags() {
        val p2p = com.mono.cinema.core.model.StreamSource(
            id = "s1",
            addonId = "torrentio",
            addonName = "Torrentio",
            title = "1080p",
            infoHash = "a687cb351385a11fb00000000000000000000001",
            isPlayableDirect = false
        )
        assertTrue(p2p.isTorrent)
        assertTrue(p2p.canPlayInternally)

        val http = p2p.copy(id = "s2", infoHash = null, url = "https://example.com/video.mp4", isPlayableDirect = true)
        assertTrue(!http.isTorrent)
        assertTrue(http.canPlayInternally)

        val extOnly = p2p.copy(id = "s3", infoHash = null, externalUrl = "https://example.com/watch", isPlayableDirect = false)
        assertTrue(!extOnly.isTorrent)
        assertTrue(!extOnly.canPlayInternally)
    }
}
