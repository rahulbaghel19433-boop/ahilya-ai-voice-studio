package com.ahilya.studio.script

import com.ahilya.studio.core.model.WordAlignmentMark

/**
 * Generates standard SubRip (.srt) and WebVTT (.vtt) caption files from Kokoro-82M
 * word-level alignment timestamps.
 */
object SubtitleFormatter {

    fun toSrt(
        words: List<WordAlignmentMark>,
        maxWordsPerCue: Int = 6,
        maxCharsPerCue: Int = 42,
    ): String {
        if (words.isEmpty()) return ""
        val cues = groupWordsIntoCues(words, maxWordsPerCue, maxCharsPerCue)
        val sb = StringBuilder()
        cues.forEachIndexed { idx, cue ->
            sb.append(idx + 1).append('\n')
            sb.append(formatSrtTime(cue.startSec)).append(" --> ").append(formatSrtTime(cue.endSec)).append('\n')
            sb.append(cue.text).append("\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun toVtt(
        words: List<WordAlignmentMark>,
        maxWordsPerCue: Int = 6,
        maxCharsPerCue: Int = 42,
    ): String {
        if (words.isEmpty()) return "WEBVTT\n\n"
        val cues = groupWordsIntoCues(words, maxWordsPerCue, maxCharsPerCue)
        val sb = StringBuilder("WEBVTT\n\n")
        cues.forEachIndexed { idx, cue ->
            sb.append(idx + 1).append('\n')
            sb.append(formatVttTime(cue.startSec)).append(" --> ").append(formatVttTime(cue.endSec)).append('\n')
            sb.append(cue.text).append("\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    private data class Cue(val startSec: Float, val endSec: Float, val text: String)

    private fun groupWordsIntoCues(
        words: List<WordAlignmentMark>,
        maxWordsPerCue: Int,
        maxCharsPerCue: Int,
    ): List<Cue> {
        val cues = mutableListOf<Cue>()
        val currentWords = mutableListOf<WordAlignmentMark>()
        var charLen = 0

        for (w in words) {
            val wordText = w.word.trim()
            if (wordText.isEmpty()) continue
            val wouldExceed = currentWords.isNotEmpty() && (
                currentWords.size >= maxWordsPerCue ||
                    charLen + wordText.length + 1 > maxCharsPerCue
                )
            if (wouldExceed) {
                cues.add(
                    Cue(
                        startSec = currentWords.first().startSec,
                        endSec = currentWords.last().endSec.coerceAtLeast(currentWords.first().startSec + 0.1f),
                        text = currentWords.joinToString(" ") { it.word.trim() },
                    )
                )
                currentWords.clear()
                charLen = 0
            }
            currentWords.add(w)
            charLen += wordText.length + 1
        }
        if (currentWords.isNotEmpty()) {
            cues.add(
                Cue(
                    startSec = currentWords.first().startSec,
                    endSec = currentWords.last().endSec.coerceAtLeast(currentWords.first().startSec + 0.1f),
                    text = currentWords.joinToString(" ") { it.word.trim() },
                )
            )
        }
        return cues
    }

    private fun formatSrtTime(seconds: Float): String {
        val totalMs = (seconds.coerceAtLeast(0f) * 1000f).toLong()
        val hrs = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1000L
        val ms = totalMs % 1000L
        return String.format("%02d:%02d:%02d,%03d", hrs, mins, secs, ms)
    }

    private fun formatVttTime(seconds: Float): String {
        val totalMs = (seconds.coerceAtLeast(0f) * 1000f).toLong()
        val hrs = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1000L
        val ms = totalMs % 1000L
        return String.format("%02d:%02d:%02d.%03d", hrs, mins, secs, ms)
    }
}
