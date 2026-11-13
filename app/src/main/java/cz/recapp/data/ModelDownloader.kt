package cz.recapp.data

import android.content.Context
import android.net.ConnectivityManager
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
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

/** The on-device models the user can choose from (public LiteRT-LM builds from litert-community). */
enum class LocalModel(
    val id: String,
    val title: String,
    val fileName: String,
    val sizeBytes: Long,
    val tagline: String,
) {
    E2B("e2b", "Gemma 4 E2B", "gemma-4-E2B-it.litertlm", 2_588_147_712L, "Faster, less accurate"),
    E4B("e4b", "Gemma 4 E4B", "gemma-4-E4B-it.litertlm", 3_659_530_240L, "Slower, more accurate");

    val url get() = "https://huggingface.co/litert-community/gemma-4-$suffix-it-litert-lm/resolve/main/$fileName"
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

    private val _states = MutableStateFlow(LocalModel.entries.associateWith { initialState(it) })
    val states: StateFlow<Map<LocalModel, ModelState>> = _states

    fun file(model: LocalModel) = File(dir, model.fileName)
    private fun partFile(model: LocalModel) = File(dir, model.fileName + ".part")

    private fun initialState(model: LocalModel): ModelState =
        if (file(model).length() == model.sizeBytes) ModelState.Ready else ModelState.Missing(partialBytes = partFile(model).length())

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
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_MODEL to model.id))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(model), ExistingWorkPolicy.KEEP, request)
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
    }

    fun delete(model: LocalModel) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(model))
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
