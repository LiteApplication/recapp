package cz.recapp.ui.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cz.recapp.RecappApp
import cz.recapp.data.TranscriptionManager
import cz.recapp.data.TranscriptionState

/** The saved recordings plus the demo notes, with the transcripts that were made on this device filled in. */
@Composable
fun rememberAllNotes(): List<Note> {
    val store = (LocalContext.current.applicationContext as RecappApp).store
    val recordings by store.notes.collectAsState()
    val transcripts by store.transcripts.collectAsState()
    return remember(recordings, transcripts) {
        (recordings + demoNotes).map { note ->
            transcripts[note.id]?.let { note.copy(transcript = it) } ?: note
        }
    }
}

@Composable
fun rememberTranscriptions(): Pair<Map<Long, TranscriptionState>, TranscriptionManager> {
    val manager = (LocalContext.current.applicationContext as RecappApp).transcriptions
    val states by manager.states.collectAsState()
    return states to manager
}
