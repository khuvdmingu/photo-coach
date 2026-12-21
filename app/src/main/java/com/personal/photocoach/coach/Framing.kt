package com.personal.photocoach.coach

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** 이미지 좌표와 사람이 보고 있는 방향의 좌표를 0..1로 주고받는다. */
data class Spot(val x: Float, val y: Float) {
    fun upright(quarter: Int) = when (quarter) {
        1 -> Spot(y, 1f - x)
        3 -> Spot(1f - y, x)
        else -> this
    }

    /** 배율이 factor 배로 바뀐 뒤의 자리 (가운데를 중심으로 퍼진다). 화면 밖으로 나가면 null */
    fun zoomed(factor: Float): Spot? =
        Spot(0.5f + (x - 0.5f) * factor, 0.5f + (y - 0.5f) * factor).takeIf { it.x in 0f..1f && it.y in 0f..1f }
}

enum class LayoutGuide(val target: Spot) {
    CENTER(Spot(0.5f, 0.5f)),
    LEFT(Spot(1f / 3f, 0.5f)),
    RIGHT(Spot(2f / 3f, 0.5f)),
    STREET(Spot(0.5f, 0.5f)),
    /** 지평선을 아래 1/3 에: 하늘이 넓다 */
    SKY(Spot(0.5f, 2f / 3f)),
    /** 지평선을 위 1/3 에: 땅과 바다가 넓다 */
    GROUND(Spot(0.5f, 1f / 3f));

    /** 높이만 맞추는 구도 */
    val flat get() = this == SKY || this == GROUND

    companion object {
        fun suggest(spot: Spot, street: Boolean) = when {
            spot.x < 0.41f -> LEFT
            spot.x > 0.59f -> RIGHT
            street -> STREET
            else -> CENTER
        }
    }
}

/** 줌은 가운데를 중심으로 확대된다. 확대 후 1/3이 될 지점을 확대 전 좌표로 환산한다. */
data class Aim(val guide: LayoutGuide, val point: Spot, val zoom: Float, val proposed: Float) {
    val scale = (proposed / zoom).coerceAtLeast(1f)
    val target = Spot(0.5f + (guide.target.x - 0.5f) / scale, 0.5f + (guide.target.y - 0.5f) / scale)
    val dx = point.x - target.x
    val dy = point.y - target.y
    val aligned = abs(dx) <= 0.045f / scale && abs(dy) <= 0.045f / scale
    val direction get() = when {
        aligned -> "구도가 맞았어요"
        abs(dx) > abs(dy) -> if (dx > 0) "폰을 오른쪽으로" else "폰을 왼쪽으로"
        else -> if (dy > 0) "폰을 아래로" else "폰을 위로"
    }
}

/** @param room 주인공이 잘리지 않고 더 당길 수 있는 배수 */
fun guideZoom(zoom: Float, maximum: Float, guide: LayoutGuide, room: Float = 99f): Float {
    val factor = when (guide) {
        LayoutGuide.CENTER -> 1.4f
        LayoutGuide.STREET -> 1.2f
        // 지평선은 폰 높이만 맞추면 된다
        LayoutGuide.SKY, LayoutGuide.GROUND -> 1f
        else -> 1.3f
    }
    return min(min((zoom * min(factor, room) * 10).roundToInt() / 10f, maximum), 5f).coerceAtLeast(zoom)
}

/**
 * 작은 밝기 배열에서 대비가 큰 지점을 찾고 9x9 패턴을 다음 화면에서 다시 찾는다.
 * 자동 선택을 탭으로 덮어쓸 수 있다. 단색이거나 패턴을 잃으면 정렬 성공으로 보지 않는다.
 */
class SpotTracker {
    companion object {
        const val W = 64
        const val H = 80
        private const val R = 4
    }
    private var anchor: IntArray? = null
    private var cx = W / 2
    private var cy = H / 2

    /** 지금 따라가는 자리. 아직 못 잡았으면 null */
    val spot: Spot? get() = if (anchor == null) null else Spot((cx + 0.5f) / W, (cy + 0.5f) / H)

    private fun contrast(a: IntArray, x: Int, y: Int): Int {
        var sum = 0
        for (j in -R..R step 2) for (i in -R..R step 2) {
            val k = (y+j)*W+x+i
            sum += abs(a[k+1]-a[k-1]) + abs(a[k+W]-a[k-W])
        }
        return sum
    }

    fun update(a: IntArray, tap: Spot? = null): Spot? {
        require(a.size == W * H)
        val ref = anchor
        if (ref == null || tap != null) {
            var best = 0f
            val tx = tap?.let { (it.x * W).roundToInt().coerceIn(6, W-7) } ?: W / 2
            val ty = tap?.let { (it.y * H).roundToInt().coerceIn(6, H-7) } ?: H / 2
            val rx = if (tap == null) 19 else 2
            val ry = if (tap == null) 23 else 2
            for (y in (ty-ry).coerceAtLeast(5)..(ty+ry).coerceAtMost(H-6)) {
                for (x in (tx-rx).coerceAtLeast(5)..(tx+rx).coerceAtMost(W-6)) {
                    val score = contrast(a,x,y) / (1f + 0.002f * ((x-tx)*(x-tx) + (y-ty)*(y-ty)))
                    if (score > best) { best = score; cx = x; cy = y }
                }
            }
            if (best < 180f) { anchor = null; return null }
            anchor = IntArray(81) { a[(cy + it / 9 - R)*W + cx + it % 9 - R] }
        } else {
            var best = Int.MAX_VALUE
            var bx = cx
            var by = cy
            val refMean = ref.sum() / 81
            for (y in (cy-10).coerceAtLeast(R)..(cy+10).coerceAtMost(H-R-1)) {
                for (x in (cx-10).coerceAtLeast(R)..(cx+10).coerceAtMost(W-R-1)) {
                    var error = 14 * (abs(x-cx) + abs(y-cy))
                    // 노출이 바뀌어 전체가 밝아지거나 어두워져도 같은 무늬로 본다
                    var mean = 0
                    for (k in ref.indices) mean += a[(y + k/9 - R)*W + x + k%9 - R]
                    mean = mean / 81 - refMean
                    for (k in ref.indices) {
                        error += abs(ref[k] - a[(y + k/9 - R)*W + x + k%9 - R] + mean)
                        if (error >= best) break
                    }
                    if (error < best) { best = error; bx = x; by = y }
                }
            }
            if (best > 81 * 27 || contrast(a,bx.coerceIn(5,W-6),by.coerceIn(5,H-6)) < 120) return null
            cx = bx
            cy = by
            // 잘 맞을 때만 무늬를 조금씩 새로 익힌다 (주인공이 천천히 돌아도 이어진다)
            if (best < 81 * 9) for (k in ref.indices) ref[k] = (4 * ref[k] + a[(cy + k/9 - R)*W + cx + k%9 - R]) / 5
        }
        return Spot((cx+0.5f)/W, (cy+0.5f)/H)
    }
}
