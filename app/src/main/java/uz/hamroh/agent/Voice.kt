package uz.hamroh.agent

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import java.io.File
import java.util.Locale

/**
 * Javoblarni ovoz bilan o'qish.
 * Avval Hamroh ovozi (serverdagi Sardor/Madina) sinab ko'riladi; u bo'lmasa — telefonning o'z ovozi.
 */
object Voice : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var app: Context? = null
    private var player: MediaPlayer? = null
    @Volatile private var seq = 0
    @Volatile private var cloudOff = 0L   // server ovozi yo'q bo'lsa, bir muddat qayta so'ramaymiz

    fun init(c: Context) {
        app = c.applicationContext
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
        val c = app
        val my = ++seq
        stopPlayer()
        val useCloud = c != null && Prefs.lang(c) == "uz" && Prefs.token(c).isNotBlank() &&
            System.currentTimeMillis() - cloudOff > 10 * 60_000 && Offline.online(c)
        if (!useCloud) { local(text); return }
        Thread {
            val audio = HamrohCloud.tts(c!!, text)
            if (my != seq) return@Thread            // bu orada boshqa gap aytildi yoki to'xtatildi
            if (audio == null) { cloudOff = System.currentTimeMillis(); local(text); return@Thread }
            try {
                val f = File(c.cacheDir, "hamroh_voice.mp3")
                f.writeBytes(audio)
                val mp = MediaPlayer()
                mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                mp.setDataSource(f.absolutePath)
                mp.setOnCompletionListener { it.release(); if (player === it) player = null }
                mp.prepare()
                if (my != seq) { mp.release(); return@Thread }
                player = mp
                mp.start()
            } catch (_: Exception) { local(text) }
        }.start()
    }

    private fun local(text: String) {
        if (ready) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hamroh")
    }

    private fun stopPlayer() {
        try { player?.release() } catch (_: Exception) {}
        player = null
    }

    fun stop() {
        seq++
        stopPlayer()
        tts?.stop()
    }
}
