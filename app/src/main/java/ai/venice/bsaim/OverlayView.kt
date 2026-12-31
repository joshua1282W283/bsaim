package ai.venice.bsaim

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager

class OverlayView(c: Context) : SurfaceView(c), SurfaceHolder.Callback {

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.rgb(0, 255, 0)
    }
    private val fovPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(160, 0, 255, 0)
    }

    @Volatile var visible = true
    private var alive = true

    init {
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.setZOrderOnTop(true)
        holder.addCallback(this)
    }

    fun show() {
        val wm = context.getSystemService(WindowManager::class.java)
        wm.addView(this, WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT))
    }

    fun hide() {
        alive = false
        try {
            context.getSystemService(WindowManager::class.java).removeView(this)
        } catch (t: Throwable) {
        }
    }

    override fun surfaceCreated(h: SurfaceHolder) {
        alive = true
        Thread {
            while (alive && h.surface.isValid) {
                val cv: Canvas? = try { h.lockCanvas() } catch (t: Throwable) { null }
                if (cv == null) {
                    Thread.sleep(8)
                    continue
                }
                cv.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                if (visible) {
                    val sx = width / CaptureService.W.toFloat()
                    val sy = height / CaptureService.H.toFloat()
                    cv.drawCircle(width / 2f, height / 2f, Cfg.fov * 2f, fovPaint)
                    val a = CaptureService.boxes
                    var i = 0
                    while (i + 4 < a.size) {
                        val hw = a[i + 2] * sx / 2f
                        val hh = a[i + 3] * sy / 2f
                        val px = a[i] * sx
                        val py = (a[i + 4] + a[i + 3] / 2f) * sy
                        cv.drawRect(px - hw, py - hh, px + hw, py + hh, boxPaint)
                        i += 5
                    }
                }
                try { h.unlockCanvasAndPost(cv) } catch (t: Throwable) {}
                Thread.sleep(14)
            }
        }.start()
    }

    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {}
    override fun surfaceDestroyed(h: SurfaceHolder) {}
}
