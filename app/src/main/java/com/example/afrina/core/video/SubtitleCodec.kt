package com.example.afrina.core.video

import java.util.Locale
import java.util.UUID

/**
 * Standard SubRip (.srt) parser and exporter for bilingual Persian/English timed cues.
 */
object SubtitleCodec {

    private val TIME_LINE_REGEX = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )

    fun parseSrt(
        rawSrt: String,
        maxTotalDurationMs: Long? = null,
    ): List<TimedSubtitleCue> {
        val normalized = rawSrt.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (normalized.isEmpty()) return emptyList()

        val blocks = normalized.split(Regex("\n\\s*\n+"))
        val cues = mutableListOf<TimedSubtitleCue>()

        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue

            val timeLineIndex = lines.indexOfFirst { TIME_LINE_REGEX.containsMatchIn(it) }
            if (timeLineIndex < 0) continue

            val match = TIME_LINE_REGEX.find(lines[timeLineIndex]) ?: continue
            val rawStartMs = parseTimestampMs(
                hours = match.groupValues[1].toLongOrNull() ?: 0L,
                minutes = match.groupValues[2].toLongOrNull() ?: 0L,
                seconds = match.groupValues[3].toLongOrNull() ?: 0L,
                millisRaw = match.groupValues[4],
            )
            val rawEndMs = parseTimestampMs(
                hours = match.groupValues[5].toLongOrNull() ?: 0L,
                minutes = match.groupValues[6].toLongOrNull() ?: 0L,
                seconds = match.groupValues[7].toLongOrNull() ?: 0L,
                millisRaw = match.groupValues[8],
            )

            val textLines = lines.drop(timeLineIndex + 1)
            val text = textLines.joinToString("\n").trim()
            if (text.isEmpty()) continue

            val boundedStart = if (maxTotalDurationMs != null && maxTotalDurationMs > 250L) {
                rawStartMs.coerceIn(0L, maxTotalDurationMs - 250L)
            } else {
                rawStartMs.coerceAtLeast(0L)
            }
            val boundedEnd = if (maxTotalDurationMs != null && maxTotalDurationMs > 250L) {
                rawEndMs.coerceIn(boundedStart + 250L, maxTotalDurationMs)
            } else {
                rawEndMs.coerceAtLeast(boundedStart + 250L)
            }

            cues += TimedSubtitleCue(
                id = "srt-${UUID.randomUUID().toString().take(6)}",
                text = text,
                startTimeMs = boundedStart,
                endTimeMs = boundedEnd,
            )
        }
        return cues.sortedBy { it.startTimeMs }
    }

    fun exportSrt(cues: List<TimedSubtitleCue>): String {
        if (cues.isEmpty()) return ""
        return buildString {
            cues.sortedBy { it.startTimeMs }.forEachIndexed { idx, cue ->
                appendLine(idx + 1)
                appendLine("${formatSrtTime(cue.startTimeMs)} --> ${formatSrtTime(cue.endTimeMs)}")
                appendLine(cue.text.trim())
                appendLine()
            }
        }.trim()
    }

    private fun parseTimestampMs(
        hours: Long,
        minutes: Long,
        seconds: Long,
        millisRaw: String,
    ): Long {
        val ms = millisRaw.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return (hours * 3_600_000L) + (minutes * 60_000L) + (seconds * 1_000L) + ms
    }

    private fun formatSrtTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }
}
