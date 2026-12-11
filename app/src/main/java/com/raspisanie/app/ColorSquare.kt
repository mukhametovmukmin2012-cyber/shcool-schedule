package com.raspisanie.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View

class ColorSquare(c: Context) : View(c) {
    var hue = 0f
    var sat = 0f
    var v = 1f
    var onPick: ((Float, Float) -> Unit)? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val satShader = LinearGradient(0f, 0f, w, 0f, Color.WHITE, Color.HSVToColor(floatArrayOf(hue, 1f, 1f)), Shader.TileMode.CLAMP)
        val valShader = LinearGradient(0f, 0f, 0f, h, Color.WHITE, Color.BLACK, Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        p.shader = ComposeShader(satShader, valShader, PorterDuff.Mode.MULTIPLY)
        canvas.drawRoundRect(0f, 0f, w, h, 24f, 24f, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        p.color = Color.WHITE
        canvas.drawCircle(sat * w, (1f - v) * h, 18f, p)
        p.color = Color.BLACK
        p.strokeWidth = 2f
        canvas.drawCircle(sat * w, (1f - v) * h, 21f, p)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        if (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE) {
            sat = (e.x / width).coerceIn(0f, 1f)
            v = 1f - (e.y / height).coerceIn(0f, 1f)
            invalidate()
            onPick?.invoke(sat, v)
        }
        return true
    }
}
