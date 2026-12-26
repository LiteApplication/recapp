package cz.recapp.data

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.android.play.core.assetpacks.AssetPackManagerFactory
import com.google.android.play.core.assetpacks.AssetPackState
import com.google.android.play.core.assetpacks.AssetPackStateUpdateListener
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** True when the app was installed by Google Play, the only case where the model can come from Play. */
fun installedFromPlay(context: Context): Boolean = runCatching {
    val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
    } else {
        @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(context.packageName)
    }
    installer == "com.android.vending"
}.getOrDefault(false)

/** The on-device models the user can choose from (public LiteRT-LM builds from litert-community). */
enum class LocalModel(
    val id: String,
    val title: String,
    val fileName: String,
    val sizeBytes: Long,
    val tagline: String,
    /** RAM the phone must have in total to offer the model. */
    val minTotalRam: Long,
    /**
     * RAM that must be free to load it on the CPU. For E4B less than its peak of about 3.2 GB: Android drops cached apps
     * to make room, which the free memory reported beforehand does not include.
     */
    val freeRamForCpu: Long,
    /** The same for the GPU or TPU, an estimate as the card leaves the GPU's own buffers out. */
    val freeRamForGpu: Long,
    /** Play Asset Delivery packs holding the model in order (a pack is 1.5 GB at most), empty when it is only on Hugging Face. */
    val playPacks: List<String> = emptyList(),
    /** Hugging Face commit the file is downloaded from; [sizeBytes] is its size there, so change them together. */
    private val revision: String,
    /** Size of the file that earlier versions of the app downloaded, which keeps working. */
    val previousSizeBytes: Long,
) {
    E2B("e2b", "Gemma 4 E2B", "gemma-4-E2B-it.litertlm", 2_481_831_936L, "Faster, less accurate", 0L, 1_800_000_000L, 2_500_000_000L, listOf("model_e2b_1", "model_e2b_2"),
        "c6a1202a829ddd234650c1adaebfa7215c935c8b", 2_588_147_712L),
    E4B("e4b", "Gemma 4 E4B", "gemma-4-E4B-it.litertlm", 3_486_040_064L, "Slower, more accurate", 10_000_000_000L, 2_000_000_000L, 4_000_000_000L, // 12 GB phones and up
        revision = "b36a48015f01c40eb6f973fc4dd3b7e67d1f734e", previousSizeBytes = 3_659_530_240L);

    /** The file of the model inside the pack with this index in [playPacks]. */
    fun packAsset(index: Int) = "$fileName.part${index + 1}"

    val url get() = "https://huggingface.co/litert-community/gemma-4-$suffix-it-litert-lm/resolve/$revision/$fileName"

    /** Named after the revision, so that a download is never resumed with the bytes of another file. */
    val partName get() = "$fileName.${revision.take(8)}.part"
    private val suffix get() = name

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: E2B
    }
}

sealed interface ModelState {
    data class Missing(val partialBytes: Long = 0) : ModelState
    data class Downloading(val bytes: Long, val total: Long) : ModelState
    data object Ready : ModelState
    data class Failed(val reason: String, val partialBytes: Long = 0) : ModelState
}

/**
 * Downloads a model into app storage. Resumes from the .part file if a download was stopped.
 * The download itself runs in a [ModelDownloadWorker] (expedited, shown as a foreground service) so it survives
 * leaving the app; its progress reaches the UI through [states], as the worker lives in the same process.
 */
class ModelDownloader(private val context: Context) {
    private val dir get() = File(context.filesDir, "models").also { it.mkdirs() }
    private val semanticModels get() = (context.applicationContext as cz.recapp.RecappApp).semanticModels

    private val _states = MutableStateFlow(LocalModel.entries.associateWith { initialState(it) })
    val states: StateFlow<Map<LocalModel, ModelState>> = _states

    fun file(model: LocalModel) = File(dir, model.fileName)
    private fun partFile(model: LocalModel) = File(dir, model.partName)

