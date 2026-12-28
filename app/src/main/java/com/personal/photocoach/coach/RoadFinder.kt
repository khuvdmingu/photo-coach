package com.personal.photocoach.coach

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** 길이 모이는 점(소실점)과 거기서 아래로 뻗은 왼쪽, 오른쪽 선의 끝. 화면 0..1 좌표 */
data class Road(val point: Spot, val left: Spot, val right: Spot)

/**
 * 작은 밝기 그림에서 기울어진 선들을 찾아(허프 변환) 한 점에서 만나는지 본다.
 * 길이라면 그 점 아래로 양쪽에 선이 길게 뻗어야 한다. 확실하지 않으면 null (선을 지어내지 않는다).
 * 굽은 길, 실내, 흰 벽은 대부분 null 이다. 긴 쪽이 128 픽셀쯤인 그림을 넣는다.
 */
object RoadFinder {
    private const val BINS = 60
    private const val HALF = 170

    private class Line(val angle: Double, val dist: Double, val votes: Int) {
        val up = tan(angle) > 0
        fun off(x: Double, y: Double) = abs(x * cos(angle) + y * sin(angle) - dist)
    }

    fun find(src: IntArray, w: Int, h: Int): Road? {
        require(src.size == w * h)
        if (w < 32 || h < 32 || hypot(w.toDouble(), h.toDouble()) > 4 * HALF - 8) return null
        val g = src.copyOf()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            g[i] = (src[i - w] + src[i + w] + src[i - 1] + src[i + 1] + 4 * src[i]) shr 3
        }
        val gx = IntArray(w * h)
        val gy = IntArray(w * h)
        val mag = IntArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            gx[i] = g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1]
            gy[i] = g[i + w - 1] + 2 * g[i + w] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - w] - g[i - w + 1]
            mag[i] = abs(gx[i]) + abs(gy[i])
        }

        val wide = 2 * HALF + 1
        val votes = IntArray(BINS * wide)
        val edges = ArrayList<Int>()
        for (y in 2 until h - 2) for (x in 2 until w - 2) {
            val i = y * w + x
            val v = mag[i]
            if (v < 70) continue
            val ax = abs(gx[i])
            val ay = abs(gy[i])
            val dx = if (ax * 2 > ay) (if (gx[i] > 0) 1 else -1) else 0
            val dy = if (ay * 2 > ax) (if (gy[i] > 0) 1 else -1) else 0
            if (v < mag[i + dy * w + dx] || v <= mag[i - dy * w - dx]) continue
            // 선에 수직인 방향, 0..180도
            val deg = (atan2(gy[i].toDouble(), gx[i].toDouble()) * 180 / PI + 360) % 180
            // 건물의 세로선과 지평선은 소실점을 알려 주지 않는다
            if (min(abs(deg - 90), min(deg, 180 - deg)) < 10) continue
            edges += i
            val k = (deg / 3).toInt()
            for (n in k - 1..k + 1) {
                val q = (n + BINS) % BINS
                val a = (q * 3 + 1.5) * PI / 180
                val r = (((x - w / 2.0) * cos(a) + (y - h / 2.0) * sin(a)) / 2).roundToInt() + HALF
                votes[q * wide + r]++
            }
        }

        val lines = ArrayList<Line>()
        for (n in 0 until 14) {
            var at = 0
            for (i in votes.indices) if (votes[i] > votes[at]) at = i
            val q = at / wide
            val r = at % wide
            if (votes[at] < 12) break
            lines += Line((q * 3 + 1.5) * PI / 180, (r - HALF) * 2.0, votes[at])
            for (d in -3..3) {
                val qq = (q + d + BINS) % BINS
                val rr = if (q + d in 0 until BINS) r else 2 * HALF - r
                for (c in max(0, rr - 4)..min(wide - 1, rr + 4)) votes[qq * wide + c] = 0
            }
        }
        if (lines.size < 2) return null

        var best = 0.0
        var bx = 0.0
        var by = 0.0
        for (i in lines.indices) for (j in 0 until i) {
            val a = lines[i]
            val b = lines[j]
            if (a.up == b.up) continue
            val det = sin(b.angle - a.angle)
            if (abs(det) < 0.3) continue
            val x = (a.dist * sin(b.angle) - b.dist * sin(a.angle)) / det
            val y = (cos(a.angle) * b.dist - cos(b.angle) * a.dist) / det
            if (abs(x) > w * 0.42 || y < -h * 0.3 || y > h * 0.2) continue
            val near = lines.filter { it.off(x, y) < 3.5 }
            val one = near.filter { it.up }.sumOf { it.votes }
            val two = near.sumOf { it.votes } - one
            val score = 2.0 * min(one, two) + 0.5 * max(one, two)
            if (score > best) {
                best = score
                bx = x
                by = y
            }
        }
        if (best == 0.0) return null
        val near = lines.filter { it.off(bx, by) < 3.5 }
        val one = near.filter { it.up }.sumOf { it.votes }
        val sum = near.sumOf { it.votes }
        val all = lines.sumOf { it.votes }
        if (min(one, sum - one) < 16 || sum < 0.45 * all) return null
        // 선이 둘뿐이면(차선 없는 길) 둘 다 뚜렷하고, 다른 선이 거의 없고, 화면 끝까지 뻗어야 한다 (지붕이나 산과 가르기)
        val two = near.size < 3
        if (two && (min(one, sum - one) < 26 || sum < 0.8 * all || by <= -h * 0.25)) return null

        // 만나는 점 아래로 양쪽에 실제 가장자리가 있는지. 가장 두꺼운 방향을 길의 가장자리로 그린다
        val count = IntArray(2)
        val far = DoubleArray(2)
        val rim = IntArray(2)
        val turn = Array(2) { IntArray(30) }
        for (i in edges) {
            val dx = i % w - w / 2.0 - bx
            val dy = i / w - h / 2.0 - by
            if (dy < 4) continue
            val len = hypot(dx, dy)
            if (abs(gx[i] * dx + gy[i] * dy) / hypot(gx[i].toDouble(), gy[i].toDouble()) > max(2.5, 0.06 * len)) continue
            val side = if (dx > 0) 1 else 0
            count[side]++
            far[side] = max(far[side], dy)
            if (i % w < 8 || i % w > w - 8 || i / w > h - 8) rim[side]++
            turn[side][(atan2(abs(dx), dy) * 180 / PI / 3).toInt().coerceIn(0, 29)]++
        }
        if (min(count[0], count[1]) < 18 || min(far[0], far[1]) < h * 0.18) return null
        if (two && min(rim[0], rim[1]) < 2) return null

        fun end(side: Int): Spot {
            val a = (turn[side].indices.maxBy { turn[side][it] } * 3 + 1.5) * PI / 180
            val sx = if (side == 1) 1 else -1
            val down = h / 2.0 - by
            val across = if (side == 1) w / 2.0 - bx else w / 2.0 + bx
            val t = min(down / cos(a), across / sin(a))
            return Spot(((bx + sx * t * sin(a)) / w + 0.5).toFloat(), ((by + t * cos(a)) / h + 0.5).toFloat())
        }
        return Road(Spot((bx / w + 0.5).toFloat(), (by / h + 0.5).toFloat()), end(0), end(1))
    }
}

/** 한 장만 보고 선을 그리면 깜빡인다. 잇따라 두 번 같은 자리에서 나와야 믿고, 두 번 놓치면 지운다 */
class RoadMemory {
    private var last: Road? = null
    private var misses = 0
    var road: Road? = null
        private set

    fun add(next: Road?) {
        val before = last
        last = next
        if (next == null) {
            if (++misses >= 2) road = null
            return
        }
        val shown = road
        road = when {
            shown != null && near(shown, next) -> mix(shown, next)
            before != null && near(before, next) -> next
            // 한 번 엉뚱한 자리에서 나온 것은 놓친 것과 같이 센다
            else -> {
                if (++misses >= 2) road = null
                return
            }
        }
        misses = 0
    }

    private fun near(a: Road, b: Road) = abs(a.point.x - b.point.x) < 0.09f && abs(a.point.y - b.point.y) < 0.09f
    private fun mix(a: Road, b: Road) = Road(mix(a.point, b.point), mix(a.left, b.left), mix(a.right, b.right))
    private fun mix(a: Spot, b: Spot) = Spot((a.x + b.x) / 2, (a.y + b.y) / 2)
}
