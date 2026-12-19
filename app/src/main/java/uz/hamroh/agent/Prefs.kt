package uz.hamroh.agent

import android.content.Context

/** Sozlamalar: foydalanuvchi, til, tarif, AI. Telefonning o'zida saqlanadi. */
object Prefs {
    /** "hamroh" — Hamroh Pro (kalitsiz, bizning server orqali). Qolganlari — o'z kaliti bilan. */
    val PROVIDERS = listOf("hamroh", "claude", "gemini", "openai", "zhipu")
    val NAMES = mapOf(
        "hamroh" to "Hamroh Pro (kalit kerak emas)",
        "claude" to "Claude (o'z kalitim)",
        "gemini" to "Gemini (o'z kalitim)",
        "openai" to "ChatGPT (o'z kalitim)",
        "zhipu" to "Zhipu GLM (o'z kalitim)",
    )
    val DEFAULT_MODELS = mapOf(
        "hamroh" to "",
        "claude" to "claude-sonnet-5-5",
        "gemini" to "gemini-2.5-flash",
        "openai" to "gpt-4o",
        "zhipu" to "glm-4.5v",
    )
    val KEY_HELP = mapOf(
        "hamroh" to "Kalit kerak emas. Sinov muddati tugagach, faollashtirish kodini kiritasiz.",
        "claude" to "Kalitni olish: console.anthropic.com → API Keys",
        "gemini" to "Kalitni olish: aistudio.google.com → Get API key",
        "openai" to "Kalitni olish: platform.openai.com → API keys",
        "zhipu" to "Kalitni olish: z.ai → API Keys",
    )
    val LANGS = listOf("uz", "ru", "en")
    val LANG_NAMES = mapOf("uz" to "O'zbekcha", "ru" to "Русский", "en" to "English")
    val LANG_PROMPT = mapOf("uz" to "o'zbek (lotin yozuvida)", "ru" to "rus", "en" to "ingliz")

    private fun sp(c: Context) = c.getSharedPreferences("hamroh", Context.MODE_PRIVATE)

    fun provider(c: Context): String = sp(c).getString("provider", "hamroh") ?: "hamroh"
    fun key(c: Context, p: String = provider(c)): String =
        if (p == "hamroh") token(c) else sp(c).getString("key_$p", "") ?: ""
    fun model(c: Context, p: String = provider(c)): String =
        sp(c).getString("model_$p", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_MODELS.getValue(p)
    fun speak(c: Context): Boolean = sp(c).getBoolean("speak", true)

    fun name(c: Context): String = sp(c).getString("name", "") ?: ""
    fun lang(c: Context): String = sp(c).getString("lang", "uz") ?: "uz"
    fun onboarded(c: Context): Boolean = sp(c).getBoolean("onboarded", false)
    fun token(c: Context): String = sp(c).getString("token", "") ?: ""
    fun serverUrl(c: Context): String = sp(c).getString("server", "") ?: ""

    fun setName(c: Context, v: String) = sp(c).edit().putString("name", v.trim()).apply()
    fun setLang(c: Context, v: String) = sp(c).edit().putString("lang", v).apply()
    fun setOnboarded(c: Context, v: Boolean) = sp(c).edit().putBoolean("onboarded", v).apply()
    fun setToken(c: Context, v: String) = sp(c).edit().putString("token", v).apply()
    fun setServerUrl(c: Context, v: String) = sp(c).edit().putString("server", v.trim().trimEnd('/')).apply()
    fun setProvider(c: Context, v: String) = sp(c).edit().putString("provider", v).apply()

    fun save(c: Context, provider: String, key: String, model: String, speak: Boolean) {
        val e = sp(c).edit().putString("provider", provider).putBoolean("speak", speak)
        if (provider != "hamroh") {
            e.putString("key_$provider", key.trim()).putString("model_$provider", model.trim())
        }
        e.apply()
    }

    // --- Duet imkoniyatlari ---
    fun proactive(c: Context) = sp(c).getBoolean("proactive", true)
    fun briefOn(c: Context) = sp(c).getBoolean("brief_on", true)
    fun briefTime(c: Context) = sp(c).getString("brief_time", "08:00") ?: "08:00"
    fun setDuet(c: Context, proactive: Boolean, briefOn: Boolean, briefTime: String) = sp(c).edit()
        .putBoolean("proactive", proactive).putBoolean("brief_on", briefOn).putString("brief_time", briefTime).apply()
    fun lastBrief(c: Context) = sp(c).getString("last_brief", "") ?: ""
    fun lastBriefAt(c: Context) = sp(c).getLong("last_brief_at", 0)
    fun setLastBrief(c: Context, text: String) = sp(c).edit().putString("last_brief", text)
        .putLong("last_brief_at", System.currentTimeMillis()).apply()
    fun lastCheck(c: Context) = sp(c).getLong("last_check", 0)
    fun setLastCheck(c: Context, t: Long) = sp(c).edit().putLong("last_check", t).apply()

    // --- Ovoz tarifi: "free" (telefonning o'zi) yoki "gemini" (yaxshiroq) ---
    fun voiceMode(c: Context) = sp(c).getString("voice_mode", "free") ?: "free"
    fun geminiVoiceKey(c: Context) = sp(c).getString("gemini_voice_key", "") ?: ""
    fun setVoice(c: Context, mode: String, key: String) = sp(c).edit().putString("voice_mode", mode)
        .putString("gemini_voice_key", key.trim()).apply()

    // --- Keksalar rejimi: katta harflar, oddiy ko'rinish ---
    fun bigMode(c: Context) = sp(c).getBoolean("big_mode", false)
    fun setBigMode(c: Context, v: Boolean) = sp(c).edit().putBoolean("big_mode", v).apply()

    // --- Telegram bot (foydalanuvchining o'z boti) ---
    fun tgToken(c: Context) = sp(c).getString("tg_token", "") ?: ""
    fun tgOwner(c: Context) = sp(c).getLong("tg_owner", 0)
    fun tgCode(c: Context) = sp(c).getString("tg_code", "") ?: ""
    fun setTg(c: Context, token: String, owner: Long, code: String) = sp(c).edit()
        .putString("tg_token", token.trim()).putLong("tg_owner", owner).putString("tg_code", code).apply()

    // --- «Ekranga qara» doimiy tugmasi ---
    fun helperBubble(c: Context) = sp(c).getBoolean("helper_bubble", true)
    fun setHelperBubble(c: Context, v: Boolean) = sp(c).edit().putBoolean("helper_bubble", v).apply()

    /** AI ishlashga tayyormi (kalit yoki Pro token bor). */
    fun ready(c: Context): Boolean = key(c).isNotBlank() && (provider(c) != "hamroh" || serverUrl(c).isNotBlank())
}
