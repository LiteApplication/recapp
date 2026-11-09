
package cz.recapp.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import cz.recapp.R
import cz.recapp.ui.components.BulletList
import cz.recapp.ui.components.PlayButton
import cz.recapp.ui.components.RecappBackTopBar

@Composable
fun NoteDetailScreen(
    noteId: Long,
    onBack: () -> Unit
) {
    val note = rememberAllNotes().firstOrNull { it.id == noteId }
        ?: return

    val waiting = note.transcript == null
    val dateLabel = formatNoteDate(note.createdAt)

    val player = rememberAudioPlayer(audioPath = note.audioPath) // empty path = the temporary test file of the demo notes
    val currentSecond = player.positionSeconds.toInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        RecappBackTopBar(title = stringResource(R.string.notes), onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = note.title ?: dateLabel,
                style = MaterialTheme.typography.headlineSmall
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
                    BulletList(lines)
                }

                Spacer(Modifier.height(32.dp))

                Text(
                    "TRANSCRIPT",
                    style = MaterialTheme.typography.labelMedium
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = note.transcript.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        if (!waiting) {
            HorizontalDivider()

            Column(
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
