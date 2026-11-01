package cz.recapp.ui.notes

data class NotesUiState(
    val notes: List<Note> = emptyList(), //notes empty until loaded
)