package uz.hamroh.agent

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Asosiy oyna: suhbat. Ochilishi bilan darrov ishlaydi. */
class MainActivity : Activity() {

    private val green = Milliy.LAZURI
    private val lime = Milliy.OLTIN_LIGHT
    private val coral = Milliy.FIRUZA
    private val bg = Milliy.QOGOZ

    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var send: Button
    private lateinit var banner: LinearLayout
    private lateinit var who: TextView

    companion object {
        const val EXTRA_TASK = "hamroh_task"
        private const val REQ_VOICE = 7
        private var askedSetup = false
        private val history = ArrayList<Pair<Boolean, String>>() // (foydalanuvchimi, matn)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun framed(color: Int, r: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat(); setStroke(dp(1), stroke)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Prefs.onboarded(this)) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        Voice.init(this)
        window.statusBarColor = Milliy.LAZURI_DARK
        setContentView(buildUi())
        if (history.isEmpty()) {
            val n = Prefs.name(this)
            history.add(false to "Salom${if (n.isNotBlank()) ", $n" else ""}! Men Hamroh — shaxsiy yordamchingizman. Nima qilay? Masalan: «Telegramda onamga ertaga boraman deb yoz» yoki «shu inglizcha xatni tarjima qil».")
        }
        history.forEach { addBubble(it.first, it.second, save = false) }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        banner.visibility = if (HamrohService.instance == null) View.VISIBLE else View.GONE
        refreshWho()
        if (!Prefs.ready(this) && !askedSetup) {
            askedSetup = true
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun refreshWho() {
        if (!Prefs.ready(this)) { who.text = "AI ulanmagan — Sozlamalarni oching"; return }
        val p = Prefs.provider(this)
        if (p != "hamroh") { who.text = Prefs.NAMES[p]; return }
        who.text = "Hamroh Pro"
        Thread {
            try {
                val s = HamrohCloud.me(applicationContext)
                runOnUiThread {
                    who.text = when {
                        !s.active -> "Obuna tugagan — kod kiriting"
                        s.plan == "pro" -> "Hamroh Pro · ${s.daysLeft} kun qoldi"
                        else -> "Bepul sinov · ${s.daysLeft} kun qoldi"
                    }
                }
            } catch (_: Exception) {}
        }.start()
    }

    /** Asosiy yordamchi sifatida ochilsa — darrov ovozli buyruq; matn ulashilsa — o'sha matn bilan. */
    private fun handleIntent(i: Intent?) {
        i?.getStringExtra(EXTRA_TASK)?.let { t ->
            i.removeExtra(EXTRA_TASK)
            input.setText(t)
            input.post { submit() }
            return
        }
        when (i?.action) {
            Intent.ACTION_ASSIST -> if (!Agent.running) startVoice()
            Intent.ACTION_SEND -> {
                val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
                input.setText("Shu matn bilan yordam ber (tarjima qil yoki javob yoz):\n\n$t")
                input.setSelection(input.text.length)
            }
        }
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }

        // Yuqori panel
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GirihDrawable(cell = dp(44).toFloat())
            setPadding(dp(16), dp(16), dp(12), dp(16))
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(TextView(this).apply {
            text = "Hamroh"
            setTextColor(Color.WHITE)
            textSize = 24f
            typeface = Typeface.create("serif", Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, Milliy.LAZURI_DARK)
        })
        who = TextView(this).apply { setTextColor(Milliy.OLTIN_LIGHT); textSize = 13f; setShadowLayer(4f, 0f, 1f, Milliy.LAZURI_DARK) }
        titles.addView(who)
        top.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(Button(this).apply {
            text = "Yangi"
            setTextColor(Milliy.LAZURI)
            background = framed(Milliy.OLTIN_LIGHT, 14, Milliy.OLTIN)
            setOnClickListener {
                Agent.clearMemory()
                history.clear()
                list.removeAllViews()
                addBubble(false, "Yangi suhbat. Nima qilay?")
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)))
        top.addView(Button(this).apply {
            text = "Sozlamalar"
            setTextColor(Milliy.LAZURI)
            background = framed(Milliy.OLTIN_LIGHT, 14, Milliy.OLTIN)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)).apply { marginStart = dp(8) })
        root.addView(top)
        root.addView(View(this).apply { background = BorderDrawable() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(12)))

        // Ruxsat banneri
        banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = framed(Color.parseColor("#FFF4DA"), 0, Milliy.OLTIN)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        banner.addView(TextView(this).apply {
            text = "Telefonni boshqarishim uchun ruxsat bering: Maxsus imkoniyatlar → Hamroh → Yoqish."
            setTextColor(Milliy.SIYOH)
            textSize = 15f
        })
        banner.addView(Button(this).apply {
            text = "Ruxsat berish"
            setTextColor(Color.WHITE)
            background = round(Milliy.LAZURI, 14)
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                Toast.makeText(this@MainActivity, "«Hamroh»ni topib yoqing", Toast.LENGTH_LONG).show()
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)).apply { topMargin = dp(8) })
        root.addView(banner)

