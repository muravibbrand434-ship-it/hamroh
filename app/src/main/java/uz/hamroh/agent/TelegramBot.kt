package uz.hamroh.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Foydalanuvchining o'z Telegram boti: @BotFather'dan olingan tokenni qo'yadi — qolgani tayyor.
 * Bot faqat egasiga (/start KOD yuborgan odamga) javob beradi.
 */
object TelegramApi {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun call(token: String, method: String, params: Map<String, String> = emptyMap(), timeoutSec: Int = 30): JSONObject {
        val body = params.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }
        val c = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = timeoutSec * 1000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
            val o = JSONObject(txt)
            if (!o.optBoolean("ok")) throw IOException(o.optString("description", "Telegram xatosi ($code)"))
            return o
        } finally {
            c.disconnect()
        }
    }

    /** Token to'g'rimi — bot nomini qaytaradi. */
    fun botName(token: String): String = call(token.trim(), "getMe").getJSONObject("result").optString("username")

    fun send(token: String, chat: Long, text: String) {
        var i = 0
        val t = text.ifBlank { "…" }
        while (i < t.length) {
            try { call(token, "sendMessage", mapOf("chat_id" to chat.toString(), "text" to t.substring(i, minOf(t.length, i + 3900)))) } catch (_: Exception) {}
            i += 3900
        }
    }

    fun download(token: String, fileId: String, dest: File) {
        val path = call(token, "getFile", mapOf("file_id" to fileId)).getJSONObject("result").getString("file_path")
        URL("https://api.telegram.org/file/bot$token/$path").openStream().use { input -> dest.outputStream().use { input.copyTo(it) } }
    }
}

class TelegramBotService : Service() {
    companion object {
        private const val CHANNEL = "hamroh_bot"
        @Volatile var status = "o'chiq"
        @Volatile private var thread: Thread? = null

        fun start(c: Context) {
            if (Prefs.tgToken(c).isBlank()) return
            try { c.startForegroundService(Intent(c, TelegramBotService::class.java)) } catch (_: Exception) {}
        }

        fun stop(c: Context) { c.stopService(Intent(c, TelegramBotService::class.java)) }

        const val HELP = "Men Hamroh — sizning shaxsiy yordamchingizman.\nIstalgan buyruqni yozing yoki ovozli xabar yuboring.\n\n" +
            "/xulosa — kun xulosasi\n/ekran — telefon ekranini tushuntirish\n/daftar — savdo va qarzlar\n/vazifalar — ochiq vazifalar\n/yordam — yordam"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Telegram bot", NotificationManager.IMPORTANCE_MIN))
        }
        val pi = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Hamroh boti ishlayapti")
            .setContentText("Telegram orqali buyruqlarni qabul qilyapman")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(9, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(9, n)
        if (thread?.isAlive != true) {
            thread = Thread { loop() }.also { it.start() }
        }
        return START_STICKY
    }

    private fun loop() {
        var offset = 0L
        while (Prefs.tgToken(this).isNotBlank()) {
            val token = Prefs.tgToken(this)
            try {
                val res = TelegramApi.call(token, "getUpdates", mapOf("timeout" to "50", "offset" to offset.toString()), 65)
                status = if (Prefs.tgOwner(this) != 0L) "ishlayapti ✓" else "egasini kutyapti (/start KOD)"
                val arr = res.getJSONArray("result")
                for (i in 0 until arr.length()) {
                    val u = arr.getJSONObject(i)
                    offset = u.getLong("update_id") + 1
                    val msg = u.optJSONObject("message") ?: continue
                    try { handle(token, msg) } catch (e: Exception) {
                        TelegramApi.send(token, msg.getJSONObject("chat").getLong("id"), "⚠ Xato: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                status = "xato: ${e.message}"
                Thread.sleep(10_000)
            }
        }
        status = "o'chiq"
        stopSelf()
    }

    private fun handle(token: String, msg: JSONObject) {
        val chat = msg.getJSONObject("chat").getLong("id")
        val text = msg.optString("text").trim()
        val owner = Prefs.tgOwner(this)

        if (owner == 0L || owner != chat) {
            val code = Prefs.tgCode(this)
            if (text.startsWith("/start") && code.isNotBlank() && text.split(" ").last() == code) {
                Prefs.setTg(this, token, chat, "")
                TelegramApi.send(token, chat, "✓ Ulandik! Endi bu bot faqat sizga xizmat qiladi.\n\n$HELP")
            } else if (owner == 0L) {
                TelegramApi.send(token, chat, "Bu shaxsiy Hamroh boti. Ulash uchun Hamroh ilovasidagi kodni yuboring: /start 123456")
            }
            return // begonalarga javob bermaymiz
        }

        val voice = msg.optJSONObject("voice") ?: msg.optJSONObject("audio")
        if (voice != null) {
            TelegramApi.send(token, chat, "🎙 Tinglayapman…")
            val f = File(cacheDir, "tg_voice.ogg")
            TelegramApi.download(token, voice.getString("file_id"), f)
            val res = try { Transcriber.handle(this, Uri.fromFile(f), voice.optString("mime_type", "audio/ogg")) } catch (e: Exception) { "⚠ ${e.message}" }
            TelegramApi.send(token, chat, res)
            return
        }
        when (text.lowercase()) {
            "" -> TelegramApi.send(token, chat, "Hozircha matn va ovozli xabarlarni tushunaman.")
            "/start", "/yordam", "/help" -> TelegramApi.send(token, chat, HELP)
            "/daftar" -> TelegramApi.send(token, chat, Store.ledgerText(this))
            "/ekran" -> {
                TelegramApi.send(token, chat, "👀 Telefon ekraniga qarayapman…")
                TelegramApi.send(token, chat, try { ScreenHelper.explain(this, "Ekranda nima bor va nima qilish kerak?") } catch (e: Exception) { "⚠ ${e.message}" })
            }
            "/vazifalar" -> TelegramApi.send(token, chat, Store.tasksText(this))
            "/xulosa" -> {
                TelegramApi.send(token, chat, "☀ Tayyorlayapman…")
                TelegramApi.send(token, chat, try { Brief.run(this, notify = false) } catch (e: Exception) { "⚠ ${e.message}" })
            }
            else -> {
                if (Agent.running) { TelegramApi.send(token, chat, "Hozir boshqa ish bajaryapman, birozdan keyin yozing."); return }
                TelegramApi.send(token, chat, "⏳ Bajaryapman…")
                Store.addChat(this, true, "✈ $text")
                val answer = Agent.run(this, text) { }
                Store.addChat(this, false, answer)
                TelegramApi.send(token, chat, answer)
            }
        }
    }
}
