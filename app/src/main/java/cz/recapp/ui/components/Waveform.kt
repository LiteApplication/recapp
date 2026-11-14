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
import android.content.Context
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import cz.recapp.R
import cz.recapp.data.AudioDecoder
import cz.recapp.data.AudioSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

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

private val peaksCache = java.util.concurrent.ConcurrentHashMap<String, List<Float>>()

/** Loudness (0..1) of [count] equal slices of the audio: from memory, else from the disk cache, else decoded (once). Blocking, call off the main thread. */
private fun computePeaks(context: Context, audioPath: String, count: Int): List<Float> {
    val key = "$audioPath#$count"
    peaksCache[key]?.let { return it }
    val cacheFile = File(File(context.cacheDir, "waveforms").apply { mkdirs() }, "${audioPath.hashCode()}_${File(audioPath).lastModified()}_$count.txt")
    val cached = if (cacheFile.exists()) cacheFile.readText().split(',').mapNotNull { it.toFloatOrNull() } else emptyList()
    val peaks = if (cached.size == count) cached else {
        val pcm = File.createTempFile("waveform", ".pcm", context.cacheDir)
        try {
            val source = if (audioPath.isBlank()) AudioSource.Resource(R.raw.test_note) else AudioSource.Path(audioPath)
            val total = AudioDecoder.decodeToPcm16(context, source, pcm)
            val sums = FloatArray(count)
            val sizes = IntArray(count)
            var n = 0L
            val buffer = ByteBuffer.allocate(1 shl 16).order(ByteOrder.LITTLE_ENDIAN)
            pcm.inputStream().buffered().use { input ->
                while (true) {
                    val read = input.read(buffer.array())
                    if (read <= 0) break
                    buffer.position(0).limit(read - read % 2)
                    while (buffer.hasRemaining()) {
                        val v = abs(buffer.getShort() / 32768f)
                        val bar = (n * count / total.coerceAtLeast(1)).toInt().coerceIn(0, count - 1)
                        sums[bar] += v * v
                        sizes[bar]++
                        n++
                    }
                    buffer.clear()
                }
            }
            val rms = List(count) { if (sizes[it] == 0) 0f else sqrt(sums[it] / sizes[it]) }
            val max = rms.maxOrNull()?.takeIf { it > 0f } ?: 1f
            rms.map { it / max }.also { cacheFile.writeText(it.joinToString(",")) }
        } finally {
            pcm.delete()
        }
    }
    peaksCache[key] = peaks
    return peaks
}

/** The small bars of a note card: the real loudness of the note's audio, the bars up to [progress] (0..1, the player position) are the played ones. */
@Composable
fun NoteWaveform(audioPath: String, modifier: Modifier = Modifier, progress: Float = 0f, count: Int = 34) {
    val context = LocalContext.current.applicationContext
    val peaks by produceState<List<Float>?>(peaksCache["$audioPath#$count"], audioPath, count) {
        value = withContext(Dispatchers.Default) { runCatching { computePeaks(context, audioPath, count) }.getOrNull() }
    }
    val playhead = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val position = (progress.coerceIn(0f, 1f) * count).toInt().coerceAtMost(count - 1)
    val bars = List(count) { i ->
        WaveBar((6 + (peaks?.getOrNull(i) ?: 0f) * 26).dp, if (i <= position) playhead else inactive)
    }
    Waveform(bars, barWidth = 3.dp, modifier = modifier.height(32.dp))
}
