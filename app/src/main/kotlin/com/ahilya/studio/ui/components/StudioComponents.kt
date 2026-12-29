package com.ahilya.studio.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ahilya.studio.audioeditor.PlaybackState
import com.ahilya.studio.core.util.DurationEstimator
import com.ahilya.studio.ui.theme.AhilyaColors

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardMod = if (onClick != null) {
        modifier.fillMaxWidth().clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }
    Card(
        modifier = cardMod,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = AhilyaColors.NavyCard),
        border = BorderStroke(1.dp, AhilyaColors.NavyCardBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun GradientActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(50.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = AhilyaColors.NavyCardBorder.copy(alpha = 0.4f),
        ),
        shape = RoundedCornerShape(14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(
                    brush = if (enabled) AhilyaColors.StudioGradient
                    else Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF334155))),
                    shape = RoundedCornerShape(14.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                if (icon != null) {
                    icon()
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun AudioWaveformView(
    peaks: List<Float>,
    progressFraction: Float,
    modifier: Modifier = Modifier,
    selectionStartFraction: Float? = null,
    selectionEndFraction: Float? = null,
    onSeekFraction: ((Float) -> Unit)? = null,
) {
    val safePeaks = if (peaks.isEmpty()) List(48) { 0.12f } else peaks
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        label = "waveform_progress",
    )

    val interactiveMod = if (onSeekFraction != null) {
        modifier.pointerInput(safePeaks.size) {
            detectTapGestures { offset ->
                if (size.width > 0) {
                    onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
        }
    } else modifier

    Canvas(
        modifier = interactiveMod
            .fillMaxWidth()
            .height(84.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0E1529))
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        val count = safePeaks.size
        val barSlot = size.width / count.toFloat()
        val barWidth = (barSlot * 0.62f).coerceAtLeast(2f)

        if (selectionStartFraction != null && selectionEndFraction != null) {
            val left = (selectionStartFraction.coerceIn(0f, 1f) * size.width)
            val right = (selectionEndFraction.coerceIn(0f, 1f) * size.width)
            if (right > left) {
                drawRect(
                    color = AhilyaColors.CyanHighlight.copy(alpha = 0.14f),
                    topLeft = Offset(left, 0f),
                    size = Size(right - left, size.height),
                )
            }
        }

        for (i in 0 until count) {
            val frac = i.toFloat() / count.toFloat()
            val amp = safePeaks[i].coerceIn(0.06f, 1.0f)
            val barHeight = amp * size.height
            val top = (size.height - barHeight) / 2f
            val x = i * barSlot + (barSlot - barWidth) / 2f
            val barColor = if (frac <= animatedProgress) {
                AhilyaColors.CyanHighlight
            } else {
                AhilyaColors.PurplePrimary.copy(alpha = 0.45f)
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
fun StudioAudioPlayerBar(
    playbackState: PlaybackState,
    waveformPeaks: List<Float>,
    targetFilePath: String?,
    onPlayFile: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isThisLoaded = targetFilePath != null && playbackState.loadedFilePath == targetFilePath
    val duration = if (isThisLoaded) playbackState.durationMs else 0L
    val position = if (isThisLoaded) playbackState.positionMs else 0L
    val fraction = if (duration > 0L) position.toFloat() / duration.toFloat() else 0f

    StudioCard(modifier = modifier) {
        AudioWaveformView(
            peaks = waveformPeaks,
            progressFraction = fraction,
            onSeekFraction = { f ->
                if (isThisLoaded && duration > 0L) {
                    onSeekMs((f * duration).toLong())
                }
            },
        )
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = {
                    if (isThisLoaded) {
                        onTogglePlayPause()
                    } else if (targetFilePath != null) {
                        onPlayFile(targetFilePath)
                    }
                },
                enabled = targetFilePath != null,
                modifier = Modifier
                    .size(44.dp)
                    .background(AhilyaColors.StudioGradient, CircleShape),
            ) {
                Icon(
                    imageVector = if (isThisLoaded && playbackState.isPlaying) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = "Play or Pause",
                    tint = Color.White,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = fraction,
                    onValueChange = { f ->
                        if (isThisLoaded && duration > 0L) {
                            onSeekMs((f * duration).toLong())
                        }
                    },
                    enabled = isThisLoaded && duration > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = AhilyaColors.CyanHighlight,
                        activeTrackColor = AhilyaColors.PurplePrimary,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = DurationEstimator.formatMillis(position),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = DurationEstimator.formatMillis(duration),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
