package cz.recapp.data

import android.content.Context
import android.util.Log
import cz.recapp.R
import cz.recapp.TAG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface TranscriptionState {
    /** [total] is 0 until the audio has been decoded and split. */
    data class Running(val done: Int = 0, val total: Int = 0) : TranscriptionState
    data class Failed(val reason: String) : TranscriptionState
}

/**
 * Transcribes notes one at a time (there's a single model in memory) and saves the text in the [RecordingStore].
 * //TODO: Not implemented yet - runs in the app process only, so Android may stop it when the app is in the background (needs a foreground service or WorkManager)
 */
class TranscriptionManager(
    context: Context,
    private val store: RecordingStore,
    private val engines: ModelEngine,
) {
    private val transcriber = Transcriber(context, engines)
    private val summarizer = Summarizer(engines)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val gate = Mutex()

    private val _states = MutableStateFlow<Map<Long, TranscriptionState>>(emptyMap())
    val states: StateFlow<Map<Long, TranscriptionState>> = _states.asStateFlow()

    /** An empty [audioPath] is the temporary test note of the demo notes. */
    fun transcribeNow(noteId: Long, audioPath: String, recordedAt: Long) {
        if (_states.value[noteId] is TranscriptionState.Running) return
        set(noteId, TranscriptionState.Running())
        scope.launch {
            try {
                gate.withLock {
                    if (engines.readyModel() == null) {
                        set(noteId, TranscriptionState.Failed("Download a model in Settings first"))
                        return@withLock
                    }
                    val source = if (audioPath.isBlank()) AudioSource.Resource(R.raw.test_note) else AudioSource.Path(audioPath)
                    // The passes of the summarizer count as steps after the chunks
                    var chunks = 0
                    val text = transcriber.transcribe(source) { done, total ->
                        chunks = total
                        set(noteId, TranscriptionState.Running(done, total + Summarizer.STEPS))
                    }
                    if (text.isNotBlank()) {
                        try {
                            val analysis = summarizer.analyse(text, recordedAt) { step ->
                                set(noteId, TranscriptionState.Running(chunks + step, chunks + Summarizer.STEPS))
                            }
                            store.saveAnalysis(noteId, analysis)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            Log.e(TAG, "Analysis of $noteId failed, keeping the transcript", e) // the transcript is still worth having
                        }
                    }
                    store.saveTranscript(noteId, text.ifBlank { "(No speech detected)" })
                    _states.update { it - noteId }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Transcription of $noteId failed", e)
                set(noteId, TranscriptionState.Failed("Transcription failed, try again"))
            }
            // Free the ~2.6 GB model once nothing else is waiting for it
            if (_states.value.none { it.value is TranscriptionState.Running }) engines.close()
        }
    }

    private fun set(id: Long, state: TranscriptionState) = _states.update { it + (id to state) }
}
