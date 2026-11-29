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
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import cz.recapp.RecappApp
import cz.recapp.data.LocalModel
import cz.recapp.data.installedFromPlay
import cz.recapp.ui.components.ConfirmDialog
import cz.recapp.ui.components.NoteListRow
import cz.recapp.ui.components.NoteSummaryCard
import cz.recapp.ui.components.NoteSurface
import cz.recapp.ui.components.RecappTopBar
import cz.recapp.ui.components.SectionLabel
import cz.recapp.ui.components.TranscribeNowButton
import cz.recapp.ui.settings.findActivity

/** The first-run intro, built from the same top bar, cards and rows as the rest of the app. */
@Composable
fun OnboardingScreen(onFinish: (Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val micGranted = { ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    // Whatever the answer, move on: recording asks again if the permission is still missing
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { step++ }
    var confirmMobileData by rememberSaveable { mutableStateOf(false) }
    val model = remember { LocalModel.fromId(context.getSharedPreferences("recapp", 0).getString("model_id", null)) }

    // On the Play version the download starts right here, Play does it in the background; otherwise Settings does it
    fun download() {
        val app = context.applicationContext as RecappApp
        if (installedFromPlay(context) && model.playPacks.isNotEmpty()) {
            app.downloader.startFromPlay(model, context.findActivity())
            onFinish(false)
        } else onFinish(true)
    }
    if (confirmMobileData) ConfirmDialog(
        title = "Download on mobile data?",
        text = "The model (about ${Formatter.formatShortFileSize(context, model.sizeBytes)}) will be downloaded over your mobile data. You can also download it later, over Wi-Fi.",
        confirmLabel = "Download",
        onConfirm = { confirmMobileData = false; download() },
        onDismiss = { confirmMobileData = false },
    )
    val titles = listOf("Record, then put the phone away", "Written up overnight, on this device", "Allow the microphone", "Search it, then hear it")
    val descriptions = listOf("Press Record and turn the screen off. Audio is saved on this device while you speak.", "While the phone charges, a local model turns speech into text and writes a short abstract. Nothing leaves the device.", "Recording starts only when you press Record, and the audio stays on this device.", "Search any word across your notes. Tap a line in a transcript to play the audio from that moment.")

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
                2 -> Unit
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
                Button(
                    onClick = {
                        val metered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
                        if (metered && installedFromPlay(context)) confirmMobileData = true else download()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Download the model") }
                OutlinedButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth()) { Text("Not now", style = MaterialTheme.typography.bodyLarge) }
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step > 0) OutlinedButton(onClick = { step-- }) { Text("Back", style = MaterialTheme.typography.bodyLarge) }
                if (step == 2 && !micGranted()) {
                    Button(onClick = { micLauncher.launch(android.Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.weight(1f)) { Text("Allow microphone") }
                } else Button(onClick = { step++ }, modifier = Modifier.weight(1f)) { Text("Next") }
            }
            Spacer(Modifier.height(16.dp))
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
