package com.meucarro.launcher

import android.content.Context
import android.graphics.*
import android.view.View

class GaugeView(ctx: Context) : View(ctx) {
    var min = 0f
    var max = 100f
    var decimals = 0
    var label = ""
    var unit = ""
    var accent = Color.parseColor("#35C8FF")
    private var value = Float.NaN
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = Color.parseColor("#16294A")
    }
    private val prog = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7F98C0"); textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    fun set(v: Float?) { value = v ?: Float.NaN; invalidate() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val s = minOf(w, h)
        val sw = s * 0.07f
        track.strokeWidth = sw; prog.strokeWidth = sw; prog.color = accent
        rect.set((w - s) / 2 + sw, (h - s) / 2 + sw, (w + s) / 2 - sw, (h + s) / 2 - sw)
        c.drawArc(rect, 135f, 270f, false, track)
        if (!value.isNaN()) {
            val f = ((value - min) / (max - min)).coerceIn(0f, 1f)
            if (f > 0f) c.drawArc(rect, 135f, 270f * f, false, prog)
        }
        big.textSize = s * 0.26f; small.textSize = s * 0.09f
        val t = if (value.isNaN()) "--" else String.format("%." + decimals + "f", value).replace('.', ',')
        c.drawText(label, w / 2, h / 2 - s * 0.2f, small)
        c.drawText(t, w / 2, h / 2 + s * 0.08f, big)
        c.drawText(unit, w / 2, h / 2 + s * 0.22f, small)
    }
}
