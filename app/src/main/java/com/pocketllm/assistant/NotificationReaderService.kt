package com.pocketllm.assistant

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotificationReaderService : NotificationListenerService() {

    private var lastAnnouncementTime = 0L

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getString(Notification.EXTRA_TITLE)?.trim() ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""

        if (title.isEmpty() && text.isEmpty()) return

        val now = System.currentTimeMillis()
        if (now - lastAnnouncementTime < 2500) return
        lastAnnouncementTime = now

        val appName = when {
            pkg.contains("whatsapp") -> "Ватсап"
            pkg.contains("telegram") -> "Телеграм"
            pkg.contains("vk") -> "ВКонтакте"
            pkg.contains("alarm") || pkg.contains("clock") -> "Будильник"
            else -> "Уведомление"
        }

        val messageToSpeak = if (text.isNotEmpty()) {
            "$appName от $title: $text"
        } else {
            "$appName: $title"
        }

        AssistantService.speakText(this, messageToSpeak)
    }
}

