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

/** Eski nomlar — yangi dizayn tokenlariga (T) bog'langan. */
object Milliy {
    val LAZURI get() = T.primary
    val LAZURI_DARK get() = T.bg
    val FIRUZA get() = T.accent
    val OLTIN get() = T.accent
    val OLTIN_LIGHT get() = T.border
    val ANOR get() = T.danger
    val QOGOZ get() = T.bg
    val SIYOH get() = T.text
    val SIYOH_SOFT get() = T.text2
    const val GOLD = 0xFFC9A227.toInt()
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
