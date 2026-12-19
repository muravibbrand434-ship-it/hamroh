package uz.hamroh.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Hamroh'ning "qo'llari va ko'zlari".
 * Ekrandagi elementlarni o'qiydi, bosadi, yozadi, suradi, ilovalarni ochadi.
 * Foydalanuvchi Sozlamalar → Maxsus imkoniyatlar → Hamroh'ni yoqqanda ishlaydi.
 */
class HamrohService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: HamrohService? = null
            private set
    }

    lateinit var overlay: Overlay
        private set

    /** Oxirgi o'qilgan ekrandagi elementlar: raqam → element. */
    private val nodes = ArrayList<AccessibilityNodeInfo>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        T.init(this)
        overlay = Overlay(this)
        instance = this
        refreshBubble()
    }

    /** «Ekranga qara» tugmasini sozlamaga qarab ko'rsatish yoki yashirish. */
    fun refreshBubble() {
        if (!Prefs.helperBubble(this)) { overlay.hideBubble(); return }
        overlay.showBubble {
            if (Agent.running) return@showBubble
            overlay.show("Hamroh: ekranga qarayapman…")
            overlay.setBubbleVisible(false)
            Thread {
                Thread.sleep(250)
                val text = try { ScreenHelper.explain(applicationContext) } catch (e: Exception) { "⚠ ${e.message}" }
                overlay.hide()
                overlay.setBubbleVisible(true)
                overlay.showAnswer(text)
                if (Prefs.speak(this)) Voice.say(text)
            }.start()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        if (::overlay.isInitialized) { overlay.hide(); overlay.hideBubble() }
        super.onDestroy()
    }

    fun screenSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    // ---------- Ekranni o'qish ----------

    /** Ekrandagi matnlar va bosiladigan joylar ro'yxati, har biriga raqam beriladi. */
    fun readScreen(): String {
        synchronized(nodes) {
            nodes.clear()
            val root = rootInActiveWindow ?: return "(ekranni o'qib bo'lmadi)"
            val sb = StringBuilder()
            sb.append("Ochiq ilova: ").append(root.packageName).append('\n')
            walk(root, sb)
            val s = sb.toString()
            return if (s.length > 12000) s.substring(0, 12000) + "\n…(qisqartirildi)" else s
        }
    }

    private fun walk(n: AccessibilityNodeInfo, sb: StringBuilder) {
        if (!n.isVisibleToUser) return
        val raw = n.text ?: n.contentDescription ?: n.hintText ?: ""
        val text = raw.toString().replace('\n', ' ').take(80)
        val interactive = n.isClickable || n.isEditable || n.isScrollable || n.isCheckable || n.isLongClickable
        if (interactive || text.isNotBlank()) {
            val id = nodes.size
            nodes.add(n)
            val r = Rect()
            n.getBoundsInScreen(r)
            val flags = ArrayList<String>()
            if (n.isClickable) flags.add("bosiladi")
            if (n.isEditable) flags.add("yoziladi")
            if (n.isScrollable) flags.add("suriladi")
            if (n.isCheckable) flags.add(if (n.isChecked) "yoqilgan" else "o'chiq")
            val cls = n.className?.toString()?.substringAfterLast('.') ?: ""
            sb.append('[').append(id).append("] ").append(cls)
                .append(" \"").append(text).append("\" ")
                .append(flags.joinToString(","))
                .append(" @(").append(r.centerX()).append(',').append(r.centerY()).append(")\n")
        }
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            walk(c, sb)
        }
    }

    /** Ekran rasmi (faqat Android 11+). Kichraytirilgan JPEG, base64. */
    fun screenshot(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val latch = CountDownLatch(1)
        var out: String? = null
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    try {
                        val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        result.hardwareBuffer.close()
                        if (bmp != null) {
                            val w = 720
                            val h = (bmp.height * (w.toFloat() / bmp.width)).toInt()
                            val small = Bitmap.createScaledBitmap(bmp, w, h, true)
                            val bos = ByteArrayOutputStream()
                            small.compress(Bitmap.CompressFormat.JPEG, 60, bos)
                            out = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                        }
                    } catch (_: Exception) {
                    } finally {
                        latch.countDown()
                    }
                }

                override fun onFailure(errorCode: Int) {
                    latch.countDown()
                }
            })
            latch.await(5, TimeUnit.SECONDS)
        } catch (_: Exception) {
        }
        return out
    }

    // ---------- Amallar ----------

    private fun node(id: Int): AccessibilityNodeInfo? = synchronized(nodes) { nodes.getOrNull(id) }

    private fun center(n: AccessibilityNodeInfo): Pair<Float, Float> {
        val r = Rect()
        n.getBoundsInScreen(r)
        return r.exactCenterX() to r.exactCenterY()
    }

    fun tapElement(id: Int): Boolean {
        val n = node(id) ?: return false
        var c: AccessibilityNodeInfo? = n
        while (c != null && !c.isClickable) c = c.parent
        if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val (x, y) = center(n)
        return tap(x, y)
    }

    fun longPressElement(id: Int): Boolean {
        val n = node(id) ?: return false
        if (n.isLongClickable && n.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true
        val (x, y) = center(n)
        return longPress(x, y)
    }

    fun tap(x: Float, y: Float) = gesture(Path().apply { moveTo(x, y) }, 60)
    fun longPress(x: Float, y: Float) = gesture(Path().apply { moveTo(x, y) }, 900)

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float) =
        gesture(Path().apply { moveTo(x1, y1); lineTo(x2, y2) }, 400)

    /** direction: "down" = pastdagi narsalarni ko'rish, "up", "left", "right". */
    fun scroll(direction: String): Boolean {
        val (w, h) = screenSize()
        val cx = w / 2f
        val cy = h / 2f
        return when (direction) {
            "up" -> swipe(cx, h * 0.3f, cx, h * 0.75f)
            "left" -> swipe(w * 0.2f, cy, w * 0.8f, cy)
            "right" -> swipe(w * 0.8f, cy, w * 0.2f, cy)
            else -> swipe(cx, h * 0.75f, cx, h * 0.3f)
        }
    }

    /** Matn yozish. id berilmasa, hozir faol bo'lgan maydonga yozadi. */
    fun typeText(id: Int?, text: String, pressEnter: Boolean): Boolean {
        val target = if (id != null) node(id) else findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        target ?: return false
        if (!target.isEditable) {
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            Thread.sleep(400)
        }
        val field = if (target.isEditable) target else findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        field.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok && pressEnter && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Thread.sleep(200)
            field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return ok
    }

    fun back() = performGlobalAction(GLOBAL_ACTION_BACK)
    fun home() = performGlobalAction(GLOBAL_ACTION_HOME)
    fun notifications() = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    /** Ilovani nomi bo'yicha topib ochish: "Telegram", "Click", "Yandex Go"... */
    fun openApp(name: String): Boolean {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0)
        val q = norm(name)
        if (q.isEmpty()) return false
        val labeled = apps.map { it to norm(it.loadLabel(pm).toString()) }
        val match = labeled.firstOrNull { it.second == q }?.first
            ?: labeled.firstOrNull { it.second.startsWith(q) || (it.second.length >= 3 && q.startsWith(it.second)) }?.first
            ?: labeled.firstOrNull { it.second.contains(q) }?.first
            ?: apps.firstOrNull { norm(it.activityInfo.packageName).contains(q) }
            ?: return false
        val intent = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    }

    /** Hamroh oynasini oldinga chiqarish (vazifa tugaganda). */
    fun bringHamrohToFront() {
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(i)
    }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun gesture(path: Path, duration: Long): Boolean {
        val latch = CountDownLatch(1)
        var ok = false
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()
        val sent = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                ok = true
                latch.countDown()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                latch.countDown()
            }
        }, null)
        if (!sent) return false
        latch.await(3, TimeUnit.SECONDS)
        return ok
    }
}
