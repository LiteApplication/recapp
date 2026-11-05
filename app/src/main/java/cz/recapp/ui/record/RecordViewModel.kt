package cz.recapp.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cz.recapp.RecappApp
import cz.recapp.RecordingService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class RecordViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(RecordUiState(pendingNotes = 2))
    val uiState: StateFlow<RecordUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    fun onRecordClick() {
        if (app.recorder.state.value.isRecording) RecordingService.stop(app) else RecordingService.start(app)
    }
}