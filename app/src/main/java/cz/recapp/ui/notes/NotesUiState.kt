package cz.recapp.ui.notes

data class NotesUiState(
    val notes: List<Note> = emptyList(), //notes empty until loaded
    val selectedNoteId: Long? = null, // id of the opened note
)

