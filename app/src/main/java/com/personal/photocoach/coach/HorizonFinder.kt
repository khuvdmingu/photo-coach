package com.personal.photocoach.coach

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 하늘과 땅(바다)의 경계 높이(0..1)를 찾는다. 밝기만 보므로 탁자나 벽 모서리도 걸릴 수 있어
 * 풍경, 여행 장면에서 길과 큰 주인공이 없을 때만 쓴다 ([Advice]).
 */
object HorizonFinder {
    private const val BAND = 4

    fun find(gray: IntArray, w: Int, h: Int): Float? {
        if (w < 32 || h < 32) return null
        // 칸마다 위 네 줄과 아래 네 줄의 밝기 차이. 위(하늘)가 밝은 쪽만 본다
        val step = IntArray(w * h) { -999 }
        for (y in BAND until h - BAND) for (x in 0 until w) {
            var d = 0
            for (k in 0 until BAND) d += gray[(y - 1 - k) * w + x] - gray[(y + k) * w + x]
            step[y * w + x] = d / BAND
        }
        val score = FloatArray(h)
        for (y in max(BAND + 2, (h * 0.15f).toInt()) until min(h - BAND - 2, (h * 0.85f).toInt())) {
            var hit = 0
            var sum = 0
            for (x in 0 until w) {
                var best = -999
                for (k in -2..2) best = max(best, step[(y + k) * w + x])
                if (best >= 12) hit++
                sum += min(best, 60)
            }
            if (hit >= w * 0.75f) score[y] = sum.toFloat() / w
        }
        val top = score.indices.maxBy { score[it] }
        if (score[top] <= 0f) return null
        // 비슷한 경계가 또 있으면(선반, 블라인드) 지평선으로 보지 않는다
        if (score.indices.any { abs(it - top) > 9 && score[it] > 0.7f * score[top] }) return null
        // 하늘은 잔잔하다
        var rough = 0L
        for (y in 0 until top - 3) for (x in 1 until w) rough += abs(gray[y * w + x] - gray[y * w + x - 1])
        if (rough > 9L * (top - 3) * (w - 1)) return null
        // 위아래 두 줄까지 넓혀 재서 또렷한 경계는 같은 점수가 여러 줄 이어지고, 그 맨 윗줄이 나온다. 그 가운데 차이가 가장 큰 줄이 진짜 경계다
        val edge = (top..min(top + 8, h - BAND - 1)).maxBy { y -> (0 until w).sumOf { x -> step[y * w + x] } }
        return edge.toFloat() / h
    }
}

/** 잇따라 두 번 비슷한 자리에서 나와야 믿고, 두 번 못 찾으면 지운다 */
class HorizonMemory {
    var y: Float? = null
        private set
    private var last: Float? = null
    private var misses = 0

    fun add(next: Float?) {
        val before = last
        if (next == null) {
            if (++misses >= 2) { y = null; last = null }
            return
        }
        misses = 0
        y = if (before != null && abs(next - before) < 0.15f) next else null
        last = next
    }

    fun clear() { y = null; last = null; misses = 0 }
}
