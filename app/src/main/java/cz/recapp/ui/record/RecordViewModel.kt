package cz.recapp.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cz.recapp.RecappApp
import cz.recapp.RecordingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class RecordViewModel(private val app: RecappApp) : ViewModel() {
    // The recording itself lives in RecordingController/RecordingService, not here, so it keeps
    // going (and the timer stays correct) when this ViewModel or the activity is destroyed.
    private val prefs = app.getSharedPreferences("recapp", 0)
    private val transcribeNow = MutableStateFlow(prefs.getBoolean("transcribe_now", false))

    // Follows the schedule chosen in Settings (2 = as soon as the recording ends)
    private val immediately = MutableStateFlow(prefs.getInt("transcribe_schedule", 0) == 2)
    private val prefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == "transcribe_schedule") immediately.value = p.getInt(key, 0) == 2
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onCleared() {
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
    }

    val uiState: StateFlow<RecordUiState> = combine(
        app.recorder.state,
        app.store.count,
        transcribeNow,
        immediately,
    ) { rec, saved, now, imm ->
        // Every saved recording is still waiting for transcription for now.
        RecordUiState(
            isRecording = rec.isRecording, seconds = rec.seconds, levels = rec.levels,
            pendingNotes = saved, transcribeNow = now, transcribeImmediately = imm,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordUiState())

    // Switches between "Transcribes tonight" and "Transcribe now" and remembers the choice.
    fun onTranscribeModeClick() {
        //TODO: The choice is only saved and shown; TranscriptionScheduler ignores it and follows the schedule from Settings
        val now = !transcribeNow.value
        transcribeNow.value = now
        prefs.edit().putBoolean("transcribe_now", now).apply()
    }

    fun onRecordClick() {
        if (app.recorder.state.value.isRecording) RecordingService.stop(app) else RecordingService.start(app)
    }
}