package cz.recapp.data

import android.content.Context
import android.util.Log
import cz.recapp.R
import cz.recapp.TAG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Saved as the transcript of a recording where no speech was heard, the notes show it grayed out. */
const val NO_SPEECH = "(No speech detected)"

sealed interface TranscriptionState {
    /** [total] is 0 until the audio has been decoded and split. */
    data class Running(val done: Int = 0, val total: Int = 0) : TranscriptionState
    data class Failed(val reason: String) : TranscriptionState
}

/**
 * Transcribes notes one at a time (there's a single model in memory) and saves the text in the [RecordingStore].
 * Both the bolt in the notes list and the background work ([TranscriptionWorker]) come through here.
 *
 * Every chunk of audio is saved as soon as it's done, so a run that gets stopped (the charger was unplugged,
 * Android ended the job) resumes at the next chunk. That makes the model loading the only cost of a restart,
 * and it takes about 2 s on the GPU.
 */
class TranscriptionManager(
    private val context: Context,
    private val store: RecordingStore,
    private val engines: ModelEngine,
    private val semantic: cz.recapp.search.SemanticSearch? = null,
) {
    private val transcriber = Transcriber(context, engines)
    private val summarizer = Summarizer(engines)
    private val gate = Mutex()

    private val _states = MutableStateFlow<Map<Long, TranscriptionState>>(emptyMap())
    val states: StateFlow<Map<Long, TranscriptionState>> = _states.asStateFlow()

    /**
     * The bolt. Hands the note to an expedited [TranscriptionWorker], so that Android treats the run as a foreground
     * service and keeps the process alive, and shows it as running right away.
     * An empty [audioPath] is the temporary test note of the demo notes.
     */
    fun transcribeNow(noteId: Long, audioPath: String, recordedAt: Long) {
        if (_states.value[noteId] is TranscriptionState.Running) return
        set(noteId, TranscriptionState.Running())
        TranscriptionWorker.enqueueNote(context, noteId, audioPath, recordedAt)
    }

    /** Transcribes one note, called by the [TranscriptionWorker] of the bolt. */
    suspend fun transcribeOne(noteId: Long, audioPath: String, recordedAt: Long) {
        try {
            gate.withLock {
                set(noteId, TranscriptionState.Running())
                process(noteId, audioPath, recordedAt)
            }
        } finally {
            releaseModelWhenIdle()
        }
    }

    /**
     * Transcribes every note that is still waiting, oldest first, with the model loaded once for all of them.
     * [onNote] gets (number of this note, total) before each note. Returns when nothing is left or the caller is cancelled.
     */
    suspend fun transcribePending(onNote: suspend (Int, Int) -> Unit = { _, _ -> }) {
        if (engines.readyModel() == null) return
        try {
            val attempted = mutableSetOf<Long>()
            while (true) {
                // Looked up again every round so recordings made meanwhile are taken along
                val next = store.pendingNotes().firstOrNull { it.id !in attempted } ?: break
                attempted += next.id
                onNote(attempted.size, attempted.size + store.pendingNotes().count { it.id !in attempted })
                gate.withLock {
                    set(next.id, TranscriptionState.Running())
                    process(next.id, next.audioPath, next.createdAt)
                }
            }
        } finally {
            releaseModelWhenIdle()
        }
    }

    private suspend fun process(noteId: Long, audioPath: String, recordedAt: Long) {
        if (noteId in store.transcripts.value) { // done by the other path while this one waited
            _states.update { it - noteId }
            return
        }
        try {
            if (engines.readyModel() == null) {
                set(noteId, TranscriptionState.Failed("Download a model in Settings first"))
                return
            }
            val source = if (audioPath.isBlank()) AudioSource.Resource(R.raw.test_note) else AudioSource.Path(audioPath)
            // The passes of the summarizer count as steps after the chunks
            var chunks = 0
            val text = transcriber.transcribe(
                source,
                cached = { store.loadChunk(noteId, it) },
                onChunk = { i, piece -> store.saveChunk(noteId, i, piece) },
            ) { done, total ->
                chunks = total
                set(noteId, TranscriptionState.Running(done, total + Summarizer.STEPS))
            }
            var analysis: NoteAnalysis? = null
            if (text.isNotBlank()) {
                try {
                    analysis = summarizer.analyse(text, recordedAt, context.getSharedPreferences("recapp", 0).getBoolean("smart_dates", false)) { step ->
                        set(noteId, TranscriptionState.Running(chunks + step, chunks + Summarizer.STEPS))
                    }
                    store.saveAnalysis(noteId, analysis)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.e(TAG, "Analysis of $noteId failed, keeping the transcript", e) // the transcript is still worth having
                }
            }
            store.saveTranscript(noteId, text.ifBlank { NO_SPEECH })
            store.clearChunks(noteId)
            if (text.isNotBlank()) {
                TranscriptionNotifications.notifyDone(context, noteId, store.titles.value[noteId] ?: analysis?.title ?: "Voice memo")
                try {
                    semantic?.indexNote(noteId, store.titles.value[noteId] ?: analysis?.title, analysis?.let { it.abstract ?: it.brief }, text)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.e(TAG, "Indexing $noteId for the search failed, the note is still saved", e) // found by plain search anyway
                }
            }
            _states.update { it - noteId }
        } catch (e: CancellationException) {
            _states.update { it - noteId } // the saved chunks are kept, the next run continues from them
            throw e
        } catch (e: ModelLoadException) {
            Log.w(TAG, "Not loading the model for $noteId: ${e.message}")
            set(noteId, TranscriptionState.Failed(e.message!!))
            throw e // the other notes can't run either
        } catch (e: Throwable) {
            Log.e(TAG, "Transcription of $noteId failed", e)
            set(noteId, TranscriptionState.Failed("Transcription failed, try again"))
        }
    }

    /** Frees the ~2.6 GB model once nothing is running or waiting for it. */
    private fun releaseModelWhenIdle() {
        if (_states.value.none { it.value is TranscriptionState.Running }) engines.close()
    }

    private fun set(id: Long, state: TranscriptionState) = _states.update { it + (id to state) }
}
