package cz.recapp.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import cz.recapp.R
import cz.recapp.ui.components.ExpandChevron
import cz.recapp.ui.components.MainScreen
import cz.recapp.ui.components.NoteCard
import cz.recapp.ui.components.NoteListRow
import cz.recapp.ui.components.NoteSummaryCard
import cz.recapp.ui.components.NoteSurface
import cz.recapp.ui.components.RecappTopBar
import cz.recapp.ui.components.SearchField
import cz.recapp.ui.components.SectionLabel
import cz.recapp.data.TranscriptionState
import cz.recapp.ui.components.TranscribeNowButton
import cz.recapp.ui.components.TranscribingIndicator
import cz.recapp.ui.theme.RecappIcons
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Temporary data - later replaced by the Room database
val demoNotes: List<Note> = run {
    val now = System.currentTimeMillis()
    val hour = 60 * 60 * 1000L
    val day = 24 * hour

    listOf(
        Note(
            id = 1L,
            title = null,
            createdAt = now - hour,
            durationSeconds = 192,
            audioPath = "",
            transcript = null,
            summary = null
        ),
        Note(
            id = 2L,
            title = null,
            createdAt = now - 4 * hour,
            durationSeconds = 48,
            audioPath = "",
            transcript = null,
            summary = null
        ),
        Note(
            id = 3L,
            title = "We moved the signing to the fourteenth",
            createdAt = now - day,
            durationSeconds = 78,
            audioPath = "",
            transcript = """
                We moved the signing to the fourteenth.
                I just got off the phone with the notary. She can only do the morning, so ten o'clock at her office.
                She will send the revised deed by Monday, and I need to read it before we sign anything.
            """.trimIndent(),
            summary = "The notary moved the signing to the 14th at " +
                    "10:00, at her office. She sends the revised deed " +
                    "on Monday; read it before signing. Bring both " +
                    "passports and the old deed. Marc signs by proxy " +
                    "if he cannot move his flight.",
            keyPoints = listOf(
                "Signing moved to the 14th, 10:00",
                "Revised deed arrives Monday",
                "Bring both passports and the old deed",
            ),
            unread = true
        ),
        Note(
            id = 4L,
            title = "Documents to bring on the fourteenth",
            createdAt = now - 3 * day,
            durationSeconds = 120,
            audioPath = "",
            transcript = """
                We need our passports and the old deed.
                Ask the notary if a certified copy is enough for the bank.
            """.trimIndent(),
            summary = "Bring both passports and the old deed. " +
                    "Ask the notary about the certified copy.",
            unread = true
        )
    )
}

fun formatNoteTime(seconds: Int): String =
    "%02d:%02d".format(seconds / 60, seconds % 60)

fun formatNoteDate(createdAt: Long): String =
    SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(createdAt))

private fun formatDuration(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

private fun dayDiff(createdAt: Long): Int {
    fun startOfDay(t: Long) = Calendar.getInstance().apply {
        timeInMillis = t
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return ((startOfDay(System.currentTimeMillis()) - startOfDay(createdAt)) / (24 * 60 * 60 * 1000L)).toInt()
}

/** "Today · 09:12 · 4:12", "Yesterday · 1:05", "Mon · 2:48", "3 Nov · 0:52" (+ " · Waiting for tonight"). */
private fun noteMeta(note: Note, transcription: TranscriptionState? = null): String {
    val days = dayDiff(note.createdAt)
    val day = when {
        days <= 0 -> "Today"
        days == 1 -> "Yesterday"
        days < 7 -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(note.createdAt))
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(note.createdAt))
    }
    val parts = mutableListOf(day)
    if (days <= 0) parts += SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(note.createdAt))
    parts += formatDuration(note.durationSeconds)
    if (note.transcript == null) when (transcription) {
        is TranscriptionState.Running -> null // the bolt turns into a progress circle instead
        is TranscriptionState.Failed -> transcription.reason
        null -> "Waiting for tonight"
    }?.let { parts += it }
    return parts.joinToString(" · ")
}

private fun noteTitle(note: Note) = note.title ?: "Voice memo"

private fun Note.matches(query: String): Boolean = transcript != null && (
        title?.contains(query, ignoreCase = true) == true ||
                brief?.contains(query, ignoreCase = true) == true ||
                summary?.contains(query, ignoreCase = true) == true ||
                transcript.contains(query, ignoreCase = true))