    private fun initialState(model: LocalModel): ModelState {
        // Left by earlier versions, which downloaded an unpinned file: complete if the file had already changed to the pinned one
        val old = File(dir, model.fileName + ".part")
        if (old.length() == model.sizeBytes) old.renameTo(file(model)) else old.delete()
        val size = file(model).length()
        return if (size == model.sizeBytes || size == model.previousSizeBytes) ModelState.Ready
        else ModelState.Missing(partialBytes = partFile(model).length())
    }

    private fun set(model: LocalModel, state: ModelState) {
        _states.value = _states.value + (model to state)
    }

    fun start(model: LocalModel, wifiOnly: Boolean) {
        if (_states.value[model] is ModelState.Downloading || _states.value[model] == ModelState.Ready) return
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm.activeNetwork == null) return set(model, ModelState.Failed("No internet connection", partFile(model).length()))
        if (wifiOnly && cm.isActiveNetworkMetered) {
            return set(model, ModelState.Failed("Connect to Wi-Fi, or turn off “Download on Wi-Fi only”", partFile(model).length()))
        }
        set(model, ModelState.Downloading(partFile(model).length(), model.sizeBytes))
        semanticModels.ensure(wifiOnly, viaPlay = false) // the files of the search come along, nobody has to know
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL to model.id))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(model), ExistingWorkPolicy.KEEP, request)
    }

    // --- Google Play (Play Asset Delivery) ---------------------------------------------------------------------

    private val packs by lazy { AssetPackManagerFactory.getInstance(context) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playStates = mutableMapOf<String, AssetPackState>()
    private var playModel: LocalModel? = null
    private var listening = false
    private var assembling: Job? = null

    private val playListener = AssetPackStateUpdateListener { state ->
        playModel?.let { onPlayState(it, state) }
    }

    /**
     * Gets the model from Play instead of Hugging Face. Only works when the app is installed from Play
     * (the download is done by Play, not by this app), so a failure leaves the Hugging Face download as the fallback.
     * The [activity] lets Play ask for the user's OK to use mobile data.
     */
    fun startFromPlay(model: LocalModel, activity: Activity?) {
        if (model.playPacks.isEmpty()) return
        if (_states.value[model] is ModelState.Downloading || _states.value[model] == ModelState.Ready) return
        playModel = model
        semanticModels.ensure(wifiOnly = true, viaPlay = true)
        synchronized(playStates) { playStates.clear() }
        set(model, ModelState.Downloading(0, model.sizeBytes))
        try {
            if (!listening) { packs.registerListener(playListener); listening = true }
            packs.fetch(model.playPacks)
                .addOnSuccessListener { result -> result.packStates().values.forEach { onPlayState(model, it, activity) } }
                .addOnFailureListener { failPlay(model, it.message) }
        } catch (e: Exception) {
            failPlay(model, e.message)
        }
    }

    @Suppress("DEPRECATION") // the replacement does not exist in the Play Asset Delivery library yet
    private fun onPlayState(model: LocalModel, state: AssetPackState, activity: Activity? = null) {
        val all = synchronized(playStates) {
            playStates[state.name()] = state
            model.playPacks.mapNotNull { playStates[it] }
        }
        if (all.size < model.playPacks.size) return
        when {
            all.any { it.status() == AssetPackStatus.FAILED } -> failPlay(model, "Google Play error ${all.first { it.status() == AssetPackStatus.FAILED }.errorCode()}")
            all.any { it.status() == AssetPackStatus.CANCELED } -> { stopListening(); set(model, ModelState.Missing(partFile(model).length())) }
            all.any { it.status() == AssetPackStatus.REQUIRES_USER_CONFIRMATION } ->
                if (activity != null) packs.showCellularDataConfirmation(activity) else failPlay(model, "Connect to Wi-Fi, or confirm mobile data in Google Play")
            all.all { it.status() == AssetPackStatus.COMPLETED } -> assemble(model)
            else -> {
                val total = all.sumOf { it.totalBytesToDownload() }
                if (total > 0) set(model, ModelState.Downloading(all.sumOf { it.bytesDownloaded() }, total))
            }
        }
    }

    private fun failPlay(model: LocalModel, reason: String?) {
        stopListening()
        set(model, ModelState.Failed("Could not download from Google Play (${reason ?: "unknown error"}). This only works for the Play Store version of the app.", partFile(model).length()))
    }

    private fun stopListening() {
        if (listening) { packs.unregisterListener(playListener); listening = false }
    }

    /** Joins the downloaded packs into the model file, then drops the packs so the model isn't stored twice. */
    private fun assemble(model: LocalModel) {
        if (assembling?.isActive == true) return
        assembling = scope.launch {
            try {
                val part = partFile(model)
                part.delete()
                if (dir.usableSpace < model.sizeBytes) throw IOException("Not enough free space (needs ${model.sizeBytes / 1_000_000} MB)")
                var done = 0L
                var lastUpdate = 0L
                java.io.FileOutputStream(part).use { out ->
                    val buf = ByteArray(1024 * 1024)
                    model.playPacks.forEachIndexed { i, pack ->
                        val root = packs.getPackLocation(pack)?.assetsPath() ?: throw IOException("Pack $pack is missing")
                        File(root, model.packAsset(i)).inputStream().use { input ->
                            while (true) {
                                ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                val now = System.currentTimeMillis()
                                if (now - lastUpdate > 250) { lastUpdate = now; set(model, ModelState.Downloading(done, model.sizeBytes)) }
                            }
                        }
                    }
                }
                if (part.length() != model.sizeBytes) { part.delete(); throw IOException("The Play download is incomplete") }
                if (!part.renameTo(file(model))) throw IOException("Could not save the model")
                set(model, ModelState.Ready)
                model.playPacks.forEach { runCatching { packs.removePack(it) } }
            } catch (e: CancellationException) {
                set(model, ModelState.Missing(partFile(model).length()))
                throw e
            } catch (e: Exception) {
                set(model, ModelState.Failed(e.message ?: "Could not save the model", partFile(model).length()))
            } finally {
                stopListening()
            }
        }
    }

    /** Runs the download until it ends, fails or the calling coroutine is cancelled. Called by the worker. */
    suspend fun run(model: LocalModel) {
        try {
            withContext(Dispatchers.IO) { download(model) }
            set(model, ModelState.Ready)
        } catch (e: CancellationException) {
            set(model, ModelState.Missing(partFile(model).length()))
            throw e
        } catch (e: Exception) {
            set(model, ModelState.Failed(e.message ?: "Download failed", partFile(model).length()))
        }
    }

    private fun workName(model: LocalModel) = "download-${model.id}"

    /** Stops the download but keeps what was downloaded so it can resume. */
    fun cancel(model: LocalModel) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(model))
        cancelPlay(model)
    }

    private fun cancelPlay(model: LocalModel) {
        if (model.playPacks.isEmpty()) return
        assembling?.cancel()
        runCatching { packs.cancel(model.playPacks) }
    }

    fun delete(model: LocalModel) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(model))
        cancelPlay(model)
        model.playPacks.forEach { runCatching { packs.removePack(it) } }
        file(model).delete()
        partFile(model).delete()
        set(model, ModelState.Missing())
    }

    private suspend fun download(model: LocalModel) {
        val part = partFile(model)
        var done = part.length()
        if (done > model.sizeBytes) { part.delete(); done = 0 }
        val free = dir.usableSpace
        if (free < model.sizeBytes - done) throw IOException("Not enough free space (needs ${(model.sizeBytes - done) / 1_000_000} MB)")

        val conn = URL(model.url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            if (done > 0) conn.setRequestProperty("Range", "bytes=$done-")
            val code = conn.responseCode
            if (code == 200) done = 0 // server ignored the range, start over
            else if (code != 206) throw IOException("Server answered HTTP $code")

            var lastUpdate = 0L
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, code == 206).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 250) {
                            lastUpdate = now
                            set(model, ModelState.Downloading(done, model.sizeBytes))
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (part.length() != model.sizeBytes) throw IOException("Download incomplete, try again to resume")
        if (!part.renameTo(file(model))) throw IOException("Could not save the model")
    }
}
