package com.ahilya.studio.core.util

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

interface DispatcherProvider {
    val main: CoroutineDispatcher
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
}

object DefaultDispatcherProvider : DispatcherProvider {
    override val main: CoroutineDispatcher get() = Dispatchers.Main
    override val io: CoroutineDispatcher get() = Dispatchers.IO
    override val default: CoroutineDispatcher get() = Dispatchers.Default
}

object DurationEstimator {
    private val whitespaceRegex = Regex("\\s+")

    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(whitespaceRegex).size
    }

    fun countCharacters(text: String): Int = text.length

    fun estimateDurationSeconds(text: String, speedMultiplier: Float): Int {
        val words = countWords(text)
        if (words == 0) return 0
        // Average Hindi/English expressive narration rate is ~135 WPM at 1.0x
        val effectiveWpm = (135.0 * speedMultiplier.coerceIn(0.5f, 2.0f))
        return ((words / effectiveWpm) * 60.0).toInt().coerceAtLeast(1)
    }

    fun formatDuration(seconds: Int): String {
        val clamped = seconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val secs = clamped % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format("%02d:%02d", minutes, secs)
        }
    }

    fun formatMillis(millis: Long): String {
        val totalSeconds = (millis / 1000L).toInt().coerceAtLeast(0)
        return formatDuration(totalSeconds)
    }
}
