package cz.recapp.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import cz.recapp.TAG
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.log10
import kotlin.time.Duration.Companion.milliseconds

/** [levels] are the latest microphone levels (0..1), oldest first, for the live waveform. */
data class RecordingState(
    val isRecording: Boolean = false,
    val seconds: Int = 0,
    val levels: List<Float> = emptyList(),
)

const val LEVEL_COUNT = 31 // bars of the live waveform
private const val LEVEL_INTERVAL_MS = 80L

/**
 * This class is what owns the [MediaRecorder] throughout the app, that way it's not tied to a
 * single screen. It also provides the UI model with the data that can berendered
 */
class RecordingController(
    private val context: Context,
    private val store: RecordingStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var partFile: File? = null
    private var startedAt = 0L
    private var timerJob: Job? = null

    /** @return true if a recording is running after the call. */
    @Synchronized
    fun start(): Boolean {
        if (recorder != null) return true
        if (!store.hasEnoughSpace()) {
            Log.e(TAG, "Not enough free storage to record")
            return false // throw later maybe ??
        }
        val file = store.newPartFile(System.currentTimeMillis())
        val r = newRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            // Ogg/Opus is a streamable container so if the app dies mid-recording the file is still playable up to that point.
            // Android 8/9 can't record Opus: AAC in ADTS is streamable too. The file keeps the .ogg name, it never leaves
            // the app and the players/decoders read the format from the content, not the name.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                r.setOutputFormat(MediaRecorder.OutputFormat.OGG)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
            } else {
                r.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            }
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000) // speech; also what transcription models expect
            r.setAudioEncodingBitRate(32_000)
            r.setOutputFile(file)
            r.setOnErrorListener { _, what, extra ->
                Log.e(TAG, "MediaRecorder error what=$what extra=$extra")
                stop()
            }
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED ||
                    what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED
                ) stop()
            }
            r.prepare()
            r.start()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording", e)
            runCatching { r.release() }
            file.delete()
            return false
        }
        recorder = r
        partFile = file
        startedAt = SystemClock.elapsedRealtime()
        _state.value = RecordingState(isRecording = true, seconds = 0)
        timerJob = scope.launch {
            while (true) {
                delay(LEVEL_INTERVAL_MS.milliseconds)
                val s = ((SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()
                val level = readLevel(r)
                _state.value = _state.value.copy(seconds = s, levels = (_state.value.levels + level).takeLast(LEVEL_COUNT))
            }
        }
        return true
    }

    /** Stops and saves the current recording. Safe to call when idle. */
    @Synchronized
    fun stop() {
        val r = recorder ?: return
        val file = partFile
        recorder = null
        partFile = null
        timerJob?.cancel()
        try {
            r.stop()
        } catch (e: RuntimeException) {
            // Thrown when no valid audio was captured; finalize() drops empty files.
            Log.w(TAG, "MediaRecorder.stop() failed", e)
        } finally {
            runCatching { r.release() }
        }
        file?.let { store.finalize(it) }
        _state.value = RecordingState()
    }

    /** Loudness since the last call as 0..1, on a dB scale so that quiet speech is still visible. */
    private fun readLevel(r: MediaRecorder): Float {
        val amplitude = runCatching { r.maxAmplitude }.getOrDefault(0)
        if (amplitude <= 0) return 0f
        val db = 20 * log10(amplitude / 32767.0)
        return ((db + 50) / 50).coerceIn(0.0, 1.0).toFloat()
    }

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
}