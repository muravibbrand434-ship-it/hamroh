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
        val green = Color.parseColor("#00463C")
        window.statusBarColor = green

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        fun label(t: String) = TextView(this).apply {
            text = t
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F1F1B"))
            setPadding(0, dp(18), 0, dp(6))
        }
        fun field() = EditText(this).apply {
            textSize = 16f
            background = GradientDrawable().apply { setColor(Color.parseColor("#EEF2EE")); cornerRadius = dp(12).toFloat() }
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        col.addView(TextView(this).apply {
            text = "Sozlamalar"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(green)
        })

        col.addView(label("Qaysi AI bilan ishlaymiz"))
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Prefs.PROVIDERS.map { Prefs.NAMES.getValue(it) })
        col.addView(spinner)

        col.addView(label("API kalit"))
        val key = field().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = "Kalitni shu yerga qo'ying"
        }
        col.addView(key)
        val help = TextView(this).apply { textSize = 13f; setTextColor(Color.parseColor("#5D6F68")); setPadding(0, dp(6), 0, 0) }
        col.addView(help)

        col.addView(label("Model"))
        val model = field()
        col.addView(model)

        val speak = CheckBox(this).apply {
            text = "Javoblarni ovoz bilan o'qib berish"
            textSize = 16f
            isChecked = Prefs.speak(this@SettingsActivity)
            setPadding(0, dp(16), 0, 0)
        }
        col.addView(speak)

        val current = Prefs.provider(this)
        spinner.setSelection(Prefs.PROVIDERS.indexOf(current).coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val prov = Prefs.PROVIDERS[pos]
                key.setText(Prefs.key(this@SettingsActivity, prov))
                model.setText(Prefs.model(this@SettingsActivity, prov))
                help.text = "Kalitni olish: " + Prefs.KEY_HELP[prov]
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }

        col.addView(Button(this).apply {
            text = "Saqlash"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(green); cornerRadius = dp(14).toFloat() }
            setOnClickListener {
                val prov = Prefs.PROVIDERS[spinner.selectedItemPosition]
                Prefs.save(this@SettingsActivity, prov, key.text.toString(), model.text.toString(), speak.isChecked)
                Toast.makeText(this@SettingsActivity, "Saqlandi", Toast.LENGTH_SHORT).show()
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
            setTextColor(Color.parseColor("#5D6F68"))
            setPadding(0, dp(16), 0, 0)
        })

        setContentView(ScrollView(this).apply { setBackgroundColor(Color.WHITE); addView(col) })
    }
}
