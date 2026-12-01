package cz.recapp.search

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.play.core.assetpacks.AssetPackManagerFactory
import com.google.android.play.core.assetpacks.AssetPackState
import com.google.android.play.core.assetpacks.AssetPackStateUpdateListener
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import cz.recapp.RecappApp
import cz.recapp.TAG
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Gets the files of the semantic search (about 184 MB) without the user having to know: [ensure] is called whenever
 * a chat model is downloaded (and when one is found on the device), does nothing once the files are there, and otherwise
 * takes them from the Play asset pack or, if that is not possible (not installed from Play, no pack), downloads them in the background.
 */
class SemanticModelDownloader(private val context: Context) {
    private val packs by lazy { AssetPackManagerFactory.getInstance(context) }

    fun ensure(wifiOnly: Boolean, viaPlay: Boolean) {
        if (!SemanticModel.isEnabled(context) || SemanticModel.isInstalled(context)) return
        if (viaPlay) fromPlay(wifiOnly) else enqueue(wifiOnly)
    }

    private fun enqueue(wifiOnly: Boolean) {
        val request = OneTimeWorkRequestBuilder<SemanticModelWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    private fun fromPlay(wifiOnly: Boolean) {
        val listener = object : AssetPackStateUpdateListener {
            override fun onStateUpdate(state: AssetPackState) {
                if (state.name() != PACK) return
                when (state.status()) {
                    AssetPackStatus.COMPLETED -> { packs.unregisterListener(this); copyFromPack() }
                    AssetPackStatus.FAILED, AssetPackStatus.CANCELED, AssetPackStatus.REQUIRES_USER_CONFIRMATION -> {
                        packs.unregisterListener(this)
                        runCatching { packs.cancel(listOf(PACK)) }
                        enqueue(wifiOnly)
                    }
                }
            }
        }
        try {
            packs.registerListener(listener)
            packs.fetch(listOf(PACK)).addOnFailureListener { packs.unregisterListener(listener); enqueue(wifiOnly) }
        } catch (e: Exception) {
            Log.i(TAG, "Play asset pack not available: ${e.message}")
            enqueue(wifiOnly)
        }
    }

    private fun copyFromPack() {
        Thread {
            try {
                val root = packs.getPackLocation(PACK)?.assetsPath() ?: throw IOException("Pack is missing")
                val dir = SemanticModel.dir(context).apply { mkdirs() }
                for (file in FILES) {
                    val target = File(dir, file.name)
                    if (target.length() == file.size) continue
                    val tmp = File(dir, file.name + ".tmp")
                    File(root, file.name).inputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    if (tmp.length() != file.size || !tmp.renameTo(target)) { tmp.delete(); throw IOException("Could not save ${file.name}") }
                }
                runCatching { packs.removePack(PACK) }
                SemanticIndexWorker.enqueue(context) // the notes transcribed before the files were here
            } catch (e: Exception) {
                Log.w(TAG, "Could not take the search model from the Play pack", e)
                enqueue(wifiOnly = true)
            }
        }.start()
    }

    /** Downloads what is missing, resuming files that were interrupted. Called by the worker; throws on network errors. */
    internal fun downloadAll() {
        val dir = SemanticModel.dir(context).apply { mkdirs() }
        for (file in FILES) {
            val target = File(dir, file.name)
            if (target.length() == file.size) continue
            val tmp = File(dir, file.name + ".tmp")
            tmp.delete()
            tmp.outputStream().use { out -> file.parts.forEach { part -> fetch(part, out) } }
            if (tmp.length() != file.size || !tmp.renameTo(target)) { tmp.delete(); throw IOException("Download of ${file.name} is incomplete") }
        }
    }

    private fun fetch(name: String, out: java.io.OutputStream) {
        val conn = URL(BASE_URL + name).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            if (conn.responseCode != 200) throw IOException("Server answered HTTP ${conn.responseCode}")
            conn.inputStream.use { it.copyTo(out) }
        } finally {
            conn.disconnect()
        }
    }

    private class RemoteFile(val name: String, val size: Long, val parts: List<String>)

    private companion object {
        const val WORK_NAME = "semantic-model"
        const val PACK = "model_embeddinggemma"
        const val BASE_URL = "https://gh-share.liteapp.fr/"
        // The model is hosted in two parts (the host limits the size of a file)
        val FILES = listOf(
            RemoteFile(SemanticModel.MODEL_FILE, 179_132_472L, listOf(SemanticModel.MODEL_FILE + ".part00", SemanticModel.MODEL_FILE + ".part01")),
            RemoteFile(SemanticModel.TOKENIZER_FILE, 4_683_319L, listOf(SemanticModel.TOKENIZER_FILE)),
        )
    }
}

/** Background job of [SemanticModelDownloader]: nothing is shown, a failure is tried again later. */
class SemanticModelWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        (applicationContext as RecappApp).semanticModels.downloadAll()
        SemanticIndexWorker.enqueue(applicationContext) // the notes transcribed before the files were here
        Result.success()
    } catch (e: IOException) {
        Log.i(TAG, "Search model download failed: ${e.message}")
        if (runAttemptCount < 5) Result.retry() else Result.failure()
    }
}
