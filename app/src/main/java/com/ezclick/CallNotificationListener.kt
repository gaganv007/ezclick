package com.ezclick

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Gets every notification, and passes WhatsApp call notifications to [CallMonitor]. */
class CallNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile
        var instance: CallNotificationListener? = null
            private set
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Brain.init(this)
        instance = this
        findCallNotification()?.let { CallMonitor.onNotificationPosted(it) }
    }

    override fun onListenerDisconnected() {
        instance = null
        super.onListenerDisconnected()
        // Ask Android to connect us again straight away.
        requestRebind(ComponentName(this, CallNotificationListener::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        CallMonitor.onNotificationPosted(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        CallMonitor.onNotificationRemoved(sbn)
    }

    fun findCallNotification(): StatusBarNotification? = try {
        activeNotifications?.firstOrNull { CallMonitor.isCallNotification(it) }
    } catch (e: Exception) {
        null
    }
}
