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

    /** 주인공 넓이의 이만큼보다 크면 일행 */
    private const val PARTY = 0.5f

    /** 주인공과 겹쳐 있으면 이만큼만 되어도 일행. 손잡은 아이나 어깨 뒤의 친구 */
    private const val TOUCH = 0.2f

    fun of(s: Subject): Glow {
        val b = s.box
        // 서 있는 사람은 온몸이 아니라 얼굴과 가슴. 밝은 바지나 바닥으로 눈이 내려가지 않게
        val standing = s.kind == Subject.PERSON && b.height > b.width * 1.2f
        val cy = if (standing) b.top + b.height * 0.24f else (b.top + b.bottom) / 2
        val ry = if (standing) b.height * 0.32f else b.height * 0.55f
        val min = if (b.area < CLOSE) WIDE else MIN
        return Glow((b.left + b.right) / 2, cy, (b.width * 0.8f).coerceIn(min, MAX), ry.coerceIn(min, MAX))
    }

    /** 함께 밝힐 만한 갈래: 사람과 동물, 상 위의 것, 나머지는 같은 종류끼리 */
    private fun family(kind: Int) = when (kind) {
        Subject.PERSON, in 15..24 -> -1
        in 43..60 -> -2
        else -> kind
    }

    /**
     * 주인공과 그 일행. 크기가 비슷하거나, 작아도 주인공과 겹쳐 있으면 일행으로 본다.
     * 모르는 사람이 바로 뒤에 겹쳐 서면 일행으로 잘못 본다. 아이를 모르는 사람이라고 하는 것보다 낫다.
     */
    private fun party(all: List<Subject>, main: Subject): List<Subject> = all.filter {
        val a = it.box
        val b = main.box
        val near = it.kind == Subject.PERSON && main.kind == Subject.PERSON &&
            minOf(a.right, b.right) - maxOf(a.left, b.left) > 0.03f && minOf(a.bottom, b.bottom) > maxOf(a.top, b.top)
        it === main || family(it.kind) == family(main.kind) && a.area / b.area > (if (near) TOUCH else PARTY)
    }

    /** 화면 아래에서 올라온 손이나 팔도 사람으로 찾는다. 이때 주인공은 손에 든 것 */
    private fun hand(s: Subject) = s.kind == Subject.PERSON && s.box.area >= CLOSE && s.box.bottom > 0.97f && s.box.top > 0.5f

    /** 주인공과 그 일행. 찾은 것이 없으면 빈 목록 */
    fun who(all: List<Subject>): List<Subject> {
        val main = SubjectDecoder.pick(all, null) ?: return emptyList()
        return if (hand(main)) listOf(main) else party(all, main)
    }

    /**
     * 저절로 고르는 자리. 일행이 있으면 함께 밝힌다. 한 사람만 밝히면 곁에 있는 일행의 얼굴이 어두워진다.
     * 손이 주인공으로 잡히면 손끝 둘레를 밝힌다. 찾은 것이 없으면 null.
     */
    fun auto(all: List<Subject>): Glow? {
        val main = SubjectDecoder.pick(all, null) ?: return null
        if (hand(main)) return Glow((main.box.left + main.box.right) / 2, main.box.top, 0.3f, 0.35f)
        val party = party(all, main)
        if (party.size < 2) return of(main)
        val each = party.map(::of)
        val left = party.minOf { it.box.left }
        val right = party.maxOf { it.box.right }
        val top = each.minOf { it.y }
        val low = each.maxOf { it.y }
        // 키가 다른 일행은 두 얼굴에 다 닿게 세로로 늘린다
        // 멀리 있는 둘도 혼자일 때처럼 넓게. 좁으면 파란 하늘에 둥근 자국이 보인다
        val least = if (party.all { it.box.area < CLOSE }) WIDE else MIN
        val ry = each.map { it.ry }.average().toFloat() + (low - top) / 2
        return Glow((left + right) / 2, (top + low) / 2, ((right - left) * 0.8f).coerceIn(least, MAX), ry.coerceIn(least, MAX))
    }

    /** 손으로 고른 자리. 그 자리에 찾은 것이 있으면 그것, 없으면 누른 곳 둘레 */
    fun at(all: List<Subject>, p: Spot): Glow =
        all.filter { it.box.has(p) }.minByOrNull { it.box.area }?.let(::of) ?: Glow(p.x, p.y, 0.24f, 0.2f)

    /**
     * 일행이 아닌 사람이 눈길을 뺏을 만한가. 아주 작으면 풍경으로 보고, 일행이 셋이 넘으면 단체 사진으로 본다.
     * 주인공이 사람일 때만 말한다.
     */
    fun crowd(all: List<Subject>): Boolean {
        val people = all.filter { it.kind == Subject.PERSON }
        val main = SubjectDecoder.pick(people, null) ?: return false
        if (main.box.area < CLOSE || hand(main)) return false
        val party = party(people, main)
        return party.size < 3 && people.any { it !in party && it.box.area / main.box.area > 0.12f }
    }
}
