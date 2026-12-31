package ai.venice.bsaim

import android.content.Context
import android.content.SharedPreferences

object Cfg {
    private lateinit var p: SharedPreferences

    var ax = 0.74f
    var ay = 0.58f
    var fx = 0.88f
    var fy = 0.80f
    var fov = 70f
    var smooth = 0.34f
    var lead = 0.18f
    var maxStep = 90f
    var trigger = false
    var esp = true
    var aim = false
    var bx = 60
    var by = 900
    var px = 60
    var py = 500

    fun load(c: Context) {
        p = c.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        ax = p.getFloat("ax", ax)
        ay = p.getFloat("ay", ay)
        fx = p.getFloat("fx", fx)
        fy = p.getFloat("fy", fy)
        fov = p.getFloat("fov", fov)
        smooth = p.getFloat("smooth", smooth)
        lead = p.getFloat("lead", lead)
        maxStep = p.getFloat("ms", maxStep)
        trigger = p.getBoolean("trg", trigger)
        esp = p.getBoolean("esp", esp)
        aim = p.getBoolean("aim", aim)
        bx = p.getInt("bx", bx)
        by = p.getInt("by", by)
        px = p.getInt("px", px)
        py = p.getInt("py", py)
    }

    fun save() {
        if (!::p.isInitialized) return
        p.edit()
            .putFloat("ax", ax).putFloat("ay", ay)
            .putFloat("fx", fx).putFloat("fy", fy)
            .putFloat("fov", fov).putFloat("smooth", smooth)
            .putFloat("lead", lead).putFloat("ms", maxStep)
            .putBoolean("trg", trigger)
            .putBoolean("esp", esp).putBoolean("aim", aim)
            .putInt("bx", bx).putInt("by", by)
            .putInt("px", px).putInt("py", py)
            .apply()
    }
}
