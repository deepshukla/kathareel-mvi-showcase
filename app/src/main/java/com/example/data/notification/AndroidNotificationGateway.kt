package com.example.data.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.NotificationType
import com.example.domain.model.RealtimeNotificationEvent
import com.example.domain.repository.NotificationGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

private const val TAG = "KathaReelNotifications"

/**
 * Dual-delivery real-time notification gateway:
 * 1. Emits immediately into a reactive StateFlow for in-app real-time banners & notification center.
 * 2. Dispatches native Android system notifications across dedicated high/low priority channels
 *    (live export progress bar + voiceover/export completion alerts) when POST_NOTIFICATIONS is granted.
 */
class AndroidNotificationGateway(
    private val context: Context
) : NotificationGateway {

    private val _notifications = MutableStateFlow<List<RealtimeNotificationEvent>>(emptyList())
    override val notifications: StateFlow<List<RealtimeNotificationEvent>> = _notifications.asStateFlow()

    init {
        ensureChannelsCreated()
    }

    private fun ensureChannelsCreated() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

            val progressChannel = NotificationChannel(
                CHANNEL_EXPORT_PROGRESS,
                "Video Export Progress",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Live frame rendering and audio mixing progress notifications."
            }

            val eventsChannel = NotificationChannel(
                CHANNEL_STUDIO_EVENTS,
                "Studio Alerts & Voiceovers",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant alerts when Hindi AI voiceovers or exported MP4 videos finish."
            }

            manager.createNotificationChannel(progressChannel)
            manager.createNotificationChannel(eventsChannel)
        }
    }

    override fun postRealtimeNotification(
        title: String,
        message: String,
        type: NotificationType,
        progressPercent: Int?
    ) {
        val event = RealtimeNotificationEvent(
            id = UUID.randomUUID().toString(),
            title = title,
            message = message,
            type = type,
            progressPercent = progressPercent,
            timestampMillis = System.currentTimeMillis(),
            isRead = false
        )

        _notifications.update { current ->
            if (type == NotificationType.EXPORT_PROGRESS) {
                val withoutOldProgress = current.filterNot { it.type == NotificationType.EXPORT_PROGRESS }
                (listOf(event) + withoutOldProgress).take(MAX_HISTORY)
            } else {
                (listOf(event) + current).take(MAX_HISTORY)
            }
        }

        dispatchSystemNotification(event)
    }

    override fun markAllRead() {
        _notifications.update { list -> list.map { it.copy(isRead = true) } }
    }

    override fun dismissNotification(id: String) {
        _notifications.update { list -> list.filterNot { it.id == id } }
    }

    private fun dispatchSystemNotification(event: RealtimeNotificationEvent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        try {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val isProgress = event.type == NotificationType.EXPORT_PROGRESS
            val channelId = if (isProgress) CHANNEL_EXPORT_PROGRESS else CHANNEL_STUDIO_EVENTS
            val notificationId = when (event.type) {
                NotificationType.EXPORT_PROGRESS,
                NotificationType.EXPORT_COMPLETE,
                NotificationType.EXPORT_ERROR -> NOTIF_ID_EXPORT
                NotificationType.VOICEOVER_READY,
                NotificationType.SCRIPT_READY -> NOTIF_ID_VOICEOVER
                NotificationType.STUDIO_INFO -> NOTIF_ID_INFO
            }

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(event.title)
                .setContentText(event.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(event.message))
                .setContentIntent(pendingIntent)
                .setOnlyAlertOnce(isProgress)
                .setOngoing(isProgress)
                .setAutoCancel(!isProgress)
                .setPriority(
                    if (isProgress) NotificationCompat.PRIORITY_LOW
                    else NotificationCompat.PRIORITY_HIGH
                )

            if (isProgress && event.progressPercent != null) {
                builder.setProgress(100, event.progressPercent.coerceIn(0, 100), false)
            }

            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission unavailable when dispatching system notification", e)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to post system notification", e)
        }
    }

    companion object {
        const val CHANNEL_EXPORT_PROGRESS = "kathareel_export_progress"
        const val CHANNEL_STUDIO_EVENTS = "kathareel_studio_events"
        private const val NOTIF_ID_EXPORT = 4001
        private const val NOTIF_ID_VOICEOVER = 4002
        private const val NOTIF_ID_INFO = 4003
        private const val MAX_HISTORY = 25
    }
}
