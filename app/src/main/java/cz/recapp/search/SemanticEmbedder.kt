package cz.recapp.search

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import java.io.File
import kotlin.math.sqrt

/** The files of EmbeddingGemma (300M, 512 tokens) the semantic search needs, in the same folder as the chat models. */
object SemanticModel {
    const val MODEL_FILE = "embeddinggemma-300M_seq512_mixed-precision.tflite"
    const val TOKENIZER_FILE = "sentencepiece.model"
    const val MAX_TOKENS = 512
    const val DIMENSION = 768

    fun dir(context: Context) = File(context.filesDir, "models")
    /** Half of the cores of the device (4 of 8 was the fastest on the test phone, more threads did not help), at least one. */
    fun defaultThreads() = maxOf(1, Runtime.getRuntime().availableProcessors() / 2)

    /** The "Smart search" switch in Settings, on unless the user turned it off. */
    fun isEnabled(context: Context) = context.getSharedPreferences("recapp", 0).getBoolean("smart_search", true)

    fun isInstalled(context: Context) = File(dir(context), MODEL_FILE).exists() && File(dir(context), TOKENIZER_FILE).exists()
}

/**
 * Turns text into 768 numbers (unit length, so the dot product of two vectors is their cosine similarity) with
 * EmbeddingGemma. Loading takes a moment, call [load] off the main thread. One text at a time.
 */
class SemanticEmbedder(private val context: Context, private val accelerator: Accelerator = Accelerator.CPU, private val threads: Int = SemanticModel.defaultThreads()) : AutoCloseable {
    private var model: CompiledModel? = null
    private var tokenizer: GemmaTokenizer? = null

    @get:Synchronized
    val isLoaded get() = model != null

    @Synchronized
    fun load() {
        if (model != null) return
        val dir = SemanticModel.dir(context)
        val tokens = GemmaTokenizer(File(dir, SemanticModel.TOKENIZER_FILE).readBytes())
        model = CompiledModel.create(File(dir, SemanticModel.MODEL_FILE).absolutePath, CompiledModel.Options(accelerator).apply { cpuOptions = CompiledModel.CpuOptions(threads, null, null) })
        tokenizer = tokens
    }

    /** A note (or a part of one) to be found; the title helps the model when there is one. */
    fun embedDocument(text: String, title: String? = null): FloatArray =
        embed("title: ${title?.takeIf { it.isNotBlank() } ?: "none"} | text: $text")

    fun embedQuery(query: String): FloatArray = embed("task: search result | query: $query")

    @Synchronized
    private fun embed(text: String): FloatArray {
        load()
        val model = model!!
        val ids = tokenizer!!.encodeForModel(text, SemanticModel.MAX_TOKENS)
        val inputs = model.createInputBuffers()
        val outputs = model.createOutputBuffers()
        try {
            inputs[0].writeInt(ids)
            model.run(inputs, outputs)
            val vector = outputs[0].readFloat()
            var norm = 0.0
            for (x in vector) norm += x * x
            val scale = if (norm > 0) (1.0 / sqrt(norm)).toFloat() else 1f
            return FloatArray(vector.size) { vector[it] * scale }
        } finally {
            inputs.forEach { it.close() }
            outputs.forEach { it.close() }
        }
    }

    @Synchronized
    override fun close() {
        model?.close()
        model = null
        tokenizer = null
    }
}
