
package cz.recapp.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.safeDrawingPadding

@Composable
fun SettingsScreen(onBack: () -> Unit, backLabel: String = "Notes") {
    var wifiOnly by rememberSaveable { mutableStateOf(true) }
    var overnight by rememberSaveable { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .safeDrawingPadding()
    ) {
        TextButton(
            onClick = onBack,
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text("‹  $backLabel")
        }

        Spacer(Modifier.height(24.dp))

        Text(
            "Local AI model",
            style = MaterialTheme.typography.headlineLarge
        )

        Spacer(Modifier.height(16.dp))

        Text(
            "Transcripts and abstracts are made on this device. " +
                    "Download the model once; after that it works offline."
        )

        Spacer(Modifier.height(32.dp))

        HorizontalDivider()

        Spacer(Modifier.height(24.dp))

        Text(
            "Recapp on-device model",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(Modifier.height(16.dp))

        LinearProgressIndicator(
            progress = { 0f },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))
        Text("Model not downloaded")

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Download model")
        }

        Spacer(Modifier.height(32.dp))
        HorizontalDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Download on Wi-Fi only")
            Checkbox(
                checked = wifiOnly,
                onCheckedChange = { wifiOnly = it }
            )
        }

        HorizontalDivider()

        Spacer(Modifier.height(24.dp))
        Text("TRANSCRIBE", style = MaterialTheme.typography.labelSmall)
        var expanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(7.dp)) {
                Text(if (overnight) "At night while charging" else "While charging")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("At night while charging") }, onClick = { overnight = true; expanded = false })
                DropdownMenuItem(text = { Text("While charging") }, onClick = { overnight = false; expanded = false })
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Until the model is ready, recordings are saved and wait.", style = MaterialTheme.typography.bodySmall)
    }
}
