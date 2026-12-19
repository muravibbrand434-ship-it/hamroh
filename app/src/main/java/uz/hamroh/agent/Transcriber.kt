package uz.hamroh.agent

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Ovozli xabarni matnga aylantirish.
 * - Bepul ovoz: telefonning o'z ovoz tanish xizmati (Android 13+).
 * - Yaxshi ovoz: Gemini (Sozlamalarda kalit qo'shilsa).
 * Keyin qisqa mazmunni asosiy AI (Claude yoki boshqa) aytadi.
 */
object Transcriber {

    fun handle(c: Context, uri: Uri, mime: String): String {
        val text = if (Prefs.voiceMode(c) == "gemini" && Prefs.geminiVoiceKey(c).isNotBlank()) {
            gemini(c, uri, mime)
        } else {
            free(c, uri)
        }
        if (text.isBlank()) throw IOException("Ovozdan matn chiqmadi. Xabar juda past yoki shovqinli bo'lishi mumkin.")
        val summary = try {
            Ai.ask(c, "Sen Hamroh — shaxsiy yordamchisan. Qisqa va aniq yozasan.", listOf(LlmClient.Msg("user",
                "Quyida ovozli xabarning yozuvi. Uning mazmunini ${Ai.langPrompt(c)} tilida 1-3 qatorda qisqa ayt. " +
                    "Agar javob kutilayotgan bo'lsa, oxirida bitta qisqa javob variantini taklif qil.\n\nYozuv:\n$text")))
        } catch (e: Exception) {
            "(Qisqa mazmunni aytib bo'lmadi: ${e.message})"
        }
        return "🎙 Ovozli xabar yozuvi:\n$text\n\n📝 Qisqacha:\n$summary"
    }

    // ---------------- Yaxshi ovoz: Gemini ----------------
    private fun gemini(c: Context, uri: Uri, mime: String): String {
        val bytes = c.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Faylni o'qib bo'lmadi")
        if (bytes.size > 7_000_000) throw IOException("Ovozli xabar juda katta (7 MB dan ko'p).")
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray()
            .put(JSONObject().put("text", "Bu ovozli xabarni so'zma-so'z, asl tilida yozib ber. Faqat yozuvni qaytar."))
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", mime.ifBlank { "audio/ogg" })
                .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))))))
        val model = URLEncoder.encode("gemini-2.5-flash", "UTF-8")
        val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 20_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", Prefs.geminiVoiceKey(c))
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val txt = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("Gemini xatosi ($code): ${txt.take(200)}")
            val parts = JSONObject(txt).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            return (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim()
        } finally {
            conn.disconnect()
        }
    }

    // ---------------- Bepul ovoz: telefonning o'zi ----------------
    private class Pcm(val data: ByteArray, val rate: Int)

    /** Har qanday audio faylni (ogg/opus, m4a, mp3) 16-bit mono PCM ga aylantirish. */
    private fun decode(c: Context, uri: Uri): Pcm {
        val ex = MediaExtractor()
        ex.setDataSource(c, uri, null)
        var track = -1
        for (i in 0 until ex.trackCount) {
            if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = i; break }
        }
        if (track < 0) throw IOException("Faylda ovoz topilmadi")
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(fmt, null, null, 0)
        codec.start()
        val out = ByteArrayOutputStream()
        var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        while (!outputDone) {
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)!!
                    val n = ex.readSampleData(buf, 0)
                    if (n < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inIdx, 0, n, ex.sampleTime, 0)
                        ex.advance()
                    }
                }
            }
            val outIdx = codec.dequeueOutputBuffer(info, 10_000)
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else if (outIdx >= 0) {
                val buf = codec.getOutputBuffer(outIdx)!!
                val chunk = ByteArray(info.size)
                buf.position(info.offset)
                buf.get(chunk)
                out.write(chunk)
                codec.releaseOutputBuffer(outIdx, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            }
            if (out.size() > 60 * 48_000 * 2 * 2 * 5) break // ~5 daqiqadan uzun bo'lsa to'xtatamiz
        }
        codec.stop(); codec.release(); ex.release()
        var pcm = out.toByteArray()
        if (channels > 1) {
            // stereo → mono
            val src = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val frames = src.remaining() / channels
            val dst = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (f in 0 until frames) {
                var sum = 0
                for (ch in 0 until channels) sum += src.get(f * channels + ch)
                dst.putShort((sum / channels).toShort())
            }
            pcm = dst.array()
        }
        return Pcm(pcm, rate)
    }

    private fun free(c: Context, uri: Uri): String {
        if (Build.VERSION.SDK_INT < 33) {
            throw IOException("Bepul ovoz Android 13 va undan yangi telefonlarda ishlaydi. Sozlamalarda «Yaxshi ovoz (Gemini)»ni yoqing.")
        }
        if (!SpeechRecognizer.isRecognitionAvailable(c)) throw IOException("Telefonda ovoz tanish xizmati yo'q (Google ilovasini o'rnating).")
        val pcm = decode(c, uri)
        val pipe = ParcelFileDescriptor.createPipe()
        Thread {
            try { FileOutputStream(pipe[1].fileDescriptor).use { it.write(pcm.data) } } catch (_: Exception) {}
            try { pipe[1].close() } catch (_: Exception) {}
        }.start()

        val lang = when (Prefs.lang(c)) { "ru" -> "ru-RU"; "en" -> "en-US"; else -> "uz-UZ" }
        val parts = ArrayList<String>()
        val latch = CountDownLatch(1)
        var error: String? = null
        val main = Handler(Looper.getMainLooper())
        var rec: SpeechRecognizer? = null
        main.post {
            try {
                rec = SpeechRecognizer.createSpeechRecognizer(c)
                rec!!.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(p: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(v: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(p: Bundle?) {}
                    override fun onEvent(t: Int, p: Bundle?) {}
                    override fun onSegmentResults(b: Bundle) {
                        b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { parts.add(it) }
                    }
                    override fun onEndOfSegmentedSession() { latch.countDown() }
                    override fun onResults(b: Bundle?) {
                        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { parts.add(it) }
                        latch.countDown()
                    }
                    override fun onError(code: Int) {
                        if (parts.isEmpty()) error = when (code) {
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Ovozdan so'z topilmadi."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Internet bilan muammo."
                            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                                "Telefoningizdagi ovoz xizmati bu tilni bilmaydi. «Yaxshi ovoz (Gemini)»ni yoqing."
                            else -> "Ovozni tanib bo'lmadi (xato $code). «Yaxshi ovoz (Gemini)»ni sinab ko'ring."
                        }
                        latch.countDown()
                    }
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, pcm.rate)
                    putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
                }
                rec!!.startListening(intent)
            } catch (e: Exception) {
                error = "Ovoz xizmatini ishga tushirib bo'lmadi: ${e.message}"
                latch.countDown()
            }
        }
        latch.await(6, TimeUnit.MINUTES)
        main.post { try { rec?.destroy() } catch (_: Exception) {} }
        try { pipe[0].close() } catch (_: Exception) {}
        if (parts.isEmpty() && error != null) throw IOException(error)
        return parts.joinToString(" ").trim()
    }
}
