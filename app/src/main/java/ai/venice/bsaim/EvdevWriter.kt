package ai.venice.bsaim

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

object EvdevWriter {

    private const val EV_SYN = 0
    private const val SYN_REPORT = 0
    private const val EV_KEY = 1
    private const val EV_ABS = 3
    private const val BTN_TOUCH = 330
    private const val ABS_MT_SLOT = 47
    private const val ABS_MT_TRACKING_ID = 57
    private const val ABS_MT_POSITION_X = 53
    private const val ABS_MT_POSITION_Y = 54
    private const val ABS_MT_PRESSURE = 58
    private const val SLOT_AIM = 1
    private const val SLOT_FIRE = 2

    private var sink: Process? = null
    private var out: OutputStream? = null
    private var watcher: Process? = null
    private var dev: String? = null
    private var xmax = 1079
    private var ymax = 2399
    private var sw = 1080
    private var sh = 2400
    private var tid = 1000

    @Volatile private var humanDown = false
    @Volatile var ok = false
        private set

    private val batch = ByteArray(24 * 16)

    fun start(width: Int, height: Int): Boolean {
        sw = width
        sh = height
        val d = findTouchscreen() ?: return false
        dev = d
        readRanges(d)
        return try {
            sink = ShizukuBridge.sh("exec dd of=$d bs=24 2>/dev/null")
            out = sink?.outputStream
            watcher = ShizukuBridge.sh("getevent -q $d 2>/dev/null")
            Thread {
                try {
                    watcher?.inputStream?.bufferedReader()?.forEachLine { line ->
                        if (line.contains("BTN_TOUCH")) humanDown = line.contains("DOWN")
                    }
                } catch (t: Throwable) {
                }
            }.start()
            Thread.sleep(200)
            ok = sink?.isAlive == true
            ok
        } catch (t: Throwable) {
            false
        }
    }

    private fun findTouchscreen(): String? {
        val txt = ShizukuBridge.text("getevent -p")
        var cur: String? = null
        for (line in txt.lineSequence()) {
            if (line.startsWith("add device")) {
                cur = line.substringAfter(": ").trim()
            } else if (cur != null && line.contains("ABS_MT_POSITION_X")) {
                return cur
            }
        }
        return null
    }

    private fun readRanges(d: String) {
        val txt = ShizukuBridge.text("getevent -p $d")
        var inX = false
        for (line in txt.lineSequence()) {
            val t = line.trim()
            if (t.contains("ABS_MT_POSITION_X")) {
                inX = true
                Regex("max (\\d+)").find(t)?.groupValues?.get(1)?.toIntOrNull()?.let { xmax = it }
            } else if (inX && t.contains("ABS_MT_POSITION_Y")) {
                Regex("max (\\d+)").find(t)?.groupValues?.get(1)?.toIntOrNull()?.let { ymax = it }
                inX = false
            }
        }
        if (xmax < 100) xmax = sw - 1
        if (ymax < 100) ymax = sh - 1
    }

    private fun sx(v: Int) = v.coerceIn(0, sw) * xmax / sw
    private fun sy(v: Int) = v.coerceIn(0, sh) * ymax / sh

    private fun put(pos: Int, type: Int, code: Int, value: Int) {
        val b = ByteBuffer.wrap(batch, pos, 24).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(0L)
        b.putLong(0L)
        b.putShort(type.toShort())
        b.putShort(code.toShort())
        b.putInt(value)
    }

    private fun flush(n: Int) {
        try {
            out?.write(batch, 0, n * 24)
        } catch (t: Throwable) {
            ok = false
        }
    }

    fun aimDown(x: Int, y: Int) {
        var i = 0
        if (!humanDown) { put(i * 24, EV_KEY, BTN_TOUCH, 1); i++ }
        put(i * 24, EV_ABS, ABS_MT_SLOT, SLOT_AIM); i++
        put(i * 24, EV_ABS, ABS_MT_TRACKING_ID, tid++); i++
        put(i * 24, EV_ABS, ABS_MT_POSITION_X, sx(x)); i++
        put(i * 24, EV_ABS, ABS_MT_POSITION_Y, sy(y)); i++
        put(i * 24, EV_ABS, ABS_MT_PRESSURE, 60); i++
        put(i * 24, EV_SYN, SYN_REPORT, 0); i++
        flush(i)
    }

    fun aimMove(x: Int, y: Int) {
        var i = 0
        put(i * 24, EV_ABS, ABS_MT_SLOT, SLOT_AIM); i++
        put(i * 24, EV_ABS, ABS_MT_POSITION_X, sx(x)); i++
        put(i * 24, EV_ABS, ABS_MT_POSITION_Y, sy(y)); i++
        put(i * 24, EV_SYN, SYN_REPORT, 0); i++
        flush(i)
    }

    fun aimUp() {
        var i = 0
        put(i * 24, EV_ABS, ABS_MT_SLOT, SLOT_AIM); i++
        put(i * 24, EV_ABS, ABS_MT_TRACKING_ID, -1); i++
        if (!humanDown) { put(i * 24, EV_KEY, BTN_TOUCH, 0); i++ }
        put(i * 24, EV_SYN, SYN_REPORT, 0); i++
        flush(i)
    }

    fun fireDown(x: Int, y: Int) {
        var i = 0
        put(i * 24, EV_ABS, ABS_MT_SLOT, SLOT_FIRE); i++
        put(i * 24, EV_ABS, ABS_MT_TRACKING_ID, tid++); i++
        put(i * 24, EV_ABS, ABS_MT_POSITION_X, sx(x)); i++
        put(i * 24, EV_ABS, ABS_MT_POSITION_Y, sy(y)); i++
        put(i * 24, EV_ABS, ABS_MT_PRESSURE, 60); i++
        put(i * 24, EV_SYN, SYN_REPORT, 0); i++
        flush(i)
    }

    fun fireUp() {
        var i = 0
        put(i * 24, EV_ABS, ABS_MT_SLOT, SLOT_FIRE); i++
        put(i * 24, EV_ABS, ABS_MT_TRACKING_ID, -1); i++
        put(i * 24, EV_SYN, SYN_REPORT, 0); i++
        flush(i)
    }

    fun stop() {
        try { aimUp() } catch (t: Throwable) {}
        try { fireUp() } catch (t: Throwable) {}
        try { out?.close() } catch (t: Throwable) {}
        try { sink?.destroy() } catch (t: Throwable) {}
        try { watcher?.destroy() } catch (t: Throwable) {}
        sink = null
        watcher = null
        out = null
        ok = false
    }
}
