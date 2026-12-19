package uz.hamroh.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Telefon bildirishnomalari: Hamroh birinchi bo'lib yozadi. */
object Notifier {
    private const val CHANNEL = "hamroh_main"

    private fun channel(c: Context): NotificationManager {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Hamroh xabarlari", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Ertalabki xulosa, eslatmalar va muhim xabarlar"
                }
            )
        }
        return nm
    }

    /**
     * @param task bosilganda bajariladigan buyruq (bo'lmasa — Hamroh'ni ochadi)
     */
    fun show(c: Context, title: String, text: String, task: String? = null, tab: String? = null, id: Int = (System.currentTimeMillis() % 100000).toInt()) {
        val nm = channel(c)
        val open = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (task != null) open.putExtra(MainActivity.EXTRA_SUGGEST, task)
        if (tab != null) open.putExtra(MainActivity.EXTRA_TAB, tab)
        val pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setColor(Milliy.LAZURI)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { nm.notify(id, n) } catch (_: SecurityException) {}
    }
}
