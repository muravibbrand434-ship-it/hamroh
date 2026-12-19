package uz.hamroh.agent

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/**
 * Asosiy oyna (Claude Duet uslubida):
 * Bugun · Suhbat · Vazifalar · Xotira — pastda buyruq maydoni doim ko'rinadi.
 */
class MainActivity : Activity() {

    companion object {
        const val EXTRA_TASK = "hamroh_task"       // darrov bajarish
        const val EXTRA_SUGGEST = "hamroh_suggest" // maydonga qo'yib, tasdiqni kutish
        const val EXTRA_TAB = "hamroh_tab"
        private const val REQ_VOICE = 7
        private const val REQ_PERMS = 8
        private var askedSetup = false
        private var askedPerms = false
    }

    private val tabs = listOf("bugun" to "Bugun", "suhbat" to "Suhbat", "vazifalar" to "Vazifalar", "xotira" to "Xotira")
    private var tab = "bugun"
    private lateinit var content: FrameLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var input: EditText
    private lateinit var send: Button
    private lateinit var who: TextView
    private var chatList: LinearLayout? = null
    private var chatScroll: ScrollView? = null
    private var statusView: TextView? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val big get() = Prefs.bigMode(this)
    private fun fs(size: Float) = if (big) size * 1.3f else size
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
        tab = savedInstanceState?.getString("tab") ?: "bugun"
        handleIntent(intent)
        showTab(tab)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", tab)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
        if (!Agent.running) showTab(tab)
    }

    override fun onResume() {
        super.onResume()
        refreshWho()
        try { Scheduler.ensureAll(applicationContext) } catch (_: Exception) {}
        try { TelegramBotService.start(applicationContext) } catch (_: Exception) {}
        if (!Agent.running) showTab(tab)
        if (!Prefs.ready(this) && !askedSetup) {
            askedSetup = true
            startActivity(Intent(this, SettingsActivity::class.java))
        } else if (!askedPerms) {
            askedPerms = true
            val need = ArrayList<String>()
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.READ_CALENDAR)
            }
            if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), REQ_PERMS)
        }
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        i.getStringExtra(EXTRA_TAB)?.let { tab = it; i.removeExtra(EXTRA_TAB) }
        i.getStringExtra(EXTRA_TASK)?.let { t ->
            i.removeExtra(EXTRA_TASK)
            input.setText(t)
            input.post { submit() }
            return
        }
        i.getStringExtra(EXTRA_SUGGEST)?.let { t ->
            i.removeExtra(EXTRA_SUGGEST)
            tab = "suhbat"
            input.setText(t)
            input.setSelection(input.text.length)
            Toast.makeText(this, "Tekshirib, ➤ ni bosing", Toast.LENGTH_SHORT).show()
            return
        }
        when (i.action) {
            Intent.ACTION_ASSIST -> if (!Agent.running) startVoice()
            Intent.ACTION_SEND -> {
                if (i.type?.startsWith("audio/") == true || (i.getStringExtra(Intent.EXTRA_TEXT) == null && streamUri(i) != null)) {
                    val uri = streamUri(i) ?: return
                    transcribe(uri, i.type ?: "audio/ogg")
                    return
                }
                val t = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
                tab = "suhbat"
                input.setText("Shu matn bilan yordam ber (tarjima qil yoki javob yoz):\n\n$t")
                input.setSelection(input.text.length)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun streamUri(i: Intent): android.net.Uri? {
        return if (Build.VERSION.SDK_INT >= 33) {
            i.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
        } else {
            i.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        }
    }

    private fun transcribe(uri: android.net.Uri, mime: String) {
        tab = "suhbat"
        input.post {
            showTab("suhbat")
            addBubble(true, "🎙 Ovozli xabar")
            statusView = addBubble(false, "Tinglayapman…", save = false)
            Thread {
                val res = try { Transcriber.handle(applicationContext, uri, mime) } catch (e: Exception) { "⚠ ${e.message}" }
                Store.addChat(applicationContext, false, res)
                runOnUiThread { showTab("suhbat"); if (Prefs.speak(this)) Voice.say(res.substringAfter("📝 Qisqacha:\n")) }
            }.start()
        }
    }

    // ======================== Asosiy tuzilma ========================
    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Milliy.QOGOZ) }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GirihDrawable(cell = dp(44).toFloat())
            setPadding(dp(16), dp(14), dp(12), dp(14))
        }
        top.addView(View(this).apply { background = StarDrawable() }, LinearLayout.LayoutParams(dp(34), dp(34)))
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        titles.addView(TextView(this).apply {
            text = "Hamroh"
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.create("serif", Typeface.BOLD)
            setShadowLayer(6f, 0f, 2f, Milliy.LAZURI_DARK)
        })
        who = TextView(this).apply { setTextColor(Milliy.OLTIN_LIGHT); textSize = 12f }
        titles.addView(who)
        top.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(Button(this).apply {
            text = "⚙"
            textSize = 18f
            setTextColor(Milliy.LAZURI)
            background = framed(Milliy.OLTIN_LIGHT, 22, Milliy.OLTIN)
            contentDescription = "Sozlamalar"
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(top)
        root.addView(View(this).apply { background = BorderDrawable() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(10)))

        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Buyruq maydoni
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = framed(Color.WHITE, 0, Milliy.OLTIN_LIGHT)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        input = EditText(this).apply {
            hint = "Hamroh'ga yozing…"
            textSize = fs(16f)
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
            contentDescription = "Ovoz bilan"
            setOnClickListener { startVoice() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        send = Button(this).apply {
            text = "➤"
            textSize = 18f
            setTextColor(Color.WHITE)
            background = round(Milliy.FIRUZA, 24)
            contentDescription = "Yuborish"
            setOnClickListener { if (Agent.running) Agent.stop() else submit() }
        }
        bottom.addView(send, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        root.addView(bottom)

        // Bo'limlar paneli
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Milliy.LAZURI)
            setPadding(dp(4), dp(4), dp(4), dp(6))
        }
        root.addView(tabBar)
        return root
    }

    private fun renderTabBar() {
        tabBar.removeAllViews()
        val waiting = Store.tasks(this).count { it.status == Store.WAITING }
        val shown = if (big) tabs.filter { it.first == "bugun" || it.first == "suhbat" } else tabs
        shown.forEach { (key, label) ->
            val active = key == tab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, dp(4))
                background = if (active) round(Color.parseColor("#22FFFFFF"), 12) else null
                isClickable = true
                contentDescription = label
                setOnClickListener { showTab(key) }
            }
            item.addView(View(this).apply {
                background = if (active) StarDrawable() else GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setStroke(dp(2), Milliy.OLTIN_LIGHT); setColor(Color.TRANSPARENT)
                }
            }, LinearLayout.LayoutParams(dp(18), dp(18)))
            item.addView(TextView(this).apply {
                text = if (key == "vazifalar" && waiting > 0) "$label ($waiting)" else label
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(if (active) Color.WHITE else Milliy.OLTIN_LIGHT)
                if (active) typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(3), 0, 0)
            })
            tabBar.addView(item, LinearLayout.LayoutParams(0, dp(54), 1f))
        }
    }

    private fun showTab(key: String) {
        tab = key
        renderTabBar()
        content.removeAllViews()
        chatList = null
        chatScroll = null
        val v = when (key) {
            "suhbat" -> chatView()
            "vazifalar" -> tasksView()
            "xotira" -> memoryView()
            else -> todayView()
        }
        content.addView(v)
    }

    // ======================== Yordamchi elementlar ========================
    private fun page(): Pair<ScrollView, LinearLayout> {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        return ScrollView(this).apply { addView(col) } to col
    }

    private fun heading(t: String, sub: String? = null): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(14), 0, dp(6))
        addView(TextView(this@MainActivity).apply {
            text = t
            textSize = 18f
            typeface = Typeface.create("serif", Typeface.BOLD)
            setTextColor(Milliy.LAZURI)
        })
        if (sub != null) addView(TextView(this@MainActivity).apply { text = sub; textSize = 13f; setTextColor(Milliy.SIYOH_SOFT) })
    }

    private fun card(accent: Int = Milliy.OLTIN_LIGHT): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = framed(Color.WHITE, 16, accent)
        elevation = dp(1).toFloat()
        setPadding(dp(14), dp(12), dp(14), dp(12))
    }

    private fun addCard(col: LinearLayout, v: View) {
        col.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
    }

    private fun txt(t: String, size: Float = 15f, color: Int = Milliy.SIYOH, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = fs(size)
        setTextColor(color)
        setLineSpacing(0f, 1.15f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun chip(t: String, color: Int) = TextView(this).apply {
        text = t
        textSize = 11f
        setTextColor(Color.WHITE)
        background = round(color, 10)
        setPadding(dp(8), dp(2), dp(8), dp(2))
    }

    private fun smallButton(t: String, primary: Boolean, onClick: () -> Unit) = Button(this).apply {
        text = t
        textSize = 13f
        isAllCaps = false
        setTextColor(if (primary) Color.WHITE else Milliy.LAZURI)
        background = if (primary) round(Milliy.LAZURI, 12) else framed(Color.WHITE, 12, Milliy.OLTIN)
        setPadding(dp(14), 0, dp(14), 0)
        setOnClickListener { onClick() }
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, 0)
        views.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)).apply { if (i > 0) marginStart = dp(8) })
        }
    }

    private fun statusColor(s: String) = when (s) {
        Store.WAITING -> Milliy.ANOR
        Store.ACTIVE -> Milliy.FIRUZA
        Store.SCHEDULED -> Milliy.OLTIN
        Store.DONE -> Color.parseColor("#2E7D4F")
        else -> Milliy.SIYOH_SOFT
    }

    // ======================== BUGUN ========================
    private fun greeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val g = when (h) { in 5..10 -> "Xayrli tong"; in 11..16 -> "Xayrli kun"; in 17..22 -> "Xayrli kech"; else -> "Xayrli tun" }
        val n = Prefs.name(this)
        return if (n.isBlank()) g else "$g, $n"
    }

    private fun todayView(): View {
        val (scroll, col) = page()
        col.addView(TextView(this).apply {
            text = greeting()
            textSize = 26f
            typeface = Typeface.create("serif", Typeface.BOLD)
            setTextColor(Milliy.SIYOH)
        })
        col.addView(txt(Store.fmt(System.currentTimeMillis(), "d MMMM, EEEE"), 14f, Milliy.SIYOH_SOFT))

        // Ruxsatlar
        val missing = ArrayList<Pair<String, () -> Unit>>()
        if (HamrohService.instance == null) missing.add("Telefonni boshqarish ruxsati" to {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        if (!notesAllowed()) missing.add("Xabarlarni ko'rish (xulosa va eslatmalar uchun)" to {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        if (missing.isNotEmpty()) {
            val c = card(Milliy.OLTIN)
            c.background = framed(Color.parseColor("#FFF6DD"), 16, Milliy.OLTIN)
            c.addView(txt("To'liq ishlashim uchun ruxsat kerak:", 14f, Milliy.SIYOH, bold = true))
            missing.forEach { (label, action) -> c.addView(row(smallButton("Yoqish", true, action), txt(label, 13f))) }
            addCard(col, c)
        }

        // Ertalabki xulosa
        col.addView(heading("☀ Kun xulosasi"))
        val brief = card(Milliy.OLTIN)
        val briefText = Prefs.lastBrief(this)
        val briefAt = Prefs.lastBriefAt(this)
        val body = txt(if (briefText.isBlank()) "Har kuni soat ${Prefs.briefTime(this)} da kun xulosasini tayyorlab beraman: uchrashuvlar, javob kutayotgan xabarlar va ishlar." else briefText)
        brief.addView(body)
        if (briefAt > 0) brief.addView(txt("Tayyorlandi: ${Store.fmt(briefAt)}", 12f, Milliy.SIYOH_SOFT).apply { setPadding(0, dp(6), 0, 0) })
        brief.addView(row(smallButton(if (briefText.isBlank()) "Hozir tayyorla" else "Yangilash", true) {
            body.text = "Tayyorlanmoqda…"
            Thread {
                val t = try { Brief.run(applicationContext, notify = false) } catch (e: Exception) { "⚠ ${e.message}" }
                runOnUiThread { if (tab == "bugun") showTab("bugun") else body.text = t }
            }.start()
        }))
        addCard(col, brief)

        // Tezkor ishlar
        col.addView(heading("Tezkor ishlar"))
        val quick = listOf(
            "🌐 Tarjimon" to "#tarjimon",
            "👀 Ekranga qara" to "#ekran",
            "💡 Kommunal qarzlar" to "Click yoki Payme ilovasini ochib, kommunal to'lovlar (gaz, svet, suv) bo'yicha qarzlarimni ko'rsat. To'lov qilma, faqat ko'rsat.",
            "🏛 my.gov.uz" to "my.gov.uz da kerakli xizmatni qanday olishni qadamma-qadam tushuntir: ",
            "✉ Xatga javob" to "Shu xatni o'zbekchaga tarjima qil va javob loyihasini xat tilida yoz:\n",
            "🛍 Mijozlarga javob" to "Telegramdagi javobsiz mijoz xabarlarini top va har biriga javob loyihasini tayyorla. Yuborishdan oldin so'ra.",
            "📒 Savdo yozish" to "Savdo daftariga yoz: ",
            "💸 Qarz yozish" to "Qarz daftariga yoz: ",
            "💊 Dori eslatmasi" to "Har kuni soat 08:00 da dori ichishni eslat",
            "🛡 Xabarni tekshir" to "Shu xabar firibgarlik emasmi? Tekshir:\n",
            "🎙 Ovozli xabar" to "",
            "🖥 Kompyuterga" to "Kompyuterda: ",
        ).let { if (big) it.filter { q -> q.first.contains("Tarjimon") || q.first.contains("Ekranga") || q.first.contains("Dori") || q.first.contains("Xabarni") || q.first.contains("Ovozli") } else it }
        var line: LinearLayout? = null
        quick.forEachIndexed { i, (label, prompt) ->
            if (i % 2 == 0) {
                line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                col.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }
            line?.addView(Button(this).apply {
                text = label
                textSize = fs(13f)
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(Milliy.SIYOH)
                setPadding(dp(12), 0, dp(8), 0)
                background = framed(Color.WHITE, 14, Milliy.OLTIN_LIGHT)
                setOnClickListener {
                    if (prompt == "#tarjimon") {
                        startActivity(Intent(this@MainActivity, InterpreterActivity::class.java))
                    } else if (prompt == "#ekran") {
                        addTip("Kerakli ilovani oching va ekran chetidagi oltin yulduzni bosing — Hamroh ekranga qarab, nima qilishni aytadi.")
                    } else if (prompt.isEmpty()) {
                        addTip("Telegramda ovozli xabarni bosib turing → «Ulashish» → «Hamroh». Men uni yozuvga aylantirib, qisqa mazmunini aytaman.")
                    } else {
                        showTab("suhbat")
                        input.setText(prompt)
                        input.setSelection(input.text.length)
                        input.requestFocus()
                    }
                }
            }, LinearLayout.LayoutParams(0, dp(if (big) 64 else 52), 1f).apply { if (i % 2 == 1) marginStart = dp(8) })
        }

        // Daftar
        if (!big && (Store.sales(this).isNotEmpty() || Store.debts(this).any { !it.closed })) {
            col.addView(heading("📒 Daftar"))
            val d = card()
            d.addView(txt(Store.ledgerText(this), 14f))
            addCard(col, d)
        }

        // Sizni kutmoqda
        val waiting = Store.tasks(this).filter { it.status == Store.WAITING }.takeLast(10).reversed()
        col.addView(heading("Sizni kutmoqda", if (waiting.isEmpty()) "Hozircha hech narsa yo'q — hammasi joyida ✓" else null))
        waiting.forEach { t ->
            val c = card(Milliy.ANOR)
            c.addView(txt(t.title, 15f, bold = true))
            c.addView(txt(Store.fmt(t.created), 12f, Milliy.SIYOH_SOFT))
            c.addView(row(
                smallButton("Bajar", true) { runSuggested(t) },
                smallButton("Kerak emas", false) { Store.updateTask(this, t.id, status = Store.DONE, result = "Kerak emas deb belgilandi"); showTab("bugun") },
            ))
            addCard(col, c)
        }

        // Rejalashtirilgan
        val scheduled = Store.tasks(this).filter { it.status == Store.SCHEDULED }.sortedBy { it.nextAt }.take(8)
        col.addView(heading("Rejalashtirilgan", if (scheduled.isEmpty()) "Masalan: «Har kuni soat 9 da dollar kursini aytib tur»" else null))
        scheduled.forEach { t ->
            val c = card()
            c.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(chip(Store.fmt(t.nextAt, "HH:mm"), Milliy.OLTIN))
                addView(txt("  " + t.title + if (t.repeat == "daily") "  · har kuni" else "", 14f))
            })
            addCard(col, c)
        }
        return scroll
    }

    private fun addTip(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    private fun notesAllowed(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(ComponentName(this, NotesListener::class.java).flattenToString())
    }

    private fun runSuggested(t: Store.Task) {
        if (Agent.running) return
        showTab("suhbat")
        startTask(t.prompt, t.id)
    }

    // ======================== SUHBAT ========================
    private fun chatView(): View {
        val (scroll, col) = page()
        chatList = col
        chatScroll = scroll
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(smallButton("Yangi suhbat", false) {
                Agent.clearMemory()
                Store.clearChatView(this@MainActivity)
                showTab("suhbat")
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)))
        })
        val lines = Store.chatForView(this)
        if (lines.isEmpty()) {
            val n = Prefs.name(this)
            addBubble(false, "Salom${if (n.isNotBlank()) ", $n" else ""}! Nima qilay? Masalan: «Telegramda onamga ertaga boraman deb yoz», «har kuni soat 8 da ob-havoni ayt» yoki «shu inglizcha xatni tarjima qil».", save = false)
        } else lines.forEach { addBubble(it.user, it.text, save = false) }
        if (Agent.running) statusView = addBubble(false, "⏳ Ishlayapman…", save = false)
        return scroll
    }

    private fun addBubble(user: Boolean, text: String, save: Boolean = true): TextView? {
        if (save) Store.addChat(this, user, text)
        val list = chatList ?: return null
        val tv = TextView(this).apply {
            this.text = text
            textSize = fs(16f)
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.12f)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            if (user) {
                setTextColor(Color.WHITE)
                background = round(Milliy.LAZURI, 18)
            } else {
                setTextColor(Milliy.SIYOH)
                background = framed(Color.WHITE, 18, Milliy.OLTIN_LIGHT)
                elevation = dp(1).toFloat()
            }
        }
        list.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = if (user) Gravity.END else Gravity.START
            topMargin = dp(8)
            if (user) marginStart = dp(48) else marginEnd = dp(48)
        })
        chatScroll?.post { chatScroll?.fullScroll(View.FOCUS_DOWN) }
        return tv
    }

    // ======================== VAZIFALAR ========================
    private fun tasksView(): View {
        val (scroll, col) = page()
        val all = Store.tasks(this)
        val groups = listOf(
            Store.ACTIVE to "Bajarilmoqda",
            Store.WAITING to "Sizni kutmoqda",
            Store.SCHEDULED to "Rejalashtirilgan",
            Store.DONE to "Bajarildi",
        )
        if (all.isEmpty()) {
            col.addView(heading("Vazifalar", "Hali vazifa yo'q. Hamroh'ga buyruq bering — shu yerda ko'rinadi."))
        }
        groups.forEach { (status, label) ->
            var items = all.filter { it.status == status || (status == Store.DONE && it.status == Store.FAILED) }
            items = if (status == Store.SCHEDULED) items.sortedBy { it.nextAt } else items.sortedByDescending { it.created }
            if (items.isEmpty()) return@forEach
            col.addView(heading("$label (${items.size})"))
            items.take(if (status == Store.DONE) 20 else 50).forEach { t ->
                val c = card(if (status == Store.WAITING) Milliy.ANOR else Milliy.OLTIN_LIGHT)
                c.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(chip(t.status, statusColor(t.status)))
                    val time = if (t.nextAt > 0 && status == Store.SCHEDULED) Store.fmt(t.nextAt) + if (t.repeat == "daily") " · har kuni" else "" else Store.fmt(t.created)
                    addView(txt("  $time", 12f, Milliy.SIYOH_SOFT))
                })
                c.addView(txt(t.title, 15f, bold = true).apply { setPadding(0, dp(6), 0, 0) })
                if (t.result.isNotBlank()) c.addView(txt(t.result.take(300), 13f, Milliy.SIYOH_SOFT).apply { setPadding(0, dp(4), 0, 0) })
                val buttons = ArrayList<View>()
                if (status == Store.WAITING) buttons.add(smallButton("Bajar", true) { runSuggested(t) })
                if (status == Store.DONE || status == Store.FAILED) buttons.add(smallButton("Qayta", false) { showTab("suhbat"); startTask(t.prompt, null) })
                buttons.add(smallButton("O'chirish", false) {
                    Scheduler.cancelTask(this, t.id)
                    Store.removeTask(this, t.id)
                    showTab("vazifalar")
                })
                c.addView(row(*buttons.toTypedArray()))
                addCard(col, c)
            }
        }
        return scroll
    }

    // ======================== XOTIRA ========================
    private fun memoryView(): View {
        val (scroll, col) = page()
        col.addView(heading("Xotira", "Hamroh siz haqingizda eslab qolganlari. Keraksizini o'chirib tashlang."))
        val add = card(Milliy.OLTIN)
        val field = EditText(this).apply {
            hint = "Masalan: Mening do'konim Chilonzorda"
            textSize = 15f
            background = framed(Milliy.QOGOZ, 12, Milliy.OLTIN_LIGHT)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        add.addView(field)
        add.addView(row(smallButton("Eslab qol", true) {
            val t = field.text.toString().trim()
            if (t.isNotEmpty()) { Store.addFact(this, t); showTab("xotira") }
        }))
        addCard(col, add)
        val facts = Store.facts(this).reversed()
        if (facts.isEmpty()) col.addView(txt("Hali hech narsa yo'q. Suhbat davomida «buni eslab qol» desangiz, shu yerda paydo bo'ladi.", 14f, Milliy.SIYOH_SOFT).apply { setPadding(0, dp(12), 0, 0) })
        facts.forEach { f ->
            val c = card()
            c.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(View(this@MainActivity).apply { background = StarDrawable() }, LinearLayout.LayoutParams(dp(14), dp(14)))
                addView(txt("  " + f.text, 15f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(Button(this@MainActivity).apply {
                    text = "✕"
                    setTextColor(Milliy.ANOR)
                    background = null
                    contentDescription = "O'chirish"
                    setOnClickListener { Store.removeFact(this@MainActivity, f.id); showTab("xotira") }
                }, LinearLayout.LayoutParams(dp(44), dp(44)))
            })
            addCard(col, c)
        }
        return scroll
    }

    // ======================== Buyruq bajarish ========================
    private fun refreshWho() {
        if (!Prefs.ready(this)) { who.text = "AI ulanmagan — ⚙ ni bosing"; return }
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

    private fun submit() {
        val task = input.text.toString().trim()
        if (task.isEmpty() || Agent.running) return
        if (!Offline.online(this)) {
            input.setText("")
            if (tab != "suhbat") showTab("suhbat")
            addBubble(true, task)
            addBubble(false, Offline.handle(this, task)
                ?: "Internet yo'q. Hozir faqat oddiy buyruqlar ishlaydi: «7:30 ga budilnik qo'y», «20:00 da dori ichishni eslat».")
            return
        }
        if (!Prefs.ready(this)) {
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        input.setText("")
        if (tab != "suhbat") showTab("suhbat")
        startTask(task, null)
    }

    private fun startTask(task: String, taskId: String?) {
        Voice.stop()
        addBubble(true, task)
        statusView = addBubble(false, "O'ylayapman…", save = false)
        send.text = "■"
        send.background = round(Milliy.ANOR, 24)
        Thread {
            val answer = Agent.run(applicationContext, task, taskId) { thought ->
                runOnUiThread { statusView?.text = "⏳ $thought" }
                HamrohService.instance?.overlay?.show("Hamroh: $thought")
            }
            Store.addChat(applicationContext, false, answer)
            runOnUiThread {
                send.text = "➤"
                send.background = round(Milliy.FIRUZA, 24)
                showTab("suhbat")
                if (Prefs.speak(this)) Voice.say(answer)
            }
            HamrohService.instance?.bringHamrohToFront()
        }.start()
    }

    private fun startVoice() {
        val lang = when (Prefs.lang(this)) { "ru" -> "ru-RU"; "en" -> "en-US"; else -> "uz-UZ" }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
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
