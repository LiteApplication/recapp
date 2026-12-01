package cz.recapp.ui.notes

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.key
import cz.recapp.ui.LocalIsWide
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.outlined.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import cz.recapp.RecappApp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
import cz.recapp.search.SemanticModel
import cz.recapp.ui.components.SearchField
import cz.recapp.ui.components.SectionLabel
import cz.recapp.data.TranscriptionState
import cz.recapp.ui.components.TranscribeNowButton
import cz.recapp.ui.components.TranscribingIndicator
import cz.recapp.ui.haptics.LocalHaptics
import cz.recapp.ui.theme.RecappIcons
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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

/** "Today · 09:12 · 4:12", "Yesterday · 1:05", "Mon · 2:48", "3 Nov · 0:52" (+ " · Waiting for tonight", following the schedule). */
private fun noteMeta(note: Note, transcription: TranscriptionState? = null, scheduleMode: Int = 0): String {
    val days = dayDiff(note.createdAt)
    val day = when {
        days <= 0 -> "Today"
        days == 1 -> "Yesterday"
        days < 7 -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(note.createdAt))
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(note.createdAt))
    }
    val parts = mutableListOf(day)
    if (days <= 0) parts += SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(note.createdAt))
    if (note.hasAudio || note.durationSeconds > 0) parts += formatDuration(note.durationSeconds)
    if (note.noSpeech) parts += "No speech"
    if (note.transcript == null) when (transcription) {
        is TranscriptionState.Running -> null // the bolt turns into a progress circle instead
        is TranscriptionState.Failed -> transcription.reason
        null -> waitingLabel(scheduleMode)
    }?.let { parts += it }
    return parts.joinToString(" · ")
}

/** Opens the Android share sheet with the note as plain text: title, summary, reminders and the transcript. */
private fun shareNote(context: Context, note: Note, title: String) {
    val text = buildString {
        append(title)
        (note.summary ?: note.brief)?.takeIf { it.isNotBlank() }?.let { append("\n\n").append(it) }
        note.reminderLines().takeIf { it.isNotEmpty() }?.let { lines -> append("\n\nReminders:\n").append(lines.joinToString("\n") { "- $it" }) }
        note.transcript?.takeIf { it.isNotBlank() }?.let { append("\n\nTranscript:\n").append(it) }
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, null))
}

/** Below this similarity a note is not about the query (the unrelated notes score around 0.1 to 0.25, the related ones from 0.35). */
private const val MIN_SEMANTIC_SCORE = 0.3f

/** The search shows at least this many notes, the closest in meaning fill up when fewer pass [MIN_SEMANTIC_SCORE]. */
private const val MIN_RESULTS = 3

/** Notes that contain the words of the query come first, then the ones close in meaning, best first. */
private fun rankedMatches(notes: List<Note>, query: String, scores: Map<Long, Float>): List<Note> {
    val ranked = notes.mapNotNull { note ->
        val score = scores[note.id]
        when {
            note.matches(query) -> note to 1f + (score ?: 0f)
            note.transcript != null && !note.noSpeech && score != null && score >= MIN_SEMANTIC_SCORE -> note to score
            else -> null
        }
    }.sortedByDescending { it.second }.map { it.first }
    if (ranked.size >= MIN_RESULTS) return ranked
    val shown = ranked.map { it.id }.toSet()
    val fill = notes.filter { it.id !in shown && it.transcript != null && !it.noSpeech && scores[it.id] != null }
        .sortedByDescending { scores[it.id] }.take(MIN_RESULTS - ranked.size)
    return ranked + fill
}

private fun noteTitle(note: Note) = note.title ?: if (note.noSpeech) "No speech detected" else "Voice memo"

private fun Note.matches(query: String): Boolean = transcript != null && !noSpeech && (
        title?.contains(query, ignoreCase = true) == true ||
                brief?.contains(query, ignoreCase = true) == true ||
                summary?.contains(query, ignoreCase = true) == true ||
                transcript.contains(query, ignoreCase = true))

/** Calendar weeks between the week of [t] and this week, following the first day of the week of the locale. */
private fun weeksAgo(t: Long): Int {
    fun startOfWeek(time: Long) = Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 12) // noon, so a daylight saving change cannot shift the day
        while (get(Calendar.DAY_OF_WEEK) != firstDayOfWeek) add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis
    return Math.round((startOfWeek(System.currentTimeMillis()) - startOfWeek(t)) / (7 * 24 * 60 * 60 * 1000.0)).toInt()
}

