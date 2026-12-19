package uz.hamroh.agent

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Birinchi ochilganda tanishuv:
 * 1) ism  2) til  3) tarif (Pro sinov / kod / o'z kaliti)  4) ruxsat  5) tayyor.
 */
class OnboardingActivity : Activity() {

    private var step = 0
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var dots: LinearLayout
    private lateinit var content: LinearLayout
    private val steps = 5

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, r: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat(); if (stroke != null) setStroke(dp(1), stroke)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Milliy.LAZURI_DARK
        step = savedInstanceState?.getInt("step") ?: 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Milliy.QOGOZ)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GirihDrawable(cell = dp(52).toFloat(), alpha = 85)
            setPadding(dp(24), dp(36), dp(24), dp(28))
        }
        header.addView(View(this).apply { background = StarDrawable() }, LinearLayout.LayoutParams(dp(72), dp(72)))
        title = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.create("serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setShadowLayer(8f, 0f, 2f, Milliy.LAZURI_DARK)
            setPadding(0, dp(14), 0, dp(4))
        }
        subtitle = TextView(this).apply {
            setTextColor(Milliy.OLTIN_LIGHT)
            textSize = 15f
            gravity = Gravity.CENTER
        }
        dots = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        }
        header.addView(title)
        header.addView(subtitle)
        header.addView(dots)
        root.addView(header)
        root.addView(View(this).apply { background = BorderDrawable() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(12)))

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(28))
        }
        root.addView(ScrollView(this).apply { addView(content) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("step", step)
    }

    override fun onResume() {
        super.onResume()
        if (step == 3) render() // ruxsatdan qaytganda holatni yangilash
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (step > 0) { step--; render() } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    // ---------- Yordamchi elementlar ----------
    private fun text(t: String, size: Float = 16f, color: Int = Milliy.SIYOH, bold: Boolean = false) =
        TextView(this).apply {
            text = t
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setLineSpacing(0f, 1.15f)
        }

    private fun primary(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t
        textSize = 17f
        isAllCaps = false
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        background = shape(Milliy.LAZURI, 16)
        setOnClickListener { onClick() }
    }

    private fun secondary(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t
        textSize = 15f
        isAllCaps = false
        setTextColor(Milliy.LAZURI)
        background = shape(Color.TRANSPARENT, 16, Milliy.OLTIN)
        setOnClickListener { onClick() }
    }

    private fun field(hint: String) = EditText(this).apply {
        this.hint = hint
        textSize = 18f
        setTextColor(Milliy.SIYOH)
        background = shape(Color.WHITE, 14, Milliy.OLTIN)
        setPadding(dp(16), dp(14), dp(16), dp(14))
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(Color.WHITE, 18, Milliy.OLTIN_LIGHT)
        elevation = dp(2).toFloat()
        setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    private fun add(v: View, top: Int = 14, height: Int = LinearLayout.LayoutParams.WRAP_CONTENT) {
        content.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height).apply { topMargin = dp(top) })
    }

    private fun renderDots() {
        dots.removeAllViews()
        for (i in 0 until steps) {
            dots.addView(View(this).apply {
                background = shape(if (i <= step) Milliy.OLTIN else Color.parseColor("#55FFFFFF"), 6)
            }, LinearLayout.LayoutParams(if (i == step) dp(26) else dp(10), dp(10)).apply { marginStart = dp(4); marginEnd = dp(4) })
        }
    }

    private fun next() { step++; render() }

    // ---------- Qadamlar ----------
    private fun render() {
        content.removeAllViews()
        renderDots()
        when (step) {
            0 -> stepName()
            1 -> stepLang()
            2 -> stepPlan()
            3 -> stepPermission()
            else -> stepReady()
        }
    }

    private fun stepName() {
        title.text = "Assalomu alaykum!"
        subtitle.text = "Men Hamroh — sizning shaxsiy yordamchingizman"
        add(text("Ismingiz nima? Sizga ismingiz bilan murojaat qilaman.", 17f), top = 4)
        val name = field("Ismingiz").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setText(Prefs.name(this@OnboardingActivity))
        }
        add(name)
        add(primary("Davom etish") {
            val n = name.text.toString().trim()
            if (n.isEmpty()) { name.error = "Ismingizni yozing"; return@primary }
            Prefs.setName(this, n)
            next()
        }, top = 22, height = dp(56))
    }

    private fun stepLang() {
        title.text = "Tanishganimdan xursandman, ${Prefs.name(this)}!"
        subtitle.text = "Qaysi tilda gaplashamiz?"
        Prefs.LANGS.forEach { code ->
            val selected = Prefs.lang(this) == code
            add(Button(this).apply {
                text = Prefs.LANG_NAMES[code]
                textSize = 18f
                isAllCaps = false
                setTextColor(if (selected) Color.WHITE else Milliy.LAZURI)
                background = if (selected) shape(Milliy.LAZURI, 16) else shape(Color.WHITE, 16, Milliy.OLTIN)
                setOnClickListener { Prefs.setLang(this@OnboardingActivity, code); next() }
            }, height = dp(58))
        }
        add(text("Javoblarni shu tilda beraman. Siz istalgan tilda yozishingiz mumkin.", 14f, Milliy.SIYOH_SOFT), top = 16)
    }

    private fun stepPlan() {
        title.text = "Qanday ishlaymiz?"
        subtitle.text = "Tarifni tanlang"

        val pro = card()
        pro.addView(text("★  Hamroh Pro", 20f, Milliy.LAZURI, bold = true))
        pro.addView(text("Hech qanday kalit kerak emas. Hammasi tayyor.\n3 kun bepul sinab ko'ring.", 15f).apply { setPadding(0, dp(6), 0, dp(12)) })
        val status = text("", 14f, Milliy.SIYOH_SOFT)
        val ref = field("Taklif kodi (ixtiyoriy) — +7 kun").apply {
            textSize = 15f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        pro.addView(ref, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        pro.addView(primary("Bepul boshlash") {
            status.text = "Ulanmoqda…"
            val refCode = ref.text.toString()
            Thread {
                try {
                    val s = HamrohCloud.register(this, refCode)
                    runOnUiThread {
                        Toast.makeText(this, "Sinov boshlandi: ${s.daysLeft} kun", Toast.LENGTH_LONG).show()
                        next()
                    }
                } catch (e: Exception) {
                    runOnUiThread { status.text = "⚠ ${e.message}" }
                }
            }.start()
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)))
        pro.addView(status)
        add(pro, top = 4)

        val codeCard = card()
        codeCard.addView(text("Faollashtirish kodim bor", 16f, Milliy.LAZURI, bold = true))
        val code = field("HAMROH-XXXX-XXXX").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        codeCard.addView(code, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        val codeStatus = text("", 14f, Milliy.SIYOH_SOFT)
        codeCard.addView(secondary("Faollashtirish") {
            val c = code.text.toString().trim()
            if (c.isEmpty()) { code.error = "Kodni kiriting"; return@secondary }
            codeStatus.text = "Tekshirilmoqda…"
            Thread {
                try {
                    val s = HamrohCloud.activate(this, c)
                    runOnUiThread {
                        Toast.makeText(this, "Pro faollashdi: ${s.daysLeft} kun", Toast.LENGTH_LONG).show()
                        next()
                    }
                } catch (e: Exception) {
                    runOnUiThread { codeStatus.text = "⚠ ${e.message}" }
                }
            }.start()
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(10) })
        codeCard.addView(codeStatus)
        add(codeCard)

        add(secondary("O'z AI kalitim bor (Claude, Gemini, ChatGPT)") {
            startActivity(Intent(this, SettingsActivity::class.java).putExtra("from_onboarding", true))
            step = 3
        }, top = 16, height = dp(52))
    }

    private fun stepPermission() {
        val granted = HamrohService.instance != null
        title.text = if (granted) "Ruxsat berildi ✓" else "Bir qadam qoldi"
        subtitle.text = "Telefonda ishlarni o'zim bajarishim uchun"
        val c = card()
        c.addView(text(if (granted) "Ajoyib! Endi ilovalarni ochib, siz uchun bosib, yoza olaman."
        else "Telefonni boshqarishim uchun ruxsat kerak. Bu 30 soniya oladi:", 16f))
        if (!granted) {
            listOf(
                "«Ruxsat berish» tugmasini bosing",
                "Ro'yxatdan «Hamroh»ni toping",
                "Uni yoqing va «Ruxsat berish»ni tasdiqlang",
            ).forEachIndexed { i, s ->
                c.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(10), 0, 0)
                    addView(TextView(this@OnboardingActivity).apply {
                        text = "${i + 1}"
                        gravity = Gravity.CENTER
                        setTextColor(Color.WHITE)
                        typeface = Typeface.DEFAULT_BOLD
                        background = shape(Milliy.FIRUZA, 14)
                    }, LinearLayout.LayoutParams(dp(28), dp(28)))
                    addView(text(s, 15f).apply { setPadding(dp(12), 0, 0, 0) })
                })
            }
            c.addView(text("Android 13+ da «Cheklangan sozlama» chiqsa: Sozlamalar → Ilovalar → Hamroh → ⋮ → «Cheklangan sozlamalarga ruxsat berish».",
                13f, Milliy.SIYOH_SOFT).apply { setPadding(0, dp(12), 0, 0) })
            c.addView(text("To'lov, xabar yuborish va o'chirishdan oldin har doim sizdan so'rayman. Parol va SMS kodlarni hech qachon kiritmayman.",
                13f, Milliy.LAZURI).apply { setPadding(0, dp(10), 0, 0) })
        }
        add(c, top = 4)
        if (granted) {
            add(primary("Davom etish") { next() }, top = 22, height = dp(56))
        } else {
            add(primary("Ruxsat berish") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, top = 22, height = dp(56))
            add(secondary("Keyinroq") { next() }, top = 10, height = dp(50))
        }
    }

    private fun stepReady() {
        title.text = "Tayyor, ${Prefs.name(this)}!"
        subtitle.text = "Birinchi buyruqni ayting yoki tanlang"
        Prefs.setOnboarded(this, true)
        listOf(
            "Telegramni ochib, oxirgi xabarlarimni o'qib ber",
            "Ertaga soat 9 ga budilnik qo'y",
            "Inglizcha «Thank you for your order» ni tarjima qil",
        ).forEach { example ->
            add(Button(this).apply {
                text = "✦  $example"
                textSize = 15f
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(Milliy.SIYOH)
                setPadding(dp(16), 0, dp(16), 0)
                background = shape(Color.WHITE, 16, Milliy.OLTIN_LIGHT)
                setOnClickListener { finishTo(example) }
            }, height = dp(64))
        }
        add(primary("Boshlash") { finishTo(null) }, top = 22, height = dp(56))
    }

    private fun finishTo(task: String?) {
        Prefs.setOnboarded(this, true)
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (task != null) i.putExtra(MainActivity.EXTRA_TASK, task)
        startActivity(i)
        finish()
    }
}

/** Katta oltin girih yulduzi (logotip). */
class StarDrawable : android.graphics.drawable.Drawable() {
    private val gold = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Milliy.OLTIN }
    private val blue = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Milliy.LAZURI }
    private val turq = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Milliy.FIRUZA }
    private val light = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Milliy.OLTIN_LIGHT }

    override fun draw(canvas: android.graphics.Canvas) {
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val r = minOf(bounds.width(), bounds.height()) / 2f
        canvas.drawPath(starPath(cx, cy, r, r * 0.68f), gold)
        canvas.drawPath(starPath(cx, cy, r * 0.78f, r * 0.52f), blue)
        canvas.drawPath(starPath(cx, cy, r * 0.52f, r * 0.34f), turq)
        canvas.drawCircle(cx, cy, r * 0.2f, light)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}
