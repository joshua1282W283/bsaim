package ai.venice.bsaim

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

class CalibratorView(c: Context) : View(c) {

    private val aimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.CYAN }
    private val firePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 34f
    }

    private var dragging = 0
    var onDone: (() -> Unit)? = null

    private fun ax() = Cfg.ax * width
    private fun ay() = Cfg.ay * height
    private fun fx() = Cfg.fx * width
    private fun fy() = Cfg.fy * height

    override fun onDraw(cv: Canvas) {
        cv.drawColor(Color.argb(60, 0, 0, 0))
        cv.drawCircle(ax(), ay(), 32f, aimPaint)
        cv.drawCircle(fx(), fy(), 32f, firePaint)
        cv.drawText("AIM", ax() - 34f, ay() - 44f, text)
        cv.drawText("FUEGO", fx() - 58f, fy() - 44f, text)
        cv.drawText("TOCA ARRIBA PARA GUARDAR", width / 2f - 260f, 80f, text)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (e.y < 130f) {
                    Cfg.save()
                    onDone?.invoke()
                    return true
                }
                val da = Math.hypot((e.x - ax()).toDouble(), (e.y - ay()).toDouble())
                val df = Math.hypot((e.x - fx()).toDouble(), (e.y - fy()).toDouble())
                dragging = if (da < df) 1 else 2
                place(e.x, e.y)
            }
            MotionEvent.ACTION_MOVE -> place(e.x, e.y)
            MotionEvent.ACTION_UP -> dragging = 0
        }
        return true
    }

    private fun place(x: Float, y: Float) {
        val nx = (x / width).coerceIn(0.05f, 0.95f)
        val ny = (y / height).coerceIn(0.05f, 0.95f)
        if (dragging == 1) {
            Cfg.ax = nx
            Cfg.ay = ny
        } else if (dragging == 2) {
            Cfg.fx = nx
            Cfg.fy = ny
        }
        invalidate()
    }
}
