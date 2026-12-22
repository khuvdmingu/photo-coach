package com.personal.photocoach.coach

import com.personal.photocoach.data.Tip

/**
 * 자주 놓치는 것: 사진을 찍는 순간 떠 있던 '고쳐 볼 것'을 최근 [KEEP]장만 센다.
 * 기록은 안내 이름뿐이고 이 폰 밖으로 나가지 않는다.
 */
object Habits {
    const val KEEP = 30

    /** 이만큼은 찍어야 말한다 */
    const val MIN_SHOTS = 10
    const val MIN_COUNT = 3
    private const val NONE = "-"

    data class Top(val tip: Tip, val count: Int, val shots: Int)

    fun add(log: String, tipId: String?): String =
        (split(log) + (tipId ?: NONE)).takeLast(KEEP).joinToString(",")

    /** 가장 자주 떠 있던 안내. 뜻이 같은 안내(장면만 다른 것)는 상황 이름으로 묶는다 */
    fun top(log: String, tips: List<Tip>): Top? {
        val shots = split(log)
        if (shots.size < MIN_SHOTS) return null
        val byId = tips.associateBy { it.id }
        val group = shots.mapNotNull { byId[it] }.groupBy { it.signal }.values.maxByOrNull { it.size } ?: return null
        if (group.size < MIN_COUNT || group.size * 5 < shots.size) return null
        return Top(group.last(), group.size, shots.size)
    }

    private fun split(log: String) = log.split(",").filter { it.isNotBlank() }
}
