package com.personal.photocoach.coach

import kotlin.math.abs
import kotlin.math.min

/** 추천 구도 하나와 까닭. 까닭의 글은 tips.json 의 reasons 에 있다 */
data class Advice(val guide: LayoutGuide, val reason: String) {
    companion object {
        val REASONS = listOf("road", "road_subject", "road_side", "big", "side", "center", "sky", "ground")

        /** @param horizon 지평선 높이. 풍경과 여행 장면에서만 넘긴다 */
        fun of(subject: Subject?, road: Road?, horizon: Float? = null): Advice? = when {
            // 하늘이 지금 더 넓으면 더 넓게, 아니면 땅을 넓게. 멀리 있는 작은 주인공은 지평선을 먼저 맞춘다
            road == null && horizon != null && (subject == null || subject.box.area < 0.08f) ->
                if (horizon >= 0.5f) Advice(LayoutGuide.SKY, "sky") else Advice(LayoutGuide.GROUND, "ground")
            subject == null && road == null -> null
            subject == null -> Advice(LayoutGuide.STREET, "road")
            subject.box.area > 0.4f -> Advice(LayoutGuide.CENTER, "big")
            road != null && abs(subject.spot.x - road.point.x) < 0.12f -> Advice(LayoutGuide.STREET, "road_subject")
            road != null -> Advice(if (subject.spot.x < road.point.x) LayoutGuide.LEFT else LayoutGuide.RIGHT, "road_side")
            else -> LayoutGuide.suggest(subject.spot, false).let { Advice(it, if (it == LayoutGuide.CENTER) "center" else "side") }
        }
    }
}

/** 이 구도로 맞춘 뒤 얼마까지 당겨도 주인공이 잘리지 않는지 (배수). 이미 화면 끝에 닿은 쪽은 세지 않는다 */
fun roomToZoom(guide: LayoutGuide, at: Spot, box: Area): Float {
    val edge = 0.03f
    val t = guide.target
    fun side(space: Float, reach: Float, cut: Boolean) = if (cut || reach <= 0.001f) 99f else (space - edge) / reach
    return min(
        min(side(t.x, at.x - box.left, box.left < 0.02f), side(1f - t.x, box.right - at.x, box.right > 0.98f)),
        min(side(t.y, at.y - box.top, box.top < 0.02f), side(1f - t.y, box.bottom - at.y, box.bottom > 0.98f)),
    ).coerceAtLeast(1f)
}

/** 세로 화면에서 뜬 그림을 사람이 보는 방향으로 바로 세운다. [Spot.upright] 와 같은 규칙 */
class Upright(val px: IntArray, val w: Int, val h: Int) {
    companion object {
        fun of(px: IntArray, w: Int, h: Int, quarter: Int): Upright {
            if (quarter != 1 && quarter != 3) return Upright(px, w, h)
            val out = IntArray(px.size)
            for (y in 0 until h) for (x in 0 until w) {
                val u = if (quarter == 1) y else h - 1 - y
                val v = if (quarter == 1) w - 1 - x else x
                out[v * h + u] = px[y * w + x]
            }
            return Upright(out, h, w)
        }
    }

    /** 칸마다 평균 낸 밝기 그림 (긴 쪽이 side) */
    fun gray(side: Int): Triple<IntArray, Int, Int> {
        val long = maxOf(w, h)
        val gw = (w * side / long).coerceAtLeast(1)
        val gh = (h * side / long).coerceAtLeast(1)
        val sum = IntArray(gw * gh)
        val n = IntArray(gw * gh)
        for (y in 0 until h) for (x in 0 until w) {
            val c = px[y * w + x]
            val i = (y * gh / h) * gw + x * gw / w
            sum[i] += ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8
            n[i]++
        }
        for (i in sum.indices) if (n[i] > 0) sum[i] /= n[i]
        return Triple(sum, gw, gh)
    }
}
