package com.personal.photocoach.coach

/**
 * 막대의 양 끝. 기기가 주는 범위를 쓸 만한 만큼으로 줄인다.
 * 겹치는 곳이 없는 기기에서는 줄이지 않고 기기 범위를 그대로 쓴다 (끝이 뒤집히면 coerceIn 이 예외를 내 앱이 꺼진다)
 */
class Limits(first: Long, last: Long, min: Long, max: Long) {
    val lo: Float
    val hi: Float

    init {
        val a = maxOf(first, min)
        val b = minOf(last, max)
        lo = (if (a <= b) a else minOf(first, last)).toFloat()
        hi = (if (a <= b) b else maxOf(first, last)).toFloat()
    }

    fun fit(v: Float) = v.coerceIn(lo, hi)

    companion object {
        fun iso(r: IntRange) = Limits(r.first.toLong(), r.last.toLong(), 50, 6400)

        /** 1/8000초에서 1초까지. 프로 패널과 용어 카드가 같이 쓴다 */
        fun shutter(r: LongRange) = Limits(r.first, r.last, 125_000L, 1_000_000_000L)
        fun kelvin(r: IntRange) = Limits(r.first.toLong(), r.last.toLong(), 2000, 10000)
    }
}
