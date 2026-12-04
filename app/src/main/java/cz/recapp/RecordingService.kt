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
import android.os.SystemClock
import android.widget.RemoteViews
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

    override fun onDestroy() {
        recorder.stop()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel(OLD_CHANNEL_ID) // was IMPORTANCE_LOW, which hid the notification in the silent section
        nm.createNotificationChannel(
            // Normal importance so it shows at the top, but no sound or vibration
            NotificationChannel(CHANNEL_ID, getString(R.string.recording_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Custom body in the system's own decorated frame, so it keeps the phone's theme (and Material You colors)
        val base = SystemClock.elapsedRealtime()
        fun body(layout: Int) = RemoteViews(packageName, layout).apply {
            setChronometer(R.id.notification_timer, base, null, true)
            setOnClickPendingIntent(R.id.notification_stop, stop)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_mic)
            .setContentTitle(getString(R.string.recording_notification_title))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(body(R.layout.notification_recording_compact))
            .setCustomBigContentView(body(R.layout.notification_recording))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val ACTION_START = "cz.recapp.action.START_RECORDING"
        private const val ACTION_STOP = "cz.recapp.action.STOP_RECORDING"
        private const val OLD_CHANNEL_ID = "recording"
        private const val CHANNEL_ID = "recording_live"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) = ContextCompat.startForegroundService(
            context, Intent(context, RecordingService::class.java).setAction(ACTION_START)
        )

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }
    }
}