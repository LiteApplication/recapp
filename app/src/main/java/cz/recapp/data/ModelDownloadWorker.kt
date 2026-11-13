package cz.recapp.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import cz.recapp.MainActivity
import cz.recapp.RecappApp
import cz.recapp.TAG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Runs a model download for [ModelDownloader] as an expedited foreground job, so it keeps going in the background. */
class ModelDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val downloader get() = (applicationContext as RecappApp).downloader
    private val model get() = LocalModel.fromId(inputData.getString(KEY_MODEL))

    override suspend fun doWork(): Result {
        Log.i(TAG, "Model download started: ${model.title}")
        tryForeground(0, model.sizeBytes)
        coroutineScope {
            // The notification follows the progress the Settings screen sees, but not more than once a second
            val progress = launch {
                downloader.states.collect { states ->
                    (states[model] as? ModelState.Downloading)?.let { tryForeground(it.bytes, it.total) }
                    delay(1000)
                }
            }
            try {
                downloader.run(model)
            } catch (e: CancellationException) {
                Log.i(TAG, "Model download stopped, it can be resumed")
                throw e
            } finally {
                progress.cancel()
            }
        }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(0, model.sizeBytes)

    private suspend fun tryForeground(bytes: Long, total: Long) {
        try {
            setForeground(info(bytes, total))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i(TAG, "Not allowed to run as a foreground service here: ${e.message}")
        }
    }

    private fun info(bytes: Long, total: Long): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Model download", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            applicationContext, 0, Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val percent = if (total > 0) (bytes * 100 / total).toInt() else 0
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${model.title}")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, bytes == 0L)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    companion object {
        const val KEY_MODEL = "model"
        private const val CHANNEL_ID = "model-download"
        private const val NOTIFICATION_ID = 3
    }
}
