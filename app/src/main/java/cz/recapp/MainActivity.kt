package cz.recapp

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import kotlin.concurrent.thread
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import cz.recapp.ui.RecappApp
import cz.recapp.ui.record.RecordScreen
import cz.recapp.ui.theme.RecappTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    /** Set when a notification asked for the notes page, cleared once the navigation has happened. */
    private var openNotes by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            importSharedAudio(intent)
            readOpenNotes(intent)
        }
        setContent {
            RecappTheme {
                RecappApp(openNotes = openNotes, onOpenNotesHandled = { openNotes = false })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        importSharedAudio(intent)
        readOpenNotes(intent)
    }

    private fun readOpenNotes(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOTES, false) == true) {
            openNotes = true
            intent.removeExtra(EXTRA_OPEN_NOTES) // not again after a rotation
        }
    }

    companion object {
        /** Put on the intent of the "transcription done" notification, to land on the notes page. */
        const val EXTRA_OPEN_NOTES = "cz.recapp.extra.OPEN_NOTES"
    }

    /** Turns audio shared from another app into notes, transcription is then scheduled like for a recording. */
    @Suppress("DEPRECATION")
    private fun importSharedAudio(intent: Intent?) {
        val uris: List<Uri> = when (intent?.action) {
            Intent.ACTION_SEND -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_STREAM)
            )
            Intent.ACTION_SEND_MULTIPLE ->
                if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                else intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            else -> return
        }
        intent?.action = null // don't import again if the intent is delivered twice
        if (uris.isEmpty()) return
        val app = application as RecappApp
        thread {
            val imported = uris.count { app.store.importAudio(app, it) }
            runOnUiThread {
                val text = if (imported == 0) getString(R.string.import_failed)
                else resources.getQuantityString(R.plurals.imported_notes, imported, imported)
                Toast.makeText(this, text, Toast.LENGTH_LONG).show()
            }
        }
    }
}


// We should move that to an ai/ folder and split the generation from the model loading and
// the displaying (because we will never render anything in realtime with the model)
// we could also use an embedding model for vector search in the notes and get free semantic search
// from the already downloaded model.
@Composable
fun ModelOutputText(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var modelOutputText by remember { mutableStateOf("Initializing model...") }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val modelFile = File(context.filesDir, "stupid-gemma.litertlm")
                if (!modelFile.exists()) {
                    context.assets.open("stupid-gemma.litertlm").use { input ->
                        FileOutputStream(modelFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }

                val engineConfig = EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.CPU() // max compatibility for now, I'll see how to choose automatically between CPU, GPU and NPU later
                )
                Engine(engineConfig).use { engine ->
                    engine.initialize()
                    engine.createConversation().use { conversation ->
                        val response =
                            conversation.sendMessage("Hello") // Doesn't really matter with the test model
                        val text = response.contents.contents
                            .filterIsInstance<Content.Text>()
                            .joinToString("") { it.text }

                        withContext(Dispatchers.Main) {
                            modelOutputText = text.ifBlank { "No output received from model." }
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    modelOutputText = "Error running model: ${e.message}"
                }
            }
        }
    }

    Text(
        text = modelOutputText,
        modifier = modifier.padding(16.dp)
    )
}