/** Older notes are grouped by day inside this calendar week, then by calendar week, then by month. */
private fun olderGroupLabel(createdAt: Long): String {
    val weeks = weeksAgo(createdAt)
    return when {
        weeks <= 0 -> SimpleDateFormat("EEEE d MMM", Locale.getDefault()).format(Date(createdAt))
        weeks == 1 -> "LAST WEEK"
        weeks < 4 -> "$weeks WEEKS AGO"
        else -> SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(createdAt))
    }.uppercase(Locale.getDefault())
}

/** Expanded card of a note; it has its own player, and the id in [playingId] is the only note that may play. */
@Composable
private fun PlayableNoteCard(
    note: Note,
    selected: Boolean,
    playingId: Long?,
    setPlayingId: (Long?) -> Unit,
    open: (Long) -> Unit,
    toggle: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val player = rememberAudioPlayer(note.audioPath, enabled = note.hasAudio)
    LaunchedEffect(player.isPlaying) { if (player.isPlaying) setPlayingId(note.id) }
    LaunchedEffect(playingId) { if (playingId != note.id && player.isPlaying) player.togglePlayPause() }
    NoteCard(
        title = noteTitle(note),
        meta = noteMeta(note),
        preview = note.brief ?: note.summary, // only the short text here, the transcript and abstract are for the opened note
        keyPoints = note.reminderLines().take(3),
        audioPath = note.audioPath,
        unread = note.unread,
        onClick = { open(note.id) },
        onLongClick = { toggle(note.id) },
        selected = selected,
        progress = if (player.durationSeconds > 0f) player.positionSeconds / player.durationSeconds else 0f,
        isPlaying = player.isPlaying,
        hasAudio = note.hasAudio,
        onPlay = player::togglePlayPause,
        onShowTranscript = { open(note.id) },
        onCopy = { scope.launch { clipboard.setClipEntry(ClipEntry(android.content.ClipData.newPlainText("Transcript", note.transcript.orEmpty()))) } },
        onShare = { shareNote(context, note, noteTitle(note)) },
        modifier = modifier,
    )
}

/** Rows of a group; waiting notes get the transcribe button or their progress, transcribed ones expand into their card. */
@Composable
private fun NoteRows(
    notes: List<Note>,
    transcriptions: Map<Long, TranscriptionState>,
    selected: Set<Long>,
    expandedId: Long?,
    playingId: Long?,
    setPlayingId: (Long?) -> Unit,
    open: (Long) -> Unit,
    expand: (Long) -> Unit,
    toggle: (Long) -> Unit,
    transcribeNow: (Note) -> Unit,
) {
    val scheduleMode = rememberScheduleMode()
    notes.forEachIndexed { index, note ->
        val isWaiting = note.transcript == null
        val transcription = transcriptions[note.id]
        NoteListRow(
            title = noteTitle(note),
            meta = noteMeta(note, transcription, scheduleMode),
            height = if (isWaiting) 64.dp else 60.dp,
            onClick = { if (isWaiting || note.noSpeech) open(note.id) else expand(note.id) },
            onLongClick = { toggle(note.id) },
            selected = note.id in selected,
            dimmed = note.noSpeech,
            showDivider = isWaiting || index > 0,
        ) {
            if (isWaiting) {
                if (transcription is TranscriptionState.Running) {
                    TranscribingIndicator(progress = if (transcription.total == 0) null else transcription.done / transcription.total.toFloat())
                } else TranscribeNowButton(onClick = { transcribeNow(note) })
            } else {
                ExpandChevron(expanded = note.id == expandedId)
            }
        }
        AnimatedVisibility(
            visible = !isWaiting && note.id == expandedId,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Box(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                PlayableNoteCard(note, note.id in selected, playingId, setPlayingId, open, toggle)
            }
        }
    }
}

