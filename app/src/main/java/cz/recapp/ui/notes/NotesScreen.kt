package cz.recapp.ui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.util.TimeUtils.formatDuration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.recapp.R
import cz.recapp.ui.components.MainScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesScreen(viewModel: NotesViewModel = viewModel()) { //takes state from viewmodel
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    NotesContent(
        state = state,
        onNoteClick = viewModel::onNoteClick,
        onBackClick = viewModel::onBackClick,
    )
}

@Composable
fun NotesContent(
    state: NotesUiState,
    onNoteClick: (Long) -> Unit,
    onBackClick: () -> Unit,
) { // draws the list or one opened note
    val selected = state.notes.find { it.id == state.selectedNoteId }
    MainScreen(title = stringResource(R.string.notes)) {
        if (selected != null) {
            NoteDetail(note = selected, onBackClick = onBackClick)
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.notes, key = { it.id }) { note ->
                    NoteRow(note = note, onClick = { onNoteClick(note.id) })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
private fun NoteRow(note: Note, onClick: () -> Unit) { // draws one note
    val waiting = note.summary == null // not processed overnight yet
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = note.title ?: formatDate(note.createdAt),
            style = MaterialTheme.typography.titleMedium
        )
        if (note.summary != null) {
            Text(
                text = note.summary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "${formatDuration(note.durationSeconds)} · " +
                    if (waiting) "Waiting for tonight" else "Transcribed",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun NoteDetail(note: Note, onBackClick: () -> Unit) { // draws one opened note
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBackClick) {
            Text(text = "Back to notes")
        }
        Text(
            text = note.title ?: formatDate(note.createdAt),
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "${formatDate(note.createdAt)} · ${formatDuration(note.durationSeconds)}",
            style = MaterialTheme.typography.bodySmall
        )
        Text(text = "Abstract", style = MaterialTheme.typography.labelLarge)
        Text(text = note.summary ?: "Waiting for tonight")
        Text(text = "Transcript", style = MaterialTheme.typography.labelLarge)
        Text(text = note.transcript ?: "Waiting for tonight")
    }
}

private fun formatDuration(totalSeconds: Int): String =
    "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)

private fun formatDate(millis: Long): String =
    SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(millis))