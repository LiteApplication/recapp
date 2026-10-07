package cz.recapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import cz.recapp.ui.theme.RecappTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RecappTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ModelOutputText(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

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
                        val response = conversation.sendMessage("Hello") // Doesn't really matter with the test model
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

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun GreetingPreview() {
    RecappTheme {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            Text(
                text = "Sample Model Output Preview",
                modifier = Modifier.padding(innerPadding).padding(16.dp)
            )
        }
    }
}
