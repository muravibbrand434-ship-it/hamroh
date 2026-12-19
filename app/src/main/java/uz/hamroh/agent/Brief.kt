package uz.hamroh.agent

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import java.util.Calendar

/** Ertalabki xulosa: bugungi uchrashuvlar, kelgan xabarlar, vazifalar — qisqa va aniq. */
object Brief {
    fun todayEvents(c: Context): String {
        if (c.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return "(kalendarga ruxsat berilmagan)"
        }
        val start = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0) }.timeInMillis
        val end = start + 24 * 3600_000L
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(start.toString()).appendPath(end.toString()).build()
        val out = ArrayList<String>()
        try {
            c.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY), null, null, CalendarContract.Instances.BEGIN)?.use { cur ->
                while (cur.moveToNext() && out.size < 20) {
                    val title = cur.getString(0) ?: continue
                    val allDay = cur.getInt(2) == 1
                    out.add((if (allDay) "kun bo'yi" else Store.fmt(cur.getLong(1), "HH:mm")) + " — " + title)
                }
            }
        } catch (_: Exception) {}
        return out.joinToString("\n").ifBlank { "(bugun uchrashuv yo'q)" }
    }

    /** Xulosani tayyorlaydi, saqlaydi va (xohlansa) bildirishnoma yuboradi. */
    fun run(c: Context, notify: Boolean): String {
        if (!Prefs.ready(c)) return "AI ulanmagan."
        val since = maxOf(Prefs.lastBriefAt(c), System.currentTimeMillis() - 18 * 3600_000L)
        val prompt = """
Bugungi sana: ${Store.fmt(System.currentTimeMillis(), "dd.MM.yyyy, EEEE")}.
${Ai.userName(c)} uchun ERTALABKI XULOSA tayyorla. Til: ${Ai.langPrompt(c)}.

Bugungi uchrashuvlar:
${todayEvents(c)}

Oxirgi xabarlar (bildirishnomalar):
${Store.notesText(Store.notes(c, since), 50)}

Vazifalar:
${Store.tasksText(c)}

Foydalanuvchi haqida:
${Store.factsText(c)}

Qoidalar: salomlashib boshla (ismi bilan). Keyin 3-6 ta eng muhim narsa, har biri bitta qisqa qatorda, "•" bilan.
Javob kutayotgan odamlar va bugungi uchrashuvlar birinchi. Reklama va keraksiz bildirishnomalarni tashla.
Oxirida bitta qatorda: "Nimadan boshlaymiz?" Faqat matn yoz, JSON emas.
        """.trimIndent()
        val text = Ai.ask(c, "Sen Hamroh — shaxsiy yordamchisan. Qisqa, iliq va aniq yozasan.",
            listOf(LlmClient.Msg("user", prompt))).trim()
        Prefs.setLastBrief(c, text)
        Store.addChat(c, false, "☀ Ertalabki xulosa\n$text")
        if (notify) Notifier.show(c, "Hamroh: ertalabki xulosa", text, tab = "bugun", id = 7001)
        return text
    }
}
