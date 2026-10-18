package cz.recapp.ui.record

import android.content.res.Configuration
import android.util.Log
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.recapp.R
import cz.recapp.TAG
import cz.recapp.ui.components.MainScreen
import cz.recapp.ui.components.PendingNotesLink
import cz.recapp.ui.components.RecordButton
import cz.recapp.ui.theme.RecappTheme
import cz.recapp.ui.theme.RecappTypography

@Composable
fun RecordScreen(viewModel: RecordViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RecordContent(state = state, onRecordClick = viewModel::onRecordClick)
}

@Composable
fun RecordContent(state: RecordUiState, onRecordClick: () -> Unit) {
    MainScreen(
        title = stringResource(R.string.record),
        footer = {
            PendingNotesLink(
                count = state.pendingNotes,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                onClick = {
                    Log.e(
                        TAG,
                        "RecordContent: please purchase the subscription to access pending nodes",
                    )
                }
            )
        }
    ) {
        Text(
            text = formatTime(state.seconds),
            style = RecappTypography.timer,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        RecordButton(isRecording = state.isRecording, onClick = onRecordClick)
        Text(
            text = if (state.isRecording) stringResource(R.string.recording_press_to_stop) else stringResource(R.string.press_record_to_start),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun formatTime(totalSeconds: Int): String =
    "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)

@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES, name = "RecordDark", showSystemUi = true)
@Preview(uiMode = Configuration.UI_MODE_NIGHT_NO, name = "RecordLight", showSystemUi = true)
@Composable
fun RecordContentPreview() {
    RecappTheme {
        RecordContent(
            RecordUiState(isRecording = true, seconds = 83, pendingNotes = 2), onRecordClick = {})
    }
}
