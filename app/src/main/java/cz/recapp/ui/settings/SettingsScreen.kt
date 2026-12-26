
package cz.recapp.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.text.format.Formatter
import cz.recapp.RecappApp
import cz.recapp.search.SemanticIndexWorker
import cz.recapp.data.LocalModel
import cz.recapp.data.ModelState
import cz.recapp.data.PREF_IGNORE_MEMORY_LIMITS
import cz.recapp.data.fitsDevice
import cz.recapp.data.forgetLoadCrashes
import cz.recapp.data.installedFromPlay
import cz.recapp.data.memoryLimitsIgnored
import cz.recapp.data.selectedModel
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import cz.recapp.ui.components.ConfirmDialog
import cz.recapp.ui.components.RadioOptionGroup
import cz.recapp.ui.components.RecappBackTopBar
import cz.recapp.ui.components.SectionLabel
import cz.recapp.ui.components.SwitchRow
import cz.recapp.ui.debug.DebugToolsButton

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Suppress("DEPRECATION") // no replacement, it is the system switch itself
private fun readTouchFeedback(context: Context) =
    android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0

@Composable
fun SettingsScreen(onBack: () -> Unit, backLabel: String = "Notes", onDebugClick: () -> Unit = {}, onLicensesClick: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("recapp", 0)
    val downloader = (context.applicationContext as RecappApp).downloader
    var model by rememberSaveable { mutableStateOf(selectedModel(context)) }
    var ignoreLimits by rememberSaveable { mutableStateOf(memoryLimitsIgnored(context)) }
    var confirmIgnoreLimits by rememberSaveable { mutableStateOf(false) }
    fun setIgnoreLimits(ignore: Boolean) {
        ignoreLimits = ignore
        if (ignore) forgetLoadCrashes(context) // asking to try anyway includes what crashed before
        prefs.edit().putBoolean(PREF_IGNORE_MEMORY_LIMITS, ignore).apply()
        model = selectedModel(context) // a model that is too big can't stay selected once the limits are back
    }
    val states = downloader.states.collectAsState().value
    // A model too big for this phone is not offered; it only stays listed while it takes up storage, so it can be deleted
    val models = LocalModel.entries.filter { it.fitsDevice(context) || states.getValue(it) != ModelState.Missing() }
    val state = states.getValue(model)
    // Android's own "Touch feedback" switch; when it is off the app has no haptics to offer, so the setting is hidden
    var systemTouchFeedback by remember { mutableStateOf(readTouchFeedback(context)) }
    DisposableEffect(context) {
        @Suppress("DEPRECATION") val uri = android.provider.Settings.System.getUriFor(android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED)
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { systemTouchFeedback = readTouchFeedback(context) }
        }
        context.contentResolver.registerContentObserver(uri, false, observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    var toDelete by remember { mutableStateOf<LocalModel?>(null) }
    var wifiOnly by rememberSaveable { mutableStateOf(prefs.getBoolean("wifi_only", true)) }
    var haptics by rememberSaveable { mutableStateOf(prefs.getBoolean("haptics", true)) }
    var smartSearch by rememberSaveable { mutableStateOf(prefs.getBoolean("smart_search", true)) }
    var smartDates by rememberSaveable { mutableStateOf(prefs.getBoolean("smart_dates", false)) }
    // 0 = at night while charging, 1 = while charging, 2 = as soon as the recording ends
    var schedule by rememberSaveable { mutableStateOf(prefs.getInt("transcribe_schedule", 0)) }

    // Whether Android's battery optimisation is already off for this app; re-read when coming back from its settings screen
    fun readUnrestricted() = context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    var unrestricted by remember { mutableStateOf(readUnrestricted()) }
    DisposableEffect(context) {
        val owner = context.findActivity() as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) unrestricted = readUnrestricted() }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    toDelete?.let { m ->
        ConfirmDialog(
            title = "Delete ${m.title}?",
            text = "The model will be removed from this device. You will need to download it again (${Formatter.formatShortFileSize(context, m.sizeBytes)}) to transcribe.",
            confirmLabel = "Delete",
            onConfirm = { downloader.delete(m); toDelete = null },
            onDismiss = { toDelete = null },
        )
    }

    if (confirmIgnoreLimits) ConfirmDialog(
        title = "Ignore memory limits?",
        text = "Loading a model without enough memory can freeze the phone and make Android close Recapp. You can turn this off again at any time.",
        confirmLabel = "Ignore limits",
        onConfirm = { setIgnoreLimits(true); confirmIgnoreLimits = false },
        onDismiss = { confirmIgnoreLimits = false },
    )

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

        SectionLabel("CHOOSE A MODEL", startPadding = 0.dp)
        RadioOptionGroup(
            options = models.map { it.title },
            supporting = models.map {
                val note = if (it.fitsDevice(context)) it.tagline else "Too big for this phone"
                "$note · ${Formatter.formatShortFileSize(context, it.sizeBytes)}"
            },
            selectedIndex = models.indexOf(model),
            enabled = state !is ModelState.Downloading,
            onSelect = {
                if (models[it].fitsDevice(context)) {
                    model = models[it]
                    prefs.edit().putString("model_id", model.id).apply()
                }
            },
            titleSuffix = {
                if (states.getValue(models[it]) == ModelState.Ready) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Downloaded",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp).size(18.dp),
                    )
                }
            },
            trailing = {
                if (states.getValue(models[it]) == ModelState.Ready || !models[it].fitsDevice(context)) {
                    IconButton(onClick = { toDelete = models[it] }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete ${models[it].title}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
        )

        SwitchRow(
            label = "Ignore memory limits",
            checked = ignoreLimits,
            onCheckedChange = { if (it) confirmIgnoreLimits = true else setIgnoreLimits(false) },
        )
        Text(
            "Offers every model and loads it even when too little memory seems free.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Everything about downloading only matters while the selected model is not on the device yet
        if (state != ModelState.Ready) {
        Spacer(Modifier.height(24.dp))

        LinearProgressIndicator(
            progress = {
                when (val st = state) {
                    is ModelState.Downloading -> st.bytes.toFloat() / st.total
                    ModelState.Ready -> 1f
                    is ModelState.Missing -> st.partialBytes.toFloat() / model.sizeBytes
                    is ModelState.Failed -> st.partialBytes.toFloat() / model.sizeBytes
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))
        Text(
            when (val st = state) {
                is ModelState.Downloading ->
                    "Downloading ${Formatter.formatShortFileSize(context, st.bytes)} of ${Formatter.formatShortFileSize(context, st.total)}"
                ModelState.Ready -> ""
                is ModelState.Missing ->
                    if (st.partialBytes > 0) "Download paused at ${Formatter.formatShortFileSize(context, st.partialBytes)}" else "Model not downloaded"
                is ModelState.Failed -> st.reason
            },
            color = if (state is ModelState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )

        Spacer(Modifier.height(16.dp))

        when (state) {
            is ModelState.Downloading -> OutlinedButton(onClick = { downloader.cancel(model) }, modifier = Modifier.fillMaxWidth()) {
                Text("Pause download")
            }
            ModelState.Ready -> Unit
            else -> Button(onClick = { downloader.start(model, wifiOnly) }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if ((state as? ModelState.Missing)?.partialBytes?.let { it > 0 } == true ||
                        (state as? ModelState.Failed)?.partialBytes?.let { it > 0 } == true
                    ) "Resume download" else "Download ${model.title}"
                )
            }
        }
        // Optional second source, so the model can come from Google Play instead of Hugging Face
        if (model.playPacks.isNotEmpty() && state !is ModelState.Downloading && installedFromPlay(context)) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { downloader.startFromPlay(model, context.findActivity()) }, modifier = Modifier.fillMaxWidth()) {
                Text("Download from Google Play")
            }
        }

        Spacer(Modifier.height(32.dp))
        HorizontalDivider()

        SwitchRow(
            label = "Download on Wi-Fi only",
            checked = wifiOnly,
            onCheckedChange = { wifiOnly = it; prefs.edit().putBoolean("wifi_only", it).apply() },
        )

        HorizontalDivider()
        }

        Spacer(Modifier.height(24.dp))
        SectionLabel("TRANSCRIBE", startPadding = 0.dp)
        RadioOptionGroup(
            options = listOf("At night while charging", "While charging", "As soon as the recording ends"),
            selectedIndex = schedule,
            onSelect = {
                schedule = it
                prefs.edit().putInt("transcribe_schedule", it).apply()
                (context.applicationContext as RecappApp).scheduler.schedule(replace = true)
            },
        )
        // Charging at night is reliable as is; the other choices run when the phone may be on battery, where Android can hold them back
        if (schedule != 0 && !unrestricted) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Recommended: set Recapp's battery usage to Unrestricted so Android does not stop or delay transcription.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    // Opens Recapp's own "App info" page, where Battery is one tap away
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Open Recapp's app info") }
        }
        if (state != ModelState.Ready) {
            Spacer(Modifier.height(24.dp))
            Text("Until the model is ready, recordings are saved and wait.", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(24.dp))
        SectionLabel("SMART FEATURES", startPadding = 0.dp)
        SwitchRow(
            label = "Smart search",
            checked = smartSearch,
            onCheckedChange = {
                smartSearch = it
                prefs.edit().putBoolean("smart_search", it).apply()
                // Turned back on: fetch the search files if they were never downloaded
                if (it) {
                    (context.applicationContext as RecappApp).semanticModels.ensure(prefs.getBoolean("wifi_only", true), viaPlay = false)
                    SemanticIndexWorker.enqueue(context)
                }
            },
        )
        Text(
            "Finds notes by meaning, not only by the exact words, using a small model on this device. When off, the search only matches the words you type. Notes you already have are prepared for it in the background.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        SwitchRow(
            label = "Smart date recognition",
            checked = smartDates,
            onCheckedChange = { smartDates = it; prefs.edit().putBoolean("smart_dates", it).apply() },
        )
        Text(
            "Works out exact dates from phrases like \"next Friday\" or \"in three days\" so a reminder can be added to your calendar. When off, the model only lists the things to remember, with their dates as it heard them. Applies to notes transcribed from now on.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "The model can, and probably will, make mistakes. Always check the dates and times before relying on them.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (systemTouchFeedback) {
        Spacer(Modifier.height(24.dp))
        SectionLabel("FEEL", startPadding = 0.dp)
        SwitchRow(
            label = "Haptic feedback",
            checked = haptics,
            onCheckedChange = { haptics = it; prefs.edit().putBoolean("haptics", it).apply() },
        )
        Text(
            "Subtle vibrations as buttons move. Turned off while recording.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        }
        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Text(
            "Open source licenses",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onLicensesClick).padding(vertical = 16.dp),
        )
        HorizontalDivider()
        DebugToolsButton(onClick = onDebugClick) // debug builds only
        Spacer(Modifier.height(24.dp))
    }
        }
}
