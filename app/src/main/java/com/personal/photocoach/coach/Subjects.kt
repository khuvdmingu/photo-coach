package com.personal.photocoach.coach

import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** 화면(사람이 보는 방향) 0..1 좌표의 네모 */
data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = max(0f, width) * max(0f, height)
    fun has(p: Spot, pad: Float = 0f) = p.x in left - pad..right + pad && p.y in top - pad..bottom + pad
    fun moved(dx: Float, dy: Float) = Area(left + dx, top + dy, right + dx, bottom + dy)
    fun overlap(o: Area): Float {
        val w = min(right, o.right) - max(left, o.left)
        val h = min(bottom, o.bottom) - max(top, o.top)
        if (w <= 0f || h <= 0f) return 0f
        return w * h / (area + o.area - w * h)
    }
}

/** 찾은 것 하나. kind 는 모델의 번호이고 화면 이름은 tips.json 의 subjects 에 있다 */
data class Subject(val kind: Int, val score: Float, val box: Area) {
    /** 구도를 맞출 자리. 서 있는 사람은 배꼽이 아니라 얼굴과 가슴 쪽 */
    val spot: Spot
        get() = Spot(
            (box.left + box.right) / 2,
            if (kind == PERSON && box.height > box.width * 1.2f) box.top + box.height * 0.3f else (box.top + box.bottom) / 2,
        )

    companion object {
        const val PERSON = 0
    }
}

/**
 * EfficientDet-Lite0 (320x320) 출력 풀기. 출력은 정리된 박스가 아니라 19206 칸의 점수와 칸 기준 어긋남이라
 * 칸(앵커)을 같은 순서로 만들어 되돌리고, 많이 겹치는 것은 점수가 높은 하나만 남긴다.
 */
object SubjectDecoder {
    const val SIZE = 320
    const val KINDS = 90

    /** cy, cx, h, w 를 칸마다 (320 픽셀 기준) */
    val anchors: FloatArray by lazy {
        val out = ArrayList<Float>(19206 * 4)
        for (level in 3..7) {
            val n = (SIZE + (1 shl level) - 1) shr level
            // 320 은 128 로 나누어떨어지지 않는다. 모델은 마지막 단계를 128 이 아니라 320 을 세 칸으로 나눈 간격으로 배웠다
            val stride = SIZE / n.toFloat()
            for (y in 0 until n) for (x in 0 until n) for (o in 0 until 3) for (ratio in floatArrayOf(1f, 2f, 0.5f)) {
                val base = 3f * stride * 2f.pow(o / 3f)
                out += (y + 0.5f) * stride
                out += (x + 0.5f) * stride
                out += base / sqrt(ratio)
                out += base * sqrt(ratio)
            }
        }
        out.toFloatArray()
    }

    /** @param w,h 320 네모 안에서 그림이 실제로 차지한 크기 (왼쪽 위에 붙여 넣는다) */
    fun decode(scores: FloatBuffer, boxes: FloatBuffer, w: Int, h: Int, known: Set<Int>, floor: Float = 0.45f): List<Subject> {
        val a = anchors
        val found = ArrayList<Subject>()
        for (i in 0 until a.size / 4) {
            var kind = -1
            var best = floor
            for (k in 0 until KINDS) {
                val s = scores.get(i * KINDS + k)
                if (s > best) {
                    best = s
                    kind = k
                }
            }
            if (kind !in known) continue
            val b = i * 4
            val cy = boxes.get(b) * a[b + 2] + a[b]
            val cx = boxes.get(b + 1) * a[b + 3] + a[b + 1]
            val bh = exp(boxes.get(b + 2)) * a[b + 2]
            val bw = exp(boxes.get(b + 3)) * a[b + 3]
            val box = Area(
                ((cx - bw / 2) / w).coerceIn(0f, 1f), ((cy - bh / 2) / h).coerceIn(0f, 1f),
                ((cx + bw / 2) / w).coerceIn(0f, 1f), ((cy + bh / 2) / h).coerceIn(0f, 1f),
            )
            if (box.area > 0.003f) found += Subject(kind, best, box)
        }
        val keep = ArrayList<Subject>()
        for (s in found.sortedByDescending { it.score }) {
            if (keep.none { it.box.overlap(s.box) > 0.5f }) keep += s
            if (keep.size == 12) break
        }
        return keep
    }

    /** 멀리 있는 사람을 다시 찾을 때 볼 아홉 칸. 겹쳐 나눠야 칸 사이에 선 사람이 잘리지 않는다 */
    val parts: List<Area> = List(9) { i ->
        val left = i % 3 * 0.275f
        val top = i / 3 * 0.275f
        Area(left, top, left + 0.45f, top + 0.45f)
    }

    /** 칸마다 찾은 것에서 사람만 골라 사진 전체의 자리로 바꾸고, 두 칸에 걸친 같은 사람은 하나로 본다 */
    fun join(found: List<Pair<Area, List<Subject>>>): List<Subject> {
        val keep = ArrayList<Subject>()
        val people = found.flatMap { (part, all) ->
            all.filter { it.kind == Subject.PERSON }.map {
                val b = it.box
                it.copy(box = Area(part.left + b.left * part.width, part.top + b.top * part.height, part.left + b.right * part.width, part.top + b.bottom * part.height))
            }
        }
        for (s in people.sortedByDescending { it.score }) if (keep.none { it.box.overlap(s.box) > 0.3f }) keep += s
        return keep
    }

    /** 주인공 하나 고르기: 또렷하고 크고 가운데에 가까운 것, 그리고 방금까지 주인공이던 것 */
    fun pick(all: List<Subject>, last: Subject?): Subject? = all.maxByOrNull { s ->
        val dx = s.spot.x - 0.5f
        val dy = s.spot.y - 0.5f
        val same = last != null && last.kind == s.kind && last.box.overlap(s.box) > 0.3f
        s.score * sqrt(s.box.area) / (1f + 2f * (dx * dx + dy * dy)) *
            (if (s.kind == Subject.PERSON) 1.3f else 1f) * (if (same) 1.5f else 1f)
    }
}