        // Suhbat
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll = ScrollView(this).apply { addView(list) }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Pastki qism: yozish, ovoz, yuborish
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = framed(Color.WHITE, 0, Milliy.OLTIN_LIGHT)
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        input = EditText(this).apply {
            hint = "Buyruq yozing yoki 🎤 bosing"
            textSize = 16f
            maxLines = 5
            background = framed(Milliy.QOGOZ, 22, Milliy.OLTIN_LIGHT)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, id, ev ->
                if (id == EditorInfo.IME_ACTION_SEND || ev?.keyCode == KeyEvent.KEYCODE_ENTER) { submit(); true } else false
            }
        }
        bottom.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bottom.addView(Button(this).apply {
            text = "🎤"
            textSize = 18f
            background = framed(Milliy.OLTIN_LIGHT, 24, Milliy.OLTIN)
            setOnClickListener { startVoice() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        send = Button(this).apply {
            text = "➤"
            textSize = 18f
            setTextColor(Color.WHITE)
            background = round(coral, 24)
            setOnClickListener { if (Agent.running) Agent.stop() else submit() }
        }
        bottom.addView(send, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        root.addView(bottom)
        return root
    }

    private fun addBubble(user: Boolean, text: String, save: Boolean = true): TextView {
        if (save) history.add(user to text)
        val tv = TextView(this).apply {
            this.text = text
            textSize = 16f
            setTextIsSelectable(true)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            if (user) {
                setTextColor(Color.WHITE)
                background = round(green, 18)
            } else {
                setTextColor(Milliy.SIYOH)
                background = framed(Color.WHITE, 18, Milliy.OLTIN_LIGHT)
                elevation = dp(1).toFloat()
            }
        }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = if (user) Gravity.END else Gravity.START
            topMargin = dp(8)
            if (user) marginStart = dp(48) else marginEnd = dp(48)
        }
        list.addView(tv, lp)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        return tv
    }

    private fun submit() {
        val task = input.text.toString().trim()
        if (task.isEmpty() || Agent.running) return
        if (!Prefs.ready(this)) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        input.setText("")
        Voice.stop()
        addBubble(true, task)
        val status = addBubble(false, "O'ylayapman…", save = false)
        send.text = "■"
        send.background = round(Milliy.ANOR, 24)
        Thread {
            val answer = Agent.run(applicationContext, task) { thought ->
                runOnUiThread { status.text = "⏳ $thought" }
                HamrohService.instance?.overlay?.show("Hamroh: $thought")
            }
            runOnUiThread {
                list.removeView(status)
                addBubble(false, answer)
                send.text = "➤"
                send.background = round(Milliy.FIRUZA, 24)
                if (Prefs.speak(this)) Voice.say(answer)
            }
            // Vazifa boshqa ilovada tugagan bo'lsa, javobni ko'rsatish uchun Hamroh'ga qaytamiz
            HamrohService.instance?.bringHamrohToFront()
        }.start()
    }

    private fun startVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Gapiring…")
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, REQ_VOICE)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Bu telefonda ovozli kiritish yo'q", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK) {
            val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
            input.setText(text)
            submit()
        }
    }
}
