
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow

@Composable
fun NoteDetailScreen(
    noteId: Long,
    onBack: () -> Unit
) {
    val note = demoNotes.firstOrNull { it.id == noteId }
        ?: return

    val player = rememberAudioPlayer(audioPath = "") // empty path = the temporary test file
    val currentSecond = player.positionSeconds.toInt()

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

                note.transcript.forEach { segment ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (currentSecond >= segment.startSecond && note.transcript.lastOrNull { it.startSecond <= currentSecond } == segment) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.background)
                            .clickable { player.playFrom(segment.startSecond.toFloat()) }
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

        if (!waiting) {
            HorizontalDivider()

            Column(
                modifier = Modifier.padding(16.dp)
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
                    OutlinedButton(
                        onClick = { player.skipBy(-10f) }
                    ) {
                        Text("-10 s")
                    }

                    Spacer(Modifier.width(8.dp))

                    Button(
                        onClick = { player.togglePlayPause() }
                    ) {
                        Icon(
                            imageVector = if (player.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (player.isPlaying) "Pause" else "Play"
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = { player.skipBy(10f) }
                    ) {
                        Text("+10 s")
                    }
                }
            }
        }
    }
}
