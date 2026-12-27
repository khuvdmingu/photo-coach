package com.personal.photocoach.color

import com.personal.photocoach.ios.BitmapShader
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.SamplingMode
import platform.Foundation.NSLock

/** 색 표를 셰이더가 읽을 그림으로. 같은 값이면 다시 만들지 않는다. 저장은 뒤에서 돌아 잠금이 있어야 한다 */
object LutShader {
    private var last: Pair<Grade, BitmapShader>? = null
    private val lock = NSLock()

    fun of(g: Grade): BitmapShader {
        lock.lock()
        try {
            last?.let { (k, s) -> if (k == g) return s }
            val n = LutBaker.N
            val px = LutBaker.pixels(g)
            val bytes = ByteArray(px.size * 4)
            for (i in px.indices) {
                val c = px[i]
                bytes[i * 4] = c.toByte()
                bytes[i * 4 + 1] = (c shr 8).toByte()
                bytes[i * 4 + 2] = (c shr 16).toByte()
                bytes[i * 4 + 3] = -1
            }
            val image = Image.makeRaster(ImageInfo(n * n, n, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), bytes, n * n * 4)
            return BitmapShader(image.makeShader(sampling = SamplingMode.LINEAR)).also { last = g to it }
        } finally {
            lock.unlock()
        }
    }
}