/** On wide screens the list and the opened note sit side by side, otherwise a tap on a note opens it as a screen. */
@Composable
fun NotesScreen(
    onRecordClick: () -> Unit = {},
    onNoteClick: (Long) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    searchRequested: Boolean = false,
    onSearchHandled: () -> Unit = {},
) {
    if (!LocalIsWide.current) {
        NotesList(onRecordClick, onNoteClick, onSettingsClick, searchRequested, onSearchHandled)
        return
    }
    var paneId by rememberSaveable { mutableStateOf<Long?>(null) }
    val shown = rememberAllNotes().firstOrNull { it.id == paneId }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.widthIn(max = 600.dp).fillMaxWidth(0.5f).fillMaxHeight()) { NotesList(onRecordClick, { paneId = it }, onSettingsClick, searchRequested, onSearchHandled) }
        Surface(
            modifier = Modifier.weight(1f).fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(start = 4.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            if (shown != null) {
                // Keyed, so a different note starts with its own player and editing state
                key(shown.id) { NoteDetailScreen(noteId = shown.id, onBack = {}, embedded = true) }
            } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Select a note to read it here", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NotesList(
    onRecordClick: () -> Unit,
    onNoteClick: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    searchRequested: Boolean,
    onSearchHandled: () -> Unit,
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    // Asked from the rail on wide screens
    LaunchedEffect(searchRequested) { if (searchRequested) { searching = true; onSearchHandled() } }
    var query by rememberSaveable { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var waitingOpen by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDeleteAudio by remember { mutableStateOf(false) }
    var expandedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var playingId by remember { mutableStateOf<Long?>(null) } // only one note plays at a time
    val selecting = selected.isNotEmpty()
    val app = LocalContext.current.applicationContext as RecappApp
    val store = app.store
    val semantic = app.semantic
    BackHandler(enabled = selecting) { selected = emptySet() }
    val haptics = LocalHaptics.current
    fun toggle(id: Long) { haptics.tick(); selected = if (id in selected) selected - id else selected + id }
    fun open(id: Long) { if (selecting) toggle(id) else onNoteClick(id) }
    fun expand(id: Long) { if (selecting) toggle(id) else expandedId = if (expandedId == id) null else id }

    // The model loads as soon as the search bar opens. Until then (or when the search model is not on the device)
    // the plain text search answers, then the results switch over to the ones ranked by meaning.
    val semanticReady by semantic.ready.collectAsState()
    var semanticScores by remember { mutableStateOf(emptyMap<Long, Float>()) }
    LaunchedEffect(searching) { if (searching) semantic.open() else semantic.close() }
    DisposableEffect(Unit) { onDispose { semantic.close() } }
    LaunchedEffect(query, semanticReady) {
        if (!semanticReady || query.isBlank()) { semanticScores = emptyMap(); return@LaunchedEffect }
        delay(250) // typing restarts this effect, so only the query the user stopped on is embedded
        semanticScores = semantic.search(query).associate { it.noteId to it.score }
    }

    val notes = rememberAllNotes()
    val (transcriptions, manager) = rememberTranscriptions()
    val transcribed = notes.filter { it.transcript != null }.sortedByDescending { it.createdAt }
    val waiting = notes.filter { it.transcript == null }.sortedByDescending { it.createdAt }

    // One line picked each time the screen is opened
    val emptyMessage = androidx.compose.ui.res.stringArrayResource(R.array.empty_notes_messages).let { remember { it.random() } }

    MainScreen(
        topBar = {
            if (selecting) {
                RecappTopBar(title = "${selected.size} selected", large = true) {
                    IconButton(onClick = { selected = emptySet() }) {
                        Icon(RecappIcons.Close, contentDescription = "Cancel selection")
                    }
                    // Only transcribed notes that still have their audio can lose just the audio
                    if (notes.any { it.id in selected && it.hasAudio && it.transcript != null }) IconButton(onClick = { confirmDeleteAudio = true }) {
                        Icon(Icons.Outlined.MusicOff, contentDescription = "Delete audio, keep text")
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete selected")
                    }
                }
            } else {
                RecappTopBar(title = stringResource(R.string.notes), large = true) {
                    // Not part of the design, but the settings need to stay reachable
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                }
            }
        },
        selectedTab = 1,
        onTabSelected = { index -> if (index == 0) onRecordClick() },
        floatingActionButton = {
            if (!LocalIsWide.current) FloatingActionButton(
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
        if (notes.isEmpty() && !searching) Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
            Text(
                emptyMessage,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else LazyColumn(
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
                        loading = !semanticReady && SemanticModel.isEnabled(app) && SemanticModel.isInstalled(app), // the model is being loaded
                    )
                }
            }

            if (query.isBlank()) {
                val recent = transcribed.filter { dayDiff(it.createdAt) <= 1 }
                val older = transcribed.filter { dayDiff(it.createdAt) > 1 }

                // Today and yesterday, deployed. The newest note gets the full card.
                listOf("TODAY" to recent.filter { dayDiff(it.createdAt) <= 0 }, "YESTERDAY" to recent.filter { dayDiff(it.createdAt) == 1 })
                    .filter { it.second.isNotEmpty() }
                    .forEach { (label, group) ->
                        item(key = "label-$label") { SectionLabel(label) }
                        items(group, key = { it.id }) { note ->
                            if (note.id == recent.first().id) {
                                PlayableNoteCard(note, note.id in selected, playingId, { playingId = it }, ::open, ::toggle, Modifier.animateItem())
                            } else {
                                NoteSummaryCard(
                                    modifier = Modifier.animateItem(),
                                    title = noteTitle(note),
                                    meta = noteMeta(note),
                                    preview = note.brief ?: note.summary,
                                    keyPoints = note.reminderLines().take(3),
                                    unread = note.unread,
                                    onClick = { open(note.id) },
                                    onLongClick = { toggle(note.id) },
                                    selected = note.id in selected,
                                )
                            }
                        }
                    }

                // Waiting for transcription, in a folding bar right under them
                if (waiting.isNotEmpty()) {
                    item(key = "waiting") {
                        NoteSurface(Modifier.animateItem()) {
                            NoteListRow(
                                title = "${waiting.size} waiting for transcription",
                                meta = waitingHint(rememberScheduleMode()),
                                height = 64.dp,
                                onClick = { waitingOpen = !waitingOpen },
                                showDivider = false,
                            ) { ExpandChevron(expanded = waitingOpen) }
                            AnimatedVisibility(visible = waitingOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                                Column {
                                    NoteRows(waiting, transcriptions, selected, expandedId, playingId, { playingId = it }, ::open, ::expand, ::toggle) { manager.transcribeNow(it.id, it.audioPath, it.createdAt) }
                                }
                            }
                        }
                    }
                }

                // Older notes: days, then weeks, then months
                older.groupBy { olderGroupLabel(it.createdAt) }.forEach { (label, group) ->
                    item(key = "group-$label") { SectionLabel(label) }
                    item(key = "rows-$label") {
                        NoteSurface(Modifier.animateItem()) { NoteRows(group, transcriptions, selected, expandedId, playingId, { playingId = it }, ::open, ::expand, ::toggle) {} }
                    }
                }
            } else {
                val matching = if (semanticReady) rankedMatches(notes, query, semanticScores) else notes.filter { it.matches(query) }
                item { SectionLabel("${matching.size} notes") }
                items(matching, key = { it.id }) { note ->
                    NoteSummaryCard(
                        modifier = Modifier.animateItem(),
                        title = noteTitle(note),
                        meta = noteMeta(note),
                        preview = note.brief ?: note.summary, // only the short text here, the transcript and abstract are for the opened note
                        unread = note.unread,
                        onClick = { open(note.id) },
                        onLongClick = { toggle(note.id) },
                        selected = note.id in selected,
                    )
                }
                if (waiting.isNotEmpty()) {
                    item {
                        Text(
                            "${waiting.size} notes are waiting for transcription and are not searched yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        }
    }

    if (confirmDeleteAudio) {
        val count = notes.count { it.id in selected && it.hasAudio && it.transcript != null }
        AlertDialog(
            onDismissRequest = { confirmDeleteAudio = false },
            title = { Text("Delete the audio of $count ${if (count == 1) "note" else "notes"}?") },
            text = { Text("The text stays, but the recording is removed from this device and can't be played or recovered. Notes still waiting for transcription keep their audio.") },
            confirmButton = {
                TextButton(onClick = {
                    store.deleteAudio(selected)
                    selected = emptySet()
                    confirmDeleteAudio = false
                }) { Text("Delete audio") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAudio = false }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${selected.size} ${if (selected.size == 1) "note" else "notes"}?") },
            text = { Text("The recordings and their transcripts will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    store.deleteNotes(selected)
                    selected = emptySet()
                    confirmDelete = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
