
package cz.recapp.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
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
    noteId: Int,
    onBack: () -> Unit
) {
    val note = demoNotes.firstOrNull { it.id == noteId }
        ?: return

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
                text = note.title,
                style = RecappTypography.noteTitle
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = "${note.dateLabel} · ${formatNoteTime(note.durationSeconds)} · Transcribed on this device",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.height(28.dp))

            if (note.waiting) {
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
                    text = note.summary,
                    style = MaterialTheme.typography.bodyLarge
                )

                Spacer(Modifier.height(32.dp))

                Text(
                    "TRANSCRIPT",
                    style = RecappTypography.label
                )

                Spacer(Modifier.height(16.dp))

                note.transcript.forEach { segment ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (position.toInt() >= segment.startSecond && note.transcript.lastOrNull { it.startSecond <= position.toInt() } == segment) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.background)
                            .clickable {
                                isPlaying = true
                                position = segment.startSecond.toFloat()
                            }
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = formatNoteTime(segment.startSecond),
                            style = RecappTypography.timestamp
                        )

                        Text(
                            text = segment.text,
                            style = RecappTypography.noteBody,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }

        if (!note.waiting) {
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
