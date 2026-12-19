package uz.hamroh.agent

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Telefonga kelgan xabarlarni (Telegram, SMS, WhatsApp...) eslab boradi.
 * Faqat telefonning o'zida saqlanadi; xulosa va eslatma uchun ishlatiladi.
 */
class NotesListener : NotificationListenerService() {
    companion object {
        @Volatile
        var connected = false
    }

    override fun onListenerConnected() { connected = true }
    override fun onListenerDisconnected() { connected = false }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            if (sbn.packageName == packageName || sbn.isOngoing) return
            val n = sbn.notification
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
            if (n.category == Notification.CATEGORY_PROGRESS || n.category == Notification.CATEGORY_TRANSPORT) return
            val ex = n.extras
            val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            if (title.isBlank() && text.isBlank()) return
            val app = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
            } catch (_: Exception) { sbn.packageName }
            Store.addNote(applicationContext, app, sbn.packageName, title, text)
            FraudGuard.check(applicationContext, app, title, text)
        } catch (_: Exception) {
        }
    }
}
