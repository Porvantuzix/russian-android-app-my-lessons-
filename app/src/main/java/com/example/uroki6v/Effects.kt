package com.example.uroki6v

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.sin

/** Конфетти. Рисуется и в приложении, и на виджете одним и тем же кодом. */
object Confetti {
    private val colors = intArrayOf(
        0xFFFFFFFF.toInt(), 0xFFFF453A.toInt(), 0xFFFFD60A.toInt(), 0xFF30D158.toInt(),
        0xFF0A84FF.toInt(), 0xFFBF5AF2.toInt(), 0xFFFF9F0A.toInt(),
    )
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Детерминированный "случайный" float 0..1 для пары (i, salt). */
    fun rnd(i: Int, salt: Int): Float {
        var x = i * 374761393 + salt * 668265263
        x = (x xor (x ushr 13)) * 1274126177
        x = x xor (x ushr 16)
        return (x and 0xFFFFFF) / 16777216f
    }

    /**
     * t — секунд с начала эффекта, total — сколько он длится,
     * unit — пикселей в одном dp, fall — множитель скорости падения,
     * spawn — за сколько секунд "высыпаются" все кусочки.
     */
    fun draw(
        canvas: Canvas,
        w: Float,
        h: Float,
        t: Float,
        total: Float,
        unit: Float,
        fall: Float,
        spawn: Float,
        count: Int,
    ) {
        val fade = ((total - t) / 0.8f).coerceIn(0f, 1f)
        for (i in 0 until count) {
            val tt = t - rnd(i, 1) * spawn
            if (tt <= 0f) continue
            val x0 = rnd(i, 2) * w
            val vx = (rnd(i, 3) - 0.5f) * 120f * unit * fall
            val vy = (180f + rnd(i, 4) * 260f) * unit * fall
            val x = x0 + vx * tt + sin(tt * 4f + rnd(i, 5) * 6.28f) * 14f * unit * fall
            val y = -12f * unit + vy * tt
            if (y > h + 20f * unit) continue
            val size = (3.5f + rnd(i, 6) * 4.5f) * unit
            val rot = rnd(i, 7) * 360f + tt * (200f + rnd(i, 8) * 400f)
            paint.color = colors[(rnd(i, 9) * colors.size).toInt() % colors.size]
            paint.alpha = (255 * fade).toInt()
            canvas.save()
            canvas.rotate(rot, x, y)
            canvas.drawRect(x - size, y - size * 0.5f, x + size, y + size * 0.5f, paint)
            canvas.restore()
        }
    }
}

/** Полоска прогресса как в музыкальном плеере (для виджета). */
object PlayerBar {
    fun render(w: Int, h: Int, fraction: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(8), h.coerceAtLeast(8), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val hh = bmp.height.toFloat()
        val ww = bmp.width.toFloat()
        val cy = hh / 2f
        val trackH = hh * 0.32f
        val r = hh / 2f - 0.5f
        val left = r
        val right = ww - r
        val x = left + (right - left) * fraction.coerceIn(0f, 1f)

        p.color = 0xFF3C3C41.toInt()
        c.drawRoundRect(RectF(left, cy - trackH / 2, right, cy + trackH / 2), trackH / 2, trackH / 2, p)
        p.color = Color.WHITE
        c.drawRoundRect(RectF(left, cy - trackH / 2, x, cy + trackH / 2), trackH / 2, trackH / 2, p)
        c.drawCircle(x, cy, r, p)
        return bmp
    }
}

/** Тонкая полоска прогресса без бегунка (для второго виджета). */
object ThinBar {
    fun render(w: Int, h: Int, fraction: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(8), h.coerceAtLeast(4), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val ww = bmp.width.toFloat()
        val hh = bmp.height.toFloat()
        val r = hh / 2f
        p.color = 0xFF3C3C41.toInt()
        c.drawRoundRect(RectF(0f, 0f, ww, hh), r, r, p)
        val x = (ww * fraction.coerceIn(0f, 1f)).coerceAtLeast(hh)
        p.color = Color.WHITE
        c.drawRoundRect(RectF(0f, 0f, x, hh), r, r, p)
        return bmp
    }
}
