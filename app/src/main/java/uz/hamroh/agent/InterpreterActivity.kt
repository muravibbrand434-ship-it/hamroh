package uz.hamroh.agent

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/**
 * Jonli tarjimon: siz o'zbekcha gapirasiz — Hamroh boshqa tilda aytadi;
 * u gapiradi — Hamroh o'zbekcha aytadi va javob taklif qiladi: «Shunday deyinmi?»
 */
class InterpreterActivity : Activity(), TextToSpeech.OnInitListener {

    private data class Lang(val code: String, val name: String, val speech: String, val locale: Locale)

    private val langs = listOf(
        Lang("zh", "Xitoy (中文)", "zh-CN", Locale.SIMPLIFIED_CHINESE),
        Lang("ru", "Rus (Русский)", "ru-RU", Locale("ru", "RU")),
        Lang("en", "Ingliz (English)", "en-US", Locale.US),
        Lang("tr", "Turk (Türkçe)", "tr-TR", Locale("tr", "TR")),
        Lang("ko", "Koreys (한국어)", "ko-KR", Locale.KOREAN),
        Lang("ar", "Arab (العربية)", "ar-SA", Locale("ar")),
    )
    private var lang = langs[0]
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private lateinit var log: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var langRow: LinearLayout
    private lateinit var themBtn: Button
    private val history = ArrayList<String>()

