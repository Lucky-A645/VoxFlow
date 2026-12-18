package com.voxflow.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat
import com.voxflow.app.core.PendingAudioStore
import com.voxflow.app.core.PrefsStore
import com.voxflow.app.service.OverlayController

class VoxFlowApp : Application() {

    private lateinit var prefsStore: PrefsStore
    private lateinit var pendingAudioStore: PendingAudioStore
    private lateinit var overlayController: OverlayController

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        prefsStore = PrefsStore(this)
        pendingAudioStore = PendingAudioStore(this)
        overlayController = OverlayController(this, prefsStore, pendingAudioStore)
    }

    fun getPrefsStore(): PrefsStore = prefsStore
    fun getPendingAudioStore(): PendingAudioStore = pendingAudioStore
    fun getOverlayController(): OverlayController = overlayController

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "voxflow_recording",
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
}