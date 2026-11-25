package cz.recapp.ui.debug

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.recapp.data.BackendChoice
import cz.recapp.ui.components.ConfirmDialog
import cz.recapp.ui.components.RecappBackTopBar
import cz.recapp.ui.components.SectionLabel

/** Debug-only playground: record up to 30 s, transcribe it, or prompt the local model directly. */
@Composable
fun DebugScreen(onBack: () -> Unit, onReplayIntro: () -> Unit, viewModel: DebugViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var prompt by rememberSaveable { mutableStateOf("Say hello in one short sentence.") }
    var withAudio by rememberSaveable { mutableStateOf(false) }

    var confirmUndo by remember { mutableStateOf(false) }
    if (confirmUndo) {
        ConfirmDialog(
            title = "Undo all transcriptions?",
            text = "Deletes the transcript and abstract of every note. The notes go back to waiting and can be transcribed again with the bolt.",
            confirmLabel = "Undo",
            onConfirm = { viewModel.undoTranscriptions(); confirmUndo = false },
            onDismiss = { confirmUndo = false },
        )
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startRecording()
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        RecappBackTopBar(title = "Settings", onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Text("Debug tools", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(state.modelStatus, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (state.activeBackend.isEmpty()) "Backend: not loaded yet" else "Backend in use: ${state.activeBackend}",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = viewModel::unloadModel, enabled = !state.busy) { Text("Unload model") }
            TextButton(onClick = viewModel::testEmbeddings, enabled = !state.busy) { Text("Test embeddings") }

            Spacer(Modifier.height(8.dp))
            SectionLabel("TEXT BACKEND", startPadding = 0.dp)
            BackendChoices(state.backend, enabled = !state.busy && !state.recording, onSelect = viewModel::setBackend)
            SectionLabel("AUDIO BACKEND", startPadding = 0.dp)
            BackendChoices(state.audioBackend, enabled = !state.busy && !state.recording, onSelect = viewModel::setAudioBackend)

            Spacer(Modifier.height(16.dp))
            SectionLabel("RECORD (MAX 30 S)", startPadding = 0.dp)
            Button(
                onClick = {
                    if (state.recording) viewModel.stopRecording()
                    else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) viewModel.startRecording()
                    else permission.launch(Manifest.permission.RECORD_AUDIO)
                },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (state.recording) "Stop" else "Record") }
            OutlinedButton(
                onClick = viewModel::loadTestAudio,
                enabled = !state.busy && !state.recording,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Use the bundled test audio") }
            Spacer(Modifier.height(8.dp))
            Text(
                if (state.hasAudio || state.recording) "%.1f s of audio ready".format(state.recordedSeconds) else "Nothing recorded yet",
                style = MaterialTheme.typography.bodySmall,
            )

            Spacer(Modifier.height(24.dp))
            SectionLabel("AUDIO FORMAT SENT TO THE MODEL", startPadding = 0.dp)
            AudioInput.entries.forEach { option ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = state.audioInput == option,
                            role = androidx.compose.ui.semantics.Role.RadioButton,
                            onClick = { viewModel.setAudioInput(option) },
                        ),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    RadioButton(selected = state.audioInput == option, onClick = null)
                    Text(option.label)
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = viewModel::transcribe,
                enabled = state.hasAudio && !state.busy && !state.recording,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Transcribe recording") }

            Spacer(Modifier.height(24.dp))
            SectionLabel("PROMPT", startPadding = 0.dp)
            OutlinedTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(checked = withAudio, onCheckedChange = { withAudio = it }, enabled = state.hasAudio)
                Text("Attach the recording")
            }
            Button(
                onClick = { viewModel.prompt(prompt, withAudio) },
                enabled = prompt.isNotBlank() && !state.busy && !state.recording,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Send prompt") }

            Spacer(Modifier.height(24.dp))
            SectionLabel("OUTPUT", startPadding = 0.dp)
            if (state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Working, the first run also loads the model...", style = MaterialTheme.typography.bodySmall)
            }
            if (state.stats.isNotEmpty()) Text(state.stats, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            SelectionContainer { Text(state.output, style = MaterialTheme.typography.bodyLarge) }
            Spacer(Modifier.height(24.dp))
            SectionLabel("NOTES", startPadding = 0.dp)
            OutlinedButton(
                onClick = { confirmUndo = true },
                enabled = !state.transcribing,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Undo transcriptions and abstracts") }
            if (state.transcribing) Text("Wait for the running transcription to finish.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(24.dp))
            SectionLabel("INTRO", startPadding = 0.dp)
            OutlinedButton(onClick = onReplayIntro, modifier = Modifier.fillMaxWidth()) { Text("Replay intro") }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackendChoices(selected: BackendChoice, enabled: Boolean, onSelect: (BackendChoice) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        BackendChoice.entries.forEachIndexed { i, choice ->
            SegmentedButton(
                selected = choice == selected,
                onClick = { onSelect(choice) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(i, BackendChoice.entries.size),
            ) { Text(choice.label) }
        }
    }
}
