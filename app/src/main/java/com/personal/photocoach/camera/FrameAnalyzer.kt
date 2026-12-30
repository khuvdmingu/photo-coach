package com.personal.photocoach.camera

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

/**
 * 프레임 밝기 요약. 값은 모두 0..1.
 * 위치(위, 가운데, 가장자리)는 화면에 보이는 방향 기준이다 (센서 방향을 돌려서 계산).
 */
data class FrameStats(
    /** 전체 평균 밝기 */
    val mean: Float,
    /** 하얗게 날아간 점 비율 */
    val clipHigh: Float,
    /** 까맣게 뭉개진 점 비율 */
    val clipLow: Float,
    /** 화면 위 1/3 평균 (하늘) */
    val topMean: Float,
    /** 화면 위 1/3 에서 날아간 점 비율 */
    val topClip: Float,
    /** 가운데 영역 평균 (피사체가 있을 곳) */
    val centerMean: Float,
    /** 가장자리 평균 (역광 판단) */
    val edgeMean: Float,
    /** 밝기 그래프: 왼쪽이 어두운 곳, 오른쪽이 밝은 곳. 높이 0..1 ([barsOf]) */
    val bars: List<Float> = emptyList(),
    /** 화면 위 1/3 의 색 진하기 (0 이 회색) */
    val topSat: Float = 0f,
    /** 화면 위 1/3 이 얼마나 파란가 (+면 파랑, -면 노랑) */
    val topBlue: Float = 0f,
    /** 밝기가 퍼진 폭: 어두운 5% 와 밝은 5% 사이 (0..1). 안개 낀 날은 좁다 */
    val spread: Float = 1f,
) {
    /** 하얗게 또는 까맣게 뭉개진 곳이 눈에 띄게 있는가 (그래프 끝 색과 글) */
    val whiteOut get() = clipHigh > END_LIMIT
    val blackOut get() = clipLow > END_LIMIT

    companion object {
        const val BARS = 32
        const val END_LIMIT = 0.03f
    }
}

/** 밝기별 점 개수에서 어두운 5% 와 밝은 5% 사이 폭 */
internal fun spreadOf(counts: IntArray): Float {
    val n = counts.sum()
    if (n == 0) return 1f
    var acc = 0
    var lo = 0
    var hi = counts.size - 1
    for (i in counts.indices) { acc += counts[i]; if (acc >= n * 0.05f) { lo = i; break } }
    acc = 0
    for (i in counts.indices.reversed()) { acc += counts[i]; if (acc >= n * 0.05f) { hi = i; break } }
    return ((hi - lo + 1).toFloat() / counts.size).coerceIn(0f, 1f)
}

/**
 * 밝기별 점 개수를 그래프 높이로 바꾼다. 가장 높은 막대가 1.
 * 양쪽 끝은 하늘이나 밤 배경에서 혼자 치솟아 나머지를 납작하게 누르므로, 기준에서 빼고 1 에서 자른다.
 */
internal fun barsOf(counts: IntArray): List<Float> {
    if (counts.size < 3 || counts.all { it == 0 }) return List(counts.size) { 0f }
    val inner = counts.copyOfRange(1, counts.size - 1).max()
    val top = if (inner > 0) inner else counts.max()
    return counts.map { (it.toFloat() / top).coerceAtMost(1f) }
}

/**
 * 밝기(Y) 판만 4칸마다 하나씩 훑어 요약한다. 분석 그림은 보통 640x480 이라 한 번에 약 2만 점.
 * 너무 자주 돌 필요는 없어서 1초에 약 6번만 계산한다.
 */
class FrameAnalyzer(private val onStats: (FrameStats) -> Unit) : ImageAnalysis.Analyzer {
    private var lastMs = 0L

