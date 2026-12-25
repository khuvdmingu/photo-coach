package com.personal.photocoach.coach

/** 밝힐 둥근 자리. 사진 폭과 높이를 1로 본 좌표 */
data class Glow(val x: Float, val y: Float, val rx: Float, val ry: Float)

/** 주인공 살리기의 분위기. [key] 는 설정과 tips.json 에 쓰는 이름 */
enum class SpotMood(val key: String) {
    /** 무대 조명 아래: 둘레를 차갑고 어둡게 */
    STAGE("stage"),

    /** 햇빛 아래 영화 한 장면: 색을 덜고 대비를 올린 뒤 둘레를 색은 그대로 어둡게만 */
    FILM("film");

    companion object {
        fun of(key: String?): SpotMood = entries.firstOrNull { it.key == key } ?: STAGE
    }
}

/**
 * 주인공 살리기: 눈이 갈 자리를 정한다. 색과 밝기는 camera/SpotShader.kt.
 * 윤곽을 따는 모델이 아니라 네모로 찾은 자리를 둥글게 쓰므로 바로 옆 사람도 조금 밝아질 수 있다.
 */
object Spotlight {
    private const val MIN = 0.2f
    private const val MAX = 0.5f

    fun of(s: Subject): Glow {
        val b = s.box
        // 서 있는 사람은 온몸이 아니라 얼굴과 가슴. 밝은 바지나 바닥으로 눈이 내려가지 않게
        val standing = s.kind == Subject.PERSON && b.height > b.width * 1.2f
        val cy = if (standing) b.top + b.height * 0.24f else (b.top + b.bottom) / 2
        val ry = if (standing) b.height * 0.32f else b.height * 0.55f
        return Glow((b.left + b.right) / 2, cy, (b.width * 0.8f).coerceIn(MIN, MAX), ry.coerceIn(MIN, MAX))
    }

    /** 손으로 고른 자리. 그 자리에 찾은 것이 있으면 그것, 없으면 누른 곳 둘레 */
    fun at(all: List<Subject>, p: Spot): Glow =
        all.filter { it.box.has(p) }.minByOrNull { it.box.area }?.let(::of) ?: Glow(p.x, p.y, 0.24f, 0.2f)

    /**
     * 뒤에 지나가는 사람이 눈길을 뺏을 만한가. 비슷한 크기면 일행으로 보고, 아주 작으면 풍경으로 본다.
     * 주인공이 사람일 때만 말한다.
     */
    fun crowd(all: List<Subject>): Boolean {
        val people = all.filter { it.kind == Subject.PERSON }
        val main = SubjectDecoder.pick(people, null) ?: return false
        if (main.box.area < 0.05f) return false
        return people.any { it !== main && it.box.area / main.box.area in 0.12f..0.6f }
    }
}
