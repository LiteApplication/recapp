package cz.recapp.ui.record

data class RecordUiState(
    val isRecording: Boolean = false,
    val seconds: Int = 0,
    val pendingNotes: Int = 0,
)
