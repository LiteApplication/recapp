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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import cz.recapp.ui.haptics.LocalHaptics
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.recapp.R
import cz.recapp.RecappApp
import cz.recapp.TAG
import cz.recapp.ui.LocalIsShort
import cz.recapp.ui.LocalIsWide
import cz.recapp.ui.components.MainScreen
import androidx.compose.foundation.layout.widthIn
import cz.recapp.ui.components.RecordButton
import cz.recapp.ui.theme.RecappTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import cz.recapp.ui.components.LiveWaveform
import cz.recapp.ui.components.RecappTopBar
import cz.recapp.ui.components.StatusChip
import cz.recapp.ui.theme.RecappIcons
import cz.recapp.ui.theme.TimerStyle

@Composable
fun RecordScreen(
    onNotesClick: () -> Unit = {},
    viewModel: RecordViewModel = viewModel { RecordViewModel(this[APPLICATION_KEY] as RecappApp) }
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        // recording works even if the notification is hidden, we only really need RECORD_AUDIO for foreground recording
        if (granted[Manifest.permission.RECORD_AUDIO] == true) viewModel.onRecordClick()
    }

    RecordContent(
        state = state,
        onRecordClick = {
            val hasMic = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic || state.isRecording) {
                viewModel.onRecordClick()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                    )
                } else {
                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
            }
        },
        onNotesClick = onNotesClick,
        onTranscribeModeClick = viewModel::onTranscribeModeClick,
    )
}

@Composable
fun RecordContent(
    state: RecordUiState,
    onRecordClick: () -> Unit,
    onNotesClick: () -> Unit = {},
    onTranscribeModeClick: () -> Unit = {},
) {
    val haptics = LocalHaptics.current
    var wasRecording by remember { mutableStateOf(state.isRecording) }
    LaunchedEffect(state.isRecording) {
        if (wasRecording && !state.isRecording) haptics.settle()
        wasRecording = state.isRecording
    }
    val short = LocalIsShort.current // a phone held sideways: tighter, so everything still fits
    val wide = LocalIsWide.current
    MainScreen(
        topBar = {
            RecappTopBar(title = stringResource(R.string.app_name), wordmark = true) {
                // Always transcribing right away, so there is nothing to choose
                if (!state.transcribeImmediately) StatusChip(
                    text = stringResource(if (state.transcribeNow) R.string.transcribe_now else R.string.transcribes_tonight),
                    icon = if (state.transcribeNow) RecappIcons.Bolt else RecappIcons.Moon,
                    onClick = onTranscribeModeClick,
                )
            }
        },
        selectedTab = 0,
        onTabSelected = { index -> if (index == 1) onNotesClick() },
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (short) 12.dp else if (wide) 44.dp else 36.dp, Alignment.CenterVertically),
        ) {
            Text(
                text = formatTime(state.seconds),
                style = TimerStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().height(if (short) 64.dp else if (wide) 128.dp else 96.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                LiveWaveform(
                    isRecording = state.isRecording,
                    levels = state.levels,
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 20.dp),
                )
            }
            RecordButton(
                isRecording = state.isRecording,
                onClick = onRecordClick,
                level = state.levels.lastOrNull() ?: 0f,
            )
            AnimatedContent(
                targetState = state.isRecording,
                transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
                },
                label = "hint",
            ) { recording ->
                Text(
                    text = stringResource(if (recording) R.string.recording_press_to_stop else R.string.press_record_to_start),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatTime(totalSeconds: Int): String =
    "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)

@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES, name = "RecordDark", showSystemUi = true)
@Preview(uiMode = Configuration.UI_MODE_NIGHT_NO, name = "RecordLight", showSystemUi = true)
@Composable
fun RecordContentPreview() {
    RecappTheme {
        RecordContent(RecordUiState(isRecording = true, seconds = 83, levels = List(31) { (it % 7) / 7f }, pendingNotes = 2), onRecordClick = {})
    }
}
