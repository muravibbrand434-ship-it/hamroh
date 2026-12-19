package uz.hamroh.agent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Hamroh'ning doimiy xotirasi (telefonda, fayllarda):
 * - facts: foydalanuvchi haqida eslab qolingan narsalar
 * - tasks: vazifalar (bajarilmoqda / sizni kutmoqda / rejalashtirilgan / bajarildi)
 * - notes: kelgan bildirishnomalar (xabarlar) — xulosa va eslatmalar uchun
 * - chat: suhbatlar tarixi (qidirish uchun)
 */
object Store {
    private val lock = Any()

    private fun file(c: Context, name: String) = File(c.filesDir, "$name.json")

    private fun load(c: Context, name: String): JSONArray = synchronized(lock) {
        try { JSONArray(file(c, name).readText()) } catch (_: Exception) { JSONArray() }
    }

    private fun save(c: Context, name: String, arr: JSONArray) = synchronized(lock) {
        val f = file(c, name)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(f)
    }

    private fun list(arr: JSONArray) = (0 until arr.length()).map { arr.getJSONObject(it) }
    private fun now() = System.currentTimeMillis()
    private fun newId() = now().toString(36) + (100..999).random()

    fun fmt(ts: Long, pattern: String = "dd.MM HH:mm"): String =
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ts))

    // ---------------- Xotira (faktlar) ----------------
    data class Fact(val id: String, val text: String, val time: Long)

    fun facts(c: Context): List<Fact> = list(load(c, "facts")).map {
        Fact(it.optString("id"), it.optString("text"), it.optLong("time"))
    }

    fun addFact(c: Context, text: String) {
        val t = text.trim().take(300)
        if (t.isEmpty()) return
        val arr = load(c, "facts")
        if (list(arr).any { it.optString("text").equals(t, ignoreCase = true) }) return
        arr.put(JSONObject().put("id", newId()).put("text", t).put("time", now()))
        while (arr.length() > 200) arr.remove(0)
        save(c, "facts", arr)
    }

    fun removeFact(c: Context, id: String) {
        val kept = JSONArray()
        list(load(c, "facts")).filter { it.optString("id") != id }.forEach { kept.put(it) }
        save(c, "facts", kept)
    }

    fun factsText(c: Context): String =
        facts(c).takeLast(60).joinToString("\n") { "- ${it.text}" }.ifBlank { "(hali hech narsa yo'q)" }

    // ---------------- Vazifalar ----------------
    const val ACTIVE = "bajarilmoqda"
    const val WAITING = "sizni kutmoqda"
    const val SCHEDULED = "rejalashtirilgan"
    const val DONE = "bajarildi"
    const val FAILED = "bajarilmadi"

    data class Task(
        val id: String, val title: String, val prompt: String, val status: String,
        val created: Long, val nextAt: Long, val repeat: String, val result: String,
    )

    private fun task(o: JSONObject) = Task(
        o.optString("id"), o.optString("title"), o.optString("prompt"), o.optString("status"),
        o.optLong("created"), o.optLong("nextAt"), o.optString("repeat"), o.optString("result"),
    )

    fun tasks(c: Context): List<Task> = list(load(c, "tasks")).map { task(it) }
    fun task(c: Context, id: String): Task? = tasks(c).firstOrNull { it.id == id }

    fun addTask(c: Context, title: String, prompt: String, status: String,
                nextAt: Long = 0, repeat: String = ""): Task {
        val arr = load(c, "tasks")
        val o = JSONObject().put("id", newId()).put("title", title.take(140)).put("prompt", prompt.take(2000))
            .put("status", status).put("created", now()).put("nextAt", nextAt).put("repeat", repeat).put("result", "")
        arr.put(o)
        // eski bajarilganlarni tozalash
        val all = list(arr)
        val done = all.filter { it.optString("status") == DONE || it.optString("status") == FAILED }
        val keep = JSONArray()
        val drop = done.dropLast(80).map { it.optString("id") }.toSet()
        all.filter { it.optString("id") !in drop }.forEach { keep.put(it) }
        save(c, "tasks", keep)
        return task(o)
    }

    fun updateTask(c: Context, id: String, status: String? = null, result: String? = null, nextAt: Long? = null) {
        val arr = load(c, "tasks")
        for (o in list(arr)) {
            if (o.optString("id") == id) {
                status?.let { o.put("status", it) }
                result?.let { o.put("result", it.take(1500)) }
                nextAt?.let { o.put("nextAt", it) }
            }
        }
        save(c, "tasks", arr)
    }

    fun removeTask(c: Context, id: String) {
        val kept = JSONArray()
        list(load(c, "tasks")).filter { it.optString("id") != id }.forEach { kept.put(it) }
        save(c, "tasks", kept)
    }

    fun tasksText(c: Context): String {
        val open = tasks(c).filter { it.status != DONE && it.status != FAILED }
        if (open.isEmpty()) return "(ochiq vazifa yo'q)"
        return open.takeLast(30).joinToString("\n") {
            val time = if (it.nextAt > 0) " — ${fmt(it.nextAt)}${if (it.repeat == "daily") " (har kuni)" else ""}" else ""
            "- [${it.status}] ${it.title}$time"
        }
    }

    /** "08:30" yoki "2026-12-20 08:30" → keyingi vaqt (ms). */
    fun parseTime(s: String): Long? {
        val t = s.trim()
        return try {
            if (Regex("""\d{1,2}:\d{2}""").matches(t)) {
                val (h, m) = t.split(":").map { it.toInt() }
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                if (cal.timeInMillis <= now() + 30_000) cal.add(Calendar.DAY_OF_MONTH, 1)
                cal.timeInMillis
            } else {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(t)?.time?.takeIf { it > now() }
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---------------- Bildirishnomalar ----------------
    data class Note(val app: String, val pkg: String, val title: String, val text: String, val time: Long)

    fun addNote(c: Context, app: String, pkg: String, title: String, text: String) {
        val arr = load(c, "notes")
        val last = list(arr).lastOrNull()
        if (last != null && last.optString("title") == title && last.optString("text") == text) return
        arr.put(JSONObject().put("app", app).put("pkg", pkg).put("title", title.take(100))
            .put("text", text.take(400)).put("time", now()))
        while (arr.length() > 300) arr.remove(0)
        save(c, "notes", arr)
    }

    fun notes(c: Context, since: Long = 0): List<Note> = list(load(c, "notes"))
        .map { Note(it.optString("app"), it.optString("pkg"), it.optString("title"), it.optString("text"), it.optLong("time")) }
        .filter { it.time > since }

    fun notesText(notes: List<Note>, max: Int = 60): String =
        notes.takeLast(max).joinToString("\n") { "${fmt(it.time, "HH:mm")} [${it.app}] ${it.title}: ${it.text}" }
            .ifBlank { "(yangi bildirishnoma yo'q)" }

    // ---------------- Suhbatlar tarixi ----------------
    data class Line(val user: Boolean, val text: String, val time: Long)

    fun addChat(c: Context, user: Boolean, text: String) {
        val arr = load(c, "chat")
        arr.put(JSONObject().put("u", user).put("t", text.take(4000)).put("time", now()))
        while (arr.length() > 1000) arr.remove(0)
        save(c, "chat", arr)
    }

    fun chat(c: Context): List<Line> = list(load(c, "chat")).map { Line(it.optBoolean("u"), it.optString("t"), it.optLong("time")) }

    fun clearChatView(c: Context) {
        // Tarix qidiruv uchun saqlanadi; faqat ekrandan tozalash belgisi qo'yiladi
        c.getSharedPreferences("hamroh", Context.MODE_PRIVATE).edit().putLong("chat_view_from", now()).apply()
    }

    fun chatForView(c: Context): List<Line> {
        val from = c.getSharedPreferences("hamroh", Context.MODE_PRIVATE).getLong("chat_view_from", 0)
        return chat(c).filter { it.time > from }.takeLast(100)
    }

    /** Oldingi suhbatlardan so'z bo'yicha qidirish. */
    fun searchChat(c: Context, query: String): String {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }
        if (words.isEmpty()) return "(qidiruv so'zi juda qisqa)"
        val lines = chat(c)
        val hits = lines.withIndex().filter { (_, l) -> words.any { l.text.lowercase().contains(it) } }.takeLast(8)
        if (hits.isEmpty()) return "(hech narsa topilmadi)"
        return hits.joinToString("\n") { (i, l) ->
            val reply = lines.getOrNull(i + 1)?.takeIf { l.user && !it.user }?.text?.take(200)
            "${fmt(l.time)} ${if (l.user) "Foydalanuvchi" else "Hamroh"}: ${l.text.take(300)}" +
                (reply?.let { "\n   → Hamroh: $it" } ?: "")
        }
    }
}
