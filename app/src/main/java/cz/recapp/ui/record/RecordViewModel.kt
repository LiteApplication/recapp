package cz.recapp.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RecordViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(RecordUiState(pendingNotes = 67))
    val uiState: StateFlow<RecordUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    fun onRecordClick() {
        if (_uiState.value.isRecording) stop() else start()
    }

    private fun start() {
        _uiState.update { it.copy(isRecording = true, seconds = 0) }
        timerJob = viewModelScope.launch {
            // for this we will have to use the actual recording status I guess
            while (true) {
                delay(1000)
                _uiState.update { it.copy(seconds = it.seconds + 1) }
            }
        }
    }

    private fun stop() {
        timerJob?.cancel()
        _uiState.update { it.copy(isRecording = false) }
    }
}
