
package cz.recapp.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import cz.recapp.RecappApp
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import cz.recapp.R
import cz.recapp.ui.components.BulletList
import cz.recapp.ui.components.PlayButton
import cz.recapp.ui.components.RecappBackTopBar

@Composable
fun NoteDetailScreen(
    noteId: Long,
    onBack: () -> Unit,
    /** Shown in a pane next to the list on wide screens: no back bar, the pane draws the background. */
    embedded: Boolean = false,
) {
    val note = rememberAllNotes().firstOrNull { it.id == noteId }
        ?: return

    val waiting = note.transcript == null
    val store = (LocalContext.current.applicationContext as RecappApp).store
    // opened: read, also when the transcription finishes while the note is open
    LaunchedEffect(noteId, note.unread) { if (note.unread) store.setUnread(noteId, false) }
    val dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val waitText = waitingLabel(rememberScheduleMode())
    val dateLabel = formatNoteDate(note.createdAt)

    val player = rememberAudioPlayer(audioPath = note.audioPath, enabled = note.hasAudio) // empty path = the temporary test file of the demo notes
    val currentSecond = player.positionSeconds.toInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (embedded) Color.Transparent else MaterialTheme.colorScheme.background)
    ) {
        if (!embedded) RecappBackTopBar(title = stringResource(R.string.notes), onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (embedded) 32.dp else 16.dp)
        ) {
            if (embedded) Spacer(Modifier.height(if (cz.recapp.ui.LocalIsShort.current) 16.dp else 32.dp))
            var editing by rememberSaveable(noteId) { mutableStateOf(false) }
            var draft by rememberSaveable(noteId) { mutableStateOf("") }
            val focus = remember { FocusRequester() }
            fun save() {
                store.saveTitle(noteId, draft)
                editing = false
            }
            BackHandler(enabled = editing) { editing = false }

            if (editing) {
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    textStyle = MaterialTheme.typography.headlineSmall,
                    placeholder = { Text(dateLabel, style = MaterialTheme.typography.headlineSmall) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
            } else {
                Text(
                    text = note.title ?: dateLabel,
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (note.noSpeech) dim else Color.Unspecified,
                    modifier = Modifier.clickable {
                        draft = note.title.orEmpty()
                        editing = true
                    }
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = "$dateLabel · ${formatNoteTime(note.durationSeconds)}" +
                        when {
                            waiting -> " · $waitText"
                            note.noSpeech -> " · No speech detected"
                            else -> ""
                        },
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.height(28.dp))

            if (waiting) {
                Text(
                    waitText,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "This note has not been transcribed yet."
                )
            } else if (note.noSpeech) {
                Text(
                    "No speech was detected in this recording.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = dim,
                )
            } else {
                Text(
                    "ABSTRACT",
                    style = MaterialTheme.typography.labelMedium
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = note.summary ?: "Summary not available yet.",
                    style = MaterialTheme.typography.bodyLarge
                )

                note.reminderLines().takeIf { it.isNotEmpty() }?.let { lines ->
                    Spacer(Modifier.height(32.dp))
                    Text("THINGS TO REMEMBER", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(12.dp))
                    val context = LocalContext.current
                    // The reminders (not the plain text the model gave instead) open the calendar with a new event
                    BulletList(
                        lines,
                        onLineClick = { index -> note.reminders.getOrNull(index)?.let { addToCalendar(context, it, note.createdAt) } },
                        clickableLines = note.reminders.size,
                    )
                }

                Spacer(Modifier.height(32.dp))

                Text(
                    "TRANSCRIPT",
                    style = MaterialTheme.typography.labelMedium
                )

                Spacer(Modifier.height(16.dp))

                val transcriptText = note.transcript.orEmpty()
                val annotatedString = androidx.compose.ui.text.buildAnnotatedString {
                    val regex = Regex("\\[([0-9.]+)-[0-9.]+]\\s*")
                    var lastEnd = 0
                    regex.findAll(transcriptText).forEach { matchResult ->
                        if (matchResult.range.first > lastEnd) {
                            append(transcriptText.substring(lastEnd, matchResult.range.first))
                        }
                        val startSecStr = matchResult.groupValues[1]
                        val startSec = startSecStr.toFloatOrNull() ?: 0f
                        
                        val link = androidx.compose.ui.text.LinkAnnotation.Clickable(
                            tag = "timestamp",
                            styles = androidx.compose.ui.text.TextLinkStyles(
                                style = androidx.compose.ui.text.SpanStyle(
                                    color = MaterialTheme.colorScheme.primary, 
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                )
                            ),
                            linkInteractionListener = { player.playFrom(startSec) }
                        )
                        
                        if (note.hasAudio) {
                            pushLink(link)
                            append("▶ ")
                            pop()
                        }
                        
                        lastEnd = matchResult.range.last + 1
                    }
                    if (lastEnd < transcriptText.length) {
                        append(transcriptText.substring(lastEnd))
                    }
                }

                Text(
                    text = annotatedString,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        if (!waiting && note.hasAudio) {
            HorizontalDivider()

            if (cz.recapp.ui.LocalIsShort.current) CompactPlayer(player) else Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp)
            ) {
                Slider(
                    value = player.positionSeconds,
                    onValueChange = { player.seekTo(it) },
                    valueRange = 0f..player.durationSeconds.coerceAtLeast(1f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatNoteTime(currentSecond))
                    Text(formatNoteTime(player.durationSeconds.toInt()))
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    FilledTonalIconButton(onClick = { player.skipBy(-10f) }) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Back 10 seconds")
                    }

                    Spacer(Modifier.width(8.dp))

                    PlayButton(isPlaying = player.isPlaying, onClick = { player.togglePlayPause() }, size = 72.dp)

                    Spacer(Modifier.width(8.dp))

                    FilledTonalIconButton(onClick = { player.skipBy(10f) }) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds")
                    }
                }
            }
        }
    }
}

/** The player on one row, for screens with little height (a phone held sideways): the buttons, the slider and the times. */
@Composable
private fun CompactPlayer(player: AudioPlayerState) {
    Row(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        IconButton(onClick = { player.skipBy(-10f) }) { Icon(Icons.Filled.Replay10, contentDescription = "Back 10 seconds") }
        PlayButton(isPlaying = player.isPlaying, onClick = { player.togglePlayPause() }, size = 48.dp)
        IconButton(onClick = { player.skipBy(10f) }) { Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds") }
        Slider(
            value = player.positionSeconds,
            onValueChange = { player.seekTo(it) },
            valueRange = 0f..player.durationSeconds.coerceAtLeast(1f),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text("${formatNoteTime(player.positionSeconds.toInt())} / ${formatNoteTime(player.durationSeconds.toInt())}", style = MaterialTheme.typography.bodySmall)
    }
}
