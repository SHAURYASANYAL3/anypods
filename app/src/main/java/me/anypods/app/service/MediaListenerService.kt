package me.anypods.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import me.anypods.app.ui.MediaIslandBus

/**
 * Feeds the Dynamic Island with now-playing metadata.
 *
 * Android only exposes MediaSession metadata to NotificationListenerService holders
 * (the `android.media.session` extras ride on the media notification). Grant access in
 * Settings > Special app access > Notification access. If not granted this service simply
 * never fires and the island shows device/battery content only.
 */
class MediaListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        activeNotifications?.let { list ->
            for (sbn in list) findMedia(sbn)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = findMedia(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName == currentPackage) {
            currentPackage = null
            MediaIslandBus.clear()
        }
    }

    private var currentPackage: String? = null

    private fun findMedia(sbn: StatusBarNotification) {
        try {
            val extras = sbn.notification?.extras ?: return
            val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString() ?: return
            val text = extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
            val template = extras.getCharSequence(android.app.Notification.EXTRA_TEMPLATE)?.toString() ?: ""
            val isMedia = template.contains("MediaTemplate") ||
                sbn.notification.channelId?.uppercase()?.contains("MEDIA") == true ||
                extras.containsKey("android.mediaSession")
            if (!isMedia || title.isBlank()) return
            if (title == "AnyPods Pro") return
            currentPackage = sbn.packageName
            MediaIslandBus.update(title, text)
        } catch (_: Exception) {
        }
    }
}
