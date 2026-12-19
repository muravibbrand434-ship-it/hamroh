package uz.hamroh.agent

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import kotlin.math.cos
import kotlin.math.sin

/** Milliy ranglar: Samarqand koshinlari, lojuvard, firuza va oltin. */
object Milliy {
    val LAZURI = Color.parseColor("#12355B")      // lojuvard ko'k
    val LAZURI_DARK = Color.parseColor("#0B2440")
    val FIRUZA = Color.parseColor("#1C9AA6")      // firuza
    val OLTIN = Color.parseColor("#C9A227")       // oltin
    val OLTIN_LIGHT = Color.parseColor("#F3E3B0")
    val ANOR = Color.parseColor("#B23A48")        // anor qizili
    val QOGOZ = Color.parseColor("#FBF7EE")       // Samarqand qog'ozi
    val SIYOH = Color.parseColor("#1B2430")
    val SIYOH_SOFT = Color.parseColor("#5B6573")
}

/** 8 qirrali girih yulduzi yo'li. */
fun starPath(cx: Float, cy: Float, outer: Float, inner: Float): Path {
    val p = Path()
    for (i in 0 until 16) {
        val r = if (i % 2 == 0) outer else inner
        val a = Math.PI * i / 8 - Math.PI / 2
        val x = cx + (r * cos(a)).toFloat()
        val y = cy + (r * sin(a)).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    return p
}

/**
 * Girih naqshi: lojuvard fonda oltin yulduzlar to'ri (koshin uslubida).
 * Sarlavhalar va bannerlar foni uchun.
 */
class GirihDrawable(
    private val base: Int = Milliy.LAZURI,
    private val line: Int = Milliy.OLTIN,
    private val cell: Float = 64f,
    private val alpha: Int = 70,
) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = base }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = line
        this.alpha = this@GirihDrawable.alpha
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Milliy.FIRUZA
        this.alpha = this@GirihDrawable.alpha + 40
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawRect(b, fill)
        canvas.save()
        canvas.clipRect(b)
        var y = b.top.toFloat()
        var row = 0
        while (y < b.bottom + cell) {
            var x = b.left.toFloat() + if (row % 2 == 0) 0f else cell / 2
            while (x < b.right + cell) {
                canvas.drawPath(starPath(x, y, cell * 0.42f, cell * 0.24f), stroke)
                canvas.drawCircle(x, y, cell * 0.06f, dot)
                x += cell
            }
            y += cell / 2
            row++
        }
        canvas.restore()
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** Oltin hoshiya: kichik yulduzlar qatori (sarlavha ostidagi chiziq). */
class BorderDrawable(private val bg: Int = Milliy.LAZURI_DARK) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
    private val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Milliy.OLTIN }
    private val turq = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Milliy.FIRUZA }

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawRect(b, fill)
        val h = b.height().toFloat()
        val step = h * 1.6f
        var x = b.left + step / 2
        var i = 0
        while (x < b.right) {
            canvas.drawPath(starPath(x, b.exactCenterY(), h * 0.42f, h * 0.2f), if (i % 2 == 0) gold else turq)
            x += step
            i++
        }
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}
