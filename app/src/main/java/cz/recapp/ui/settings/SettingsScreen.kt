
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cz.recapp.ui.components.RadioOptionGroup
import cz.recapp.ui.components.RecappBackTopBar
import androidx.compose.foundation.layout.safeDrawingPadding

@Composable
fun SettingsScreen(onBack: () -> Unit, backLabel: String = "Notes") {
    var wifiOnly by rememberSaveable { mutableStateOf(true) }
    val prefs = LocalContext.current.getSharedPreferences("recapp", 0)
    // 0 = at night while charging, 1 = while charging, 2 = as soon as the recording ends
    var schedule by rememberSaveable { mutableStateOf(prefs.getInt("transcribe_schedule", 0)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        RecappBackTopBar(title = backLabel, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
        ) {

        Text(
            "Local AI model",
            style = MaterialTheme.typography.headlineMedium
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
            style = MaterialTheme.typography.titleLarge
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
        Text("TRANSCRIBE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RadioOptionGroup(
            options = listOf("At night while charging", "While charging", "As soon as the recording ends"),
            selectedIndex = schedule,
            onSelect = {
                //TODO: Not implemented yet - only the choice is saved, nothing transcribes yet
                schedule = it
                prefs.edit().putInt("transcribe_schedule", it).apply()
            },
        )
        Spacer(Modifier.height(24.dp))
        Text("Until the model is ready, recordings are saved and wait.", style = MaterialTheme.typography.bodySmall)
    }
        }
}
