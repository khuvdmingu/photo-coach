package com.personal.photocoach.iphone

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.get
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.reinterpret
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.DirectContext
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Pixmap
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import platform.Metal.MTLCreateSystemDefaultDevice
import platform.posix.calloc
import platform.posix.free
import platform.posix.memcpy
import kotlin.concurrent.Volatile

private fun bgra(w: Int, h: Int) = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)

/** 그림을 [w] x [h] 칸에 꽉 차게(넘친 곳은 잘리게) 놓는 셰이더 */
internal fun cover(image: Image, w: Float, h: Float, sampling: SamplingMode = SamplingMode.LINEAR): Shader {
    val s = maxOf(w / image.width, h / image.height)
    val place = Matrix33(s, 0f, (w - image.width * s) / 2, 0f, s, (h - image.height * s) / 2, 0f, 0f, 1f)
    return image.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, sampling, place)
}

/** 화면에서 누른 곳을 프레임 안 자리(0..1)로. [cover] 와 같은 셈 */
internal fun spotInFrame(x: Float, y: Float, w: Float, h: Float, frameW: Int, frameH: Int): Pair<Float, Float> {
    val s = maxOf(w / frameW, h / frameH)
    val px = (x - (w - frameW * s) / 2) / (frameW * s)
    val py = (y - (h - frameH * s) / 2) / (frameH * s)
    return px.coerceIn(0f, 1f) to py.coerceIn(0f, 1f)
}

/**
 * 카메라가 준 프레임을 옮겨 담는 자리. 네 칸을 돌려 쓴다.
 * 화면은 다른 스레드가 조금 늦게 그리므로, 방금 보여 준 칸은 몇 프레임 동안 덮어쓰지 않는다.
 */
internal class FrameRing {
    private val slots = arrayOfNulls<CPointer<ByteVar>>(4)
    private var size = 0
    private var at = 0

    fun copy(base: COpaquePointer, w: Int, h: Int, rowBytes: Int): Image {
        val need = rowBytes * h
        if (need > size) {
            // 커질 때만 새로 잡는다. 앞 칸은 아직 그리는 중일 수 있어 놓지 않는다 (시작할 때 한두 번뿐)
            for (i in slots.indices) slots[i] = nativeHeap.allocArray<ByteVar>(need)
            size = need
        }
        at = (at + 1) % slots.size
        val slot = slots[at]!!
        memcpy(slot, base, need.toULong())
        val map = Pixmap.make(bgra(w, h), slot.rawValue, rowBytes)
        return try { Image.makeFromPixmap(map) } finally { map.close() }
    }
}

/**
 * 화면에 보이는 부분([aspect] = 가로 / 세로)만 [w] x [h] 점으로 뽑는다 (밝기 요약용).
 * 한 점은 그 칸 안의 네 곳을 더해 평균 낸다.
 */
internal fun sample(base: COpaquePointer, fw: Int, fh: Int, rowBytes: Int, aspect: Float, w: Int, h: Int): IntArray {
    val px = base.reinterpret<ByteVar>()
    val seenW = if (fw.toFloat() / fh > aspect) fh * aspect else fw.toFloat()
    val seenH = if (fw.toFloat() / fh > aspect) fh.toFloat() else fw / aspect
    val x0 = (fw - seenW) / 2
    val y0 = (fh - seenH) / 2
    val out = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        var r = 0
        var g = 0
        var b = 0
        for (k in 0 until 4) {
            val sx = (x0 + (x + 0.25f + 0.5f * (k and 1)) / w * seenW).toInt().coerceIn(0, fw - 1)
            val sy = (y0 + (y + 0.25f + 0.5f * (k shr 1)) / h * seenH).toInt().coerceIn(0, fh - 1)
            val o = sy.toLong() * rowBytes + sx * 4L
            b += px[o].toInt() and 0xFF
            g += px[o + 1].toInt() and 0xFF
            r += px[o + 2].toInt() and 0xFF
        }
        out[y * w + x] = (0xFF shl 24) or (r / 4 shl 16) or (g / 4 shl 8) or (b / 4)
    }
    return out
}

