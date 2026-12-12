package app.unplug

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Silently removes new notifications from apps while they are blocked.
 * Notifications from other apps, or that arrive while nothing is blocked, are left alone.
 */
class NotifBlocker : NotificationListenerService() {

    companion object {
        /** True when "Notification access" for Unplug is switched on in Settings. */
        fun isEnabled(c: Context): Boolean {
            val enabled = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners")
                ?: return false
            val me = ComponentName(c, NotifBlocker::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        try {
            val pkg = sbn?.packageName ?: return
            if (pkg != packageName && pkg in Blocker.blockedNow(this)) {
                cancelNotification(sbn.key)
            }
        } catch (e: Throwable) {
            // An error here must not crash the app, which would also stop the app blocker.
            Prefs.setLastError(this, e)
        }
    }
}