@Composable
fun NotesScreen(
    onRecordClick: () -> Unit = {},
    onNoteClick: (Long) -> Unit = {},
    onSettingsClick: () -> Unit = {}
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(searching) { if (searching) searchFocus.requestFocus() }

    val notes = rememberAllNotes()
    val (transcriptions, manager) = rememberTranscriptions()
    val transcribed = notes.filter { it.transcript != null }.sortedByDescending { it.createdAt }
    val waiting = notes.filter { it.transcript == null }.sortedByDescending { it.createdAt }

    MainScreen(
        topBar = {
            RecappTopBar(title = stringResource(R.string.notes), large = true) {
                // Not part of the design, but the settings need to stay reachable
                IconButton(onClick = onSettingsClick) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            }
        },
        selectedTab = 1,
        onTabSelected = { index -> if (index == 0) onRecordClick() },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { searching = true },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                elevation = FloatingActionButtonDefaults.elevation(),
            ) {
                Icon(RecappIcons.Search, contentDescription = stringResource(R.string.search_notes))
            }
        },
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (searching) {
                item {
                    SearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.search_notes),
                        onClose = { searching = false; query = "" },
                        focusRequester = searchFocus,
                    )
                }
            }

            if (query.isBlank()) {
                transcribed.firstOrNull()?.let { note ->
                    item(key = note.id) {
                        NoteCard(
                            title = noteTitle(note),
                            meta = noteMeta(note),
                            preview = note.brief ?: note.summary, // only the short text here, the transcript and abstract are for the opened note
                            keyPoints = note.reminderLines().take(3),
                            unread = note.unread,
                            onClick = { onNoteClick(note.id) },
                            //TODO: Not implemented yet - playing from the card, use the player of the detail screen
                            onPlay = { onNoteClick(note.id) },
                            onShowTranscript = { onNoteClick(note.id) },
                            onCopy = { clipboard.setText(AnnotatedString(note.transcript.orEmpty())) },
                            //TODO: Not implemented yet - sharing the note
                            onShare = {},
                        )
                    }
                }
                transcribed.getOrNull(1)?.let { note ->
                    item(key = note.id) {
                        NoteSummaryCard(
                            title = noteTitle(note),
                            meta = noteMeta(note),
                            preview = note.brief ?: note.summary, // only the short text here, the transcript and abstract are for the opened note
                            keyPoints = note.reminderLines().take(3),
                            unread = note.unread,
                            onClick = { onNoteClick(note.id) },
                        )
                    }
                }
                val earlier = transcribed.drop(2) + waiting
                if (earlier.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.earlier)) }
                    item {
                        NoteSurface {
                            earlier.forEachIndexed { index, note ->
                                val isWaiting = note.transcript == null
                                val transcription = transcriptions[note.id]
                                NoteListRow(
                                    title = noteTitle(note),
                                    meta = noteMeta(note, transcription),
                                    height = if (isWaiting) 64.dp else 60.dp,
                                    onClick = { onNoteClick(note.id) },
                                    showDivider = index > 0,
                                ) {
                                    if (isWaiting) {
                                        if (transcription is TranscriptionState.Running) {
                                            TranscribingIndicator(progress = if (transcription.total == 0) null else transcription.done / transcription.total.toFloat())
                                        }
                                        else TranscribeNowButton(onClick = { manager.transcribeNow(note.id, note.audioPath, note.createdAt) })
                                    } else {
                                        //TODO: Not implemented yet - the row should expand in place, for now it opens the note
                                        ExpandChevron()
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val matching = notes.filter { it.matches(query) }
                item { SectionLabel("${matching.size} notes") }
                items(matching, key = { it.id }) { note ->
                    NoteSummaryCard(
                        title = noteTitle(note),
                        meta = noteMeta(note),
                        preview = note.brief ?: note.summary, // only the short text here, the transcript and abstract are for the opened note
                        unread = note.unread,
                        onClick = { onNoteClick(note.id) },
                    )
                }
                if (waiting.isNotEmpty()) {
                    item {
                        Text(
                            "${waiting.size} notes are waiting for tonight and are not searched yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }
    }
}
