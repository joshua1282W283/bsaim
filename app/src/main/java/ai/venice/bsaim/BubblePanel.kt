package ai.venice.bsaim

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.abs

@SuppressLint("ViewConstructor")
class BubblePanel(private val ctx: Context) {

    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var bubble: TextView? = null
    private var panel: LinearLayout? = null
    private var bLp: WindowManager.LayoutParams? = null
    private var pLp: WindowManager.LayoutParams? = null
    private var timer: Runnable? = null

    private var startX = 0
    private var startY = 0
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    var onAim: ((Boolean) -> Unit)? = null
    var onEsp: ((Boolean) -> Unit)? = null
    var onCalibrate: (() -> Unit)? = null
    var onStop: (() -> Unit)? = null
    var onBounds: ((Rect?) -> Unit)? = null

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun show() {
        if (bubble != null) return
        val b = TextView(ctx).apply {
            text = "◉"
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(210, 18, 18, 18))
                setStroke(dp(2), Color.argb(230, 0, 220, 120))
            }
        }
        val lp = WindowManager.LayoutParams(
            dp(52), dp(52),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = Cfg.bx
            y = Cfg.by
        }
        b.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    downX = e.rawX
                    downY = e.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - downX) > dp(8) || abs(e.rawY - downY) > dp(8)) {
                        moved = true
                        lp.x = startX + (e.rawX - downX).toInt()
                        lp.y = startY + (e.rawY - downY).toInt()
                        bubble?.let { wm.updateViewLayout(it, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) expand()
                    else {
                        Cfg.bx = lp.x
                        Cfg.by = lp.y
                        Cfg.save()
                    }
                    true
                }
                else -> false
            }
        }
        wm.addView(b, lp)
        bubble = b
        bLp = lp
    }

    fun expand() {
        if (panel != null) return
        val p = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(18)
                setColor(Color.argb(245, 14, 14, 16))
                setStroke(dp(1), Color.argb(170, 0, 200, 110))
            }
        }

        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(TextView(ctx).apply {
            text = "BS AIM"
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(0, dp(6), 0, dp(6))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(ctx).apply {
            text = "▾"
            setTextColor(Color.argb(235, 0, 220, 120))
            textSize = 20f
            setPadding(dp(14), 0, dp(6), dp(6))
            setOnClickListener { collapse() }
        })
        p.addView(head)

        p.addView(toggle("ESP", Cfg.esp) { v -> Cfg.esp = v; Cfg.save(); onEsp?.invoke(v); touch() })
        p.addView(toggle("Aimbot", Cfg.aim) { v -> Cfg.aim = v; Cfg.save(); onAim?.invoke(v); touch() })
        p.addView(toggle("Triggerbot", Cfg.trigger) { v -> Cfg.trigger = v; Cfg.save(); touch() })
        p.addView(slider("FOV", 180, Cfg.fov) { Cfg.fov = it; Cfg.save() })
        p.addView(slider("Suave", 100, Cfg.smooth * 100f) { Cfg.smooth = it / 100f; Cfg.save() })
        p.addView(slider("Paso", 300, Cfg.maxStep) { Cfg.maxStep = it; Cfg.save() })

        p.addView(action("Calibrar AIM / FUEGO") {
            collapse()
            onCalibrate?.invoke()
        })
        p.addView(action("Cerrar servicio") { onStop?.invoke() })

        val lp = WindowManager.LayoutParams(
            dp(272), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = Cfg.px.coerceIn(0, 300)
            y = Cfg.py.coerceIn(0, 1200)
        }

        var hStartX = 0
        var hStartY = 0
        var hDownX = 0f
        var hDownY = 0f
        head.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    hStartX = lp.x
                    hStartY = lp.y
                    hDownX = e.rawX
                    hDownY = e.rawY
                    touch()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = hStartX + (e.rawX - hDownX).toInt()
                    lp.y = hStartY + (e.rawY - hDownY).toInt()
                    p.let { wm.updateViewLayout(it, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    Cfg.px = lp.x
                    Cfg.py = lp.y
                    Cfg.save()
                    pushBounds()
                    true
                }
                else -> false
            }
        }

        wm.addView(p, lp)
        panel = p
        pLp = lp

        bubble?.let { try { wm.removeView(it) } catch (t: Throwable) {} }
        bubble = null

        p.post { pushBounds() }
        touch()
    }

    fun collapse() {
        timer?.let { handler.removeCallbacks(it) }
        panel?.let { try { wm.removeView(it) } catch (t: Throwable) {} }
        panel = null
        pLp = null
        onBounds?.invoke(null)
        show()
    }

    private fun touch() {
        timer?.let { handler.removeCallbacks(it) }
        val r = Runnable { collapse() }
        timer = r
        handler.postDelayed(r, 8000)
    }

    private fun pushBounds() {
        val l = pLp ?: return
        val p = panel ?: return
        onBounds?.invoke(Rect(l.x, l.y, l.x + p.width, l.y + p.height))
    }

    private fun toggle(label: String, checked: Boolean, set: (Boolean) -> Unit): View =
        Switch(ctx).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 13f
            isChecked = checked
            setOnCheckedChangeListener { _, v -> set(v) }
        }

    private fun slider(label: String, max: Int, value: Float, set: (Float) -> Unit): View {
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        box.addView(TextView(ctx).apply {
            text = label
            setTextColor(Color.argb(200, 255, 255, 255))
            textSize = 11f
        })
        box.addView(SeekBar(ctx).apply {
            this.max = max
            progress = value.toInt().coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, pr: Int, fromUser: Boolean) {
                    set(pr.toFloat())
                    touch()
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })
        return box
    }

    private fun action(label: String, click: () -> Unit): View {
        val b = Button(ctx).apply {
            text = label
            textSize = 12f
            setOnClickListener { click() }
        }
        b.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(6) }
        return b
    }

    fun hide() {
        timer?.let { handler.removeCallbacks(it) }
        panel?.let { try { wm.removeView(it) } catch (t: Throwable) {} }
        bubble?.let { try { wm.removeView(it) } catch (t: Throwable) {} }
        panel = null
        bubble = null
    }
}
