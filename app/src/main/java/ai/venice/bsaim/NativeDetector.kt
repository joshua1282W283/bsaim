package ai.venice.bsaim

import org.opencv.core.Mat

object NativeDetector {
    init { System.loadLibrary("detector") }
    const val MAX = 24
    external fun init(w: Int, h: Int)
    external fun setUiRect(x: Int, y: Int, w: Int, h: Int)
    external fun clearUiRect()
    external fun detect(matAddr: Long, out: FloatArray): Int

    private val out = FloatArray(MAX * 5)

    fun run(m: Mat): FloatArray? {
        val n = detect(m.nativeObj, out)
        return if (n > 0) out.copyOf(n * 5) else null
    }
}
