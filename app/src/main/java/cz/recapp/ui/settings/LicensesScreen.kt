package cz.recapp.ui.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import cz.recapp.ui.components.RecappBackTopBar
import cz.recapp.ui.components.SectionLabel

private data class License(val name: String, val owner: String, val license: String, val url: String)

private val libraries = listOf(
    License("AndroidX (Core, Lifecycle, Activity, Navigation, WorkManager, Media3)", "The Android Open Source Project", "Apache License 2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    License("Jetpack Compose and Material 3", "The Android Open Source Project", "Apache License 2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    License("Kotlin and kotlinx.coroutines", "JetBrains s.r.o.", "Apache License 2.0", "https://www.apache.org/licenses/LICENSE-2.0"),
    License("LiteRT-LM", "Google LLC", "Apache License 2.0", "https://github.com/google-ai-edge/LiteRT-LM/blob/main/LICENSE"),
    License("Play Asset Delivery", "Google LLC", "Android Software Development Kit License", "https://developer.android.com/studio/terms"),
)

private val models = listOf(
    License("Gemma (chat models) and EmbeddingGemma (search)", "Google LLC", "Gemma Terms of Use. The models run on this device and nothing is sent to Google.", "https://ai.google.dev/gemma/terms"),
)

/** The open source libraries and models Recapp is built on, each with its license; a tap opens the license text. */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    fun open(url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        RecappBackTopBar(title = "Open source licenses", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding()) {
            Spacer(Modifier.height(8.dp))
            SectionLabel("LIBRARIES", startPadding = 0.dp)
            libraries.forEach { Entry(it) { open(it.url) } }
            Spacer(Modifier.height(24.dp))
            SectionLabel("MODELS", startPadding = 0.dp)
            models.forEach { Entry(it) { open(it.url) } }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Entry(item: License, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp)) {
        Text(item.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(item.owner, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(item.license, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}
