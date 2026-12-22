package com.personal.photocoach.coach

import com.personal.photocoach.data.Tip

/**
 * 찍은 뒤 돌아보기 카드에 담을 것. 문장은 tips.json 의 review 에 있고 여기는 무엇을 고를지만 정한다.
 * 사진 자체를 채점하지 않는다. 셔터를 누를 때 켜져 있던 안내와 카메라 값만 쓴다.
 */
data class Lesson(
    /** 안내 위 작은 제목 (review 의 fix, more). 안내가 없으면 null */
    val head: String?,
    val tip: String?,
    val why: String,
    val term: String?,
    /** 고칠 점이 없었다고 말할 수 있나 (안내를 꺼 두었으면 말하지 않는다) */
    val good: Boolean,
    /** review 의 light_enough, light_some, light_low */
    val light: String?,
    val slow: Boolean,
    val iso: Int?,
    val exposureNs: Long?,
)

fun lookBack(warning: Tip?, idle: Tip?, iso: Int?, exposureNs: Long?, mode: String): Lesson {
    val tip = warning ?: idle
    // 야간은 여러 장을 겹치고 프로는 값을 직접 정해서, 미리보기 값으로 빛을 말하면 틀린다
    val auto = mode != "night" && mode != "pro"
    return Lesson(
        head = if (warning != null) "fix" else if (idle != null) "more" else null,
        tip = tip?.text,
        why = tip?.why ?: "",
        term = tip?.term,
        good = warning == null && idle != null,
        light = if (!auto || iso == null) null else if (iso < 200) "light_enough" else if (iso < 800) "light_some" else "light_low",
        slow = auto && exposureNs != null && exposureNs >= 33_000_000L,
        iso = iso.takeIf { auto },
        exposureNs = exposureNs.takeIf { auto },
    )
}

/** 1/125초, 0.5초 처럼 */
fun shutterText(ns: Long): String =
    if (ns >= 400_000_000L) "%.1f초".format(java.util.Locale.US, ns / 1e9) else "1/" + Math.round(1e9 / ns.coerceAtLeast(1L)) + "초"
