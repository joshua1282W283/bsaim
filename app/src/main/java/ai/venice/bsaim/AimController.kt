package ai.venice.bsaim

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class AimController {

    var enabled = false

    private var locked = -1
    private var aiming = false
    private var firing = false
    private var curX = 0f
    private var curY = 0f
    private var anchorX = 0f
    private var anchorY = 0f
    private var lastEx = 0f
    private var lastEy = 0f
    private var idle = 0

    fun step(boxes: FloatArray?, w: Int, h: Int, sw: Int, sh: Int) {
        if (!enabled || !EvdevWriter.ok) {
            release()
            return
        }
        if (boxes == null || boxes.isEmpty()) {
            if (aiming && ++idle > 5) release()
            return
        }

        val cx = w / 2f
        val cy = h / 2f
        val count = boxes.size / 5

        var chosen = -1
        if (locked in 0 until count) {
            if (hypot(boxes[locked * 5] - cx, boxes[locked * 5 + 1] - cy) < Cfg.fov * 1.5f) {
                chosen = locked
            }
        }
        if (chosen < 0) {
            var best = Cfg.fov
            for (i in 0 until count) {
                val d = hypot(boxes[i * 5] - cx, boxes[i * 5 + 1] - cy)
                if (d < best) {
                    best = d
                    chosen = i
                }
            }
        }
        locked = chosen
        if (chosen < 0) {
            if (aiming && ++idle > 5) release()
            return
        }
        idle = 0

        val errX = boxes[chosen * 5] - cx
        val errY = boxes[chosen * 5 + 1] - cy
        val kx = sw / w.toFloat()
        val ky = sh / h.toFloat()

        if (!aiming) {
            anchorX = Cfg.ax * sw
            anchorY = Cfg.ay * sh
            curX = anchorX
            curY = anchorY
            EvdevWriter.aimDown(curX.toInt(), curY.toInt())
            aiming = true
            lastEx = errX
            lastEy = errY
            return
        }

        var dx = (errX * Cfg.smooth + (errX - lastEx) * Cfg.lead) * kx
        var dy = (errY * Cfg.smooth + (errY - lastEy) * Cfg.lead) * ky
        lastEx = errX
        lastEy = errY

        dx += (Random.nextFloat() - 0.5f) * 0.7f
        dy += (Random.nextFloat() - 0.5f) * 0.7f

        val mag = hypot(dx, dy)
        if (mag > Cfg.maxStep) {
            dx = dx / mag * Cfg.maxStep
            dy = dy / mag * Cfg.maxStep
        }

        val fireX = (Cfg.fx * sw).toInt().coerceIn(0, sw - 1)
        val fireY = (Cfg.fy * sh).toInt().coerceIn(0, sh - 1)
        val onTarget = hypot(errX * kx, errY * ky) < 14f

        if (abs(dx) < 0.35f && abs(dy) < 0.35f) {
            if (Cfg.trigger) setFire(onTarget, fireX, fireY)
            return
        }

        curX += dx
        curY += dy
        if (curX < 40f || curX > sw - 40f || curY < 80f || curY > sh - 80f) {
            curX = anchorX
            curY = anchorY
            EvdevWriter.aimUp()
            EvdevWriter.aimDown(curX.toInt(), curY.toInt())
        } else {
            EvdevWriter.aimMove(curX.toInt(), curY.toInt())
        }

        if (Cfg.trigger) setFire(onTarget, fireX, fireY)
    }

    private fun setFire(on: Boolean, x: Int, y: Int) {
        if (on == firing) return
        firing = on
        if (on) EvdevWriter.fireDown(x, y) else EvdevWriter.fireUp()
    }

    fun release() {
        if (aiming) {
            EvdevWriter.aimUp()
            aiming = false
        }
        if (firing) {
            EvdevWriter.fireUp()
            firing = false
        }
        locked = -1
    }
}
