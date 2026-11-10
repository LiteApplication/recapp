package cz.recapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.recapp.ui.components.NoteListRow
import cz.recapp.ui.components.NoteSummaryCard
import cz.recapp.ui.components.NoteSurface
import cz.recapp.ui.components.RecappTopBar
import cz.recapp.ui.components.SectionLabel
import cz.recapp.ui.components.TranscribeNowButton

/** The first-run intro, built from the same top bar, cards and rows as the rest of the app. */
@Composable
fun OnboardingScreen(onFinish: (Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf("Record, then put the phone away", "Written up overnight, on this device", "Two permissions, nothing more", "Search it, then hear it")
    val descriptions = listOf("Press Record and turn the screen off. Audio is saved on this device while you speak.", "While the phone charges, a local model turns speech into text and writes a short abstract. Nothing leaves the device.", "No audio is recorded now. Recording starts only when you press Record.", "Search any word across your notes. Tap a line in a transcript to play the audio from that moment.")

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        RecappTopBar(title = "${step + 1} of 4", actions = {
            TextButton(onClick = { onFinish(false) }) {
                Text("Skip", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(16.dp))
            Text(titles[step], style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(14.dp))
            Text(descriptions[step], color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(32.dp))
            when (step) {
                0 -> {
                    SectionLabel("AFTER YOU PRESS STOP", startPadding = 0.dp)
                    Spacer(Modifier.height(8.dp))
                    NoteSurface {
                        NoteListRow(
                            title = "Voice memo",
                            meta = "Today · 11:20 · 3:12 · Waiting for tonight",
                            height = 72.dp,
                            onClick = {},
                            showDivider = false,
                            trailing = { TranscribeNowButton(onClick = {}) },
                        )
                    }
                    Text("Saved. Transcription tonight.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
                }
                1 -> {
                    SectionLabel("THE NEXT MORNING", startPadding = 0.dp)
                    Spacer(Modifier.height(8.dp))
                    NoteSummaryCard(
                        title = "Voice memo",
                        meta = "Yesterday · 1:18",
                        preview = "The notary moved the signing to the 14th at 10:00.",
                        unread = true,
                        onClick = {},
                        keyPoints = listOf("Sat 14 Nov, 10:00 · signing at the notary", "Mon 16 Nov · revised deed arrives"),
                    )
                }
                2 -> {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
                    PermissionCard(
                        title = "Microphone",
                        description = "Needed to record your voice. It is used only while you press Record, and the audio stays on this device.",
                        action = "Allow microphone",
                        onClick = { launcher.launch(android.Manifest.permission.RECORD_AUDIO) }
                    )
                    Spacer(Modifier.height(16.dp))
                    PermissionCard(
                        title = "Battery optimisation",
                        description = "Turn it off for Recapp so the phone does not stop the work overnight. Transcription runs only while the phone is charging and you are not using it.",
                        action = "Turn off for Recapp",
                        onClick = { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    )
                    Text(
                        "You can change both at any time in your phone's settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
                else -> {
                    SectionLabel("IN A TRANSCRIPT", startPadding = 0.dp)
                    Spacer(Modifier.height(8.dp))
                    NoteSurface {
                        TranscriptExampleRow("00:05", "I just got off the phone with the notary.", false)
                        TranscriptExampleRow("00:19", "She will send the revised deed by Monday.", true)
                    }
                    Text("The shaded line is the one playing.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(4) { Box(Modifier.weight(1f).height(4.dp).background(if (it == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp))) }
            }
            if (step == 3) {
                Button(onClick = { onFinish(true) }, modifier = Modifier.fillMaxWidth()) { Text("Download the model") }
                OutlinedButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth()) { Text("Not now", style = MaterialTheme.typography.bodyLarge) }
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step > 0) OutlinedButton(onClick = { step-- }) { Text("Back", style = MaterialTheme.typography.bodyLarge) }
                Button(onClick = { step++ }, modifier = Modifier.weight(1f)) { Text("Next") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PermissionCard(title: String, description: String, action: String, onClick: () -> Unit) {
    NoteSurface {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
                Text(action, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun TranscriptExampleRow(time: String, text: String, highlighted: Boolean) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            time,
            modifier = Modifier.width(40.dp).padding(top = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlighted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
