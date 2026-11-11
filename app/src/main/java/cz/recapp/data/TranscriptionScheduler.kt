package cz.recapp.data

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import cz.recapp.TAG
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Asks Android to wake the app up to transcribe the waiting notes, following the choice in Settings:
 * 0 = at night while charging (and the phone idle), 1 = while charging, 2 = as soon as the recording ends.
 * Android decides the exact moment, this only sets the conditions.
 */
class TranscriptionScheduler(private val context: Context, private val store: RecordingStore) {
    private val prefs = context.getSharedPreferences("recapp", 0)

    /**
     * Makes sure a run is queued if any note is waiting. A run that is already queued or going keeps its place
     * (it picks up new notes by itself) unless [replace] is set, which is for when the schedule was changed.
     */
    fun schedule(replace: Boolean = false) {
        val work = WorkManager.getInstance(context)
        if (store.pendingNotes().isEmpty()) {
            if (replace) work.cancelUniqueWork(NAME)
            return
        }
        val mode = prefs.getInt("transcribe_schedule", 0)
        val request = OneTimeWorkRequestBuilder<TranscriptionWorker>().apply {
            when (mode) {
                2 -> setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                else -> {
                    val constraints = Constraints.Builder().setRequiresCharging(true).setRequiresBatteryNotLow(true)
                    if (mode == 0) {
                        constraints.setRequiresDeviceIdle(true) // screen off, nobody using the phone
                        setInitialDelay(millisUntilNight(), TimeUnit.MILLISECONDS)
                    }
                    setConstraints(constraints.build())
                }
            }
        }.build()
        Log.i(TAG, "Scheduling background transcription, mode $mode")
        work.enqueueUniqueWork(NAME, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    /** 0 from 23:00 to 07:00, otherwise the time left until 23:00. */
    private fun millisUntilNight(now: Calendar = Calendar.getInstance()): Long {
        val hour = now.get(Calendar.HOUR_OF_DAY)
        if (hour >= NIGHT_START || hour < NIGHT_END) return 0
        val start = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, NIGHT_START); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        return start.timeInMillis - now.timeInMillis
    }

    private companion object {
        const val NAME = "transcribe-pending"
        const val NIGHT_START = 23
        const val NIGHT_END = 7
    }
}
