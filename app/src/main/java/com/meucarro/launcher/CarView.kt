package com.meucarro.launcher

import android.content.Context
import android.graphics.*
import android.view.View

/** Desenho de um hatch compacto (estilo Honda Fit). Para usar uma foto, veja o LEIA-ME. */
class CarView(ctx: Context) : View(ctx) {
    private val corpo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borda = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f; color = Color.parseColor("#6F87AD") }
    private val vidro = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#14284A") }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lata = Path()
    private val v1 = Path()
    private val v2 = Path()

    init {
        corpo.shader = LinearGradient(0f, 46f, 0f, 128f, Color.parseColor("#F4F8FF"), Color.parseColor("#A9B8D2"), Shader.TileMode.CLAMP)
        lata.apply {
            moveTo(30f, 128f); lineTo(24f, 104f); quadTo(26f, 90f, 40f, 76f); lineTo(66f, 50f)
            quadTo(72f, 46f, 82f, 46f); lineTo(214f, 46f); quadTo(224f, 46f, 232f, 52f); lineTo(292f, 90f)
            quadTo(296f, 92f, 304f, 93f); lineTo(352f, 100f); quadTo(372f, 104f, 374f, 116f); lineTo(374f, 128f); close()
        }
        v1.apply { moveTo(80f, 56f); lineTo(154f, 56f); lineTo(154f, 88f); lineTo(68f, 88f); quadTo(68f, 72f, 80f, 56f); close() }
        v2.apply { moveTo(162f, 56f); lineTo(212f, 56f); quadTo(219f, 56f, 224f, 60f); lineTo(268f, 88f); lineTo(162f, 88f); close() }
    }

    override fun onDraw(c: Canvas) {
        val s = minOf(width / 400f, height / 175f)
        c.save()
        c.translate((width - 400f * s) / 2f, (height - 175f * s) / 2f)
        c.scale(s, s)
        p.color = Color.parseColor("#66000000"); c.drawOval(RectF(40f, 150f, 370f, 168f), p)
        c.drawPath(lata, corpo); c.drawPath(lata, borda)
        c.drawPath(v1, vidro); c.drawPath(v2, vidro)
        c.drawLine(158f, 56f, 158f, 124f, borda)
        p.color = Color.parseColor("#FFE9A8"); c.drawRoundRect(RectF(350f, 98f, 372f, 108f), 3f, 3f, p)
        p.color = Color.parseColor("#FF5A5A"); c.drawRoundRect(RectF(24f, 92f, 33f, 108f), 2f, 2f, p)
        for (x in floatArrayOf(96f, 310f)) {
            p.color = Color.parseColor("#0B1424"); c.drawCircle(x, 130f, 29f, p)
            p.color = Color.parseColor("#10192B"); c.drawCircle(x, 132f, 24f, p)
            p.color = Color.parseColor("#8EA3C4"); c.drawCircle(x, 132f, 13f, p)
            p.color = Color.parseColor("#10192B"); c.drawCircle(x, 132f, 4f, p)
        }
        c.restore()
    }
}