    private companion object {
        const val REQ_ME = 21
        const val REQ_THEM = 22
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, r: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat(); if (stroke != null) setStroke(dp(1), stroke)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        T.init(this)
        Ui.systemBars(this)
        tts = TextToSpeech(this, this)
        val saved = getSharedPreferences("hamroh", MODE_PRIVATE).getString("interp_lang", "zh")
        lang = langs.firstOrNull { it.code == saved } ?: langs[0]

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(T.bg) }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(16), dp(4))
        }
        head.addView(Ui.iconButton(this, R.drawable.ph_x, "Yopish") { finish() })
        val ht = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), 0, 0, 0) }
        ht.addView(Ui.text(this, "Jonli tarjimon", 22f, T.text, 700))
        ht.addView(Ui.text(this, "Telefonni ikkalangizning o'rtangizga qo'ying", 13f, T.text2))
        head.addView(ht)
        root.addView(head)

        langRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(10), dp(8), dp(10), 0) }
        root.addView(android.widget.HorizontalScrollView(this).apply { addView(langRow); isHorizontalScrollBarEnabled = false })
        renderLangs()

        log = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(8), dp(14), dp(14)) }
        scroll = ScrollView(this).apply { addView(log) }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        note("Pastdagi tugmani bosib gapiring. Men tarjima qilib, ovoz chiqarib aytaman.")

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(10), dp(10), dp(14))
            setBackgroundColor(T.surface)
        }
        buttons.addView(bigButton("Men\nO'zbekcha", T.primary, T.onPrimary) { listen(REQ_ME, "uz-UZ") },
            LinearLayout.LayoutParams(0, dp(86), 1f))
        themBtn = bigButton("", T.accent, T.onAccent) { listen(REQ_THEM, lang.speech) }
        buttons.addView(themBtn, LinearLayout.LayoutParams(0, dp(86), 1f).apply { marginStart = dp(10) })
        root.addView(buttons)
        updateThemBtn()
        setContentView(root)
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
    }

    private fun bigButton(t: String, color: Int, fg: Int, onClick: () -> Unit) = Button(this).apply {
        text = t
        textSize = 17f
        isAllCaps = false
        stateListAnimator = null
        setTextColor(fg)
        typeface = Ui.font(this@InterpreterActivity, 700)
        background = Ui.ripple(shape(color, 20), shape(Color.WHITE, 20))
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ph_microphone, 0, 0)
        compoundDrawableTintList = android.content.res.ColorStateList.valueOf(fg)
        compoundDrawablePadding = dp(4)
        setPadding(dp(8), dp(12), dp(8), dp(10))
        setOnClickListener { onClick() }
    }

    private fun updateThemBtn() {
        themBtn.text = "U\n${lang.name.substringBefore(" (")}"
    }

    private fun renderLangs() {
        langRow.removeAllViews()
        langs.forEach { l ->
            val on = l == lang
            langRow.addView(TextView(this).apply {
                text = l.name
                textSize = 14f
                typeface = Ui.font(this@InterpreterActivity, if (on) 600 else 500)
                setTextColor(if (on) T.onPrimary else T.text)
                background = if (on) shape(T.primary, 99) else shape(T.surface, 99, T.border)
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener {
                    lang = l
                    getSharedPreferences("hamroh", MODE_PRIVATE).edit().putString("interp_lang", l.code).apply()
                    renderLangs()
                    if (::themBtn.isInitialized) updateThemBtn()
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
    }

    // ---------------- Yozuvlar ----------------
    private fun note(t: String) {
        log.addView(TextView(this).apply {
            text = t
            textSize = 14f
            setTextColor(T.text2)
            setPadding(0, dp(8), 0, dp(4))
        })
    }

    private fun bubble(title: String, main: String, sub: String?, mine: Boolean): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = if (mine) shape(T.surface, 18, T.border) else shape(T.accentSoft, 18)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        box.addView(TextView(this).apply { text = title; textSize = 12f; setTextColor(if (mine) T.text2 else T.accent); typeface = Ui.font(this@InterpreterActivity, 700) })
        box.addView(TextView(this).apply { text = main; textSize = 22f; setTextColor(T.text); setPadding(0, dp(4), 0, 0); setTextIsSelectable(true) })
        if (sub != null) box.addView(TextView(this).apply { text = sub; textSize = 15f; setTextColor(T.text2); setPadding(0, dp(4), 0, 0) })
        Ui.restyle(this, box)
        log.addView(box, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        return box
    }

    private fun speak(text: String, locale: Locale) {
        val t = tts ?: return
        if (!ttsReady) { Toast.makeText(this, "Ovoz hali tayyor emas", Toast.LENGTH_SHORT).show(); return }
        val r = t.setLanguage(locale)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            Toast.makeText(this, "Telefonda bu tilning ovozi yo'q. Sozlamalar → Matnni ovozga aylantirish → tilni yuklab oling.", Toast.LENGTH_LONG).show()
            return
        }
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "interp")
    }

    // ---------------- Tinglash ----------------
    private fun listen(req: Int, speech: String) {
        if (!Offline.online(this)) { Toast.makeText(this, "Tarjima uchun internet kerak", Toast.LENGTH_LONG).show(); return }
        if (!Prefs.ready(this)) { startActivity(Intent(this, SettingsActivity::class.java)); return }
        tts?.stop()
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speech)
            putExtra(RecognizerIntent.EXTRA_PROMPT, if (req == REQ_ME) "O'zbekcha gapiring…" else "…")
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, req)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Bu telefonda ovoz tanish xizmati yo'q", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim() ?: return
        if (heard.isEmpty()) return
        if (requestCode == REQ_ME) translateMine(heard) else translateTheirs(heard)
    }

    private fun context(): String = history.takeLast(8).joinToString("\n")

    /** Men → ular: o'zbekchadan tarjima va ovoz chiqarib aytish. */
    private fun translateMine(uz: String) {
        val box = bubble("Siz (o'zbekcha)", uz, "Tarjima qilyapman…", true)
        Thread {
            val res = try {
                Ai.askJson(this, "Sen professional og'zaki tarjimonsan. Faqat JSON qaytarasan.",
                    """Suhbat: o'zbek tilidagi odam va ${lang.name} tilidagi odam.
Oldingi gaplar:
${context()}

O'zbekcha gapni ${lang.name} tiliga tabiiy, odobli og'zaki uslubda tarjima qil.
Gap: "$uz"
JSON: {"tarjima":"...","oqilishi":"lotin harflarida talaffuzi (xitoy/koreys/arab bo'lsa), aks holda bo'sh"}""")
            } catch (e: Exception) { null }
            runOnUiThread {
                val tr = res?.optString("tarjima").orEmpty()
                if (tr.isBlank()) { (box.getChildAt(2) as? TextView)?.text = "⚠ Tarjima bo'lmadi. Internet yoki AI ni tekshiring."; return@runOnUiThread }
                (box.getChildAt(2) as? TextView)?.text = "→ $tr" + res?.optString("oqilishi").orEmpty().let { if (it.isNotBlank()) "\n($it)" else "" }
                history.add("O'zbek: $uz")
                history.add("${lang.name}: $tr")
                speak(tr, lang.locale)
            }
        }.start()
    }

    /** Ular → men: o'zbekchaga tarjima + javob taklifi «Shunday deyinmi?» */
    private fun translateTheirs(foreign: String) {
        val box = bubble(lang.name.substringBefore(" ("), foreign, "Tarjima qilyapman…", false)
        Thread {
            val res = try {
                Ai.askJson(this, "Sen professional og'zaki tarjimon va yordamchisan. Faqat JSON qaytarasan.",
                    """Suhbat: ${Prefs.name(this).ifBlank { "foydalanuvchi" }} (o'zbek) va ${lang.name} tilidagi odam.
Oldingi gaplar:
${context()}

${lang.name} tilidagi gapni o'zbekchaga tarjima qil va o'zbek egasi uchun mos, odobli javob taklif qil.
Gap: "$foreign"
JSON: {"ozbekcha":"tarjima","javob_uz":"taklif qilinayotgan javob o'zbekcha","javob":"o'sha javob ${lang.name} tilida","oqilishi":"talaffuzi lotincha (kerak bo'lsa)"}""")
            } catch (e: Exception) { null }
            runOnUiThread {
                val uz = res?.optString("ozbekcha").orEmpty()
                if (uz.isBlank()) { (box.getChildAt(2) as? TextView)?.text = "⚠ Tarjima bo'lmadi."; return@runOnUiThread }
                (box.getChildAt(2) as? TextView)?.text = "O'zbekcha: $uz"
                history.add("${lang.name}: $foreign")
                history.add("(o'zbekcha: $uz)")
                Voice.say(uz)
                offerReply(res!!.optString("javob_uz"), res.optString("javob"), res.optString("oqilishi"))
            }
        }.start()
    }

    private fun offerReply(uz: String, foreign: String, pron: String) {
        if (foreign.isBlank()) return
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(T.accentSoft, 18, T.accent)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        card.addView(TextView(this).apply { text = "Shunday deyinmi?"; textSize = 15f; setTextColor(T.text); typeface = Ui.font(this@InterpreterActivity, 700) })
        card.addView(TextView(this).apply { text = "«$uz»"; textSize = 17f; setTextColor(T.text); setPadding(0, dp(4), 0, 0) })
        card.addView(TextView(this).apply { text = foreign + if (pron.isNotBlank()) "\n($pron)" else ""; textSize = 15f; setTextColor(T.text2); setPadding(0, dp(4), 0, 0) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, 0) }
        row.addView(Button(this).apply {
            text = "Ha, ayt"
            isAllCaps = false
            setTextColor(T.onPrimary)
            stateListAnimator = null
            background = shape(T.primary, 14)
            setOnClickListener {
                speak(foreign, lang.locale)
                history.add("O'zbek (javob): $uz")
                visibility = View.GONE
            }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        row.addView(Button(this).apply {
            text = "O'zim aytaman"
            isAllCaps = false
            setTextColor(T.text)
            stateListAnimator = null
            background = shape(T.surface, 14, T.border)
            setOnClickListener { card.visibility = View.GONE; listen(REQ_ME, "uz-UZ") }
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(8) })
        card.addView(row)
        log.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
}
