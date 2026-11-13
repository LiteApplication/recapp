package cz.recapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * This is the foreground service that ensures the app stays active even when leaving the app for the
 * to continue recording. The actual recording is not done here though.
 */
class RecordingService : Service() {
    private val recorder get() = (application as RecappApp).recorder

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            else -> { // ACTION_STOP, or a null/unknown intent
                recorder.stop()
                stopForegroundAndSelf()
            }
        }
        return START_NOT_STICKY // 'Do Not Revive' card for my process, RIP
    }

    private fun startRecording() {
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } catch (e: Exception) { // e.g. missing RECORD_AUDIO permission
            Log.e(TAG, "Could not enter foreground", e)
            stopSelf()
            return
        }
        if (!recorder.start()) stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // Swiping the app away, or the system tearing the service down: save what we have.
    override fun onTaskRemoved(rootIntent: Intent?) {
        recorder.stop()
        notifyStopped()
        stopForegroundAndSelf()
    }

    override fun onDestroy() {
        recorder.stop()
        super.onDestroy()
    }

    private fun notifyStopped() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(STOPPED_CHANNEL_ID, getString(R.string.recording_stopped_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            STOPPED_NOTIFICATION_ID,
            NotificationCompat.Builder(this, STOPPED_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle(getString(R.string.recording_stopped_title))
                .setContentText(getString(R.string.recording_stopped_text))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build()
        )
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.recording_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.recording_notification_title))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setUsesChronometer(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.stop_recording), stop)
            .build()
    }

    companion object {
        private const val ACTION_START = "cz.recapp.action.START_RECORDING"
        private const val ACTION_STOP = "cz.recapp.action.STOP_RECORDING"
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1
        private const val STOPPED_CHANNEL_ID = "recording_stopped"
        private const val STOPPED_NOTIFICATION_ID = 4

        fun start(context: Context) = ContextCompat.startForegroundService(
            context, Intent(context, RecordingService::class.java).setAction(ACTION_START)
        )

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }
    }
}