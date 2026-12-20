package com.meucarro.launcher

import android.content.Context
import android.graphics.*
import android.view.View

class MetricCard(ctx: Context) : View(ctx) {
    var label = ""
    var unit = ""
    var decimals = 0
    var accent = Color.WHITE
    private var value = Float.NaN
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.parseColor("#1C3B6B") }
    private val tl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#7F98C0") }
    private val tv = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val tu = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#35C8FF") }
    private val r = RectF()

    fun set(v: Float?) { value = v ?: Float.NaN; invalidate() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val s = minOf(h, w * 0.5f)
        fill.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor("#0D2347"), Color.parseColor("#0B1A33"), Shader.TileMode.CLAMP)
        r.set(2f, 2f, w - 2f, h - 2f)
        c.drawRoundRect(r, s * 0.22f, s * 0.22f, fill)
        c.drawRoundRect(r, s * 0.22f, s * 0.22f, stroke)
        val pad = s * 0.2f
        tl.textSize = s * 0.17f
        c.drawText(label, pad, pad + s * 0.15f, tl)
        val t = if (value.isNaN()) "--" else String.format("%." + decimals + "f", value).replace('.', ',')
        tv.textSize = s * 0.42f; tv.color = accent
        c.drawText(t, pad, h - pad, tv)
        tu.textSize = s * 0.17f
        c.drawText(unit, pad + tv.measureText(t) + s * 0.08f, h - pad, tu)
    }
}
