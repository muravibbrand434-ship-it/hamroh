package uz.hamroh.agent

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.AlarmClock

/** Internet bo'lmaganda ham ishlaydigan oddiy buyruqlar: budilnik, eslatma, qo'ng'iroq oynasi. */
object Offline {
    fun online(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private val time = Regex("(\\d{1,2})[:.](\\d{2})")

    /** Buyruqni tushunsa — natija matni, tushunmasa — null. */
    fun handle(c: Context, text: String): String? {
        val t = text.lowercase()
        val m = time.find(t)
        if (m != null && (t.contains("budilnik") || t.contains("будильник") || t.contains("alarm") || t.contains("uyg'ot"))) {
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            val i = Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, min)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Hamroh").putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try { c.startActivity(i); "Budilnik qo'yildi: ${"%02d:%02d".format(h, min)} ✓" } catch (_: Exception) { "Budilnik ilovasi topilmadi." }
        }
        if (m != null && (t.contains("eslat") || t.contains("напомни") || t.contains("remind"))) {
            val at = Store.parseTime("${m.groupValues[1]}:${m.groupValues[2]}") ?: return null
            val what = text.replace(m.value, " ")
                .replace(Regex("(?i)\\b(eslatib qo'y|eslatib|eslat|напомни|remind me|remind|soat|har kuni)\\b"), " ")
                .replace(Regex("(?i)^\\s*(da|ga)\\b"), " ")
                .replace(Regex("\\s+"), " ").trim().ifBlank { "Eslatma" }
            val repeat = if (t.contains("har kuni") || t.contains("каждый день") || t.contains("every day")) "daily" else ""
            val task = Store.addTask(c, "Eslatma: $what", "ESLATMA:$what", Store.SCHEDULED, at, repeat)
            Scheduler.scheduleTask(c, task)
            return "Eslatma qo'yildi: ${Store.fmt(at)} — $what ✓"
        }
        return null
    }
}
