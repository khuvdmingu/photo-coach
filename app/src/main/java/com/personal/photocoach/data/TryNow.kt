package com.personal.photocoach.data

import java.time.LocalDateTime

/** 카메라로 해 볼 연습 묶음 하나 (terms.json 의 now) */
class TryList(val say: String, val ids: List<String>)

/** 지금 권하는 연습과 그 까닭 */
class TryNow(val say: String, val term: Term)

/** 서울의 달마다 해 지는 시각 어림(시). 위치를 묻지 않으려고 달로만 정한다 */
private val SUNSET = floatArrayOf(17.6f, 18.1f, 18.6f, 19f, 19.5f, 19.9f, 19.8f, 19.4f, 18.6f, 17.9f, 17.3f, 17.3f)

/** night(밤), low(해가 낮은 때), meal(점심 무렵), day(낮) */
fun partOfDay(at: LocalDateTime): String {
    val hour = at.hour + at.minute / 60f
    val sunset = SUNSET[at.monthValue - 1]
    return when {
        // 해 뜨는 시각은 한낮(12시 반쯤)을 가운데 두고 해 지는 시각과 거의 마주 본다. 그 30분 전부터 밝다
        hour < 25.1f - sunset - 0.5f || hour >= sunset + 0.7f -> "night"
        hour >= sunset - 1.5f -> "low"
        hour in 11.5f..13.5f -> "meal"
        else -> "day"
    }
}

/**
 * 지금 때에 맞으면서 아직 카메라로 찍어 보지 않은 연습 하나.
 * 때에 맞는 것을 다 해 봤으면 남은 것 가운데 다음 것, 모두 해 봤으면 null
 */
fun tryNow(content: Content, shot: Set<String>, at: LocalDateTime): TryNow? {
    for (key in listOf(partOfDay(at), "next")) {
        val list = content.now[key] ?: continue
        val term = list.ids.firstOrNull { it !in shot }?.let(content::term) ?: continue
        return TryNow(list.say, term)
    }
    return null
}
