package cz.recapp.ui.notes

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cz.recapp.RecappApp
import cz.recapp.data.TranscriptionManager
import cz.recapp.data.TranscriptionState

/** The saved recordings with the transcripts and abstracts made on this device filled in. */
@Composable
fun rememberAllNotes(): List<Note> {
    val store = (LocalContext.current.applicationContext as RecappApp).store
    val recordings by store.notes.collectAsState()
    val transcripts by store.transcripts.collectAsState()
    val analyses by store.analyses.collectAsState()
    val titles by store.titles.collectAsState()
    val unread by store.unread.collectAsState()
    return remember(recordings, transcripts, analyses, titles, unread) {
        recordings.map { note ->
            val analysis = analyses[note.id]
            note.copy(
                title = titles[note.id] ?: analysis?.title ?: note.title,
                transcript = transcripts[note.id] ?: note.transcript,
                // short notes have no paragraphs, the opened note then shows the sentence
                summary = analysis?.let { it.abstract ?: it.brief } ?: note.summary,
                brief = analysis?.brief ?: note.brief,
                unread = note.id in unread,
                reminders = analysis?.reminders ?: note.reminders,
                remindersText = analysis?.remindersText ?: note.remindersText,
            )
        }
    }
}

/** The schedule chosen in Settings: 0 = at night while charging, 1 = while charging, 2 = as soon as the recording ends. */
@Composable
fun rememberScheduleMode(): Int {
    val prefs = LocalContext.current.applicationContext.getSharedPreferences("recapp", 0)
    val mode = remember { mutableIntStateOf(prefs.getInt("transcribe_schedule", 0)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "transcribe_schedule") mode.intValue = p.getInt(key, 0)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return mode.intValue
}

/** What a note that is not transcribed yet waits for. */
fun waitingLabel(mode: Int) = when (mode) {
    1 -> "Waiting for charging"
    2 -> "Waiting to transcribe"
    else -> "Waiting for tonight"
}

/** When the notes get transcribed by themselves, for the bar of the waiting notes. */
fun waitingHint(mode: Int) = when (mode) {
    1 -> "Transcribed while charging, or tap the bolt"
    2 -> "Transcribed as soon as possible, or tap the bolt"
    else -> "Transcribed tonight, or tap the bolt"
}

@Composable
fun rememberTranscriptions(): Pair<Map<Long, TranscriptionState>, TranscriptionManager> {
    val manager = (LocalContext.current.applicationContext as RecappApp).transcriptions
    val states by manager.states.collectAsState()
    return states to manager
}
