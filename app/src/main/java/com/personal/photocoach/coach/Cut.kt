package com.personal.photocoach.coach

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/** 사진에서 남길 네모. 픽셀 단위이고 가운데와 반쪽 크기로 적는다. 사진을 돌린 만큼 네모가 사진 위에서 거꾸로 기울어 있다 */
data class CutFrame(val cx: Float, val cy: Float, val halfW: Float, val halfH: Float)

/** 사진 속 똑바른 네모 (픽셀) */
data class PhotoBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val w get() = right - left
    val h get() = bottom - top

    /** 바로 선 사진의 네모를, 시계 방향으로 [deg] 도 돌려야 바로 서는 파일([rawW] x [rawH])에서의 자리로 */
    fun toRaw(deg: Int, rawW: Int, rawH: Int): PhotoBox = when (deg) {
        90 -> PhotoBox(top, rawH - right, bottom, rawH - left)
        180 -> PhotoBox(rawW - right, rawH - bottom, rawW - left, rawH - top)
        270 -> PhotoBox(rawW - bottom, left, rawW - top, right)
        else -> this
    }
}

/**
 * 사진을 바로 세우고 자르는 값. 크기가 다른 사진(화면의 작은 것, 저장할 큰 것)에 똑같이 쓰려고 비율로 적는다.
 * 어떻게 움직여도 남길 네모가 사진 밖으로 나가지 않아 빈 귀퉁이가 생기지 않는다.
 */
data class Cut(
    /** 사진을 시계 방향으로 돌릴 각도 */
    val turn: Float = 0f,
    /** 남길 네모의 가로 / 세로. null 이면 사진 그대로 */
    val ratio: Float? = null,
    /** 1 이면 들어가는 만큼 가장 크게 */
    val zoom: Float = 1f,
    /** 네모의 가운데 (사진 폭과 높이가 1) */
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
) {
    val isIdentity: Boolean get() = abs(turn) < 0.05f && ratio == null && zoom < 1.005f

    fun frame(w: Float, h: Float): CutFrame {
        val c = cos(Math.toRadians(turn.toDouble())).toFloat()
        val s = abs(sin(Math.toRadians(turn.toDouble()))).toFloat()
        val r = ratio ?: (w / h)
        // 기운 네모를 감싸는 똑바른 네모가 사진 안에 들어가면 네 귀퉁이도 모두 안이다
        val halfH = minOf(w / 2 / (r * c + s), h / 2 / (r * s + c)) / zoom.coerceIn(1f, MAX_ZOOM)
        val halfW = halfH * r
        val outW = halfW * c + halfH * s
        val outH = halfW * s + halfH * c
        return CutFrame(within(cx * w, outW, w), within(cy * h, outH, h), halfW, halfH)
    }

    /** 기운 네모를 감싸는 똑바른 네모. 큰 사진에서 이만큼만 연다 */
    fun box(w: Int, h: Int): PhotoBox {
        val f = frame(w.toFloat(), h.toFloat())
        val c = cos(Math.toRadians(turn.toDouble())).toFloat()
        val s = abs(sin(Math.toRadians(turn.toDouble()))).toFloat()
        val x = f.halfW * c + f.halfH * s
        val y = f.halfW * s + f.halfH * c
        return PhotoBox((f.cx - x).toInt().coerceIn(0, w - 1), (f.cy - y).toInt().coerceIn(0, h - 1), (f.cx + x + 1).toInt().coerceIn(1, w), (f.cy + y + 1).toInt().coerceIn(1, h))
    }

    private fun within(at: Float, half: Float, full: Float): Float =
        if (full - half <= half) full / 2 else at.coerceIn(half, full - half)

    /** 손가락으로 [dx], [dy] 만큼 끌고 [scale] 배 벌렸을 때. 끈 거리는 보이는 네모의 폭과 높이가 1 */
    fun moved(dx: Float, dy: Float, scale: Float, w: Float, h: Float): Cut {
        val f = frame(w, h)
        val a = Math.toRadians(-turn.toDouble())
        val x = dx * 2 * f.halfW
        val y = dy * 2 * f.halfH
        val ix = (x * cos(a) - y * sin(a)).toFloat()
        val iy = (x * sin(a) + y * cos(a)).toFloat()
        val next = copy(zoom = (zoom.coerceIn(1f, MAX_ZOOM) * scale).coerceIn(1f, MAX_ZOOM), cx = (f.cx - ix) / w, cy = (f.cy - iy) / h)
        // 가장자리를 넘겨 끈 거리가 쌓이지 않게 잘린 자리를 적는다
        val g = next.frame(w, h)
        return next.copy(cx = g.cx / w, cy = g.cy / h)
    }

    companion object {
        const val MAX_ZOOM = 4f
        const val MAX_TURN = 15f

        /**
         * 셔터를 누를 때의 센서 값으로 사진을 바로 세울 각도. 돌릴 만큼 기울지 않았거나 일부러 기울였거나 폰을 눕혔으면 null
         * @param tilt Motion.tiltDeg. + 면 화면 속 수평선이 시계 방향으로 기울어 보인다
         */
        fun turnFor(tilt: Float, fromFlat: Float): Float? =
            (-tilt).takeIf { fromFlat in 35f..145f && abs(tilt) in 1f..MAX_TURN }
    }
}

