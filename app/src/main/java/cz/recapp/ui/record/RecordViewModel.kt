package cz.recapp.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cz.recapp.RecappApp
import cz.recapp.RecordingService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class RecordViewModel(private val app: RecappApp) : ViewModel() {
    // The recording itself lives in RecordingController/RecordingService, not here, so it keeps
    // going (and the timer stays correct) when this ViewModel or the activity is destroyed.
    val uiState: StateFlow<RecordUiState> = combine(
        app.recorder.state,
        app.store.count,
    ) { rec, saved ->
        // Every saved recording is still waiting for transcription for now.
        RecordUiState(isRecording = rec.isRecording, seconds = rec.seconds, pendingNotes = saved)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordUiState())

    fun onRecordClick() {
        if (app.recorder.state.value.isRecording) RecordingService.stop(app) else RecordingService.start(app)
    }
}