    override fun analyze(image: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastMs < 160) {
            image.close()
            return
        }
        lastMs = now
        try {
            onStats(summarize(image))
        } catch (_: IndexOutOfBoundsException) {
            // 기기마다 프레임 버퍼 끝이 조금씩 다르다. 한 장 못 잰 것으로 앱이 꺼지지 않게 넘긴다
        } finally {
            image.close()
        }
    }

    private fun summarize(image: ImageProxy): FrameStats {
        val plane = image.planes[0]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixStride = plane.pixelStride
        // 화면 비율(ViewPort)로 잘린 곳만 본다. 1:1, 9:16 에서 안 보이는 위아래가 하늘, 역광 판정에 끼지 않게
        val crop = image.cropRect.takeIf {
            !it.isEmpty && it.left >= 0 && it.top >= 0 && it.right <= image.width && it.bottom <= image.height
        } ?: android.graphics.Rect(0, 0, image.width, image.height)
        val x0 = crop.left
        val y0 = crop.top
        val w = crop.width()
        val h = crop.height()
        val rot = image.imageInfo.rotationDegrees
        // 돌린 뒤(화면에 보이는) 크기
        val dispH = if (rot == 90 || rot == 270) w else h
        val dispW = if (rot == 90 || rot == 270) h else w

        var sum = 0L
        var n = 0
        var high = 0
        var low = 0
        var topSum = 0L
        var topN = 0
        var topHigh = 0
        var cenSum = 0L
        var cenN = 0
        var edgeSum = 0L
        var edgeN = 0
        val counts = IntArray(FrameStats.BARS)
        // 하늘 색: 위 1/3 에서 U(파랑 쪽), V(빨강 쪽) 판을 같이 읽는다
        val uPlane = image.planes.getOrNull(1)
        val vPlane = image.planes.getOrNull(2)
        var satSum = 0f
        var blueSum = 0f
        var colN = 0

        val step = 4
        var y = 0
        while (y < h) {
            var x = 0
            val sy = y0 + y
            val row = sy * rowStride
            while (x < w) {
                val sx = x0 + x
                val v = buf.get(row + sx * pixStride).toInt() and 0xFF
                sum += v
                n++
                counts[v * FrameStats.BARS / 256]++
                if (v >= 245) high++
                if (v <= 10) low++

                // 센서 좌표 → 화면 좌표
                val u: Int
                val t: Int
                when (rot) {
                    90 -> { u = h - 1 - y; t = x }
                    180 -> { u = w - 1 - x; t = h - 1 - y }
                    270 -> { u = y; t = w - 1 - x }
                    else -> { u = x; t = y }
                }
                val fx = u.toFloat() / dispW
                val fy = t.toFloat() / dispH
                if (fy < 1f / 3f) {
                    topSum += v
                    topN++
                    if (v >= 245) topHigh++
                    if (uPlane != null && vPlane != null) {
                        val cu = (uPlane.buffer.get((sy / 2) * uPlane.rowStride + (sx / 2) * uPlane.pixelStride).toInt() and 0xFF) - 128
                        val cv = (vPlane.buffer.get((sy / 2) * vPlane.rowStride + (sx / 2) * vPlane.pixelStride).toInt() and 0xFF) - 128
                        satSum += kotlin.math.sqrt((cu * cu + cv * cv).toFloat()) / 128f
                        blueSum += (cu - cv) / 256f
                        colN++
                    }
                }
                if (fx in 0.3f..0.7f && fy in 0.3f..0.7f) {
                    cenSum += v
                    cenN++
                } else if (fx < 0.15f || fx > 0.85f || fy < 0.15f || fy > 0.85f) {
                    edgeSum += v
                    edgeN++
                }
                x += step
            }
            y += step
        }

        fun avg(s: Long, c: Int) = if (c == 0) 0f else s.toFloat() / c / 255f
        return FrameStats(
            mean = avg(sum, n),
            clipHigh = if (n == 0) 0f else high.toFloat() / n,
            clipLow = if (n == 0) 0f else low.toFloat() / n,
            topMean = avg(topSum, topN),
            topClip = if (topN == 0) 0f else topHigh.toFloat() / topN,
            centerMean = avg(cenSum, cenN),
            edgeMean = avg(edgeSum, edgeN),
            bars = barsOf(counts),
            topSat = if (colN == 0) 0f else satSum / colN,
            topBlue = if (colN == 0) 0f else blueSum / colN,
            spread = spreadOf(counts),
        )
    }
}

/**
 * 확장 모드(야간, 인물 등)가 프레임 분석을 같이 못 붙일 때 쓰는 대신 길.
 * 화면에 보이는 미리보기 그림을 작게 줄여 같은 요약을 낸다. 방향은 이미 화면 기준이다.
 */
/** 세로 미리보기를 시계 방향으로 돌렸을 때 실제 위쪽 1/3에 해당하는지 판정한다. */
internal fun inTopThird(x: Int, y: Int, w: Int, h: Int, clockwise: Int): Boolean = when (clockwise) {
    90 -> 3 * x < w
    180 -> 3 * (h - 1 - y) < h
    270 -> 3 * (w - 1 - x) < w
    else -> 3 * y < h
}

fun statsFromBitmap(src: android.graphics.Bitmap, clockwise: Int): FrameStats {
    val small = android.graphics.Bitmap.createScaledBitmap(src, 72, 96, true)
    val w = small.width
    val h = small.height
    val px = IntArray(w * h)
    small.getPixels(px, 0, w, 0, 0, w, h)
    if (small !== src) small.recycle()

    var sum = 0L
    var high = 0
    var low = 0
    var topSum = 0L
    var topN = 0
    var topHigh = 0
    var cenSum = 0L
    var cenN = 0
    var edgeSum = 0L
    var edgeN = 0
    val counts = IntArray(FrameStats.BARS)
    var satSum = 0f
    var blueSum = 0f
    for (y in 0 until h) {
        for (x in 0 until w) {
            val c = px[y * w + x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val v = (r * 77 + g * 150 + b * 29) shr 8
            sum += v
            counts[v * FrameStats.BARS / 256]++
            if (v >= 245) high++
            if (v <= 10) low++
            val fx = x.toFloat() / w
            val fy = y.toFloat() / h
            if (inTopThird(x, y, w, h, clockwise)) {
                topSum += v
                topN++
                if (v >= 245) topHigh++
                val cu = (-43 * r - 85 * g + 128 * b) shr 8
                val cv = (128 * r - 107 * g - 21 * b) shr 8
                satSum += kotlin.math.sqrt((cu * cu + cv * cv).toFloat()) / 128f
                blueSum += (cu - cv) / 256f
            }
            if (fx in 0.3f..0.7f && fy in 0.3f..0.7f) {
                cenSum += v
                cenN++
            } else if (fx < 0.15f || fx > 0.85f || fy < 0.15f || fy > 0.85f) {
                edgeSum += v
                edgeN++
            }
        }
    }
    val n = w * h
    fun avg(s: Long, c: Int) = if (c == 0) 0f else s.toFloat() / c / 255f
    return FrameStats(
        mean = avg(sum, n),
        clipHigh = high.toFloat() / n,
        clipLow = low.toFloat() / n,
        topMean = avg(topSum, topN),
        topClip = if (topN == 0) 0f else topHigh.toFloat() / topN,
        centerMean = avg(cenSum, cenN),
        edgeMean = avg(edgeSum, edgeN),
        bars = barsOf(counts),
        topSat = if (topN == 0) 0f else satSum / topN,
        topBlue = if (topN == 0) 0f else blueSum / topN,
        spread = spreadOf(counts),
    )
}
