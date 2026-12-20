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
    /** 화면 위 1/3 평균 (세로로 들었을 때 하늘) */
    val topMean: Float,
    /** 화면 위 1/3 에서 날아간 점 비율 */
    val topClip: Float,
    /** 가운데 영역 평균 (피사체가 있을 곳) */
    val centerMean: Float,
    /** 가장자리 평균 (역광 판단) */
    val edgeMean: Float,
    /**
     * 세로 화면 기준 오른쪽, 아래, 왼쪽 1/3 의 평균과 날아간 비율.
     * 폰을 가로로 들면 하늘이 세로 화면의 옆에 있어서 든 방향에 맞는 쪽을 본다 ([sky]).
     */
    val rightMean: Float = 0f,
    val rightClip: Float = 0f,
    val bottomMean: Float = 0f,
    val bottomClip: Float = 0f,
    val leftMean: Float = 0f,
    val leftClip: Float = 0f,
) {
    /**
     * 사람 눈 기준 위 1/3 (하늘)의 평균과 날아간 비율.
     * [holdDeg] 는 MotionState.holdDeg (90 = 오른쪽 옆이 아래 → 하늘은 세로 화면의 왼쪽).
     */
    fun sky(holdDeg: Int): Pair<Float, Float> = when (holdDeg) {
        90 -> leftMean to leftClip
        270 -> rightMean to rightClip
        180 -> bottomMean to bottomClip
        else -> topMean to topClip
    }
}

/** 위, 오른쪽, 아래, 왼쪽 1/3 칸 모으기 (세로 화면 좌표 0..1) */
private class Thirds {
    private val sum = LongArray(4)
    private val n = IntArray(4)
    private val high = IntArray(4)

    fun add(v: Int, fx: Float, fy: Float) {
        if (fy < 1f / 3f) put(0, v)
        if (fx > 2f / 3f) put(1, v)
        if (fy > 2f / 3f) put(2, v)
        if (fx < 1f / 3f) put(3, v)
    }

    private fun put(k: Int, v: Int) {
        sum[k] += v
        n[k]++
        if (v >= 245) high[k]++
    }

    fun mean(k: Int): Float = if (n[k] == 0) 0f else sum[k].toFloat() / n[k] / 255f
    fun clip(k: Int): Float = if (n[k] == 0) 0f else high[k].toFloat() / n[k]
}

/**
 * 밝기(Y) 판만 4칸마다 하나씩 훑어 요약한다. 분석 판 기본 크기(640x480)에서 한 번에 약 2만 점.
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
        } finally {
            image.close()
        }
    }

    private fun summarize(image: ImageProxy): FrameStats {
        val plane = image.planes[0]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixStride = plane.pixelStride
        val w = image.width
        val h = image.height
        val rot = image.imageInfo.rotationDegrees
        // 돌린 뒤(화면에 보이는) 크기
        val dispH = if (rot == 90 || rot == 270) w else h
        val dispW = if (rot == 90 || rot == 270) h else w

        var sum = 0L
        var n = 0
        var high = 0
        var low = 0
        var cenSum = 0L
        var cenN = 0
        var edgeSum = 0L
        var edgeN = 0
        val thirds = Thirds()

        val step = 4
        var y = 0
        while (y < h) {
            var x = 0
            val row = y * rowStride
            while (x < w) {
                val v = buf.get(row + x * pixStride).toInt() and 0xFF
                sum += v
                n++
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
                thirds.add(v, fx, fy)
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
            topMean = thirds.mean(0),
            topClip = thirds.clip(0),
            centerMean = avg(cenSum, cenN),
            edgeMean = avg(edgeSum, edgeN),
            rightMean = thirds.mean(1),
            rightClip = thirds.clip(1),
            bottomMean = thirds.mean(2),
            bottomClip = thirds.clip(2),
            leftMean = thirds.mean(3),
            leftClip = thirds.clip(3),
        )
    }
}

/**
 * 확장 모드(야간, 인물 등)가 프레임 분석을 같이 못 붙일 때 쓰는 대신 길.
 * 화면에 보이는 미리보기 그림을 작게 줄여 같은 요약을 낸다. 방향은 이미 화면 기준이다.
 */
fun statsFromBitmap(src: android.graphics.Bitmap): FrameStats {
    val small = android.graphics.Bitmap.createScaledBitmap(src, 72, 96, true)
    val w = small.width
    val h = small.height
    val px = IntArray(w * h)
    small.getPixels(px, 0, w, 0, 0, w, h)
    if (small !== src) small.recycle()

    var sum = 0L
    var high = 0
    var low = 0
    var cenSum = 0L
    var cenN = 0
    var edgeSum = 0L
    var edgeN = 0
    val thirds = Thirds()
    for (y in 0 until h) {
        for (x in 0 until w) {
            val c = px[y * w + x]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val v = (r * 77 + g * 150 + b * 29) shr 8
            sum += v
            if (v >= 245) high++
            if (v <= 10) low++
            val fx = x.toFloat() / w
            val fy = y.toFloat() / h
            thirds.add(v, fx, fy)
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
        topMean = thirds.mean(0),
        topClip = thirds.clip(0),
        centerMean = avg(cenSum, cenN),
        edgeMean = avg(edgeSum, edgeN),
        rightMean = thirds.mean(1),
        rightClip = thirds.clip(1),
        bottomMean = thirds.mean(2),
        bottomClip = thirds.clip(2),
        leftMean = thirds.mean(3),
        leftClip = thirds.clip(3),
    )
}
