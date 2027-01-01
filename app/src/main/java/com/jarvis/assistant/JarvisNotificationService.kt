package com.jarvis.assistant

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class JarvisNotificationService : NotificationListenerService() {

    companion object {
        private val recent = ArrayDeque<String>()

        fun getRecentList(): List<String> = synchronized(recent) { recent.toList() }

        fun clear() = synchronized(recent) { recent.clear() }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        val appName = try {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) { "Uygulama" }

        val entry = "$appName: $title — $text".trim()
        synchronized(recent) {
            recent.addFirst(entry)
            while (recent.size > 8) recent.removeLast()
        }
    }
}