/** 저장할 사진 [base](BGRA, 위에서 아래로)에 색감을 입혀 그 자리에 되돌려 쓴다. 미리보기와 같은 셰이더다 */
internal fun paintPhoto(p: LookParams, base: COpaquePointer, w: Int, h: Int, rowBytes: Int): Boolean = autoreleasepool {
    // 뒤로 간 앱의 그래픽 일은 iOS 가 받지 않는다. 그때는 처음부터 CPU 로 한다
    !Stage.away && onGpu(p, base, w, h, rowBytes) || draw(Surface.makeRaster(bgra(w, h)), p, base, base, w, h, rowBytes)
}

/** 앱이 화면에 없나 */
internal object Stage {
    @Volatile var away = false
}

private fun onGpu(p: LookParams, base: COpaquePointer, w: Int, h: Int, rowBytes: Int): Boolean {
    val device = MTLCreateSystemDefaultDevice() ?: return false
    val queue = device.newCommandQueue() ?: return false
    val context = DirectContext.makeMetal(device.objcPtr(), queue.objcPtr())
    return try {
        val surface = runCatching { Surface.makeRenderTarget(context, false, bgra(w, h)) }.getOrNull() ?: return false
        // 그래픽 일이 거절되어도 읽기는 성공이라고 할 수 있다. 사진에 바로 덮지 않고 따로 받아, 제대로 그려졌을 때만 옮긴다
        val size = rowBytes.toULong() * h.toULong()
        val sheet = calloc(1u, size) ?: return false
        try {
            if (!draw(surface, p, base, sheet, w, h, rowBytes) || !painted(sheet, w, h, rowBytes)) return false
            memcpy(base, sheet, size)
            true
        } finally {
            free(sheet)
        }
    } finally {
        context.close()
    }
}

/** 그려진 그림인가. 불투명하게 그렸으니 어디를 봐도 알파가 가득하다. 거절된 일은 0 으로 남는다 */
private fun painted(sheet: COpaquePointer, w: Int, h: Int, rowBytes: Int): Boolean {
    val px = sheet.reinterpret<ByteVar>()
    for (y in 0..8) for (x in 0..8) {
        val at = (h - 1) * y / 8 * rowBytes.toLong() + (w - 1) * x / 8 * 4L + 3
        if (px[at].toInt() and 0xFF != 0xFF) return false
    }
    return true
}

/** [base] 의 사진에 색을 입혀 [out] 에 적는다. 둘은 같아도 된다 */
private fun draw(surface: Surface, p: LookParams, base: COpaquePointer, out: COpaquePointer, w: Int, h: Int, rowBytes: Int): Boolean {
    val map = Pixmap.make(bgra(w, h), base.rawValue, rowBytes)
    val done = Pixmap.make(bgra(w, h), out.rawValue, rowBytes)
    val image = Image.makeFromPixmap(map)
    val content = cover(image, w.toFloat(), h.toFloat(), SamplingMode.DEFAULT)
    val shader = LookShader.forSaving(p, w.toFloat(), h.toFloat()).over(content)
    val paint = Paint()
    return try {
        paint.shader = shader
        surface.canvas.drawPaint(paint)
        surface.flushAndSubmit(true)
        surface.readPixels(done, 0, 0)
    } finally {
        paint.close()
        shader.close()
        content.close()
        image.close()
        surface.close()
        map.close()
        done.close()
    }
}

/** 색감 목록에 쓸 작은 정사각 그림. 프레임 자리는 곧 덮어쓰니 따로 떠 둔다 */
internal fun thumbSource(frame: Image, side: Int = 160): Image = square(side) {
    cover(frame, side.toFloat(), side.toFloat(), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR))
}

internal fun thumb(source: Image, p: LookParams): ImageBitmap {
    val side = source.width
    val done = square(side) {
        val content = cover(source, side.toFloat(), side.toFloat())
        try { LookShader.forSaving(p, side.toFloat(), side.toFloat()).over(content) } finally { content.close() }
    }
    return try { done.toComposeImageBitmap() } finally { done.close() }
}

private fun square(side: Int, shaderOf: () -> Shader): Image {
    val surface = Surface.makeRaster(bgra(side, side))
    val paint = Paint()
    val shader = shaderOf()
    return try {
        paint.shader = shader
        surface.canvas.drawPaint(paint)
        surface.makeImageSnapshot()
    } finally {
        paint.close()
        shader.close()
        surface.close()
    }
}
