package uz.hamroh.agent

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Hamroh Pro serveri bilan aloqa: ro'yxatdan o'tish, kodni faollashtirish, holat. */
object HamrohCloud {
    /** Server manzili shu fayldan olinadi (egasi uni yangilab turadi). */
    private const val SERVER_INFO = "https://raw.githubusercontent.com/muravibbrand434-ship-it/hamroh/main/server.json"

    data class Status(val name: String, val plan: String, val active: Boolean, val daysLeft: Int,
                      val priceText: String, val contact: String, val refCode: String = "", val kind: String = "",
                      val paired: Boolean = false)

    /** Saqlangan manzil, bo'lmasa GitHub'dagi server.json dan. */
    fun serverUrl(c: Context, refresh: Boolean = false): String {
        val saved = Prefs.serverUrl(c)
        if (saved.isNotBlank() && !refresh) return saved
        return try {
            val txt = (URL(SERVER_INFO).openConnection() as HttpURLConnection).run {
                connectTimeout = 10_000; readTimeout = 10_000
                inputStream.bufferedReader().use { it.readText() }
            }
            val url = JSONObject(txt).optString("url").trim().trimEnd('/')
            if (url.isNotBlank()) Prefs.setServerUrl(c, url)
            url.ifBlank { saved }
        } catch (_: Exception) {
            saved
        }
    }

    private fun call(url: String, method: String, body: JSONObject?, token: String? = null): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            c.setRequestProperty("Content-Type", "application/json")
            if (token != null) c.setRequestProperty("X-Hamroh-Token", token)
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
            val obj = try { JSONObject(txt) } catch (_: Exception) { JSONObject().put("error", txt.take(200)) }
            if (code !in 200..299) throw IOException(obj.optString("error", "Server xatosi ($code)"))
            return obj
        } catch (e: java.net.UnknownHostException) {
            throw IOException("Serverga ulanib bo'lmadi. Internetni tekshiring.")
        } catch (e: java.net.ConnectException) {
            throw IOException("Server hozir ishlamayapti. Birozdan keyin urinib ko'ring.")
        } finally {
            c.disconnect()
        }
    }

    private fun status(o: JSONObject) = Status(
        o.optString("name"), o.optString("plan"), o.optBoolean("active"), o.optInt("days_left"),
        o.optString("price_text"), o.optString("contact"), o.optString("ref_code"), o.optString("kind"),
        o.optBoolean("paired"),
    )

    /** Yangi foydalanuvchi: 3 kunlik bepul sinov. */
    fun register(c: Context, ref: String = ""): Status {
        val base = serverUrl(c, refresh = true)
        if (base.isBlank()) throw IOException("Server manzili topilmadi. Sozlamalarda kiriting.")
        val o = call("$base/v1/register", "POST",
            JSONObject().put("name", Prefs.name(c)).put("platform", "android ${Build.VERSION.RELEASE}").put("ref", ref.trim()))
        Prefs.setToken(c, o.getString("token"))
        Prefs.setProvider(c, "hamroh")
        return status(o)
    }

    fun activate(c: Context, code: String): Status {
        if (Prefs.token(c).isBlank()) register(c)
        val o = call("${serverUrl(c)}/v1/activate", "POST",
            JSONObject().put("token", Prefs.token(c)).put("code", code.trim()))
        return status(o)
    }

    fun me(c: Context): Status = status(call("${serverUrl(c)}/v1/me", "GET", null, Prefs.token(c)))

    /** AI so'rovi server orqali. */
    fun chat(c: Context, system: String, msgs: List<LlmClient.Msg>, image: String?): String {
        val arr = org.json.JSONArray()
        msgs.forEach { arr.put(JSONObject().put("role", it.role).put("text", it.text)) }
        val body = JSONObject().put("token", Prefs.token(c)).put("system", system).put("msgs", arr)
        if (image != null) body.put("image", image)
        val base = serverUrl(c)
        return try {
            call("$base/v1/chat", "POST", body).optString("text")
        } catch (e: IOException) {
            // Server manzili o'zgargan bo'lishi mumkin — yangisini olib, bir marta qayta urinamiz
            val fresh = serverUrl(c, refresh = true)
            if (fresh != base && fresh.isNotBlank()) call("$fresh/v1/chat", "POST", body).optString("text") else throw e
        }
    }

    // --- Telefon ↔ kompyuter ---
    /** Hamroh ovozi (mp3). Server ovozga ulanmagan bo'lsa — null. */
    fun tts(c: Context, text: String): ByteArray? {
        val token = Prefs.token(c)
        if (token.isBlank()) return null
        return try {
            val o = call("${serverUrl(c)}/v1/tts", "POST", JSONObject().put("token", token).put("text", text.take(700)))
            android.util.Base64.decode(o.optString("audio"), android.util.Base64.DEFAULT).takeIf { it.isNotEmpty() }
        } catch (_: Exception) { null }
    }

    fun pairJoin(c: Context, code: String) {
        call("${serverUrl(c)}/v1/pair/join", "POST", JSONObject().put("token", Prefs.token(c)).put("code", code.trim()))
    }

    /** Buyruqni kompyuterga yuboradi va natijani kutadi (ko'pi bilan ~3 daqiqa). */
    fun sendToPc(c: Context, text: String, onWait: (String) -> Unit = {}): String {
        val base = serverUrl(c)
        val id = call("$base/v1/relay/send", "POST", JSONObject().put("token", Prefs.token(c)).put("text", text)).optInt("id")
        for (i in 0 until 60) {
            Thread.sleep(3000)
            val st = call("$base/v1/relay/status", "POST", JSONObject().put("token", Prefs.token(c)).put("id", id))
            when (st.optString("status")) {
                "done" -> return st.optString("result").ifBlank { "Kompyuter bajardi." }
                "taken" -> onWait("Kompyuter bajaryapti…")
                else -> onWait("Kompyuter javobini kutyapman… (kompyuterda Hamroh ochiq bo'lishi kerak)")
            }
        }
        return "Kompyuter 3 daqiqada javob bermadi. Kompyuterda Hamroh ochiqligini tekshiring."
    }
}
