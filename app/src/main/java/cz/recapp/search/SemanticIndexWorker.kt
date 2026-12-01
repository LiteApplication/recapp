package cz.recapp.search

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import cz.recapp.RecappApp
import cz.recapp.TAG
import cz.recapp.data.NO_SPEECH

/**
 * Embeds the notes that are transcribed but not in the search index yet: the ones from before the model files were
 * downloaded, or from while Smart search was off. Only the embedding part of a transcription, so it is quick and
 * runs in the background without a notification. Every note is saved as it is done, a stopped run continues where it was.
 */
class SemanticIndexWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as RecappApp
        if (!SemanticModel.isEnabled(applicationContext) || !SemanticModel.isInstalled(applicationContext)) return Result.success()
        val items = app.store.transcripts.value.mapNotNull { (id, text) ->
            if (text.isBlank() || text == NO_SPEECH) return@mapNotNull null
            val analysis = app.store.analyses.value[id]
            SemanticSearch.IndexItem(id, app.store.titles.value[id] ?: analysis?.title, analysis?.let { it.abstract ?: it.brief }, text)
        }
        return try {
            val done = app.semantic.indexMissing(items)
            if (done > 0) Log.i(TAG, "Indexed $done note(s) for the search")
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Indexing the notes for the search failed", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        /** Does nothing when every note is indexed already, so it is cheap to call whenever something might have changed. */
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork("semantic-index", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<SemanticIndexWorker>().build())
        }
    }
}
