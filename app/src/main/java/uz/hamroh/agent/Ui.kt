package uz.hamroh.agent

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Dizayn tokenlari: «premium va sokin» — iliq oq fon, qora-kulrang matn, oltin urg'u.
 * Yorug' va tungi rejim telefon sozlamasiga qarab tanlanadi.
 */
object T {
    var dark = false; private set
    var bg = 0; private set
    var surface = 0; private set
    var surface2 = 0; private set
    var border = 0; private set
    var text = 0; private set
    var text2 = 0; private set
    var primary = 0; private set
    var onPrimary = 0; private set
    var accent = 0; private set
    var accentSoft = 0; private set
    var onAccent = 0; private set
    var danger = 0; private set
    var dangerSoft = 0; private set
    var success = 0; private set
    var userBubble = 0; private set
    var onUserBubble = 0; private set

    private fun c(s: String) = Color.parseColor(s)

    fun init(ctx: Context) {
        dark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (!dark) {
            bg = c("#FAFAF9"); surface = c("#FFFFFF"); surface2 = c("#F5F5F4"); border = c("#E7E5E4")
            text = c("#1C1917"); text2 = c("#57534E")
            primary = c("#1C1917"); onPrimary = c("#FFFFFF")
            accent = c("#A16207"); accentSoft = c("#FEF7E6"); onAccent = c("#FFFFFF")
            danger = c("#B91C1C"); dangerSoft = c("#FEF2F2"); success = c("#15803D")
            userBubble = c("#1C1917"); onUserBubble = c("#FFFFFF")
        } else {
            bg = c("#0C0A09"); surface = c("#1C1917"); surface2 = c("#292524"); border = c("#3A3532")
            text = c("#F5F5F4"); text2 = c("#A8A29E")
            primary = c("#F5F5F4"); onPrimary = c("#1C1917")
            accent = c("#D4A017"); accentSoft = c("#2A2210"); onAccent = c("#1C1917")
            danger = c("#F87171"); dangerSoft = c("#2A1414"); success = c("#4ADE80")
            userBubble = c("#D4A017"); onUserBubble = c("#1C1917")
        }
    }
}

object Ui {
    private val fonts = HashMap<Int, Typeface>()

    fun dp(c: Context, v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics).toInt()

    /** weight: 400, 500, 600, 700 */
    fun font(c: Context, weight: Int = 400): Typeface = fonts.getOrPut(weight) {
        val res = when {
            weight >= 700 -> R.font.jakarta_bold
            weight >= 600 -> R.font.jakarta_semibold
            weight >= 500 -> R.font.jakarta_medium
            else -> R.font.jakarta_regular
        }
        try { c.resources.getFont(res) } catch (_: Exception) { Typeface.DEFAULT }
    }

    fun scale(c: Context) = if (Prefs.bigMode(c)) 1.25f else 1f

    fun text(c: Context, s: CharSequence, size: Float = 15f, color: Int = T.text, weight: Int = 400): TextView =
        TextView(c).apply {
            text = s
            textSize = size * scale(c)
            setTextColor(color)
            typeface = font(c, weight)
            setLineSpacing(0f, 1.3f)
            includeFontPadding = true
        }

