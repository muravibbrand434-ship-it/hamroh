package uz.hamroh.agent

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Claude, Gemini, ChatGPT va Zhipu bilan gaplashish. Rasm (ekran) ham yuboriladi. */
class LlmClient(
    private val provider: String,
    private val key: String,
    private val model: String,
) {
    data class Msg(val role: String, val text: String) // role: "user" | "assistant"

    fun complete(system: String, msgs: List<Msg>, imageB64: String?): String = when (provider) {
        "claude" -> claude(system, msgs, imageB64)
        "gemini" -> gemini(system, msgs, imageB64)
        "zhipu" -> openAiStyle("https://api.z.ai/api/paas/v4/chat/completions", system, msgs, imageB64)
        else -> openAiStyle("https://api.openai.com/v1/chat/completions", system, msgs, imageB64)
    }

    private fun claude(system: String, msgs: List<Msg>, img: String?): String {
        val arr = JSONArray()
        msgs.forEachIndexed { i, m ->
            val content = JSONArray().put(JSONObject().put("type", "text").put("text", m.text))
            if (i == msgs.lastIndex && img != null) {
                content.put(
                    JSONObject().put("type", "image").put(
                        "source",
                        JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", img)
                    )
                )
            }
            arr.put(JSONObject().put("role", m.role).put("content", content))
        }
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("system", system)
            .put("messages", arr)
        val r = post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
            body
        )
        val parts = r.getJSONArray("content")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (p.optString("type") == "text") sb.append(p.optString("text"))
        }
        return sb.toString()
    }

    private fun openAiStyle(url: String, system: String, msgs: List<Msg>, img: String?): String {
        val arr = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        msgs.forEachIndexed { i, m ->
            if (i == msgs.lastIndex && img != null) {
                val content = JSONArray()
                    .put(JSONObject().put("type", "text").put("text", m.text))
                    .put(
                        JSONObject().put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$img"))
                    )
                arr.put(JSONObject().put("role", m.role).put("content", content))
            } else {
                arr.put(JSONObject().put("role", m.role).put("content", m.text))
            }
        }
        val body = JSONObject().put("model", model).put("messages", arr).put("max_tokens", 1024)
        val r = post(url, mapOf("Authorization" to "Bearer $key"), body)
        return r.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
    }

    private fun gemini(system: String, msgs: List<Msg>, img: String?): String {
        val contents = JSONArray()
        msgs.forEachIndexed { i, m ->
            val parts = JSONArray().put(JSONObject().put("text", m.text))
            if (i == msgs.lastIndex && img != null) {
                parts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().put("mime_type", "image/jpeg").put("data", img)
                    )
                )
            }
            contents.put(
                JSONObject().put("role", if (m.role == "assistant") "model" else "user").put("parts", parts)
            )
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val m = URLEncoder.encode(model, "UTF-8")
        val r = post(
            "https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent",
            mapOf("x-goog-api-key" to key),
            body
        )
        val parts = r.getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
        return sb.toString()
    }

    private fun post(url: String, headers: Map<String, String>, body: JSONObject): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 20_000
            c.readTimeout = 90_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val txt = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = try {
                    val e = JSONObject(txt).opt("error")
                    if (e is JSONObject) e.optString("message", txt) else txt
                } catch (_: Exception) {
                    txt
                }
                throw IOException("AI xatosi ($code): ${msg.take(300)}")
            }
            return JSONObject(txt)
        } finally {
            c.disconnect()
        }
    }
}
