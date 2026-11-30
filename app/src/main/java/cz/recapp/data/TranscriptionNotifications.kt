package cz.recapp.data

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import cz.recapp.MainActivity

/** The "your note is ready" notification, one per transcribed note, named after the note. */
object TranscriptionNotifications {
    private const val CHANNEL_ID = "transcription_done"

    /** Skipped while the app is on screen, the list already shows the new text. */
    fun notifyDone(context: Context, noteId: Long, title: String) {
        val app = context.applicationContext
        val info = ActivityManager.RunningAppProcessInfo().also { ActivityManager.getMyMemoryState(it) }
        if (info.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return
        runCatching {
            val nm = app.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Finished transcriptions", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                app, 3, // not 0: the other notifications open the app without the notes page
                Intent(app, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_OPEN_NOTES, true)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            nm.notify(
                noteId.hashCode(),
                NotificationCompat.Builder(app, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
                    .setContentTitle(title)
                    .setContentText("Transcription done")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .build()
            )
        }
    }
}
