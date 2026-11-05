package cz.recapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import cz.recapp.ui.theme.Pangolin
import cz.recapp.ui.theme.surfaceRaisedLight
import cz.recapp.ui.theme.RecappTypography

@Composable
fun OnboardingScreen(onFinish: (Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf("Record, then put the phone away", "Written up overnight, on this device", "Two permissions,\nnothing more", "Search it, then hear it")
    val descriptions = listOf("Press Record and turn the screen off. Audio is saved on this device while you speak.", "While the phone charges, a local model turns speech into text and writes a short abstract. Nothing leaves the device.", "No audio is recorded now. Recording starts only when you press Record.", "Search any word across your notes. Tap a line in a transcript to play the audio from that moment.")
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${step + 1} of 4", modifier = Modifier.padding(top = 16.dp), style = RecappTypography.uiSmall)
            TextButton(onClick = { onFinish(false) }) { Text("Skip", style = RecappTypography.ui, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(28.dp))
            if (step == 1) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontFamily = Pangolin, fontWeight = FontWeight.Normal)) {
                            append("Written up")
                        }
                        append(" overnight, on this device")
                    },
                    style = RecappTypography.display
                )
            } else Text(titles[step], style = RecappTypography.display)
            Spacer(Modifier.height(14.dp))
            Text(descriptions[step], color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(if (step == 2) 30.dp else 100.dp))
            when (step) {
                0 -> {
                    Text("AFTER YOU PRESS STOP", style = RecappTypography.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier.layout { measurable, constraints ->
                            val gutter = 16.dp.roundToPx()
                            val placeable = measurable.measure(constraints.copy(
                                minWidth = constraints.maxWidth + gutter * 2,
                                maxWidth = constraints.maxWidth + gutter * 2
                            ))
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.placeRelative(-gutter, 0)
                            }
                        }.background(surfaceRaisedLight)
                    ) {
                        HorizontalDivider()
                        Column(Modifier.padding(16.dp)) {
                            Text("Today, 11:20", style = RecappTypography.noteTitle, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("03:12  ·", style = RecappTypography.uiSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("●  Waiting for tonight", style = RecappTypography.uiSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        HorizontalDivider()
                    }
                    Text("Saved. Transcription tonight.", style = RecappTypography.uiSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
                }
                1 -> {
                    Text("THE NEXT MORNING", style = RecappTypography.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    // The sample note spans the screen; its text keeps the page gutters.
                    Column(
                        Modifier.layout { measurable, constraints ->
                            val gutter = 16.dp.roundToPx()
                            val placeable = measurable.measure(constraints.copy(
                                minWidth = constraints.maxWidth + gutter * 2,
                                maxWidth = constraints.maxWidth + gutter * 2
                            ))
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.placeRelative(-gutter, 0)
                            }
                        }.background(surfaceRaisedLight)
                    ) {
                        HorizontalDivider()
                        Column(Modifier.padding(16.dp)) {
                            Text("We moved the signing to the fourteenth", style = RecappTypography.noteTitle)
                            Spacer(Modifier.height(12.dp))
                            Text("Yesterday, 18:42 · 01:18 · Transcribed", style = RecappTypography.uiSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider(Modifier.padding(vertical = 16.dp))
                            Text("ABSTRACT", style = RecappTypography.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("The notary moved the signing to the 14th at 10:00. The revised deed arrives Monday.", style = RecappTypography.ui, modifier = Modifier.padding(top = 8.dp))
                        }
                        HorizontalDivider()
                    }
                }
                2 -> {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
                    PermissionPanel(
                        title = "Microphone",
                        description = "Needed to record your voice. It is used only while you press Record, and the audio stays on this device.",
                        action = "Allow microphone",
                        onClick = { launcher.launch(android.Manifest.permission.RECORD_AUDIO) }
                    )
                    Spacer(Modifier.height(16.dp))
                    PermissionPanel(
                        title = "Battery optimisation",
                        description = "Turn it off for Recapp so the phone does not stop the work overnight. Transcription runs only while the phone is charging and you are not using it.",
                        action = "Turn off for Recapp",
                        onClick = { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    )
                    Text(
                        "You can change both at any time in your\nphone's settings.",
                        style = RecappTypography.uiSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
                else -> {
                    Text("IN A TRANSCRIPT", style = RecappTypography.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier.layout { measurable, constraints ->
                            val gutter = 16.dp.roundToPx()
                            val placeable = measurable.measure(constraints.copy(
                                minWidth = constraints.maxWidth + gutter * 2,
                                maxWidth = constraints.maxWidth + gutter * 2
                            ))
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.placeRelative(-gutter, 0)
                            }
                        }.background(surfaceRaisedLight)
                    ) {
                        HorizontalDivider()
                        TranscriptExampleRow("00:05", "I just got off the phone with the\nnotary.", false)
                        TranscriptExampleRow("00:19", "She will send the revised deed by\nMonday.", true)
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                    }
                    Text("The shaded line is the one playing.", style = RecappTypography.uiSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
                }
            }
        }
        Row(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { Box(Modifier.weight(1f).height(4.dp).background(if (it == step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp))) }
        }
        if (step == 3) {
            Button(onClick = { onFinish(true) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(7.dp)) { Text("Download the model") }
            OutlinedButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(7.dp)) { Text("Not now", style = RecappTypography.ui) }
        } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > 0) OutlinedButton(onClick = { step-- }, shape = RoundedCornerShape(7.dp)) { Text("Back", style = RecappTypography.ui) }
            Button(onClick = { step++ }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(7.dp)) { Text("Next") }
        }
    }
}

@Composable
private fun PermissionPanel(title: String, description: String, action: String, onClick: () -> Unit) {
    Column(
        Modifier.layout { measurable, constraints ->
            val gutter = 16.dp.roundToPx()
            val placeable = measurable.measure(constraints.copy(
                minWidth = constraints.maxWidth + gutter * 2,
                maxWidth = constraints.maxWidth + gutter * 2
            ))
            layout(constraints.maxWidth, placeable.height) {
                placeable.placeRelative(-gutter, 0)
            }
        }.background(surfaceRaisedLight)
    ) {
        HorizontalDivider()
        Column(Modifier.padding(16.dp)) {
            Text(title, style = RecappTypography.uiStrong, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(description, style = RecappTypography.uiSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(7.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(action, style = RecappTypography.ui, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun TranscriptExampleRow(time: String, text: String, highlighted: Boolean) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (highlighted) cz.recapp.ui.theme.surfaceSunkenLight else surfaceRaisedLight)
            .padding(horizontal = 16.dp, vertical = if (highlighted) 12.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            time,
            modifier = Modifier.width(40.dp).padding(top = 4.dp),
            style = RecappTypography.timestamp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlighted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text, modifier = Modifier.weight(1f), style = RecappTypography.noteBody, color = MaterialTheme.colorScheme.onSurface)
    }
}