/**
 * 사진 속의 긴 선(지평선, 건물, 창틀)이 바로 서려면 몇 도 돌릴지 찾는다.
 * 각도마다 선을 이루는 점들을 한 줄로 모아 보고, 가장 좁게 모이는 각도를 고른다.
 * 기준은 만든 사진 쉰 장을 일부러 돌려 놓고 맞췄다: 1.5 이상이면 열에 여덟은 1.5도 안쪽이다. 나머지는 틀리니 물어볼 때만 쓴다.
 */
object LevelFinder {
    const val SIDE = 320
    private const val SURE = 1.5f
    private const val STEP = 0.5
    private const val REACH = 12.0
    private const val BINS = 600

    /** @param light 밝기 0..255, 긴 변 [SIDE] 까지. @return 시계 방향으로 돌릴 각도. 믿을 만하지 않으면 null */
    fun find(light: FloatArray, w: Int, h: Int): Float? {
        if (w < 16 || h < 16) return null
        val iw = w - 2
        val ih = h - 2
        val gx = FloatArray(iw * ih)
        val gy = FloatArray(iw * ih)
        val mag = FloatArray(iw * ih)
        for (y in 0 until ih) for (x in 0 until iw) {
            fun p(dx: Int, dy: Int) = light[(y + dy) * w + x + dx]
            val i = y * iw + x
            gx[i] = (p(2, 1) - p(0, 1)) + 0.5f * (p(2, 0) - p(0, 0)) + 0.5f * (p(2, 2) - p(0, 2))
            gy[i] = (p(1, 2) - p(1, 0)) + 0.5f * (p(2, 2) - p(2, 0)) + 0.5f * (p(0, 2) - p(0, 0))
            mag[i] = hypot(gx[i], gy[i])
        }
        val strong = maxOf(mag.sortedArray()[(mag.size * 0.85f).toInt()], 24f)
        val near = tan(Math.toRadians(16.0)).toFloat()
        val flat = mag.indices.filter { mag[it] > strong && abs(gx[it]) < abs(gy[it]) * near }
        val tall = mag.indices.filter { mag[it] > strong && abs(gy[it]) < abs(gx[it]) * near }
        if (flat.size + tall.size < 40) return null

        val turns = generateSequence(-REACH) { it + STEP }.takeWhile { it <= REACH + 0.01 }.toList()
        val bins = FloatArray(BINS)
        fun gather(of: List<Int>, a: Double, b: Double): Double {
            bins.fill(0f)
            var all = 0.0
            for (i in of) {
                val m = minOf(mag[i], 160f)
                val at = (i % iw - iw / 2.0) * a + (i / iw - ih / 2.0) * b
                bins[(at + BINS / 2).toInt().coerceIn(0, BINS - 1)] += m
                all += m
            }
            return bins.sumOf { it.toDouble() * it } / (all + 1)
        }
        val score = DoubleArray(turns.size) { k ->
            val r = Math.toRadians(turns[k])
            gather(flat, sin(r), cos(r)) + gather(tall, cos(r), -sin(r))
        }
        val best = score.indices.maxBy { score[it] }
        if (score[best] < score.sortedArray()[score.size / 2] * SURE) return null
        // 끝에 걸렸으면 더 기울어 있을 수 있어 알 수 없다
        if (best == 0 || best == turns.lastIndex) return null
        val (l, c, r) = Triple(score[best - 1], score[best], score[best + 1])
        val bend = l - 2 * c + r
        val between = if (abs(bend) < 1e-9) 0.0 else 0.5 * (l - r) / bend
        return (turns[best] + between.coerceIn(-0.5, 0.5) * STEP).toFloat()
    }
}
