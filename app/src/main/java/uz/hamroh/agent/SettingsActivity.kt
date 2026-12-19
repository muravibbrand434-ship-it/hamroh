package uz.hamroh.agent

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

/** AI'ni ulash: qaysi AI, kalit, model, ovoz. */
class SettingsActivity : Activity() {

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val green = Milliy.LAZURI
        window.statusBarColor = Milliy.LAZURI_DARK

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        fun label(t: String) = TextView(this).apply {
            text = t
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Milliy.SIYOH)
            setPadding(0, dp(18), 0, dp(6))
        }
        fun field() = EditText(this).apply {
            textSize = 16f
            background = GradientDrawable().apply { setColor(Milliy.QOGOZ); setStroke(dp(1), Milliy.OLTIN_LIGHT); cornerRadius = dp(12).toFloat() }
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GirihDrawable(cell = dp(44).toFloat())
            setPadding(dp(20), dp(28), dp(20), dp(24))
        }
        header.addView(TextView(this).apply {
            text = "Sozlamalar"
            textSize = 28f
            typeface = Typeface.create("serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        header.addView(TextView(this).apply {
            text = "Hamroh — sizning shaxsiy yordamchingiz"
            textSize = 14f
            setTextColor(Milliy.OLTIN_LIGHT)
        })

        col.addView(label("Qaysi AI bilan ishlaymiz"))
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Prefs.PROVIDERS.map { Prefs.NAMES.getValue(it) })
        col.addView(spinner)

        // --- Hamroh Pro bo'limi ---
        val proBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val proStatus = TextView(this).apply { textSize = 15f; setTextColor(Milliy.LAZURI); setPadding(0, dp(10), 0, 0) }
        proBox.addView(proStatus)
        proBox.addView(label("Faollashtirish kodi"))
        val codeField = field().apply {
            hint = "HAMROH-XXXX-XXXX"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        }
        proBox.addView(codeField)
        val activate = Button(this).apply {
            text = "Faollashtirish"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(Milliy.FIRUZA); cornerRadius = dp(14).toFloat() }
        }
        proBox.addView(activate, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(10) })
        proBox.addView(label("Server manzili"))
        val serverField = field().apply {
            setText(Prefs.serverUrl(this@SettingsActivity))
            hint = "Avtomatik aniqlanadi"
            textSize = 14f
        }
        proBox.addView(serverField)
        val refText = TextView(this).apply { textSize = 14f; setTextColor(Milliy.SIYOH); setPadding(0, dp(12), 0, 0) }
        proBox.addView(refText)
        val shareRef = Button(this).apply { text = "Do'stga yuborish"; isAllCaps = false; visibility = View.GONE }
        proBox.addView(shareRef, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))
        proBox.addView(label("Kompyuterni ulash"))
        proBox.addView(TextView(this).apply {
            text = "Kompyuterdagi Hamroh → Sozlamalar → «Telefonni ulash» bosilganda chiqqan 6 raqamli kodni kiriting. Keyin telefondan «kompyuterda …» deb buyruq bera olasiz."
            textSize = 12f; setTextColor(Milliy.SIYOH_SOFT)
        })
        val pairField = field().apply { hint = "123456"; inputType = InputType.TYPE_CLASS_NUMBER }
        proBox.addView(pairField)
        val pairBtn = Button(this).apply { text = "Ulash"; isAllCaps = false }
        proBox.addView(pairBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))
        pairBtn.setOnClickListener {
            val code = pairField.text.toString().trim()
            if (code.length != 6) { pairField.error = "6 raqam"; return@setOnClickListener }
            proStatus.text = "Ulanmoqda…"
            Thread {
                val msg = try { HamrohCloud.pairJoin(this, code); "✓ Kompyuter ulandi" } catch (e: Exception) { "⚠ ${e.message}" }
                runOnUiThread { proStatus.text = msg }
            }.start()
        }
        col.addView(proBox)

        fun loadPro() {
            proStatus.text = "Holat tekshirilmoqda…"
            Thread {
                val msg = try {
                    if (Prefs.token(this).isBlank()) "Hali ulanmagan. Saqlang — 3 kunlik bepul sinov boshlanadi."
                    else HamrohCloud.me(this).let { st ->
                        when {
                            !st.active -> "Obuna tugagan. ${st.priceText}. Kod olish: ${st.contact}"
                            st.plan == "pro" -> "Hamroh Pro faol · ${st.daysLeft} kun qoldi"
                            else -> "Bepul sinov · ${st.daysLeft} kun qoldi. ${st.priceText}. Kod: ${st.contact}"
                        } + (if (st.paired) "\nKompyuter ulangan ✓" else "")
                    }
                } catch (e: Exception) { "⚠ ${e.message}" }
                val ref = try { if (Prefs.token(this).isNotBlank()) HamrohCloud.me(this).refCode else "" } catch (_: Exception) { "" }
                runOnUiThread {
                    proStatus.text = msg
                    if (ref.isNotBlank()) {
                        refText.text = "Sizning taklif kodingiz: $ref\nDo'stingiz shu kodni kiritsa — ikkalangizga +7 kun bepul."
                        shareRef.visibility = View.VISIBLE
                        shareRef.setOnClickListener {
                            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                                "Hamroh — telefoningizni o'zi boshqaradigan o'zbekcha AI yordamchi. Taklif kodim: $ref (ikkalamizga +7 kun bepul).\n" +
                                    "https://github.com/muravibbrand434-ship-it/hamroh/releases/latest/download/Hamroh.apk"), "Yuborish"))
                        }
                    }
                }
            }.start()
        }
        activate.setOnClickListener {
            val c = codeField.text.toString().trim()
            if (c.isEmpty()) { codeField.error = "Kodni kiriting"; return@setOnClickListener }
            if (serverField.text.isNotBlank()) Prefs.setServerUrl(this, serverField.text.toString())
            proStatus.text = "Tekshirilmoqda…"
            Thread {
                val msg = try {
                    val st = HamrohCloud.activate(this, c)
                    "✓ Pro faollashdi · ${st.daysLeft} kun"
                } catch (e: Exception) { "⚠ ${e.message}" }
                runOnUiThread { proStatus.text = msg }
            }.start()
        }

        val keyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(keyBox)
        keyBox.addView(label("API kalit"))
        val key = field().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "Kalitni shu yerga qo'ying"
        }
        keyBox.addView(key)
        keyBox.addView(label("Model"))
        val model = field()
        keyBox.addView(model)
        val help = TextView(this).apply { textSize = 13f; setTextColor(Milliy.SIYOH_SOFT); setPadding(0, dp(6), 0, 0) }
        col.addView(help)

        val speak = CheckBox(this).apply {
            text = "Javoblarni ovoz bilan o'qib berish"
            textSize = 16f
            isChecked = Prefs.speak(this@SettingsActivity)
            setPadding(0, dp(16), 0, 0)
        }
        col.addView(speak)

        col.addView(label("Ovoz tarifi"))
        val goodVoice = CheckBox(this).apply {
            text = "Yaxshi ovoz (Gemini) — ovozli xabarlarni aniqroq yozadi"
            textSize = 15f
            isChecked = Prefs.voiceMode(this@SettingsActivity) == "gemini"
        }
        col.addView(TextView(this).apply {
            text = "Odatiy: bepul ovoz — telefonning o'z ovoz xizmati (Android 13+)."
            textSize = 12f; setTextColor(Milliy.SIYOH_SOFT)
        })
        col.addView(goodVoice)
        val voiceKey = field().apply {
            hint = "Gemini kaliti (aistudio.google.com)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(Prefs.geminiVoiceKey(this@SettingsActivity))
        }
        col.addView(voiceKey)

        val helper = CheckBox(this).apply {
            text = "Ekran chetida «Ekranga qara» tugmasi (istalgan ilovada: «hozir nima qilishim kerak?»)"
            textSize = 15f
            isChecked = Prefs.helperBubble(this@SettingsActivity)
            setPadding(0, dp(12), 0, 0)
        }
        col.addView(helper)

        val bigMode = CheckBox(this).apply {
            text = "Katta harflar va oddiy ko'rinish (keksalar uchun)"
            textSize = 15f
            isChecked = Prefs.bigMode(this@SettingsActivity)
            setPadding(0, dp(12), 0, 0)
        }
        col.addView(bigMode)

        // --- Claude Duet uslubidagi imkoniyatlar ---
        col.addView(label("Kun xulosasi va eslatmalar"))
        val briefOn = CheckBox(this).apply {
            text = "Har kuni ertalabki xulosa"
            textSize = 16f
            isChecked = Prefs.briefOn(this@SettingsActivity)
        }
        col.addView(briefOn)
        val briefTime = field().apply {
            setText(Prefs.briefTime(this@SettingsActivity))
            hint = "08:00"
            inputType = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
        }
        col.addView(TextView(this).apply { text = "Xulosa vaqti (soat:daqiqa)"; textSize = 13f; setTextColor(Milliy.SIYOH_SOFT) })
        col.addView(briefTime)
        val proactive = CheckBox(this).apply {
            text = "Muhim xabarlarni o'zim aytib turay (har 3 soatda tekshiraman)"
            textSize = 16f
            isChecked = Prefs.proactive(this@SettingsActivity)
            setPadding(0, dp(8), 0, 0)
        }
        col.addView(proactive)
        col.addView(Button(this).apply {
            text = "Xabarlarni ko'rishga ruxsat"
            isAllCaps = false
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(8) })
        // --- Telegram bot ---
        col.addView(label("Telegram bot (o'z botingiz)"))
        col.addView(TextView(this).apply {
            text = "1) Telegram'da @BotFather → /newbot → bot nomini yozing\n2) Berilgan tokenni shu yerga qo'ying va «Ulash»ni bosing\n3) Botingizga chiqqan kodni yuboring: /start 123456\nShundan keyin botga yozgan buyruqlaringizni Hamroh telefonda bajaradi."
            textSize = 13f; setTextColor(Milliy.SIYOH_SOFT)
        })
        val tgField = field().apply {
            hint = "123456789:AAF…"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(Prefs.tgToken(this@SettingsActivity))
        }
        col.addView(tgField)
        val tgStatus = TextView(this).apply { textSize = 14f; setTextColor(Milliy.LAZURI); setPadding(0, dp(6), 0, 0) }
        tgStatus.text = when {
            Prefs.tgOwner(this) != 0L -> "Bot ulangan ✓ (${TelegramBotService.status})"
            Prefs.tgCode(this).isNotBlank() -> "Botingizga yuboring: /start ${Prefs.tgCode(this)}"
            else -> ""
        }
        val tgRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tgRow.addView(Button(this).apply {
            text = "Ulash"
            isAllCaps = false
            setOnClickListener {
                val token = tgField.text.toString().trim()
                if (token.isEmpty()) { tgField.error = "Tokenni qo'ying"; return@setOnClickListener }
                tgStatus.text = "Tekshirilmoqda…"
                Thread {
                    val msg = try {
                        val name = TelegramApi.botName(token)
                        val code = "%06d".format((0..999999).random())
                        Prefs.setTg(this@SettingsActivity, token, 0L, code)
                        TelegramBotService.start(applicationContext)
                        "@$name topildi. Endi botingizga yuboring:  /start $code"
                    } catch (e: Exception) { "⚠ ${e.message}" }
                    runOnUiThread { tgStatus.text = msg }
                }.start()
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        tgRow.addView(Button(this).apply {
            text = "O'chirish"
            isAllCaps = false
            setOnClickListener {
                Prefs.setTg(this@SettingsActivity, "", 0L, "")
                TelegramBotService.stop(applicationContext)
                tgField.setText("")
                tgStatus.text = "Bot o'chirildi"
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
        col.addView(tgRow)
        col.addView(tgStatus)

        col.addView(TextView(this).apply {
            text = "Xabarlar faqat shu telefonda saqlanadi. Xulosa tayyorlash uchun AI'ga yuboriladi."
            textSize = 12f
            setTextColor(Milliy.SIYOH_SOFT)
        })

        val current = Prefs.provider(this)
        spinner.setSelection(Prefs.PROVIDERS.indexOf(current).coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val prov = Prefs.PROVIDERS[pos]
                val isPro = prov == "hamroh"
                proBox.visibility = if (isPro) View.VISIBLE else View.GONE
                keyBox.visibility = if (isPro) View.GONE else View.VISIBLE
                if (!isPro) {
                    key.setText(Prefs.key(this@SettingsActivity, prov))
                    model.setText(Prefs.model(this@SettingsActivity, prov))
                } else loadPro()
                help.text = Prefs.KEY_HELP[prov]
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }

        col.addView(Button(this).apply {
            text = "Saqlash"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(green); cornerRadius = dp(14).toFloat() }
            setOnClickListener {
                val prov = Prefs.PROVIDERS[spinner.selectedItemPosition]
                val ctx = this@SettingsActivity
                val bt = briefTime.text.toString().trim().takeIf { Regex("""\d{1,2}:\d{2}""").matches(it) } ?: "08:00"
                Prefs.setDuet(ctx, proactive.isChecked, briefOn.isChecked, bt)
                Prefs.setVoice(ctx, if (goodVoice.isChecked && voiceKey.text.isNotBlank()) "gemini" else "free", voiceKey.text.toString())
                Prefs.setBigMode(ctx, bigMode.isChecked)
                Prefs.setHelperBubble(ctx, helper.isChecked)
                HamrohService.instance?.refreshBubble()
                try { Scheduler.ensureAll(ctx.applicationContext) } catch (_: Exception) {}
                Prefs.save(ctx, prov, key.text.toString(), model.text.toString(), speak.isChecked)
                if (prov == "hamroh") {
                    if (serverField.text.isNotBlank()) Prefs.setServerUrl(ctx, serverField.text.toString())
                    if (Prefs.token(ctx).isBlank()) {
                        proStatus.text = "Ulanmoqda…"
                        Thread {
                            val err = try { HamrohCloud.register(ctx); null } catch (e: Exception) { e.message }
                            runOnUiThread {
                                if (err == null) { Toast.makeText(ctx, "Bepul sinov boshlandi", Toast.LENGTH_LONG).show(); finish() }
                                else proStatus.text = "⚠ $err"
                            }
                        }.start()
                        return@setOnClickListener
                    }
                }
                Toast.makeText(ctx, "Saqlandi", Toast.LENGTH_SHORT).show()
                finish()
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(24) })

        col.addView(Button(this).apply {
            text = "Telefonni boshqarish ruxsati"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(12) })

        col.addView(Button(this).apply {
            text = "Hamroh'ni asosiy yordamchi qilish"
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply { topMargin = dp(12) })

        col.addView(TextView(this).apply {
            text = "Asosiy yordamchi qilsangiz, quvvat yoki «Home» tugmasini bosib turganda Hamroh darrov ochiladi va sizni tinglaydi.\n\nKalit faqat shu telefonda saqlanadi va faqat siz tanlagan AI'ga yuboriladi."
            textSize = 13f
            setTextColor(Milliy.SIYOH_SOFT)
            setPadding(0, dp(16), 0, 0)
        })

        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Milliy.QOGOZ) }
        page.addView(header)
        page.addView(View(this).apply { background = BorderDrawable() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(12)))
        page.addView(col)
        setContentView(ScrollView(this).apply { setBackgroundColor(Milliy.QOGOZ); addView(page) })
    }
}
