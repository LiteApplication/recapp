package cz.recapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class WaveBar(val height: Dp, val color: Color)

/** A row of rounded vertical bars, evenly spread over the available width. */
@Composable
fun Waveform(bars: List<WaveBar>, barWidth: Dp, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        bars.forEach { bar ->
            // Each bar glides to its new height, so the live levels flow instead of jumping
            val height by animateDpAsState(bar.height, tween(durationMillis = 120, easing = LinearOutSlowInEasing), label = "barHeight")
            val color by animateColorAsState(bar.color, tween(durationMillis = 200), label = "barColor")
            Box(
                Modifier
                    .width(barWidth)
                    .height(height)
                    .background(color, RoundedCornerShape(2.dp))
            )
        }
    }
}

/** The big bars of the Record screen: flat and grey when idle, the real microphone levels (newest on the right) in red while recording. */
@Composable
fun LiveWaveform(isRecording: Boolean, levels: List<Float>, modifier: Modifier = Modifier, count: Int = 31) {
    val color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val shown = if (isRecording) List(count) { i -> levels.getOrNull(levels.size - count + i) ?: 0f } else List(count) { 0f }
    val bars = shown.map { WaveBar((6 + it * 54).dp, color) }
    Waveform(bars, barWidth = 4.dp, modifier = modifier)
}

/** The small bars of a note card: the first one is the playhead. */
@Composable
fun NoteWaveform(modifier: Modifier = Modifier, count: Int = 34) {
    //TODO: Not implemented yet - the bars are fake, they should be the real waveform of the audio and the playhead should move
    val playhead = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val bars = List(count) { i ->
        if (i == 0) {
            WaveBar(32.dp, playhead)
        } else {
            val a = abs(sin(i * 0.62)) * abs(cos(i * 0.23 + 0.4))
            WaveBar((6 + a * 24).dp, inactive)
        }
    }
    Waveform(bars, barWidth = 3.dp, modifier = modifier.height(32.dp))
}
