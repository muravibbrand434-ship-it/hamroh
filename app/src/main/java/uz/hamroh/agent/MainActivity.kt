package uz.hamroh.agent

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

/**
 * Asosiy oyna (Claude Duet uslubida, «premium va sokin» dizayn):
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

    private data class Tab(val key: String, val label: String, val icon: Int, val iconOn: Int)
    private data class Q(val icon: Int, val label: String, val prompt: String, val gold: Boolean = false)

    private val tabs = listOf(
        Tab("bugun", "Bugun", R.drawable.ph_house, R.drawable.ph_house_fill),
        Tab("suhbat", "Suhbat", R.drawable.ph_chat_circle_text, R.drawable.ph_chat_circle_text_fill),
        Tab("vazifalar", "Vazifalar", R.drawable.ph_list_checks, R.drawable.ph_list_checks_fill),
        Tab("xotira", "Xotira", R.drawable.ph_brain, R.drawable.ph_brain_fill),
    )
    private var tab = "bugun"
    private lateinit var content: FrameLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var input: EditText
    private lateinit var sendBtn: FrameLayout
    private lateinit var who: TextView
    private var chatList: LinearLayout? = null
    private var chatScroll: ScrollView? = null
    private var statusView: TextView? = null

    private fun dp(v: Int) = Ui.dp(this, v)
    private val big get() = Prefs.bigMode(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Prefs.onboarded(this)) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        T.init(this)
        Voice.init(this)
        Ui.systemBars(this)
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

    // ======================== Kiruvchi so'rovlar ========================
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
            Toast.makeText(this, "Tekshirib, yuborish tugmasini bosing", Toast.LENGTH_SHORT).show()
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
            addBubble(true, "Ovozli xabar")
            statusView = addThinking("Tinglayapman…")
            Thread {
                val res = try { Transcriber.handle(applicationContext, uri, mime) } catch (e: Exception) { "⚠ ${e.message}" }
                Store.addChat(applicationContext, false, res)
                runOnUiThread { showTab("suhbat"); if (Prefs.speak(this)) Voice.say(res.substringAfter("📝 Qisqacha:\n")) }
            }.start()
        }
    }

    // ======================== Asosiy tuzilma ========================
    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(T.bg) }

        // Yuqori panel: logotip, nom, holat, sozlamalar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(8), dp(6))
        }
        top.addView(Ui.logo(this, 34))
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        titles.addView(Ui.text(this, "Hamroh", 19f, T.text, 700))
        who = Ui.text(this, "", 12f, T.text2)
        titles.addView(who)
        top.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(Ui.iconButton(this, R.drawable.ph_gear_six, "Sozlamalar") {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        root.addView(top)

        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Buyruq maydoni
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.shape(this@MainActivity, T.surface, 26, T.border)
            setPadding(dp(16), 0, dp(4), 0)
            minimumHeight = dp(52)
        }
        input = EditText(this).apply {
            hint = "Hamroh'ga yozing…"
            textSize = 15f * Ui.scale(this@MainActivity)
            typeface = Ui.font(this@MainActivity)
            setTextColor(T.text)
            setHintTextColor(T.text2)
            background = null
            maxLines = 5
            setPadding(0, dp(12), 0, dp(12))
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, id, ev ->
                if (id == EditorInfo.IME_ACTION_SEND || ev?.keyCode == KeyEvent.KEYCODE_ENTER) { submit(); true } else false
            }
        }
        pill.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        pill.addView(Ui.iconButton(this, R.drawable.ph_microphone, "Ovoz bilan aytish", T.text2, size = 44) { startVoice() })
        bottom.addView(pill, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        sendBtn = Ui.iconButton(this, R.drawable.ph_paper_plane_right, "Yuborish", T.onPrimary, T.primary, 52) {
            if (Agent.running) Agent.stop() else submit()
        }
        bottom.addView(sendBtn, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(8) })
        root.addView(bottom)

        // Bo'limlar paneli
        root.addView(Ui.divider(this))
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(T.surface)
            setPadding(dp(6), dp(6), dp(6), dp(8))
        }
        root.addView(tabBar)
        return root
    }

    private fun setSendState(running: Boolean) {
        sendBtn.removeAllViews()
        sendBtn.background = Ui.ripple(Ui.oval(if (running) T.danger else T.primary), Ui.oval(Color.WHITE))
        sendBtn.contentDescription = if (running) "To'xtatish" else "Yuborish"
        sendBtn.addView(Ui.icon(this, if (running) R.drawable.ph_stop else R.drawable.ph_paper_plane_right,
            if (running) Color.WHITE else T.onPrimary, 22),
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
    }

    private fun renderTabBar() {
        tabBar.removeAllViews()
        val waiting = Store.tasks(this).count { it.status == Store.WAITING }
        val shown = if (big) tabs.filter { it.key == "bugun" || it.key == "suhbat" } else tabs
        shown.forEach { t ->
            val active = t.key == tab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                background = Ui.ripple(null, Ui.shape(this@MainActivity, Color.WHITE, 16))
                contentDescription = t.label + if (active) ", tanlangan" else ""
                setOnClickListener { showTab(t.key) }
            }
            val pillBox = FrameLayout(this).apply {
                background = if (active) Ui.shape(this@MainActivity, T.accentSoft, 16) else null
            }
            pillBox.addView(Ui.icon(this, if (active) t.iconOn else t.icon, if (active) T.accent else T.text2, 22),
                FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            if (t.key == "vazifalar" && waiting > 0) {
                pillBox.addView(Ui.text(this, waiting.toString(), 10f, Color.WHITE, 700).apply {
                    gravity = Gravity.CENTER
                    background = Ui.shape(this@MainActivity, T.danger, 99)
                    setPadding(dp(5), 0, dp(5), 0)
                }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, dp(16), Gravity.TOP or Gravity.END).apply { topMargin = dp(1); rightMargin = dp(6) })
            }
            item.addView(pillBox, LinearLayout.LayoutParams(dp(60), dp(32)))
            item.addView(Ui.text(this, t.label, 11.5f, if (active) T.text else T.text2, if (active) 700 else 500).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, 0)
            })
            tabBar.addView(item, LinearLayout.LayoutParams(0, dp(60), 1f))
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
        setSendState(Agent.running)
    }

    // ======================== Yordamchilar ========================
    private fun page(): Pair<ScrollView, LinearLayout> {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(24))
        }
        return ScrollView(this).apply { addView(col); isVerticalScrollBarEnabled = false } to col
    }

    private fun add(col: LinearLayout, v: View, top: Int = 8) {
        col.addView(v, Ui.lp(this, top = top))
    }

    private fun smallBtn(label: String, kind: Ui.Kind, onClick: () -> Unit): View =
        Ui.button(this, label, kind, height = 42, onClick = onClick)

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(10), 0, 0)
        views.forEachIndexed { i, v ->
            addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(42)).apply { if (i > 0) marginStart = dp(8) })
        }
    }

    private fun iconTile(res: Int, gold: Boolean) = FrameLayout(this).apply {
        background = Ui.shape(this@MainActivity, if (gold) T.accentSoft else T.surface2, 12)
        addView(Ui.icon(this@MainActivity, res, if (gold) T.accent else T.text, 20), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
    }

    private fun listCard(iconRes: Int, title: String, sub: String?, gold: Boolean = true, trailing: View? = null): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.shape(this@MainActivity, T.surface, 18, T.border)
            setPadding(dp(14), dp(12), dp(10), dp(12))
        }
        c.addView(iconTile(iconRes, gold), LinearLayout.LayoutParams(dp(40), dp(40)))
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(4), 0) }
        texts.addView(Ui.text(this, title, 14.5f, T.text, 600))
        if (!sub.isNullOrBlank()) texts.addView(Ui.text(this, sub, 12.5f, T.text2))
        c.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing != null) c.addView(trailing)
        return c
    }

    private fun sectionHead(col: LinearLayout, title: String, right: String? = null) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(0, dp(22), 0, dp(2))
        }
        r.addView(Ui.text(this, title, 16f, T.text, 700), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (right != null) r.addView(Ui.text(this, right, 12.5f, T.text2, 500))
        col.addView(r)
    }

    // ======================== BUGUN ========================
    private fun greeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val g = when (h) { in 5..10 -> "Xayrli tong"; in 11..16 -> "Xayrli kun"; in 17..22 -> "Xayrli kech"; else -> "Xayrli tun" }
        val n = Prefs.name(this)
        return if (n.isBlank()) g else "$g,\n$n"
    }

    private fun todayView(): View {
        val (scroll, col) = page()
        col.addView(Ui.text(this, greeting(), 26f, T.text, 700).apply { setLineSpacing(0f, 1.1f); setPadding(0, dp(6), 0, 0) })
        col.addView(Ui.text(this, Store.fmt(System.currentTimeMillis(), "EEEE, d MMMM"), 13f, T.text2).apply { setPadding(0, dp(4), 0, 0) })

        // Ruxsatlar
        val missing = ArrayList<Pair<String, () -> Unit>>()
        if (HamrohService.instance == null) missing.add("Telefonni boshqarish" to {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        if (!notesAllowed()) missing.add("Xabarlarni ko'rish" to {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        if (missing.isNotEmpty()) {
            val c = Ui.card(this, T.surface, T.border)
            c.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(Ui.icon(this@MainActivity, R.drawable.ph_warning_circle, T.accent, 20))
                addView(Ui.text(this@MainActivity, "  To'liq ishlashim uchun ruxsat kerak", 14f, T.text, 600))
            })
            missing.forEach { (label, action) ->
                c.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(10), 0, 0)
                    addView(Ui.text(this@MainActivity, label, 14f, T.text2), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(smallBtn("Yoqish", Ui.Kind.PRIMARY, action), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(42)))
                })
            }
            add(col, c, 16)
        }

        // Kun xulosasi
        val brief = Ui.card(this, T.accentSoft, null)
        val at = Prefs.lastBriefAt(this)
        brief.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.icon(this@MainActivity, R.drawable.ph_sun, T.accent, 18))
            addView(Ui.text(this@MainActivity, "  KUN XULOSASI" + if (at > 0) " · ${Store.fmt(at, "HH:mm")}" else "", 12.5f, T.accent, 700))
        })
        val briefText = Prefs.lastBrief(this)
        val body = Ui.text(this, briefText.ifBlank { "Har kuni soat ${Prefs.briefTime(this)} da kun xulosasini tayyorlayman: uchrashuvlar, javob kutayotgan xabarlar va ishlar." }, 14.5f, T.text)
        body.setPadding(0, dp(6), 0, 0)
        brief.addView(body)
        brief.addView(row(smallBtn(if (briefText.isBlank()) "Hozir tayyorla" else "Yangilash", Ui.Kind.SECONDARY) {
            body.text = "Tayyorlanmoqda…"
            Thread {
                val t = try { Brief.run(applicationContext, notify = false) } catch (e: Exception) { "⚠ ${e.message}" }
                runOnUiThread { if (tab == "bugun") showTab("bugun") else body.text = t }
            }.start()
        }))
        add(col, brief, 16)

        // Sizni kutmoqda
        val waiting = Store.tasks(this).filter { it.status == Store.WAITING }.takeLast(10).reversed()
        if (waiting.isNotEmpty()) {
            sectionHead(col, "Sizni kutmoqda", waiting.size.toString())
            waiting.forEach { t ->
                val c = Ui.card(this, T.surface, T.border)
                val holder = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                holder.addView(View(this).apply { background = Ui.shape(this@MainActivity, T.danger, 2) },
                    LinearLayout.LayoutParams(dp(3), LinearLayout.LayoutParams.MATCH_PARENT).apply { marginEnd = dp(12) })
                val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                inner.addView(Ui.text(this, t.title, 14.5f, T.text, 700))
                inner.addView(Ui.text(this, Store.fmt(t.created), 12f, T.text2))
                inner.addView(row(
                    smallBtn("Bajar", Ui.Kind.PRIMARY) { runSuggested(t) },
                    smallBtn("Kerak emas", Ui.Kind.SECONDARY) {
                        Store.updateTask(this, t.id, status = Store.DONE, result = "Kerak emas deb belgilandi"); showTab("bugun")
                    },
                ))
                holder.addView(inner, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                c.addView(holder)
                add(col, c)
            }
        }

        // Tezkor ishlar
        sectionHead(col, "Tezkor ishlar")
        var quick = listOf(
            Q(R.drawable.ph_eye, "Ekranga qara", "#ekran", true),
            Q(R.drawable.ph_translate, "Tarjimon", "#tarjimon", true),
            Q(R.drawable.ph_waveform, "Ovozli xabar", ""),
            Q(R.drawable.ph_shield_check, "Xabarni tekshir", "Shu xabar firibgarlik emasmi? Tekshir:\n"),
            Q(R.drawable.ph_envelope_simple, "Xatga javob", "Shu xatni o'zbekchaga tarjima qil va javob loyihasini xat tilida yoz:\n"),
            Q(R.drawable.ph_storefront, "Mijozlarga javob", "Telegramdagi javobsiz mijoz xabarlarini top va har biriga javob loyihasini tayyorla. Yuborishdan oldin so'ra."),
            Q(R.drawable.ph_receipt, "Savdo yozish", "Savdo daftariga yoz: "),
            Q(R.drawable.ph_hand_coins, "Qarz yozish", "Qarz daftariga yoz: "),
            Q(R.drawable.ph_pill, "Dori eslatmasi", "Har kuni soat 08:00 da dori ichishni eslat"),
            Q(R.drawable.ph_lightbulb, "Kommunal qarzlar", "Click yoki Payme ilovasini ochib, kommunal to'lovlar (gaz, svet, suv) bo'yicha qarzlarimni ko'rsat. To'lov qilma, faqat ko'rsat."),
            Q(R.drawable.ph_bank, "my.gov.uz", "my.gov.uz da kerakli xizmatni qanday olishni qadamma-qadam tushuntir: "),
            Q(R.drawable.ph_desktop, "Kompyuterga", "Kompyuterda: "),
        )
        if (big) quick = quick.filter { it.label in setOf("Ekranga qara", "Tarjimon", "Ovozli xabar", "Xabarni tekshir", "Dori eslatmasi") }
        var line: LinearLayout? = null
        quick.forEachIndexed { i, q ->
            if (i % 2 == 0) {
                val l = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                col.addView(l, Ui.lp(this, top = 8))
                line = l
            }
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = Ui.ripple(Ui.shape(this@MainActivity, T.surface, 16, T.border), Ui.shape(this@MainActivity, Color.WHITE, 16))
                setPadding(dp(12), dp(12), dp(12), dp(12))
                isClickable = true
                isFocusable = true
                contentDescription = q.label
                setOnClickListener { onQuick(q) }
            }
            tile.addView(iconTile(q.icon, q.gold), LinearLayout.LayoutParams(dp(36), dp(36)))
            tile.addView(Ui.text(this, q.label, 13.5f, T.text, 600).apply { setPadding(0, dp(8), 0, 0) })
            line?.addView(tile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (i % 2 == 1) marginStart = dp(8) })
        }

        // Rejalashtirilgan
        val scheduled = Store.tasks(this).filter { it.status == Store.SCHEDULED }.sortedBy { it.nextAt }.take(6)
        if (scheduled.isNotEmpty()) {
            sectionHead(col, "Rejalashtirilgan", scheduled.size.toString())
            scheduled.forEach { t ->
                val icon = if (t.prompt.startsWith("ESLATMA:")) R.drawable.ph_bell else R.drawable.ph_clock
                add(col, listCard(icon, t.title.removePrefix("Eslatma: "),
                    (if (t.repeat == "daily") "Har kuni · " else Store.fmt(t.nextAt, "dd.MM") + " · ") + Store.fmt(t.nextAt, "HH:mm")))
            }
        }
        return scroll
    }

    private fun onQuick(q: Q) {
        when (q.prompt) {
            "#tarjimon" -> startActivity(Intent(this, InterpreterActivity::class.java))
            "#ekran" -> tip("Kerakli ilovani oching va ekran chetidagi oltin yulduzni bosing — Hamroh ekranga qarab, nima qilishni aytadi.")
            "" -> tip("Telegramda ovozli xabarni bosib turing → «Ulashish» → «Hamroh». Men uni yozuvga aylantirib, qisqa mazmunini aytaman.")
            else -> {
                showTab("suhbat")
                input.setText(q.prompt)
                input.setSelection(input.text.length)
                input.requestFocus()
            }
        }
    }

    private fun tip(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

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
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        head.addView(Ui.button(this, "Yangi suhbat", Ui.Kind.GHOST, R.drawable.ph_plus, 40) {
            Agent.clearMemory()
            Store.clearChatView(this)
            showTab("suhbat")
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)))
        col.addView(head)
        val lines = Store.chatForView(this)
        if (lines.isEmpty()) {
            val n = Prefs.name(this)
            addBubble(false, "Salom${if (n.isNotBlank()) ", $n" else ""}! Nima qilay? Masalan: «Telegramda onamga ertaga boraman deb yoz», «har kuni soat 8 da ob-havoni ayt» yoki «shu inglizcha xatni tarjima qil».", save = false)
        } else lines.forEach { addBubble(it.user, it.text, save = false) }
        if (Agent.running) statusView = addThinking("Ishlayapman…")
        return scroll
    }

    private fun addThinking(text: String): TextView? {
        val list = chatList ?: return null
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(10), 0, 0)
        }
        r.addView(View(this).apply { background = Ui.oval(T.accent) }, LinearLayout.LayoutParams(dp(7), dp(7)))
        val tv = Ui.text(this, text, 13.5f, T.text2).apply { setPadding(dp(8), 0, 0, 0) }
        r.addView(tv)
        list.addView(r)
        chatScroll?.post { chatScroll?.fullScroll(View.FOCUS_DOWN) }
        return tv
    }

    private fun addBubble(user: Boolean, text: String, save: Boolean = true): TextView? {
        if (save) Store.addChat(this, user, text)
        val list = chatList ?: return null
        val tv = Ui.text(this, text, 15f, if (user) T.onUserBubble else T.text).apply {
            setTextIsSelectable(true)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = if (user) Ui.shape(this@MainActivity, T.userBubble, 18) else Ui.shape(this@MainActivity, T.surface, 18, T.border)
        }
        list.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = if (user) Gravity.END else Gravity.START
            topMargin = dp(8)
            if (user) marginStart = dp(48) else marginEnd = dp(40)
        })
        chatScroll?.post { chatScroll?.fullScroll(View.FOCUS_DOWN) }
        return tv
    }

    // ======================== VAZIFALAR ========================
    private fun tasksView(): View {
        val (scroll, col) = page()
        col.addView(Ui.text(this, "Vazifalar", 24f, T.text, 700).apply { setPadding(0, dp(6), 0, 0) })
        val all = Store.tasks(this)
        if (all.isEmpty()) {
            col.addView(Ui.text(this, "Hali vazifa yo'q. Hamroh'ga buyruq bering — shu yerda ko'rinadi.", 14f, T.text2).apply { setPadding(0, dp(6), 0, 0) })
        }
        val groups = listOf(
            Store.ACTIVE to "Bajarilmoqda",
            Store.WAITING to "Sizni kutmoqda",
            Store.SCHEDULED to "Rejalashtirilgan",
            Store.DONE to "Bajarildi",
        )
        groups.forEach { (status, label) ->
            var items = all.filter { it.status == status || (status == Store.DONE && it.status == Store.FAILED) }
            items = if (status == Store.SCHEDULED) items.sortedBy { it.nextAt } else items.sortedByDescending { it.created }
            if (items.isEmpty()) return@forEach
            sectionHead(col, label, items.size.toString())
            items.take(if (status == Store.DONE) 20 else 50).forEach { t -> add(col, taskCard(t, status)) }
        }
        return scroll
    }

    private fun taskCard(t: Store.Task, status: String): View {
        val icon = when (t.status) {
            Store.DONE -> R.drawable.ph_check_circle
            Store.FAILED -> R.drawable.ph_warning_circle
            Store.SCHEDULED -> if (t.prompt.startsWith("ESLATMA:")) R.drawable.ph_bell else R.drawable.ph_clock
            Store.WAITING -> R.drawable.ph_warning_circle
            else -> R.drawable.ph_lightning
        }
        val sub = (if (t.nextAt > 0 && status == Store.SCHEDULED)
            (if (t.repeat == "daily") "Har kuni · " else Store.fmt(t.nextAt, "dd.MM") + " · ") + Store.fmt(t.nextAt, "HH:mm")
        else Store.fmt(t.created)) + (if (t.result.isNotBlank()) "\n" + t.result.take(160) else "")
        val del = Ui.iconButton(this, R.drawable.ph_trash, "O'chirish", T.text2, size = 44) {
            Scheduler.cancelTask(this, t.id)
            Store.removeTask(this, t.id)
            showTab("vazifalar")
        }
        val card = listCard(icon, t.title.removePrefix("Eslatma: "), sub, status != Store.DONE, del)
        val tappable = status == Store.WAITING || status == Store.DONE
        if (tappable) {
            card.isClickable = true
            card.isFocusable = true
            card.background = Ui.ripple(Ui.shape(this, T.surface, 18, T.border), Ui.shape(this, Color.WHITE, 18))
            card.contentDescription = t.title + if (status == Store.WAITING) ", bajarish" else ", qayta bajarish"
            card.setOnClickListener {
                if (status == Store.WAITING) runSuggested(t) else { showTab("suhbat"); startTask(t.prompt, null) }
            }
        }
        return card
    }

    // ======================== XOTIRA ========================
    private fun memoryView(): View {
        val (scroll, col) = page()
        col.addView(Ui.text(this, "Xotira", 24f, T.text, 700).apply { setPadding(0, dp(6), 0, 0) })
        col.addView(Ui.text(this, "Hamroh siz haqingizda eslab qolganlari", 13.5f, T.text2).apply { setPadding(0, dp(2), 0, 0) })

        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.shape(this@MainActivity, T.surface, 16, T.border)
            setPadding(dp(14), 0, dp(4), 0)
        }
        val field = EditText(this).apply {
            hint = "Yangi narsa qo'shish…"
            textSize = 15f
            typeface = Ui.font(this@MainActivity)
            setTextColor(T.text)
            setHintTextColor(T.text2)
            background = null
            setPadding(0, dp(14), 0, dp(14))
        }
        addRow.addView(field, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addRow.addView(Ui.iconButton(this, R.drawable.ph_plus, "Eslab qol", T.accent, size = 44) {
            val t = field.text.toString().trim()
            if (t.isNotEmpty()) { Store.addFact(this, t); showTab("xotira") }
        })
        add(col, addRow, 14)

        val facts = Store.facts(this).reversed()
        if (facts.isEmpty()) {
            col.addView(Ui.text(this, "Hali hech narsa yo'q. Suhbatda «buni eslab qol» desangiz, shu yerda paydo bo'ladi.", 13.5f, T.text2).apply { setPadding(0, dp(12), 0, 0) })
        }
        facts.forEach { f ->
            add(col, listCard(R.drawable.ph_bookmark_simple, f.text, null, true,
                Ui.iconButton(this, R.drawable.ph_x, "O'chirish", T.text2, size = 44) {
                    Store.removeFact(this, f.id); showTab("xotira")
                }))
        }

        // Daftar
        val sales = Store.sales(this, Store.startOfDay())
        val open = Store.debts(this).filter { !it.closed }
        if (Store.sales(this).isNotEmpty() || open.isNotEmpty()) {
            sectionHead(col, "Daftar", "Bugun")
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = Ui.shape(this@MainActivity, T.surface, 18, T.border)
                setPadding(dp(16), dp(14), dp(16), dp(14))
            }
            c.addView(stat("Savdo", Store.money(sales.sumOf { it.amount }), T.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            c.addView(stat("Menga qarz", Store.money(open.filter { it.dir == "menga" }.sumOf { it.amount }), T.accent), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            add(col, c)
            add(col, Ui.text(this, Store.ledgerText(this), 13f, T.text2).apply { setPadding(dp(4), dp(4), 0, 0) })
        }
        return scroll
    }

    private fun stat(label: String, value: String, color: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(Ui.text(this@MainActivity, label, 12f, T.text2))
        addView(Ui.text(this@MainActivity, value, 17f, color, 700))
    }

    // ======================== Buyruq bajarish ========================
    private fun refreshWho() {
        if (!Prefs.ready(this)) { who.text = "AI ulanmagan — sozlamalarni oching"; return }
        val p = Prefs.provider(this)
        if (p != "hamroh") { who.text = Prefs.NAMES[p]; return }
        who.text = "Hamroh Pro"
        Thread {
            try {
                val s = HamrohCloud.me(applicationContext)
                runOnUiThread {
                    who.text = when {
                        !s.active -> "Obuna tugagan — kod kiriting"
                        s.plan == "pro" -> "Hamroh Pro · ${s.daysLeft} kun"
                        else -> "Bepul sinov · ${s.daysLeft} kun"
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
        statusView = addThinking("O'ylayapman…")
        setSendState(true)
        Thread {
            val answer = Agent.run(applicationContext, task, taskId) { thought ->
                runOnUiThread { statusView?.text = thought }
                HamrohService.instance?.overlay?.show("Hamroh: $thought")
            }
            Store.addChat(applicationContext, false, answer)
            runOnUiThread {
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
