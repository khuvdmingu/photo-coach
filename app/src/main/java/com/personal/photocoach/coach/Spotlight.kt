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

    /** 멀리 있는 작은 주인공은 넓게 밝힌다. 좁게 밝히면 파란 하늘에 둥근 자국이 보인다 */
    private const val WIDE = 0.3f

    /** 이보다 작으면 풍경 속의 사람 */
    private const val CLOSE = 0.05f

    /** 주인공 넓이의 이만큼보다 크면 일행, 작으면 뒤에 지나가는 사람 */
    private const val PARTY = 0.6f

    fun of(s: Subject): Glow {
        val b = s.box
        // 서 있는 사람은 온몸이 아니라 얼굴과 가슴. 밝은 바지나 바닥으로 눈이 내려가지 않게
        val standing = s.kind == Subject.PERSON && b.height > b.width * 1.2f
        val cy = if (standing) b.top + b.height * 0.24f else (b.top + b.bottom) / 2
        val ry = if (standing) b.height * 0.32f else b.height * 0.55f
        val min = if (b.area < CLOSE) WIDE else MIN
        return Glow((b.left + b.right) / 2, cy, (b.width * 0.8f).coerceIn(min, MAX), ry.coerceIn(min, MAX))
    }

    /**
     * 저절로 고르는 자리. 주인공 옆에 비슷한 크기의 사람이 있으면 일행으로 보고 얼굴 높이에서 함께 밝힌다.
     * 한 사람만 밝히면 어깨를 맞댄 일행의 얼굴이 어두워진다. 찾은 것이 없으면 null.
     */
    fun auto(all: List<Subject>): Glow? {
        val main = SubjectDecoder.pick(all, null) ?: return null
        val party = if (main.kind != Subject.PERSON || main.box.area < CLOSE) emptyList()
            else all.filter { it.kind == Subject.PERSON && it.box.area / main.box.area > PARTY }
        if (party.size < 2) return of(main)
        val left = party.minOf { it.box.left }
        val right = party.maxOf { it.box.right }
        val face = party.map { it.box.top + it.box.height * 0.24f }.average().toFloat()
        val ry = party.map { it.box.height * 0.32f }.average().toFloat()
        return Glow((left + right) / 2, face, ((right - left) * 0.8f).coerceIn(MIN, MAX), ry.coerceIn(MIN, MAX))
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
        if (main.box.area < CLOSE) return false
        return people.any { it !== main && it.box.area / main.box.area in 0.12f..PARTY }
    }
}
