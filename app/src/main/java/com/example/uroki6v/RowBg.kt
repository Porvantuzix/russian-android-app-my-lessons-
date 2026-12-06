package com.example.uroki6v

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader

/** Цветная подложка строки урока для виджетов (в виджете нельзя задать градиент кодом, поэтому рисуем картинкой). */
object RowBg {
    private val cache = HashMap<String, Bitmap>()

    fun get(color: Int, wPx: Int, hPx: Int, radiusPx: Float): Bitmap = synchronized(cache) {
        val key = "$color:$wPx:$hPx"
        val hit = cache[key]
        if (hit != null) {
            hit
        } else {
            if (cache.size > 24) cache.clear()
            val bmp = render(color, wPx, hPx, radiusPx)
            cache[key] = bmp
            bmp
        }
    }

    private fun render(color: Int, w: Int, h: Int, radius: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(8), h.coerceAtLeast(8), Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(
            0f, 0f, bmp.width.toFloat(), 0f,
            SubjectColors.gradient(color), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        Canvas(bmp).drawRoundRect(RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat()), radius, radius, p)
        return bmp
    }
}
