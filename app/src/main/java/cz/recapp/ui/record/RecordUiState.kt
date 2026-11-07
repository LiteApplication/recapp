package cz.recapp.ui.record

data class RecordUiState(
    val isRecording: Boolean = false,
    val seconds: Int = 0,
    val levels: List<Float> = emptyList(),
    val pendingNotes: Int = 0,
    val transcribeImmediately: Boolean = false, // settings: transcribe as soon as a recording ends, so no per-recording choice
    val transcribeNow: Boolean = false, // false: transcribe tonight while charging
)
