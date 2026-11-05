package cz.recapp.ui.record

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.recapp.R
import cz.recapp.RecappApp
import cz.recapp.TAG
import cz.recapp.ui.components.MainScreen
import cz.recapp.ui.components.PendingNotesLink
import cz.recapp.ui.components.RecordButton
import cz.recapp.ui.theme.RecappTheme
import cz.recapp.ui.theme.RecappTypography

@Composable
fun RecordScreen(onNotesClick: () -> Unit = {},viewModel: RecordViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RecordContent(state = state, onRecordClick = viewModel::onRecordClick, onNotesClick = onNotesClick)
}

@Composable
fun RecordContent(state: RecordUiState, onRecordClick: () -> Unit, onNotesClick: () -> Unit = {}) {
    MainScreen(
        title = stringResource(R.string.record),
        selectedTab = 0,
        onTabSelected = { index ->
            if (index == 1) {
                onNotesClick()
            }
        },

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
        PendingNotesLink(count = state.pendingNotes, onClick = onNotesClick)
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
