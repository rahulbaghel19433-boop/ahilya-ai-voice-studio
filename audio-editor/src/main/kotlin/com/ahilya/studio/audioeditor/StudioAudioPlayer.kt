package com.ahilya.studio.audioeditor

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackState(
    val loadedFilePath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val previewEndMs: Long? = null,
)

class StudioAudioPlayer(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun loadAndPlay(filePath: String, startMs: Long = 0L, endMs: Long? = null) {
        val file = File(filePath)
        if (!file.exists() || file.length() < 44L) return

        releasePlayerOnly()
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setDataSource(context.applicationContext, Uri.fromFile(file))
            prepare()
            val dur = duration.toLong().coerceAtLeast(0L)
            if (startMs in 1 until dur) {
                seekTo(startMs.toInt())
            }
            setOnCompletionListener {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    positionMs = _state.value.durationMs,
                    previewEndMs = null,
                )
                stopTicker()
            }
            start()
        }
        mediaPlayer = player
        _state.value = PlaybackState(
            loadedFilePath = filePath,
            isPlaying = true,
            positionMs = startMs.coerceAtLeast(0L),
            durationMs = player.duration.toLong().coerceAtLeast(0L),
            previewEndMs = endMs,
        )
        startTicker()
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) {
            mp.pause()
            stopTicker()
            _state.value = _state.value.copy(isPlaying = false, positionMs = mp.currentPosition.toLong())
        } else {
            mp.start()
            _state.value = _state.value.copy(isPlaying = true)
            startTicker()
        }
    }

    fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs)
        mp.seekTo(clamped.toInt())
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun stop() {
        releasePlayerOnly()
        _state.value = PlaybackState()
    }

    private fun startTicker() {
        stopTicker()
        tickerJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer ?: break
                if (mp.isPlaying) {
                    val pos = mp.currentPosition.toLong()
                    val endLimit = _state.value.previewEndMs
                    if (endLimit != null && pos >= endLimit) {
                        mp.pause()
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            positionMs = endLimit,
                            previewEndMs = null,
                        )
                        break
                    }
                    _state.value = _state.value.copy(positionMs = pos)
                }
                delay(120L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun releasePlayerOnly() {
        stopTicker()
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }
}
