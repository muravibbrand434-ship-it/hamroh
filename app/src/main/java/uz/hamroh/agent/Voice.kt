package uz.hamroh.agent

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Javoblarni ovoz bilan o'qish. O'zbek ovozi bo'lmasa, telefonning standart ovozi ishlatiladi. */
object Voice : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false

    fun init(c: Context) {
        if (tts == null) tts = TextToSpeech(c.applicationContext, this)
    }

    override fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        val r = t.setLanguage(Locale("uz", "UZ"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            t.setLanguage(Locale.getDefault())
        }
        ready = true
    }

    fun say(text: String) {
        if (ready) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hamroh")
    }

    fun stop() {
        tts?.stop()
    }
}
