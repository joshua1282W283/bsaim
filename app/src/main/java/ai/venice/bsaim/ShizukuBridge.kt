package ai.venice.bsaim

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess

object ShizukuBridge {

    fun ready(): Boolean = try {
        Shizuku.pingBinder() &&
            !Shizuku.isPreV11() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (t: Throwable) {
        false
    }

    fun request(cb: (Boolean) -> Unit) {
        val l = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                try {
                    Shizuku.removeRequestPermissionResultListener(this)
                } catch (t: Throwable) {
                }
                cb(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        try {
            Shizuku.addRequestPermissionResultListener(l)
            Shizuku.requestPermission(0)
        } catch (t: Throwable) {
            cb(false)
        }
    }

    fun sh(cmd: String): Process =
        ShizukuRemoteProcess.newInstance(arrayOf("sh", "-c", cmd), null, null)

    fun text(cmd: String): String = try {
        val p = sh(cmd)
        val s = p.inputStream.bufferedReader().readText()
        p.waitFor()
        s
    } catch (t: Throwable) {
        ""
    }
}
