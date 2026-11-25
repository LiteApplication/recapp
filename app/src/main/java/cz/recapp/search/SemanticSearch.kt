package cz.recapp.search

import android.content.Context
import android.util.Log
import cz.recapp.TAG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * The semantic search of the notes: [indexNote] is called when a note was transcribed, the search bar calls [open] when
 * it appears (loading takes a moment, [ready] turns true when searches can use the embeddings) and [close] when it goes away.
 */
class SemanticSearch(private val context: Context, private val transcribed: () -> Set<Long>) {
    private val embedder = SemanticEmbedder(context)
    private val index = NoteIndex(File(context.filesDir, "embeddings"))
    private val indexing = AtomicInteger(0)
    @Volatile private var searchOpen = false

    private val _ready = MutableStateFlow(false)
    /** True while the search bar is open and the model and the vectors are loaded. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /** Loads the model and the vectors; does nothing (and [ready] stays false) while the model files are not on the device. */
    suspend fun open() = withContext(Dispatchers.Default) {
        searchOpen = true
        if (!SemanticModel.isInstalled(context)) return@withContext
        try {
            index.prune(transcribed())
            embedder.load()
            if (searchOpen) _ready.value = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Semantic search is not available", e)
        }
    }

    fun close() {
        searchOpen = false
        _ready.value = false
        if (indexing.get() == 0) embedder.close()
    }

    /** The notes closest in meaning to [query], best first. */
    suspend fun search(query: String, limit: Int = 30): List<SearchHit> = withContext(Dispatchers.Default) {
        index.search(embedder.embedQuery(query), limit)
    }

    /** Embeds a transcribed note (slow, call off the main thread). Does nothing while the model is not on the device. */
    fun indexNote(noteId: Long, title: String?, summary: String?, transcript: String) {
        if (!SemanticModel.isInstalled(context)) return
        indexing.incrementAndGet()
        try {
            val vectors = Chunker.forNote(summary, transcript).map { embedder.embedDocument(it, title) }
            if (vectors.isNotEmpty()) index.write(noteId, vectors)
        } finally {
            if (indexing.decrementAndGet() == 0 && !searchOpen) embedder.close()
        }
    }

    fun remove(noteIds: Collection<Long>) = index.remove(noteIds)
}
