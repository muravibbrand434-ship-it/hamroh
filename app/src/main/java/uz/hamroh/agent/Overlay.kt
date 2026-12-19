package uz.hamroh.agent

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Boshqa ilovalar ustida ko'rinadigan kichik oyna:
 * - Hamroh nima qilayotganini ko'rsatadi va "To'xtat" tugmasi bor;
 * - muhim amallardan oldin "Ha / Yo'q" deb so'raydi.
 */
class Overlay(private val svc: AccessibilityService) {
    private val wm = svc.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var bar: View? = null
    private var status: TextView? = null
    var onStop: (() -> Unit)? = null

    private fun dp(v: Int) = (v * svc.resources.displayMetrics.density).toInt()

    private fun params(focusable: Boolean) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP
        y = dp(36)
    }

    private fun card(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(18).toFloat()
    }

    fun show(text: String) {
        main.post {
            if (bar == null) {
                val row = LinearLayout(svc).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = card(Milliy.LAZURI)
                    setPadding(dp(16), dp(10), dp(10), dp(10))
                }
                val tv = TextView(svc).apply {
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    maxLines = 3
                }
                val stop = Button(svc).apply {
                    this.text = "To'xtat"
                    setTextColor(Color.WHITE)
                    background = card(Milliy.ANOR)
                    setOnClickListener { onStop?.invoke() }
                }
                row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(stop, LinearLayout.LayoutParams(dp(96), dp(44)))
                val wrap = LinearLayout(svc).apply {
                    setPadding(dp(12), 0, dp(12), 0)
                    addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                }
                try {
                    wm.addView(wrap, params(false))
                    bar = wrap
                    status = tv
                } catch (_: Exception) {
                }
            }
            status?.text = text
        }
    }

    fun hide() {
        main.post {
            bar?.let { try { wm.removeView(it) } catch (_: Exception) {} }
            bar = null
            status = null
        }
    }

    /**
     * Foydalanuvchidan so'rash. Natija kelguncha (yoki 2 daqiqa) kutadi.
     * okText/noText bilan "Davom etish" kabi bitta tugmali so'rov ham qilsa bo'ladi (noText = null).
     */
    fun ask(question: String, okText: String = "Ha", noText: String? = "Yo'q"): Boolean {
        val latch = CountDownLatch(1)
        var result = false
        main.post {
            val box = LinearLayout(svc).apply {
                orientation = LinearLayout.VERTICAL
                background = card(Milliy.QOGOZ).apply { setStroke(dp(2), Milliy.OLTIN) }
                elevation = dp(8).toFloat()
                setPadding(dp(20), dp(18), dp(20), dp(14))
            }
            val title = TextView(svc).apply {
                text = "Hamroh so'rayapti"
                setTextColor(Milliy.LAZURI)
                textSize = 14f
            }
            val q = TextView(svc).apply {
                text = question
                setTextColor(Milliy.SIYOH)
                textSize = 17f
                setPadding(0, dp(6), 0, dp(12))
            }
            val buttons = LinearLayout(svc).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
            val wrap = LinearLayout(svc).apply { setPadding(dp(12), 0, dp(12), 0) }
            fun finish(v: Boolean) {
                result = v
                try { wm.removeView(wrap) } catch (_: Exception) {}
                latch.countDown()
            }
            if (noText != null) {
                buttons.addView(Button(svc).apply {
                    text = noText
                    setOnClickListener { finish(false) }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)))
            }
            buttons.addView(Button(svc).apply {
                text = okText
                setTextColor(Color.WHITE)
                background = card(Milliy.LAZURI)
                setOnClickListener { finish(true) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).apply { marginStart = dp(10) })
            box.addView(title)
            box.addView(q)
            box.addView(buttons)
            wrap.addView(box, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            try {
                wm.addView(wrap, params(true).apply { gravity = Gravity.CENTER; y = 0 })
            } catch (_: Exception) {
                latch.countDown()
            }
        }
        latch.await(120, TimeUnit.SECONDS)
        return result
    }

    // ---------- Doimiy yordamchi tugma («Ekranga qara») ----------
    private var bubble: View? = null
    private var answer: View? = null

    fun showBubble(onTap: () -> Unit) {
        main.post {
            if (bubble != null) return@post
            val size = dp(52)
            val v = View(svc).apply {
                background = StarDrawable()
                elevation = dp(6).toFloat()
                contentDescription = "Hamroh: ekranga qara"
            }
            val lp = WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
                gravity = Gravity.TOP or Gravity.START
                x = svc.resources.displayMetrics.widthPixels - size - dp(6)
                y = svc.resources.displayMetrics.heightPixels / 2
            }
            var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
            v.setOnTouchListener { _, e ->
                when (e.action) {
                    android.view.MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - downX).toInt(); val dy = (e.rawY - downY).toInt()
                        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(8)) moved = true
                        lp.x = startX + dx; lp.y = startY + dy
                        try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                    }
                    android.view.MotionEvent.ACTION_UP -> if (!moved) onTap()
                }
                true
            }
            try { wm.addView(v, lp); bubble = v } catch (_: Exception) {}
        }
    }

    fun hideBubble() {
        main.post {
            bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
            bubble = null
        }
    }

    fun setBubbleVisible(visible: Boolean) {
        main.post { bubble?.visibility = if (visible) View.VISIBLE else View.INVISIBLE }
    }

    /** Javob kartasi (pastda): matn + «Yopish». */
    fun showAnswer(text: String) {
        main.post {
            answer?.let { try { wm.removeView(it) } catch (_: Exception) {} }
            val box = LinearLayout(svc).apply {
                orientation = LinearLayout.VERTICAL
                background = card(Milliy.QOGOZ).apply { setStroke(dp(2), Milliy.OLTIN) }
                elevation = dp(8).toFloat()
                setPadding(dp(18), dp(14), dp(18), dp(10))
            }
            box.addView(TextView(svc).apply {
                this.text = "Hamroh"
                setTextColor(Milliy.LAZURI)
                textSize = 14f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            val scroll = android.widget.ScrollView(svc)
            scroll.addView(TextView(svc).apply {
                this.text = text
                setTextColor(Milliy.SIYOH)
                textSize = if (Prefs.bigMode(svc)) 20f else 16f
                setLineSpacing(0f, 1.15f)
                setPadding(0, dp(6), 0, dp(8))
            })
            box.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val wrap = LinearLayout(svc).apply { setPadding(dp(12), 0, dp(12), dp(24)) }
            box.addView(Button(svc).apply {
                this.text = "Tushundim"
                setTextColor(Color.WHITE)
                background = card(Milliy.LAZURI)
                setOnClickListener {
                    Voice.stop()
                    try { wm.removeView(wrap) } catch (_: Exception) {}
                    answer = null
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
            wrap.addView(box, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT).apply { gravity = Gravity.BOTTOM }
            try { wm.addView(wrap, lp); answer = wrap } catch (_: Exception) {}
        }
    }
}
