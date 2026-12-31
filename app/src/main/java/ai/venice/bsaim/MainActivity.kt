package ai.venice.bsaim

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var status: TextView

    private val capture = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            startForegroundService(Intent(this, CaptureService::class.java)
                .putExtra(CaptureService.EXTRA_CODE, 1)
                .putExtra(CaptureService.EXTRA_DATA, result.data))
            status.text = "Listo. Cierra esta pantalla y usa la burbuja ◉"
        } else {
            status.text = "Captura cancelada."
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        Cfg.load(this)
        setContentView(R.layout.activity_main)
        status = findViewById(R.id.status)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        findViewById<Button>(R.id.overlay).setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")))
        }

        findViewById<Button>(R.id.shizuku).setOnClickListener {
            if (ShizukuBridge.ready()) {
                status.text = "Shizuku ya concedido."
            } else {
                ShizukuBridge.request { ok ->
                    runOnUiThread {
                        status.text = if (ok) "Shizuku concedido." else "Shizuku denegado."
                    }
                }
            }
        }

        findViewById<Button>(R.id.start).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                status.text = "Falta el permiso de overlay."
                return@setOnClickListener
            }
            val mgr = getSystemService(MediaProjectionManager::class.java)
            capture.launch(mgr.createScreenCaptureIntent())
        }

        findViewById<Button>(R.id.stop).setOnClickListener {
            stopService(Intent(this, CaptureService::class.java))
            status.text = "Detenido."
        }
    }
}
