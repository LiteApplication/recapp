
package cz.recapp.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cz.recapp.ui.theme.RecappTypography
import androidx.compose.foundation.layout.safeDrawingPadding

@Composable
fun NoteDetailScreen(
    noteId: Long,
    onBack: () -> Unit
) {
    val note = demoNotes.firstOrNull { it.id == noteId }
        ?: return

    val waiting = note.transcript == null
    val dateLabel = formatNoteDate(note.createdAt)

    var isPlaying by rememberSaveable(noteId) {
        mutableStateOf(false)
    }

    var position by rememberSaveable(noteId) {
        mutableFloatStateOf(0f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("‹  Notes")
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = note.title ?: dateLabel,
                style = RecappTypography.noteTitle
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = "$dateLabel · ${formatNoteTime(note.durationSeconds)} · " +
                        if (waiting) {
                            "Waiting for tonight"
                        } else {
                            "Transcribed on this device"
                        },
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.height(28.dp))

            if (waiting) {
                Text(
                    "Waiting for tonight",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "This note has not been transcribed yet."
                )
            } else {
                Text(
                    "ABSTRACT",
                    style = RecappTypography.label
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = note.summary ?: "Summary not available yet.",
                    style = MaterialTheme.typography.bodyLarge
                )

                Spacer(Modifier.height(32.dp))

                Text(
                    "TRANSCRIPT",
                    style = RecappTypography.label
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = note.transcript.orEmpty(),
                    style = RecappTypography.noteBody
                )
            }
        }

        if (!waiting) {
            HorizontalDivider()

            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Slider(
                    value = position,
                    onValueChange = { position = it },
                    valueRange = 0f..note.durationSeconds.toFloat()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatNoteTime(position.toInt()))
                    Text(formatNoteTime(note.durationSeconds))
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    OutlinedButton(
                        onClick = {
                            position = (position - 10f).coerceAtLeast(0f)
                        }
                    ) {
                        Text("-10 s")
                    }

                    Spacer(Modifier.width(8.dp))

                    Button(
                        onClick = { isPlaying = !isPlaying }
                    ) {
                        Text(if (isPlaying) "Ⅱ" else "▶")
                    }

                    Spacer(Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = {
                            position = (position + 10f)
                                .coerceAtMost(note.durationSeconds.toFloat())
                        }
                    ) {
                        Text("+10 s")
                    }
                }
            }
        }
    }
}
