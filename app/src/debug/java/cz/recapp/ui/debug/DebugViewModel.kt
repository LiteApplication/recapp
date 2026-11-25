package cz.recapp.ui.debug

import android.annotation.SuppressLint
import android.app.Application
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import cz.recapp.RecappApp
import cz.recapp.TAG
import cz.recapp.data.AudioDecoder
import cz.recapp.data.AudioSource
import cz.recapp.data.BackendChoice
import cz.recapp.data.ModelEngine
import cz.recapp.data.SAMPLE_RATE
import cz.recapp.data.TranscriptionState
import cz.recapp.data.TRANSCRIBE_PROMPT
import cz.recapp.data.wavBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** How the recorded audio is handed to LiteRT-LM, the docs don't say which one is expected. */
enum class AudioInput(val label: String) {
    WAV_BYTES("WAV bytes"),
    FLOAT_BYTES("Raw float32 bytes"),
    WAV_FILE("WAV file path"),
}

data class DebugState(
    val backend: BackendChoice = BackendChoice.AUTO,
    val audioBackend: BackendChoice = BackendChoice.AUTO,
    /** What the loaded engine actually runs on, empty while no model is loaded. */
    val activeBackend: String = "",
    val modelStatus: String = "",
    /** A note is being transcribed right now. */
    val transcribing: Boolean = false,
    val recording: Boolean = false,
    val recordedSeconds: Float = 0f,
    val hasAudio: Boolean = false,
    val audioInput: AudioInput = AudioInput.WAV_BYTES,
    val busy: Boolean = false,
    val output: String = "",
    val stats: String = "",
)

const val MAX_SECONDS = 30

