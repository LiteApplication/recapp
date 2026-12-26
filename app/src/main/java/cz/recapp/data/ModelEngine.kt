package cz.recapp.data

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import cz.recapp.TAG
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** AUTO tries the fastest backend that loads (TPU = Google Tensor, then GPU, then CPU). */
enum class BackendChoice(val label: String) { AUTO("Auto"), CPU("CPU"), GPU("GPU"), TPU("TPU"), NPU("NPU") }

/**
 * Owns the single loaded LiteRT-LM [Engine]. The model is ~2.6 GB in memory so there must only ever
 * be one, shared by the transcription and the debug screen. Close it when nothing needs it.
 *
 * Measured on a Pixel 9 (Tensor G4): GPU ~0.85 s to first text, CPU ~4.8 s. NPU is left out of AUTO as it
 * runs like the CPU (no vendor libs bundled) and TPU isn't recognized by litertlm 0.18.0 yet. The audio
 * encoder of the Gemma models only allows the CPU.
 */
class ModelEngine(private val context: Context, private val downloader: ModelDownloader) {
    private var engine: Engine? = null
    private var loadedModel: LocalModel? = null

    private val _active = MutableStateFlow("")

    /** What the loaded engine runs on, e.g. "GPU (text), CPU (audio)", empty while nothing is loaded. */
    val active: StateFlow<String> = _active.asStateFlow()

    val isLoaded get() = engine != null

    /** The model picked in the settings if it's downloaded, otherwise any downloaded one. */
    fun readyModel(): LocalModel? {
        val states = downloader.states.value
        val selected = selectedModel(context)
        return if (states[selected] == ModelState.Ready) selected
        else LocalModel.entries.firstOrNull { states[it] == ModelState.Ready && it.fitsDevice(context) }
    }

    /** Loads the engine on first use (slow, call off the main thread) and returns it. */
    @Synchronized
    fun get(
        text: List<BackendChoice> = AUTO_TEXT,
        audio: List<BackendChoice> = AUTO_AUDIO,
    ): Engine {
        val model = readyModel() ?: error("No model downloaded")
        engine?.let { if (loadedModel == model) return it }
        close()

        val file = File(context.filesDir, "models/${model.fileName}")
        val failures = mutableListOf<String>()
        // Checked after close(), so the memory of the previous model counts as free
        val safe = backendsThatDidNotCrash(context, model, text)
        if (safe.isEmpty()) throw CrashedBeforeException()
        val fitting = model.backendsThatFit(context, safe)
        if (fitting.isEmpty()) throw LowMemoryException()
        for (t in fitting) for (a in audio) {
            val candidate = Engine(
                EngineConfig(
                    modelPath = file.absolutePath,
                    backend = t.toBackend(),
                    audioBackend = a.toBackend(),
                    cacheDir = context.cacheDir.absolutePath,
                )
            )
            val start = SystemClock.elapsedRealtime()
            try {
                guardedLoad(context, model, t) { candidate.initialize() }
            } catch (e: Throwable) {
                Log.w(TAG, "Backend ${t.label}/${a.label} failed: ${e.message}")
                failures += "${t.label}/${a.label}: ${e.message}"
                runCatching { candidate.close() }
                continue
            }
            Log.i(TAG, "Loaded ${model.title} on ${t.label}/${a.label} in ${SystemClock.elapsedRealtime() - start} ms")
            engine = candidate
            loadedModel = model
            _active.value = "${t.label} (text), ${a.label} (audio)"
            return candidate
        }
        error("No backend could load the model. " + failures.joinToString("; "))
    }

    @Synchronized
    fun close() {
        runCatching { engine?.close() }
        engine = null
        loadedModel = null
        _active.value = ""
    }

    private fun BackendChoice.toBackend(): Backend = when (this) {
        BackendChoice.GPU -> Backend.GPU()
        BackendChoice.TPU -> Backend.GOOGLE_TENSOR()
        BackendChoice.NPU -> Backend.NPU(context.applicationInfo.nativeLibraryDir)
        else -> Backend.CPU()
    }

    companion object {
        val AUTO_TEXT = listOf(BackendChoice.TPU, BackendChoice.GPU, BackendChoice.CPU)
        val AUTO_AUDIO = listOf(BackendChoice.CPU)
    }
}
