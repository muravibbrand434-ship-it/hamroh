package uz.hamroh.agent

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Birinchi ochilishda tanishuv: 1) ism  2) til  3) tarif  4) ruxsat  5) tayyor.
 * Dizayn: toza oq fon, ingichka oltin progress chizig'i, katta sarlavha.
 */
class OnboardingActivity : Activity() {

    private var step = 0
    private val steps = 5
    private lateinit var progress: View
    private lateinit var progressTrack: FrameLayout
    private lateinit var content: LinearLayout

    private fun dp(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        T.init(this)
        Ui.systemBars(this)
        step = savedInstanceState?.getInt("step") ?: 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(T.bg)
            setPadding(dp(24), dp(20), dp(24), 0)
        }
        progressTrack = FrameLayout(this).apply { background = Ui.shape(this@OnboardingActivity, T.surface2, 2) }
        progress = View(this).apply { background = Ui.shape(this@OnboardingActivity, T.accent, 2) }
        progressTrack.addView(progress, FrameLayout.LayoutParams(0, dp(4)))
        root.addView(progressTrack, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)))

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(28), 0, dp(32))
        }
        root.addView(ScrollView(this).apply { addView(content); isVerticalScrollBarEnabled = false },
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

    // ---------- Yordamchilar ----------
    private fun add(v: View, top: Int = 12) {
        content.addView(v, Ui.lp(this, top = top))
    }

    private fun header(title: String, sub: String, withLogo: Boolean = false) {
        if (withLogo) content.addView(Ui.logo(this, 64), LinearLayout.LayoutParams(dp(64), dp(64)).apply { topMargin = dp(24) })
        add(Ui.text(this, title, 28f, T.text, 700).apply { setLineSpacing(0f, 1.1f) }, if (withLogo) 22 else 8)
        add(Ui.text(this, sub, 15f, T.text2), 8)
    }

    private fun option(iconRes: Int, title: String, sub: String, selected: Boolean, onClick: () -> Unit): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(16), dp(14))
            background = Ui.ripple(
                if (selected) Ui.shape(this@OnboardingActivity, T.accentSoft, 16, T.accent, 2) else Ui.shape(this@OnboardingActivity, T.surface, 16, T.border),
                Ui.shape(this@OnboardingActivity, android.graphics.Color.WHITE, 16))
            isClickable = true
            isFocusable = true
            contentDescription = title
            setOnClickListener { onClick() }
        }
        val tile = FrameLayout(this).apply { background = Ui.shape(this@OnboardingActivity, if (selected) T.surface else T.surface2, 12) }
        tile.addView(Ui.icon(this, iconRes, if (selected) T.accent else T.text, 20), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        box.addView(tile, LinearLayout.LayoutParams(dp(40), dp(40)))
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        t.addView(Ui.text(this, title, 15f, T.text, 600))
        if (sub.isNotBlank()) t.addView(Ui.text(this, sub, 13f, T.text2))
        box.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return box
    }

    private fun next() { step++; render() }

    private fun render() {
        content.removeAllViews()
        progressTrack.post {
            progress.layoutParams = FrameLayout.LayoutParams(progressTrack.width * (step + 1) / steps, dp(4))
        }
        when (step) {
            0 -> stepName()
            1 -> stepLang()
            2 -> stepPlan()
            3 -> stepPermission()
            else -> stepReady()
        }
    }

    // ---------- Qadamlar ----------
    private fun stepName() {
        header("Assalomu alaykum!", "Men Hamroh — telefoningizda ishlaydigan shaxsiy yordamchingizman.", withLogo = true)
        add(Ui.label(this, "Ismingiz"), 22)
        val name = Ui.field(this, "Ismingiz").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setText(Prefs.name(this@OnboardingActivity))
        }
        content.addView(name, Ui.lp(this))
        val err = Ui.text(this, "", 13f, T.danger)
        add(err, 6)
        add(Ui.button(this, "Davom etish") {
            val n = name.text.toString().trim()
            if (n.isEmpty()) {
                err.text = "Ismingizni yozing"
            } else {
                Prefs.setName(this, n)
                next()
            }
        }, 18)
    }

    private fun stepLang() {
        header("Tanishganimdan xursandman, ${Prefs.name(this)}!", "Qaysi tilda gaplashamiz?")
        Prefs.LANGS.forEachIndexed { i, code ->
            add(option(R.drawable.ph_globe, Prefs.LANG_NAMES[code] ?: code, "", Prefs.lang(this) == code) {
                Prefs.setLang(this, code); next()
            }, if (i == 0) 18 else 8)
        }
        add(Ui.text(this, "Javoblarni shu tilda beraman. Siz istalgan tilda yozishingiz mumkin.", 13f, T.text2), 14)
    }

    private var planMode = "pro"

    private fun stepPlan() {
        header("Qanday ishlaymiz?", "Keyin istalgan vaqtda o'zgartirsa bo'ladi")
        add(option(R.drawable.ph_sparkle, "Hamroh Pro", "Kalit kerak emas · 3 kun bepul", planMode == "pro") { planMode = "pro"; render() }, 18)
        add(option(R.drawable.ph_bookmark_simple, "Faollashtirish kodim bor", "HAMROH-XXXX-XXXX", planMode == "code") { planMode = "code"; render() }, 8)
        add(option(R.drawable.ph_lightning, "O'z AI kalitim", "Claude, Gemini, ChatGPT", planMode == "own") { planMode = "own"; render() }, 8)
        val status = Ui.text(this, "", 13.5f, T.text2)
        val field: TextView? = when (planMode) {
            "pro" -> Ui.field(this, "Taklif kodi (ixtiyoriy) · +7 kun").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS }
            "code" -> Ui.field(this, "HAMROH-XXXX-XXXX").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS }
            else -> null
        }
        if (field != null) add(field, 12)
        add(status, 8)
        val label = when (planMode) { "pro" -> "Bepul boshlash"; "code" -> "Faollashtirish"; else -> "Kalitni kiritish" }
        add(Ui.button(this, label) {
            val value = field?.text?.toString()?.trim().orEmpty()
            when (planMode) {
                "own" -> {
                    startActivity(Intent(this, SettingsActivity::class.java).putExtra("from_onboarding", true))
                    step = 3
                }
                "code" -> if (value.isEmpty()) status.text = "Kodni kiriting" else {
                    status.text = "Tekshirilmoqda…"
                    Thread {
                        try {
                            val s = HamrohCloud.activate(this, value)
                            runOnUiThread { Toast.makeText(this, "Pro faollashdi: ${s.daysLeft} kun", Toast.LENGTH_LONG).show(); next() }
                        } catch (e: Exception) { runOnUiThread { status.text = "⚠ ${e.message}" } }
                    }.start()
                }
                else -> {
                    status.text = "Ulanmoqda…"
                    Thread {
                        try {
                            val s = HamrohCloud.register(this, value)
                            runOnUiThread { Toast.makeText(this, "Sinov boshlandi: ${s.daysLeft} kun", Toast.LENGTH_LONG).show(); next() }
                        } catch (e: Exception) { runOnUiThread { status.text = "⚠ ${e.message}" } }
                    }.start()
                }
            }
        }, 14)
    }

    private fun stepPermission() {
        val granted = HamrohService.instance != null
        header(if (granted) "Ruxsat berildi" else "Bir qadam qoldi", "Telefonda ishlarni o'zim bajarishim uchun")
        val c = Ui.card(this)
        if (granted) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            r.addView(Ui.icon(this, R.drawable.ph_check_circle, T.success, 22))
            r.addView(Ui.text(this, "  Endi ilovalarni ochib, siz uchun bosib, yoza olaman.", 14.5f, T.text))
            c.addView(r)
        } else {
            c.addView(Ui.text(this, "Telefonni boshqarishim uchun ruxsat kerak. Bu 30 soniya oladi:", 14.5f, T.text))
            listOf("«Ruxsat berish» tugmasini bosing", "Ro'yxatdan «Hamroh»ni toping", "Uni yoqing va tasdiqlang").forEachIndexed { i, s ->
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, 0) }
                r.addView(Ui.text(this, "${i + 1}", 12f, T.accent, 700).apply {
                    gravity = Gravity.CENTER
                    background = Ui.shape(this@OnboardingActivity, T.accentSoft, 99)
                }, LinearLayout.LayoutParams(dp(24), dp(24)))
                r.addView(Ui.text(this, s, 14f, T.text).apply { setPadding(dp(12), 0, 0, 0) })
                c.addView(r)
            }
            c.addView(Ui.text(this, "Android 13+ da «Cheklangan sozlama» chiqsa: Sozlamalar → Ilovalar → Hamroh → ⋮ → «Cheklangan sozlamalarga ruxsat berish».",
                12.5f, T.text2).apply { setPadding(0, dp(12), 0, 0) })
            val safe = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, 0) }
            safe.addView(Ui.icon(this, R.drawable.ph_shield_check, T.accent, 18))
            safe.addView(Ui.text(this, "  To'lov, xabar va o'chirishdan oldin doim so'rayman.", 12.5f, T.text2))
            c.addView(safe)
        }
        add(c, 18)
        if (granted) {
            add(Ui.button(this, "Davom etish") { next() }, 20)
        } else {
            add(Ui.button(this, "Ruxsat berish") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, 20)
            add(Ui.button(this, "Keyinroq", Ui.Kind.GHOST) { next() }, 8)
        }
    }

    private fun stepReady() {
        header("Tayyor, ${Prefs.name(this)}!", "Birinchi buyruqni yozing yoki tanlang", withLogo = true)
        Prefs.setOnboarded(this, true)
        listOf(
            R.drawable.ph_chat_circle_text to "Telegramni ochib, oxirgi xabarlarimni o'qib ber",
            R.drawable.ph_clock to "Ertaga soat 9 ga budilnik qo'y",
            R.drawable.ph_translate to "«Thank you for your order» ni tarjima qil",
        ).forEachIndexed { i, (icon, example) ->
            add(option(icon, example, "", false) { finishTo(example) }, if (i == 0) 18 else 8)
        }
        add(Ui.button(this, "Boshlash") { finishTo(null) }, 20)
    }

    private fun finishTo(task: String?) {
        Prefs.setOnboarded(this, true)
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (task != null) i.putExtra(MainActivity.EXTRA_TASK, task)
        startActivity(i)
        finish()
    }
}

/** Logotip: oltin girih yulduzi — tashqi oltin, ichi matn rangida, markazda oltin. */
class StarDrawable : Drawable() {
    private val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Milliy.GOLD }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        ink.color = if (T.text != 0) T.text else 0xFF1C1917.toInt()
        hole.color = if (T.bg != 0) T.bg else 0xFFFAFAF9.toInt()
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        val r = minOf(bounds.width(), bounds.height()) / 2f
        canvas.drawPath(starPath(cx, cy, r, r * 0.7f), gold)
        canvas.drawPath(starPath(cx, cy, r * 0.74f, r * 0.52f), ink)
        canvas.drawPath(starPath(cx, cy, r * 0.46f, r * 0.32f), gold)
        canvas.drawCircle(cx, cy, r * 0.14f, hole)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
