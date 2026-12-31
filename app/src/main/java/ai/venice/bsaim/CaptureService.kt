package ai.venice.bsaim

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import android.view.WindowManager
import org.opencv.android.OpenCVLoader
import org.opencv.core.CvType
import org.opencv.core.Mat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class CaptureService : Service() {

    companion object {
        var W = 400
        var H = 900
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        @Volatile var boxes: FloatArray = FloatArray(0)
        var aim: AimController? = null
    }

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var overlay: OverlayView? = null
    private var bubble: BubblePanel? = null
    private var calibrator: CalibratorView? = null

    private val worker = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    private lateinit var buf: ByteArray

    @Volatile private var espOn = true
    @Volatile private var aimOn = false
    @Volatile private var calibrating = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification())
        Cfg.load(this)
        OpenCVLoader.initLocal()

        val dm = resources.displayMetrics
        val sw = dm.widthPixels
        val sh = dm.heightPixels
        W = 400
        H = (400.0 * sh / sw).toInt() and 0xFFFE
        buf = ByteArray(W * 4)
        NativeDetector.init(W, H)

        espOn = Cfg.esp
        aimOn = Cfg.aim

        overlay = OverlayView(this).also { it.show() }

        val ctl = AimController()
        aim = ctl

        bubble = BubblePanel(this).also { b ->
            b.onEsp = { v -> espOn = v; overlay?.visible = v }
            b.onAim = { v -> aimOn = v; if (!v) ctl.release() }
            b.onCalibrate = { openCalibration() }
            b.onStop = { stopSelf() }
            b.onBounds = { r -> pushUiRect(r) }
            b.show()
        }

        Thread {
            if (ShizukuBridge.ready()) EvdevWriter.start(sw, sh)
        }.start()

        val mgr = getSystemService(MediaProjectionManager::class.java)
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        if (data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        projection = mgr.getMediaProjection(code, data).also {
            it.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }, null)
        }

        reader = ImageReader.newInstance(W, H, PixelFormat.RGBA_8888, 3).also { r ->
            r.setOnImageAvailableListener({ ir ->
                if (busy.get()) {
                    ir.acquireLatestImage()?.close()
                    return@setOnImageAvailableListener
                }
                val img = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                busy.set(true)
                val mat = toMat(img)
                img.close()
                worker.execute {
                    try {
                        if (!calibrating && (espOn || aimOn)) {
                            val found = NativeDetector.run(mat)
                            boxes = if (espOn) (found ?: FloatArray(0)) else FloatArray(0)
                            ctl.enabled = aimOn && !calibrating
                            ctl.step(found, W, H, sw, sh)
                        } else if (!espOn) {
                            boxes = FloatArray(0)
                            ctl.release()
                        }
                    } catch (t: Throwable) {
                    } finally {
                        mat.release()
                        busy.set(false)
                    }
                }
            }, null)
        }

        display = projection!!.createVirtualDisplay(
            "bsaim", W, H, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader!!.surface, null, null)

        return START_STICKY
    }

    private fun openCalibration() {
        if (calibrator != null) return
        calibrating = true
        aim?.release()
        val v = CalibratorView(this)
        v.onDone = { closeCalibration() }
        calibrator = v
        getSystemService(WindowManager::class.java).addView(v,
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT))
    }

    private fun closeCalibration() {
        try {
            getSystemService(WindowManager::class.java).removeView(calibrator)
        } catch (t: Throwable) {
        }
        calibrator = null
        calibrating = false
        aim?.release()
    }

    private fun pushUiRect(r: Rect?) {
        if (r == null) {
            NativeDetector.clearUiRect()
            return
        }
        val dm = resources.displayMetrics
        val x = (r.left * W / dm.widthPixels.toFloat()).toInt()
        val y = (r.top * H / dm.heightPixels.toFloat()).toInt()
        val w = (r.width() * W / dm.widthPixels.toFloat()).toInt()
        val h = (r.height() * H / dm.heightPixels.toFloat()).toInt()
        NativeDetector.setUiRect(x, y, w, h)
    }

    private fun toMat(img: android.media.Image): Mat {
        val plane = img.planes[0]
        val mat = Mat(H, W, CvType.CV_8UC4)
        for (y in 0 until H) {
            plane.buffer.position(y * plane.rowStride)
            plane.buffer.get(buf, 0, W * 4)
            mat.put(y, 0, buf)
        }
        return mat
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(
                NotificationChannel("cap", "BS Aim", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "cap")
            .setContentTitle("BS Aim activo")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        aim?.release()
        aim = null
        try { display?.release() } catch (t: Throwable) {}
        try { reader?.close() } catch (t: Throwable) {}
        try { projection?.stop() } catch (t: Throwable) {}
        bubble?.hide()
        overlay?.hide()
        EvdevWriter.stop()
        worker.shutdown()
        super.onDestroy()
    }
}