    fun shape(c: Context, color: Int, radius: Int, stroke: Int? = null, strokeW: Int = 1): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(c, radius).toFloat()
        if (stroke != null) setStroke(dp(c, strokeW), stroke)
    }

    fun oval(color: Int): GradientDrawable = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    /** Bosilganda ko'rinadigan to'lqin (tap feedback). */
    fun ripple(content: Drawable?, mask: Drawable? = null): RippleDrawable {
        val rc = if (T.dark) Color.argb(40, 255, 255, 255) else Color.argb(28, 0, 0, 0)
        return RippleDrawable(ColorStateList.valueOf(rc), content, mask ?: content ?: GradientDrawable().apply { setColor(Color.WHITE) })
    }

    fun icon(c: Context, res: Int, color: Int = T.text, size: Int = 22): ImageView = ImageView(c).apply {
        setImageResource(res)
        setColorFilter(color, PorterDuff.Mode.SRC_IN)
        layoutParams = LinearLayout.LayoutParams(dp(c, size), dp(c, size))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** 48dp tegish maydoniga ega ikonka-tugma. */
    fun iconButton(c: Context, res: Int, desc: String, color: Int = T.text, bg: Int? = null, size: Int = 48, onClick: () -> Unit): FrameLayout =
        FrameLayout(c).apply {
            val base = if (bg != null) oval(bg) else null
            background = ripple(base, oval(Color.WHITE))
            isClickable = true
            isFocusable = true
            contentDescription = desc
            setOnClickListener { onClick() }
            addView(icon(c, res, color, 22), FrameLayout.LayoutParams(dp(c, 22), dp(c, 22), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dp(c, size), dp(c, size))
        }

    enum class Kind { PRIMARY, ACCENT, SECONDARY, GHOST, DANGER }

    fun button(c: Context, label: String, kind: Kind = Kind.PRIMARY, iconRes: Int? = null, height: Int = 52, onClick: () -> Unit): LinearLayout {
        val (bg, fg, stroke) = when (kind) {
            Kind.PRIMARY -> Triple(T.primary, T.onPrimary, null)
            Kind.ACCENT -> Triple(T.accent, T.onAccent, null)
            Kind.SECONDARY -> Triple(T.surface, T.text, T.border)
            Kind.GHOST -> Triple(Color.TRANSPARENT, T.text, null)
            Kind.DANGER -> Triple(T.dangerSoft, T.danger, null)
        }
        return LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(c, 18), 0, dp(c, 18), 0)
            minimumHeight = dp(c, 48)
            background = ripple(shape(c, bg, 14, stroke), shape(c, Color.WHITE, 14))
            isClickable = true
            isFocusable = true
            contentDescription = label
            setOnClickListener { onClick() }
            if (iconRes != null) {
                addView(icon(c, iconRes, fg, 20))
                addView(View(c), LinearLayout.LayoutParams(dp(c, 8), 1))
            }
            addView(text(c, label, 15f, fg, 600).apply { maxLines = 2; gravity = Gravity.CENTER })
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(c, height))
        }
    }

    fun card(c: Context, fill: Int = T.surface, stroke: Int? = T.border, pad: Int = 16): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(c, fill, 18, stroke)
        setPadding(dp(c, pad), dp(c, pad - 2), dp(c, pad), dp(c, pad - 2))
    }

    fun chip(c: Context, label: String, color: Int, soft: Boolean = true): TextView = text(c, label, 12f, if (soft) color else T.onPrimary, 600).apply {
        background = shape(c, if (soft) (color and 0x00FFFFFF) or 0x22000000 else color, 999)
        setPadding(dp(c, 10), dp(c, 3), dp(c, 10), dp(c, 3))
    }

    fun field(c: Context, hint: String, password: Boolean = false): EditText = EditText(c).apply {
        this.hint = hint
        textSize = 16f * scale(c)
        typeface = font(c, 400)
        setTextColor(T.text)
        setHintTextColor(T.text2)
        background = shape(c, T.surface, 14, T.border)
        setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14))
        if (password) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }

    fun label(c: Context, s: String) = text(c, s, 13f, T.text2, 600).apply { setPadding(0, dp(c, 18), 0, dp(c, 8)) }

    fun section(c: Context, title: String, sub: String? = null): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(c, 24), 0, dp(c, 4))
        addView(text(c, title, 17f, T.text, 700))
        if (sub != null) addView(text(c, sub, 13f, T.text2).apply { setPadding(0, dp(c, 2), 0, 0) })
    }

    fun divider(c: Context) = View(c).apply {
        setBackgroundColor(T.border)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
    }

    fun lp(c: Context, w: Int = LinearLayout.LayoutParams.MATCH_PARENT, h: Int = LinearLayout.LayoutParams.WRAP_CONTENT, top: Int = 0) =
        LinearLayout.LayoutParams(w, h).apply { topMargin = dp(c, top) }

    /** Tizim panellari ranglari (status va navigatsiya). */
    fun systemBars(a: android.app.Activity) {
        a.window.statusBarColor = T.bg
        a.window.navigationBarColor = T.surface
        var flags = a.window.decorView.systemUiVisibility
        flags = if (!T.dark) flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        else flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        @Suppress("DEPRECATION")
        a.window.decorView.systemUiVisibility = flags
    }

    /**
     * Eski uslubda yasalgan ko'rinishlarni yangi dizaynga moslash:
     * tugmalar (tag: "primary"/"accent" yoki ikkinchi darajali), belgilash qutilari, matn shrifti.
     */
    fun restyle(c: Context, v: View) {
        when (v) {
            is android.widget.CompoundButton -> {
                v.typeface = font(c, 500)
                v.setTextColor(T.text)
                v.buttonTintList = ColorStateList.valueOf(T.accent)
                v.minHeight = dp(c, 48)
            }
            is android.widget.Button -> {
                val (bg, fg, stroke) = when (v.tag) {
                    "primary" -> Triple(T.primary, T.onPrimary, null)
                    "accent" -> Triple(T.accent, T.onAccent, null)
                    else -> Triple(T.surface, T.text, T.border)
                }
                v.isAllCaps = false
                v.stateListAnimator = null
                v.typeface = font(c, 600)
                v.textSize = 15f
                v.setTextColor(fg)
                v.background = ripple(shape(c, bg, 14, stroke), shape(c, Color.WHITE, 14))
            }
            is EditText -> {
                v.typeface = font(c, 400)
                v.setTextColor(T.text)
                v.setHintTextColor(T.text2)
            }
            is TextView -> if (!fonts.containsValue(v.typeface)) {
                val bold = v.typeface?.isBold == true
                v.typeface = font(c, if (bold) 700 else 400)
            }
            is android.view.ViewGroup -> for (i in 0 until v.childCount) restyle(c, v.getChildAt(i))
        }
    }

    /** Logotip: oltin girih yulduzi (milliy ruh). */
    fun logo(c: Context, size: Int = 36): View = View(c).apply {
        background = StarDrawable()
        layoutParams = LinearLayout.LayoutParams(dp(c, size), dp(c, size))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
}