class DebugViewModel(app: Application) : AndroidViewModel(app) {
    private val engines = (app as RecappApp).engines
    private val _state = MutableStateFlow(DebugState(modelStatus = describeModel()))
    val state: StateFlow<DebugState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            (app as RecappApp).transcriptions.states.collect { states ->
                _state.update { it.copy(transcribing = states.values.any { s -> s is TranscriptionState.Running }) }
            }
        }
        viewModelScope.launch {
            engines.active.collect { active ->
                _state.update { it.copy(activeBackend = active, modelStatus = describeModel()) }
            }
        }
    }

    private var recordJob: Job? = null
    private var samples: FloatArray = FloatArray(0)

    private fun describeModel(): String {
        val model = engines.readyModel() ?: return "No model downloaded, get one in the settings first"
        return if (engines.isLoaded) "${model.title} loaded" else "${model.title} (not loaded)"
    }

    /** Removes all the transcripts and abstracts so the notes can be transcribed again. */
    fun undoTranscriptions() {
        viewModelScope.launch(Dispatchers.IO) { (getApplication<Application>() as RecappApp).store.clearTranscripts() }
    }

    /** Loads EmbeddingGemma from the models folder (pushed with adb) and prints the timing and some similarities, on the GPU and the CPU. */
    fun testEmbeddings() {
        _state.update { it.copy(busy = true, output = "Loading embedding model...") }
        viewModelScope.launch(Dispatchers.Default) {
            val report = StringBuilder()
            for (threads in listOf(cz.recapp.search.SemanticModel.defaultThreads())) {
                val acc = com.google.ai.edge.litert.Accelerator.CPU
                try {
                    val embedder = cz.recapp.search.SemanticEmbedder(getApplication<Application>(), acc, threads)
                    val t0 = android.os.SystemClock.elapsedRealtime()
                    embedder.load()
                    val loadMs = android.os.SystemClock.elapsedRealtime() - t0
                    fun dot(a: FloatArray, b: FloatArray) = a.indices.sumOf { (a[it] * b[it]).toDouble() }
                    val q = embedder.embedQuery("money for the renovation")
                    val docs = listOf("The notary moved the signing to the 14th at 10:00.", "We need to agree on a budget for the kitchen works.", "Buy milk, eggs and bread on the way home.")
                    val t1 = android.os.SystemClock.elapsedRealtime()
                    val scores = docs.map { dot(q, embedder.embedDocument(it)) }
                    val ms = android.os.SystemClock.elapsedRealtime() - t1
                    embedder.close()
                    report.append("$threads threads: dim=${q.size} load=${loadMs} ms, 3 docs=${ms} ms, scores " + scores.joinToString { "%.3f".format(it) } + "\n")
                } catch (e: Throwable) {
                    Log.e(TAG, "Embedding test failed on $acc", e)
                    report.append("$threads threads failed: ${e::class.simpleName}: ${e.message}\n")
                }
            }
            _state.update { it.copy(busy = false, output = report.toString()) }
        }
    }

    fun setAudioInput(input: AudioInput) = _state.update { it.copy(audioInput = input) }

    // A different backend needs a fresh engine, so the loaded one is dropped.
    fun setBackend(choice: BackendChoice) {
        _state.update { it.copy(backend = choice) }
        unloadModel()
    }

    fun setAudioBackend(choice: BackendChoice) {
        _state.update { it.copy(audioBackend = choice) }
        unloadModel()
    }

    @SuppressLint("MissingPermission") // the screen asks for RECORD_AUDIO before calling this
    fun startRecording() {
        if (recordJob != null) return
        _state.update { it.copy(recording = true, recordedSeconds = 0f, hasAudio = false) }
        recordJob = viewModelScope.launch(Dispatchers.IO) {
            val max = SAMPLE_RATE * MAX_SECONDS
            val buffer = FloatArray(max)
            var count = 0
            val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT)
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_FLOAT, maxOf(minBuffer, SAMPLE_RATE * 4),
            )
            try {
                rec.startRecording()
                while (isActive && count < max) {
                    val n = rec.read(buffer, count, minOf(4096, max - count), AudioRecord.READ_BLOCKING)
                    if (n <= 0) break
                    count += n
                    _state.update { it.copy(recordedSeconds = count / SAMPLE_RATE.toFloat()) }
                }
            } finally {
                runCatching { rec.stop() }
                rec.release()
                samples = buffer.copyOf(count)
                _state.update { it.copy(recording = false, hasAudio = count > 0, recordedSeconds = count / SAMPLE_RATE.toFloat()) }
                recordJob = null
            }
        }
    }

    /** Loads the app's bundled test note (R.raw.test_note) in place of a recording. */
    fun loadTestAudio() {
        if (_state.value.busy || _state.value.recording) return
        viewModelScope.launch(Dispatchers.Default) {
            val pcm = File.createTempFile("test", ".pcm", getApplication<Application>().cacheDir)
            try {
                val count = AudioDecoder.decodeToPcm16(getApplication(), AudioSource.Resource(cz.recapp.R.raw.test_note), pcm)
                val shorts = ByteBuffer.wrap(pcm.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                samples = FloatArray(minOf(count.toInt(), SAMPLE_RATE * MAX_SECONDS)) { shorts.get() / 32768f }
            } finally {
                pcm.delete()
            }
            _state.update { it.copy(hasAudio = true, recordedSeconds = samples.size / SAMPLE_RATE.toFloat()) }
        }
    }

    fun stopRecording() {
        recordJob?.cancel()
    }

    /** Sends the recording with the recommended transcription prompt. */
    fun transcribe() = run("Transcribe", audio = true, prompt = TRANSCRIBE_PROMPT)

    fun prompt(text: String, withAudio: Boolean) = run("Prompt", audio = withAudio && samples.isNotEmpty(), prompt = text)

    fun unloadModel() {
        viewModelScope.launch(Dispatchers.Default) {
            engines.close()
        }
    }

    private fun run(label: String, audio: Boolean, prompt: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, output = "", stats = "") }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.Default) { generate(audio, prompt) }
                _state.update { it.copy(output = result.first, stats = "$label: ${result.second}") }
            } catch (e: Throwable) {
                Log.e(TAG, "Debug $label failed", e)
                _state.update { it.copy(output = "", stats = "$label failed: ${e.javaClass.simpleName}: ${e.message}") }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun generate(audio: Boolean, prompt: String): Pair<String, String> {
        val s = _state.value
        val wasLoaded = engines.isLoaded
        val loadStart = SystemClock.elapsedRealtime()
        val engine = engines.get(
            text = if (s.backend == BackendChoice.AUTO) ModelEngine.AUTO_TEXT else listOf(s.backend),
            audio = if (s.audioBackend == BackendChoice.AUTO) ModelEngine.AUTO_AUDIO else listOf(s.audioBackend),
        )
        val loadMs = if (wasLoaded) 0 else SystemClock.elapsedRealtime() - loadStart
        val parts = mutableListOf<Content>()
        if (audio) parts += audioContent(_state.value.audioInput)
        parts += Content.Text(prompt)

        val start = SystemClock.elapsedRealtime()
        var firstMs = -1L
        val out = StringBuilder()
        engine.createConversation().use { conversation ->
            conversation.sendMessageAsync(Contents.of(parts)).collect { message ->
                val piece = message.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                if (piece.isNotEmpty() && firstMs < 0) firstMs = SystemClock.elapsedRealtime() - start
                out.append(piece)
            }
        }
        val total = SystemClock.elapsedRealtime() - start
        val stats = buildString {
            if (loadMs > 0) append("model loaded in ${loadMs / 1000.0}s, ")
            append("first text after ${if (firstMs < 0) "-" else "${firstMs} ms"}, total ${total / 1000.0}s, ${out.length} chars")
            if (audio) append(", ${"%.1f".format(samples.size / SAMPLE_RATE.toFloat())}s of audio as ${_state.value.audioInput.label}")
        }
        return out.toString().trim() to stats
    }

    private fun audioContent(input: AudioInput): Content = when (input) {
        AudioInput.WAV_BYTES -> Content.AudioBytes(wav(samples))
        AudioInput.FLOAT_BYTES -> Content.AudioBytes(
            ByteBuffer.allocate(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { samples.forEach { putFloat(it) } }.array()
        )
        AudioInput.WAV_FILE -> {
            val f = File(getApplication<Application>().cacheDir, "debug.wav")
            f.writeBytes(wav(samples))
            Content.AudioFile(f.absolutePath)
        }
    }

    private fun wav(pcm: FloatArray): ByteArray =
        wavBytes(ShortArray(pcm.size) { (pcm[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() })

    override fun onCleared() {
        recordJob?.cancel()
    }
}
