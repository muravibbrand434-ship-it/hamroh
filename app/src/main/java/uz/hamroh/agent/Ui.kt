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
    /** Gradiyent: tugmalar, foydalanuvchi xabari, faol menyu. */
    var g1 = 0; private set
    var g2 = 0; private set
    /** Bosh karta (kun xulosasi) gradiyenti. */
    var hero = IntArray(3); private set
    var glow = 0; private set

    /** Tezkor ishlar ikonkalari uchun iliq ranglar juftliklari. */
    val tiles = listOf(
        intArrayOf(0xFF6F4E37.toInt(), 0xFFA47148.toInt()),
        intArrayOf(0xFF8C6A4F.toInt(), 0xFFC9A27E.toInt()),
        intArrayOf(0xFFC08552.toInt(), 0xFFE0A96D.toInt()),
        intArrayOf(0xFF7A8450.toInt(), 0xFFA3A86B.toInt()),
        intArrayOf(0xFF9C5B4A.toInt(), 0xFFC88A6E.toInt()),
        intArrayOf(0xFFB7814A.toInt(), 0xFFDDB27C.toInt()),
    )

    private fun c(s: String) = Color.parseColor(s)

    fun init(ctx: Context) {
        dark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (!dark) {
            bg = c("#F5EDE3"); surface = c("#FFFCF7"); surface2 = c("#EFE4D6"); border = c("#E6D7C6")
            text = c("#2B1E16"); text2 = c("#7A6656")
            primary = c("#6F4E37"); onPrimary = c("#FFFFFF")
            accent = c("#8C5A3C"); accentSoft = c("#F1E2D0"); onAccent = c("#FFFFFF")
            danger = c("#B4442F"); dangerSoft = c("#F7E3DC"); success = c("#5E7A3A")
            userBubble = c("#6F4E37"); onUserBubble = c("#FFFFFF")
            g1 = c("#6F4E37"); g2 = c("#A47148")
            hero = intArrayOf(c("#3B2A20"), c("#6F4E37"), c("#B07A4F"))
            glow = c("#33C08552")
        } else {
            bg = c("#17110D"); surface = c("#221A14"); surface2 = c("#2C221B"); border = c("#3A2E25")
            text = c("#F5EDE3"); text2 = c("#B8A595")
            primary = c("#C08552"); onPrimary = c("#1A120D")
            accent = c("#D9B99B"); accentSoft = c("#2E2219"); onAccent = c("#1A120D")
            danger = c("#E57A62"); dangerSoft = c("#3A1F18"); success = c("#A3B86B")
            userBubble = c("#8C5A3C"); onUserBubble = c("#FFFFFF")
            g1 = c("#8C5A3C"); g2 = c("#C08552")
            hero = intArrayOf(c("#3B2A20"), c("#6F4E37"), c("#B07A4F"))
            glow = c("#40C08552")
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

    fun gradient(c: Context, colors: IntArray, radius: Int, oval: Boolean = false): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            if (oval) shape = GradientDrawable.OVAL else cornerRadius = dp(c, radius).toFloat()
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
            Kind.PRIMARY -> Triple(T.primary, Color.WHITE, null)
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
            val base = if (kind == Kind.PRIMARY) gradient(c, intArrayOf(T.g1, T.g2), 16) else shape(c, bg, 16, stroke)
            background = ripple(base, shape(c, Color.WHITE, 16))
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
        background = shape(c, fill, 20, stroke)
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
                    "primary" -> Triple(T.primary, Color.WHITE, null)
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

    /** Logotip: qahva rangidagi «tirik» shar. */
    fun logo(c: Context, size: Int = 36): View = View(c).apply {
        background = OrbDrawable()
        layoutParams = LinearLayout.LayoutParams(dp(c, size), dp(c, size))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
}

/** Hamroh shari: aylana gradiyent (espresso → karamel → sut) va yumshoq yaltiroq. */
class OrbDrawable : Drawable() {
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val shine = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    override fun draw(canvas: android.graphics.Canvas) {
        val cx = bounds.exactCenterX(); val cy = bounds.exactCenterY()
        val r = minOf(bounds.width(), bounds.height()) / 2f
        val cols = intArrayOf(0xFF3B2A20.toInt(), 0xFF8C5A3C.toInt(), 0xFFD9B99B.toInt(), 0xFFC08552.toInt(), 0xFF3B2A20.toInt())
        p.shader = android.graphics.SweepGradient(cx, cy, cols, null).also {
            val m = android.graphics.Matrix(); m.setRotate(200f, cx, cy); it.setLocalMatrix(m)
        }
        canvas.drawCircle(cx, cy, r, p)
        shine.shader = android.graphics.RadialGradient(cx - r * 0.35f, cy - r * 0.4f, r * 0.9f,
            intArrayOf(0x88FFFFFF.toInt(), 0x00FFFFFF), null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, shine)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}
