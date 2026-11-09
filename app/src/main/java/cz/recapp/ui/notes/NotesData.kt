package cz.recapp.ui.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cz.recapp.RecappApp
import cz.recapp.data.TranscriptionManager
import cz.recapp.data.TranscriptionState

/** The saved recordings plus the demo notes, with the transcripts and abstracts made on this device filled in. */
@Composable
fun rememberAllNotes(): List<Note> {
    val store = (LocalContext.current.applicationContext as RecappApp).store
    val recordings by store.notes.collectAsState()
    val transcripts by store.transcripts.collectAsState()
    val analyses by store.analyses.collectAsState()
    return remember(recordings, transcripts, analyses) {
        (recordings + demoNotes).map { note ->
            val analysis = analyses[note.id]
            note.copy(
                transcript = transcripts[note.id] ?: note.transcript,
                // short notes have no paragraphs, the opened note then shows the sentence
                summary = analysis?.let { it.abstract ?: it.brief } ?: note.summary,
                brief = analysis?.brief ?: note.brief,
                reminders = analysis?.reminders ?: note.reminders,
            )
        }
    }
}

@Composable
fun rememberTranscriptions(): Pair<Map<Long, TranscriptionState>, TranscriptionManager> {
    val manager = (LocalContext.current.applicationContext as RecappApp).transcriptions
    val states by manager.states.collectAsState()
    return states to manager
}
