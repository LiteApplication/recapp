package cz.recapp.ui.notes

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class NotesViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(NotesUiState(notes = mockNotes()))
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    fun onNoteClick(id: Long) { // user opened a note
        _uiState.update { it.copy(selectedNoteId = id) }
    }

    fun onBackClick() { // user went back to the list
        _uiState.update { it.copy(selectedNoteId = null) }
    }
}

//temporary fake notes
private fun mockNotes(): List<Note> {
    val now = System.currentTimeMillis()
    val hour = 60 * 60 * 1000L
    return listOf(
        Note(
            id = 1,
            title = "Doctor appointment",
            createdAt = now - 2 * hour,
            durationSeconds = 754,
            audioPath = "",
            transcript = "Full transcript goes here...",
            summary = "Blood test results are normal. Follow-up in three months.",
        ),
        Note(
            id = 2,
            title = "Project meeting",
            createdAt = now - 26 * hour,
            durationSeconds = 1830,
            audioPath = "",
            transcript = null,
            summary = "Agreed on splitting tasks. Presentation deadline is Friday.",
        ),
        Note(
            id = 3,
            title = null,
            createdAt = now - 72 * hour,
            durationSeconds = 95,
            audioPath = "",
            transcript = null,
            summary = null,
        ),
    )
}