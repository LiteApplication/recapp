package cz.recapp.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import cz.recapp.MainActivity
import cz.recapp.R
import cz.recapp.RecappApp
import cz.recapp.TAG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Wakes the app up in the background (see [TranscriptionScheduler] for when) and transcribes the waiting notes.
 *
 * Android may stop a job at any time, e.g. when the charger is unplugged or after its time limit, and
 * WorkManager then runs it again once its constraints hold. That is safe because [TranscriptionManager] saves
 * every chunk as it goes: a restart only has to load the model again.
 *
 * Without input it transcribes every waiting note; with [KEY_NOTE_ID] (the bolt, see [enqueueNote]) just that one.
 */
class TranscriptionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val manager get() = (applicationContext as RecappApp).transcriptions
    private val store get() = (applicationContext as RecappApp).store

    override suspend fun doWork(): Result {
        val noteId = inputData.getLong(KEY_NOTE_ID, -1)
        if (noteId < 0 && store.pendingNotes().isEmpty()) return Result.success()
        Log.i(TAG, "Background transcription started, ${if (noteId >= 0) "note $noteId" else "${store.pendingNotes().size} note(s) waiting"}")
        // Android 12+ only lets some jobs (the expedited ones) become a foreground service from the background
        var label = if (noteId >= 0) "Transcribing a note" else "Transcribing notes"
        tryForeground(label)
        try {
            coroutineScope {
                // The bar follows the chunks of the note being transcribed, but is redrawn once a second at most
                val progress = launch {
                    manager.states.collect { states ->
                        val running = states.values.filterIsInstance<TranscriptionState.Running>().firstOrNull()
                        if (running != null && running.total > 0) tryForeground(label, running.done, running.total)
                        delay(1000)
                    }
                }
                try {
                    if (noteId >= 0) {
                        manager.transcribeOne(noteId, inputData.getString(KEY_AUDIO_PATH).orEmpty(), inputData.getLong(KEY_RECORDED_AT, 0))
                    } else manager.transcribePending { n, total ->
                        label = if (total > 1) "Transcribing note $n of $total" else "Transcribing a note"
                        tryForeground(label)
                    }
                } finally {
                    progress.cancel()
                }
            }
        } catch (e: ModelLoadException) {
            // Short on memory, the queued run of all the notes tries again later; a single note (the bolt) stays waiting
            // for that run. After a crash there is nothing to retry.
            return if (e is LowMemoryException && noteId < 0) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            Log.i(TAG, "Background transcription stopped, it continues at the next chunk")
            throw e
        }
        Log.i(TAG, "Background transcription finished")
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info("Transcribing notes")

    private suspend fun tryForeground(text: String, done: Int = 0, total: Int = 0) {
        try {
            setForeground(info(text, done, total))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i(TAG, "Not allowed to run as a foreground service here: ${e.message}")
        }
    }

    /** A bar that fills as [done] of [total] steps pass, or just moves while [total] is not known yet. */
    private fun info(text: String, done: Int = 0, total: Int = 0): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Transcription", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            applicationContext, 0, Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(text)
            .setContentText("On this device, nothing leaves the phone")
            .setContentIntent(open)
            .setOngoing(true)
            .setProgress(total, done, total == 0)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    companion object {
        private const val KEY_NOTE_ID = "note_id"
        private const val KEY_AUDIO_PATH = "audio_path"
        private const val KEY_RECORDED_AT = "recorded_at"

        /** Runs as soon as possible (expedited), one note at a time; tapping the bolt twice doesn't queue it twice. */
        fun enqueueNote(context: Context, noteId: Long, audioPath: String, recordedAt: Long) {
            val request = OneTimeWorkRequestBuilder<TranscriptionWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setInputData(workDataOf(KEY_NOTE_ID to noteId, KEY_AUDIO_PATH to audioPath, KEY_RECORDED_AT to recordedAt))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("transcribe-note-$noteId", ExistingWorkPolicy.KEEP, request)
        }

        private const val CHANNEL_ID = "transcription"
        private const val NOTIFICATION_ID = 2
    }
}
