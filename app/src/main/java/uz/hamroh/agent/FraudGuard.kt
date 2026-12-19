package uz.hamroh.agent

import android.content.Context

/**
 * Firibgarlikdan himoya: kelgan xabarda xavf belgilari bo'lsa, darrov ogohlantiradi.
 * Internet va AI kerak emas — telefonning o'zida tekshiriladi.
 */
object FraudGuard {
    private val askCode = Regex("(kod(ni)?|code|код|parol|пароль|pin)[^.\\n]{0,40}(ayt|yubor|yoz|ber|скаж|назов|отправ|сообщ|send|tell)", RegexOption.IGNORE_CASE)
    private val card = Regex("(karta|карт|card)[^.\\n]{0,25}(raqam|номер|number|cvv|cvc|muddat|срок)", RegexOption.IGNORE_CASE)
    private val prize = Regex("(yutib oldingiz|yutdingiz|g'olib bo'ldingiz|выиграли|вы победили|you won|приз|sovg'a yutdi)", RegexOption.IGNORE_CASE)
    private val urgent = Regex("(shoshiling|tezda|hisobingiz bloklan|karta bloklan|срочно|заблокир|blocked|urgent)", RegexOption.IGNORE_CASE)
    private val link = Regex("(https?://|bit\\.ly|t\\.me/|\\.xyz|\\.top|\\.click)", RegexOption.IGNORE_CASE)
    private val bankSafe = Regex("(hech kimga aytmang|никому не сообщайте|do not share)", RegexOption.IGNORE_CASE)

    @Volatile
    private var lastWarn = 0L

    fun check(c: Context, app: String, title: String, text: String) {
        val t = "$title $text"
        var score = 0
        val why = ArrayList<String>()
        if (askCode.containsMatchIn(t) && !bankSafe.containsMatchIn(t)) { score += 3; why.add("kod yoki parol so'ralmoqda") }
        if (card.containsMatchIn(t)) { score += 3; why.add("karta ma'lumoti so'ralmoqda") }
        if (prize.containsMatchIn(t)) { score += 2; why.add("«yutib oldingiz» degan va'da") }
        if (urgent.containsMatchIn(t)) { score += 1; why.add("shoshiltirish") }
        if (link.containsMatchIn(t) && score > 0) { score += 1; why.add("notanish havola") }
        if (score < 3) return
        val now = System.currentTimeMillis()
        if (now - lastWarn < 60_000) return
        lastWarn = now
        val msg = "«$app» dagi xabar firibgarlik bo'lishi mumkin: ${why.joinToString(", ")}.\n" +
            "Hech kimga SMS kod, parol va karta ma'lumotini bermang. Havolani ochmang."
        Notifier.show(c, "⚠ Ehtiyot bo'ling!", msg, id = 7500)
        Store.addChat(c, false, "⚠ Ogohlantirish: $msg\n\nXabar: ${title.take(60)} — ${text.take(160)}")
    }
}
