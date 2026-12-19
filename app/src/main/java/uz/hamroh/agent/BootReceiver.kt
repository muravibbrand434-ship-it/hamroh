package uz.hamroh.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Telefon qayta yoqilganda jadvallarni tiklash. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            try { Scheduler.ensureAll(context.applicationContext) } catch (_: Exception) {}
            try { TelegramBotService.start(context.applicationContext) } catch (_: Exception) {}
        }
    }
}
