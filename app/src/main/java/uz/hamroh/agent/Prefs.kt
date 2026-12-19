package uz.hamroh.agent

import android.content.Context

/** Sozlamalar: qaysi AI, kalit, model. Telefonning o'zida saqlanadi. */
object Prefs {
    val PROVIDERS = listOf("claude", "gemini", "openai", "zhipu")
    val NAMES = mapOf(
        "claude" to "Claude (Anthropic)",
        "gemini" to "Gemini (Google)",
        "openai" to "ChatGPT (OpenAI)",
        "zhipu" to "Zhipu GLM (Xitoy)",
    )
    val DEFAULT_MODELS = mapOf(
        "claude" to "claude-sonnet-5-5",
        "gemini" to "gemini-2.5-flash",
        "openai" to "gpt-4o",
        "zhipu" to "glm-4.5v",
    )
    val KEY_HELP = mapOf(
        "claude" to "console.anthropic.com → API Keys",
        "gemini" to "aistudio.google.com → Get API key",
        "openai" to "platform.openai.com → API keys",
        "zhipu" to "z.ai → API Keys",
    )

    private fun sp(c: Context) = c.getSharedPreferences("hamroh", Context.MODE_PRIVATE)

    fun provider(c: Context): String = sp(c).getString("provider", "claude") ?: "claude"
    fun key(c: Context, p: String = provider(c)): String = sp(c).getString("key_$p", "") ?: ""
    fun model(c: Context, p: String = provider(c)): String =
        sp(c).getString("model_$p", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_MODELS.getValue(p)
    fun speak(c: Context): Boolean = sp(c).getBoolean("speak", true)

    fun save(c: Context, provider: String, key: String, model: String, speak: Boolean) {
        sp(c).edit()
            .putString("provider", provider)
            .putString("key_$provider", key.trim())
            .putString("model_$provider", model.trim())
            .putBoolean("speak", speak)
            .apply()
    }
}
