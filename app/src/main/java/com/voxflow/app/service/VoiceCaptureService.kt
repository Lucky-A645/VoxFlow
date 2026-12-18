package com.voxflow.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.voxflow.app.R
import com.voxflow.app.audio.AudioCaptureEngine
import com.voxflow.app.ui.MainActivity

class VoiceCaptureService : Service() {

    private lateinit var audioCaptureEngine: AudioCaptureEngine
    private val NOTIFICATION_ID = 1001
    private val CHANNEL_ID = "voxflow_recording"

    override fun onCreate() {
        super.onCreate()
        audioCaptureEngine = AudioCaptureEngine()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForegroundWithNotification()
            audioCaptureEngine.startRecording()
        } catch (e: Exception) {
            // ForegroundServiceStartNotAllowedException or SecurityException on Android 14+
            // If we can't start FGS, stop self to avoid crash
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithNotification() {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.recording_in_progress))
            .setContentText(getString(R.string.tap_to_stop))
            .setSmallIcon(R.drawable.ic_notif_mic)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    fun stopCapture() {
        audioCaptureEngine.stopAndExtract()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        audioCaptureEngine.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}