package uz.hamroh.agent

import android.content.Context
import org.json.JSONObject

/** AI'ga murojaat: tanlangan tarifga qarab (Hamroh Pro serveri yoki o'z kaliti). */
object Ai {
    fun ask(c: Context, system: String, msgs: List<LlmClient.Msg>, image: String? = null): String {
        val p = Prefs.provider(c)
        return if (p == "hamroh") HamrohCloud.chat(c, system, msgs, image)
        else LlmClient(p, Prefs.key(c), Prefs.model(c)).complete(system, msgs, image)
    }

    /** Bitta savol → JSON obyekt (topilmasa null). */
    fun askJson(c: Context, system: String, prompt: String): JSONObject? {
        val reply = ask(c, system, listOf(LlmClient.Msg("user", prompt)))
        val s = reply.indexOf('{')
        val e = reply.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        return try { JSONObject(reply.substring(s, e + 1)) } catch (_: Exception) { null }
    }

    fun langPrompt(c: Context) = Prefs.LANG_PROMPT[Prefs.lang(c)] ?: "o'zbek (lotin yozuvida)"
    fun userName(c: Context) = Prefs.name(c).ifBlank { "foydalanuvchi" }
}
