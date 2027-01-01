package com.mono.cinema.player

import com.mono.cinema.core.model.SubtitleCue

object SubtitleParser {

    fun parse(content: String, formatHint: String = "srt"): List<SubtitleCue> {
        val cleaned = content.replace("\uFEFF", "").replace("\r\n", "\n").replace("\r", "\n")
        return when {
            formatHint.equals("ass", true) || formatHint.equals("ssa", true) || cleaned.contains("[Events]") ->
                parseAss(cleaned)
            formatHint.equals("vtt", true) || cleaned.trimStart().startsWith("WEBVTT") ->
                parseSrtOrVtt(cleaned)
            else -> parseSrtOrVtt(cleaned)
        }
    }

    private fun parseSrtOrVtt(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val blocks = text.split(Regex("""\n{2,}"""))
        var index = 1
        val timeLineRegex = Regex("""(\d{1,2}:)?(\d{2}):(\d{2})[.,](\d{3})\s*-->\s*(\d{1,2}:)?(\d{2}):(\d{2})[.,](\d{3})""")

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty() || lines.first().startsWith("WEBVTT") || lines.first().startsWith("NOTE")) continue
            val timeIdx = lines.indexOfFirst { timeLineRegex.containsMatchIn(it) }
            if (timeIdx == -1) continue
            val match = timeLineRegex.find(lines[timeIdx]) ?: continue
            val startMs = parseTimestamp(match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4])
            val endMs = parseTimestamp(match.groupValues[5], match.groupValues[6], match.groupValues[7], match.groupValues[8])
            val cueText = lines.drop(timeIdx + 1)
                .joinToString("\n")
                .replace(Regex("""<[^>]+>"""), "") // Strip basic HTML tags
                .trim()
            if (cueText.isNotEmpty() && endMs >= startMs) {
                cues.add(SubtitleCue(index = index++, startMs = startMs, endMs = endMs, text = cueText))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    private fun parseAss(text: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        var inEvents = false
        var index = 1
        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.equals("[Events]", true)) {
                inEvents = true
                continue
            }
            if (line.startsWith("[") && inEvents) break
            if (!inEvents || !line.startsWith("Dialogue:", true)) continue
            val parts = line.removePrefix("Dialogue:").trim().split(",", limit = 10)
            if (parts.size < 10) continue
            val startMs = parseAssTime(parts[1].trim()) ?: continue
            val endMs = parseAssTime(parts[2].trim()) ?: continue
            val cueText = parts[9]
                .replace(Regex("""\{[^}]*\}"""), "") // Strip ASS override tags
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ")
                .trim()
            if (cueText.isNotEmpty() && endMs >= startMs) {
                cues.add(SubtitleCue(index = index++, startMs = startMs, endMs = endMs, text = cueText))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    private fun parseTimestamp(h: String, m: String, s: String, ms: String): Long {
        val hours = h.removeSuffix(":").toLongOrNull() ?: 0L
        val mins = m.toLongOrNull() ?: 0L
        val secs = s.toLongOrNull() ?: 0L
        val millis = ms.toLongOrNull() ?: 0L
        return (hours * 3600 + mins * 60 + secs) * 1000 + millis
    }

    private fun parseAssTime(str: String): Long? {
        val p = str.split(":")
        if (p.size != 3) return null
        val h = p[0].toLongOrNull() ?: return null
        val m = p[1].toLongOrNull() ?: return null
        val secParts = p[2].split(".")
        val s = secParts.getOrNull(0)?.toLongOrNull() ?: return null
        val cs = secParts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0L
        return (h * 3600 + m * 60 + s) * 1000 + cs * 10
    }

    fun findActiveCue(cues: List<SubtitleCue>, positionMs: Long, delayMs: Long): SubtitleCue? {
        if (cues.isEmpty()) return null
        // Positive delayMs shows subtitle later; subtract delay from video position
        val targetMs = positionMs - delayMs
        var low = 0
        var high = cues.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cue = cues[mid]
            when {
                targetMs < cue.startMs -> high = mid - 1
                targetMs > cue.endMs -> low = mid + 1
                else -> return cue
            }
        }
        return null
    }
}
