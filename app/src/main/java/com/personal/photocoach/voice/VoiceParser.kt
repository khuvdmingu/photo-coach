package com.personal.photocoach.voice

import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.data.Flash
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.LookGroup
import com.personal.photocoach.data.Ratio
import com.personal.photocoach.data.Scene
import kotlin.math.abs

/** 말 한마디에서 뽑은 할 일 */
sealed interface VoiceCmd {
    data class SetLook(val look: Look) : VoiceCmd
    data object ClearLook : VoiceCmd
    data class Mode(val mode: CaptureMode) : VoiceCmd
    data class Zoom(val ratio: Float) : VoiceCmd
    /** 지금 배율의 몇 배로. 1 보다 크면 당기고 작으면 넓힌다 */
    /** 하던 대로 둔다 */
    data object Keep : VoiceCmd
    data class ZoomBy(val factor: Float) : VoiceCmd
    /** +1 따뜻하게, -1 차갑게 */
    data class Warm(val dir: Int) : VoiceCmd
    /** +1 밝게, -1 어둡게 */
    data class Bright(val dir: Int) : VoiceCmd
    data class Timer(val seconds: Int) : VoiceCmd
    data class SetFlash(val flash: Flash) : VoiceCmd
    data class SetRatio(val ratio: Ratio) : VoiceCmd
    data class SetScene(val scene: Scene) : VoiceCmd
    data object Shoot : VoiceCmd
}

/**
 * 한국어 한마디를 할 일 목록으로 바꾼다. 인터넷 없이 글자만 본다.
 * "1970년대 따뜻하게", "웨스 앤더슨 색감으로 두 배", "야간 모드 3초 뒤 찍어" 처럼 섞어 말해도 된다.
 * 순서: 원래대로 → 색감 이름(가장 긴 말) → 연도 → 모드 → 배율 → 타이머 → 플래시 → 비율 → 색온도, 밝기 → 장면 → 찍기
 */
class VoiceParser(private val looks: List<Look>) {
    private val aliasIndex: List<Pair<String, Look>> = looks
        .flatMap { l -> (l.aliases + l.title).map { norm(it) to l } }
        .filter { it.first.length >= 2 }
        .sortedByDescending { it.first.length }

    fun parse(raw: String): List<VoiceCmd> {
        var t = norm(raw)
        val out = mutableListOf<VoiceCmd>()
        fun eat(word: String): Boolean {
            val i = t.indexOf(word)
            if (i < 0) return false
            t = t.removeRange(i, i + word.length)
            return true
        }
        fun eatAny(vararg words: String): Boolean = words.any { eat(it) }
        /** 조사가 끼어도 ('플래시를 꺼', '타이머 좀 꺼') 잡는다 */
        fun eatRe(re: Regex): Boolean {
            val m = re.find(t) ?: return false
            t = t.removeRange(m.range)
            return true
        }

        // "야간 모드 끄지 마": 하던 대로 두라는 말이다. 거기까지는 아무것도 하지 않는다
        val kept = eatRe(keepWord)

        // 원래대로
        if (eatAny("원래대로", "원본으로", "기본색", "원래색") || eatRe(clearLookWord)) {
            out += VoiceCmd.ClearLook
        }

        // "2011 정사각형 SNS 꺼": 색감 이름에 든 '정사각형' 은 비율이 아니다
        t = t.replace(snsOffWord, "sns")
        // "플래시랑 타이머 꺼": 둘 다 끄라는 말이다
        t = t.replace(bothOffWord, "$1꺼")
        // "광각 꺼", "망원 말고": 1배로 돌아간다. "확대하지 마": 배율을 그대로 둔다
        val plainZoom = eatRe(zoomOffWord)
        val held = eatRe(zoomKeepWord)

        // 찍지 말라는 말은 맨 먼저 뺀다. 남은 '찍', '촬영' 만 찍으라는 말이다
        while (eatRe(noShootWord)) Unit
        // "10초 말고 3초", "정사각형 말고 3대4": 말고 앞의 것은 버린다
        while (eatRe(insteadWord)) Unit

        // "전체 화면 꺼": 카메라의 본래 비율로 돌아간다. 다른 비율도 말했으면 그쪽이다
        val plainRatio = eatRe(ratioOffWord)
        // 비율은 색감 이름보다 먼저 ('정사각' 이 들어간 색감이 있다)
        val ratio = when {
            eatAny("정사각형", "정사각", "1대1", "일대일", "1:1", "11비율") -> Ratio.R1_1
            eatAny("9대16", "구대십육", "9:16", "16대9", "십육대구", "16:9", "세로로길게") -> Ratio.R9_16
            eatAny("3대4", "삼대사", "3:4", "4대3", "사대삼") -> Ratio.R3_4
            eatAny("꽉채워", "꽉차게", "전체화면", "풀화면", "화면꽉") -> Ratio.FULL
            plainRatio -> Ratio.R3_4
            else -> null
        }

        // 색감: 부르는 말 (긴 것부터)
        val wantFilm = t.contains("영화") || t.contains("감독")
        var look: Look? = null
        if (out.none { it is VoiceCmd.ClearLook }) {
            // "흑백 꺼줘", "흑백 말고 폴라로이드": 끄라는 이름은 고르지 않는다
            var off = false
            for ((alias, _) in aliasIndex) {
                val i = t.indexOf(alias)
                val m = if (i < 0) null else lookOffTail.find(t.substring(i + alias.length))
                if (m != null) {
                    t = t.removeRange(i, i + alias.length + m.value.length)
                    off = true
                }
            }
            for ((alias, l) in aliasIndex) {
                val i = t.indexOf(alias)
                // "부모님 찍어줘", "계단에서 찍어" 는 찍을 것이나 자리를 말한 것이다
                if (i >= 0 && (alias !in everyday || asLook.containsMatchIn(t.substring(i + alias.length)))) {
                    look = l
                    eat(alias)
                    break
                }
            }
            // "1970년대 말고 1990년대": 끄라는 때를 빼고 남은 말에서 다시 찾는다
            while (look == null) {
                val y = findYear(t) ?: break
                val i = t.indexOf(y.third)
                val m = lookOffTail.find(t.substring(i + y.third.length))
                if (m != null) {
                    t = t.removeRange(i, i + y.third.length + m.value.length)
                    off = true
                } else {
                    look = byYear(y.first, y.second, if (wantFilm) LookGroup.FILM else LookGroup.ERA)
                    eat(y.third)
                }
            }
            if (off && look == null) out += VoiceCmd.ClearLook
        }
        look?.let { out += VoiceCmd.SetLook(it) }

        // 모드. 끄라는 말이면 사진 모드로 돌아간다 ("야간 모드 말고 인물 모드" 는 인물)
        val leaving = eatRe(modeOffWord)
        val mode = when {
            eatAny("야간모드", "야간", "밤모드", "나이트", "야경", "밤사진") -> CaptureMode.NIGHT
            eatAny("인물모드", "배경흐림", "배경흐리게", "아웃포커스", "보케") -> CaptureMode.PORTRAIT
            eatAny("hdr", "에이치디알", "에이치디아르") -> CaptureMode.HDR
            eatAny("얼굴보정", "뽀샵", "피부보정") -> CaptureMode.RETOUCH
            eatAny("프로모드", "수동모드", "수동으로") || proWord.find(t)?.let { eat(it.value) } == true -> CaptureMode.PRO
            eatAny("사진모드", "자동모드", "일반모드", "기본모드") -> CaptureMode.PHOTO
            leaving -> CaptureMode.PHOTO
            else -> null
        }
        mode?.let { out += VoiceCmd.Mode(it) }

        // 배율
        val zoom = findZoom(t)
        if (zoom != null) {
            out += VoiceCmd.Zoom(zoom.first)
            eat(zoom.second)
        } else if (eat("초광각") || eat("광각") || eat("넓게")) {
            out += VoiceCmd.Zoom(0.6f)
        } else if (eatRe(teleWord)) {
            out += VoiceCmd.Zoom(3f)
        } else if (eatRe(zoomOutWord)) {
            out += VoiceCmd.ZoomBy(1 / 1.5f)
        } else if (eatAny("더당겨", "당겨줘", "확대", "줌인", "줌해")) {
            out += VoiceCmd.ZoomBy(1.5f)
        } else if (plainZoom) {
            out += VoiceCmd.Zoom(1f)
        }

        // 타이머
        val sec = findSeconds(t)
        when {
            eatRe(timerOffWord) -> out += VoiceCmd.Timer(0)
            // '바로 찍어' 는 타이머를 끄고 찍기도 한다. '찍' 은 남겨 둔다
            t.contains("바로찍") -> {
                eat("바로")
                out += VoiceCmd.Timer(0)
            }
            sec != null -> {
                out += VoiceCmd.Timer(sec.first)
                eat(sec.second)
            }
            eat("타이머") -> out += VoiceCmd.Timer(3)
        }

        // 플래시
        when {
            eatRe(flashAutoWord) -> out += VoiceCmd.SetFlash(Flash.AUTO)
            eatRe(flashOffWord) -> out += VoiceCmd.SetFlash(Flash.OFF)
            eatAny("플래시켜", "플래시켬", "플래쉬켜", "플래시", "플래쉬") -> out += VoiceCmd.SetFlash(Flash.ON)
        }

        ratio?.let { out += VoiceCmd.SetRatio(it) }

        // 색온도, 밝기
        when {
            // '덜 따뜻하게', '따뜻하지 않게' 는 반대로
            eatRe(lessWarm) -> out += VoiceCmd.Warm(-1)
            eatRe(lessCool) -> out += VoiceCmd.Warm(1)
            eatRe(warmWord) -> out += VoiceCmd.Warm(1)
            eatRe(coolWord) -> out += VoiceCmd.Warm(-1)
        }
        when {
            eatRe(lessBright) -> out += VoiceCmd.Bright(-1)
            eatRe(lessDark) -> out += VoiceCmd.Bright(1)
            // '너무 밝아' 는 불평이라 반대로
            eatAny("너무밝", "눈부셔") || eatRe(brightDown) -> out += VoiceCmd.Bright(-1)
            eatAny("너무어두", "너무어둡") || eatRe(brightUp) -> out += VoiceCmd.Bright(1)
            // '얼굴이 어두워', '안 밝아' 도 불평이다. 바라는 말은 '밝게', '어둡게' 처럼 '게' 로 끝난다
            eatAny("안밝아", "밝지않아") -> out += VoiceCmd.Bright(1)
            eatAny("안어두워", "어둡지않아") -> Unit
            eatRe(brightWord) -> out += VoiceCmd.Bright(1)
            eatAny("어둡게", "어두운느낌") -> out += VoiceCmd.Bright(-1)
            eatAny("어두워", "어둡") -> out += VoiceCmd.Bright(1)
            eatAny("밝아") -> out += VoiceCmd.Bright(-1)
        }

        // 장면
        val scene = when {
            eatAny("전신", "다리길", "키크게", "온몸") -> Scene.FULLBODY
            eatAny("음식", "먹방", "요리", "카페") -> Scene.FOOD
            eatAny("여행", "관광") -> Scene.TRAVEL
            eatAny("오브제", "물건", "제품", "소품", "정물") -> Scene.OBJECT
            eatAny("풍경", "하늘", "바다", "노을") -> Scene.LANDSCAPE
            eatAny("인물", "사람", "얼굴") -> Scene.PEOPLE
            else -> null
        }
        scene?.let { out += VoiceCmd.SetScene(it) }

        // '촬영 모드', '셔터 소리' 는 찍으라는 말이 아니다
        if (eatAny("찰칵", "셔터눌러", "셔터쳐") || eatRe(shootWord)) out += VoiceCmd.Shoot
        // 그대로 두라는 말뿐이면 모르는 말이 아니라 알아들은 것이다
        if (out.isEmpty() && (kept || held)) out += VoiceCmd.Keep
        return out
    }

    /** 할 일을 사람 말로 (화면 알림) */
    fun describe(cmds: List<VoiceCmd>): String = cmds.joinToString(", ") { c ->
        when (c) {
            is VoiceCmd.SetLook -> c.look.title
            VoiceCmd.ClearLook -> "원래 색"
            is VoiceCmd.Mode -> c.mode.label
            is VoiceCmd.Zoom -> trimZoom(c.ratio) + "배"
            VoiceCmd.Keep -> "그대로 둘게요"
            is VoiceCmd.ZoomBy -> if (c.factor > 1f) "더 당기기" else "더 넓게"
            is VoiceCmd.Warm -> if (c.dir > 0) "따뜻하게" else "차갑게"
            is VoiceCmd.Bright -> if (c.dir > 0) "밝게" else "어둡게"
            is VoiceCmd.Timer -> if (c.seconds == 0) "타이머 끔" else "타이머 ${c.seconds}초"
            is VoiceCmd.SetFlash -> "플래시 " + c.flash.label
            is VoiceCmd.SetRatio -> "비율 " + c.ratio.label
            is VoiceCmd.SetScene -> c.scene.label
            VoiceCmd.Shoot -> "찍기"
        }
    }

    private fun trimZoom(z: Float): String = if (z == z.toInt().toFloat()) z.toInt().toString() else "%.1f".format(z)

    /** 해(또는 연대)에 가장 가까운 색감. 연대면 그 10년 안을 먼저 본다 */
    private fun byYear(year: Int, decade: Boolean, prefer: LookGroup): Look? {
        val target = if (decade) year + 5 else year
        fun pick(pool: List<Look>) = pool.minByOrNull { abs(it.year - target) }
        if (decade) {
            val inDecade = looks.filter { it.year in year..(year + 9) }
            pick(inDecade.filter { it.group == prefer })?.let { return it }
            pick(inDecade)?.let { return it }
        }
        return pick(looks.filter { it.group == prefer }) ?: pick(looks)
    }

    companion object {
        fun norm(s: String): String = s.lowercase().replace(Regex("[\\s,!?~'\"]|\\.(?!\\d)"), "")

        private val tens = mapOf(
            "십" to 10, "이십" to 20, "삼십" to 30, "사십" to 40, "오십" to 50,
            "육십" to 60, "칠십" to 70, "팔십" to 80, "구십" to 90,
        )
        private val ones = mapOf(
            "일" to 1, "이" to 2, "삼" to 3, "사" to 4, "오" to 5, "육" to 6, "칠" to 7, "팔" to 8, "구" to 9,
        )

        /** (해, 연대인가, 먹을 글자) */
        fun findYear(t: String): Triple<Int, Boolean, String>? {
            Regex("(1[5-9]\\d{2}|20[0-3]\\d)년대").find(t)?.let {
                return Triple(it.groupValues[1].toInt() / 10 * 10, true, it.value)
            }
            Regex("(1[5-9]\\d{2}|20[0-3]\\d)년?").find(t)?.let {
                if (!t.startsWith("배", it.range.last + 1) && !t.startsWith("초", it.range.last + 1)) {
                    return Triple(it.groupValues[1].toInt(), false, it.value)
                }
            }
            Regex("(\\d{2})년대").find(t)?.let {
                val n = it.groupValues[1].toInt()
                return Triple(if (n >= 30) 1900 + n else 2000 + n, true, it.value)
            }
            Regex("(1[5-9]|2[01])세기").find(t)?.let {
                val c = it.groupValues[1].toInt()
                return Triple((c - 1) * 100 + 50, false, it.value)
            }
            Regex("(이천|2천)(십|이십)?년대").find(t)?.let {
                val add = when (it.groupValues[2]) {
                    "십" -> 10
                    "이십" -> 20
                    else -> 0
                }
                return Triple(2000 + add, true, it.value)
            }
            Regex("(천구백|천팔백)?(이십|삼십|사십|오십|육십|칠십|팔십|구십)년대").find(t)?.let {
                val base = if (it.groupValues[1] == "천팔백") 1800 else 1900
                return Triple(base + (tens[it.groupValues[2]] ?: 0), true, it.value)
            }
            Regex("천(팔|구)백(이십|삼십|사십|오십|육십|칠십|팔십|구십)?(일|이|삼|사|오|육|칠|팔|구)?년").find(t)?.let {
                val base = if (it.groupValues[1] == "팔") 1800 else 1900
                val y = base + (tens[it.groupValues[2]] ?: 0) + (ones[it.groupValues[3]] ?: 0)
                return Triple(y, false, it.value)
            }
            return null
        }

        private val zoomWords = listOf(
            "영점육" to 0.6f, "반" to 0.6f, "한" to 1f, "일" to 1f, "두" to 2f, "이" to 2f, "세" to 3f, "삼" to 3f,
            "네" to 4f, "사" to 4f, "다섯" to 5f, "오" to 5f, "열" to 10f, "십" to 10f, "스무" to 20f, "이십" to 20f,
            "삼십" to 30f, "백" to 100f,
        ).sortedByDescending { it.first.length }

        /** (배율, 먹을 글자) */
        fun findZoom(t: String): Pair<Float, String>? {
            Regex("(\\d+(?:\\.\\d+)?)$times").find(t)?.let { return it.groupValues[1].toFloat() to it.value }
            // '일점오배', '영점육배' (단일 글자 '오배' 보다 먼저)
            decimalZoom.find(t)?.let {
                val v = digitWords.getValue(it.groupValues[1]) + digitWords.getValue(it.groupValues[2]) / 10f
                return v to it.value
            }
            compound(t, times)?.let { return it.first.toFloat() to it.second }
            for ((w, v) in zoomWords) {
                // '세배하는 사진', '세뱃돈' 은 3배가 아니다
                val more = if (w == "세") "(?!하는|하러|하고있|드리|돈)" else ""
                if (Regex(w + times + more).containsMatchIn(t)) return v to (w + "배")
            }
            return null
        }

        /** 배율의 '배'. '이 배경', '한 배우' 는 배율이 아니다 */
        private const val times = "배(?!경|우|치|터|달|낭|추|열|고파|송)"

        /** 끄거나 말라는 말. 새로 생각나면 여기 한 곳에만 더한다. '마' 는 '엄마', '안' 은 '안경' 에도 있어 앞뒤를 같이 본다 */
        private const val off = "(?:꺼|끄|끔|없|빼|취소|해제|그만|말고|말아|켜?지(?:마|말|않)|안(?=써|쓸|쓰|켜|할|해|하|돼|되|필요|터(?!져|졌|진)|맞|걸|눌|누르))"

        /** 이름과 끄는 말 사이. '플래시 켜고 마지막에' 처럼 켜라는 말이 끼거나, '야간 모드 플래시 꺼' 처럼 다른 것을 끄라는 말이면 아니다 */
        private const val gap = "(?:(?!켜|초|\\d|찍|촬영|플래[시쉬]|타이머|필터|색감).)"

        /** 색감을 부르는 말이지만 평소에는 찍을 것이나 자리를 가리키는 말. 색감답게 말했을 때만([asLook]) 고른다 */
        private val everyday = setOf(
            "부모님", "계단", "복도", "사막", "파리", "홍콩", "동화", "아가씨", "웨딩", "세븐", "네온", "매직아워", "소실점", "대칭",
            "어두운방", "첫사진", "거리사진", "잡지사진", "여행영상", "모노", "즉석", "후지", "리코", "청량", "주네", "아이폰",
            "초록", "녹색", "갈색", "보라", "주황", "오렌지", "원색", "청록",
        )
        private val asLook = Regex("^(?:$|느낌|색(?:$|감|으로|로|입|을|톤)|빛으로|필터|필름|효과|톤|풍(?!경|선)|영화|스타일|감성|분위기|시절|처럼|에서찍은(?:것|거|듯|느낌)|같[은이]|으로|로(?!고)|해|적용|입혀|바꿔)")
        private val snsOffWord = Regex("(?:2011년?)?정사각형?sns(?=$gap{0,3}$off)")

        private val bothOffWord = Regex("(플래[시쉬]|타이머|필터|색감)(?:이?랑|하고|와|과)(?=(?:플래[시쉬]|타이머|필터|색감)$gap{0,4}$off)")
        private val zoomOffWord = Regex("(?:(?:초?광각|망원(?!경|동|시장)|넓게|줌(?!빼|좀빼|인|아웃))(?:$gap{0,3}$off|(?:으?로)?찍지(?:마|말)))|(?:확대|줌인)(?:를|을|좀)?(?:꺼|끄|취소|해제)|(?:\\d+(?:\\.\\d+)?|[영일이삼사오육칠팔구십한두세네열점]+|다섯|스무)배(?:꺼|끄|취소|해제)")
        private val zoomKeepWord = Regex("밝기.{0,2}(?:올리|높이|키우|낮추|내리|줄이)지(?:마|말)|(?:더|그만)?(?:확대|축소|줌인|줌아웃|당기|당겨)$gap{0,2}(?:지(?:마|말|않)|그만|말고|안(?=해|하|돼|되))|(?:그만|안)(?:확대|축소|당겨|당기)[가-힣]?")
        private val zoomOutWord = Regex("줌(?:좀|을)?빼|축소|줌아웃")
        private val teleWord = Regex("망원(?!경|동|시장)")
        private val ratioOffWord = Regex("(?:정사각형?|전체화면|풀화면|꽉채우|꽉채워|꽉차게|화면꽉)$gap{0,3}$off")
        private val brightUp = Regex("밝기.{0,2}(?:올(?!리지)|높(?!이지)|키(?!우지))")
        private val brightDown = Regex("밝기.{0,2}(?:낮(?!추지)|내(?!리지)|줄(?!이지))")

        private val keepWord = Regex("^.*?(끄|빼|없애|취소하|해제하)지(말고|말아|마|않)")
        private val insteadWord = Regex("((\\d+(\\.\\d+)?|[영일이삼사오육칠팔구십한두세네열점]+|다섯|스무)(초|배)|정사각형?|\\d+대\\d+|전체화면)말고")

        private val clearLookWord = Regex("(필터|색감)$gap{0,3}$off")
        private val lookOffTail = Regex("^(?:색감|필터|색|효과|느낌|영화|필름)?(?:을|를|은|는|좀)?$off")
        private val timerOffWord = Regex("타이머$gap{0,4}$off")
        private val flashAutoWord = Regex("플래[시쉬].{0,3}자동(?!말고)")
        private val flashOffWord = Regex("플래[시쉬]$gap{0,4}$off")
        private val modeOffWord = Regex(
            "(야간|밤모드|나이트|야경|인물모드|배경흐림|배경흐리게|아웃포커스|보케|hdr|에이치디알|에이치디아르|얼굴보정|뽀샵|피부보정|프로모드|수동모드)(모드)?$gap{0,3}$off",
        )

        /** '촬영하지 마', '찍어 주지 마', '안 찍을래' */
        private val noShootWord = Regex("(찍|촬영)(어|하)?주?(지|기|을)?(는|은|좀)?(말|않|취소|그만|중지|마(?!지막|이크|음|치))|(안|그만)(찍|촬영)|(어떻게|언제|어디서|왜|뭘)(찍|촬영)어?")

        /** 사진을 찍자는 말. '촬영 모드', '김치찌개', '치즈케이크' 는 아니다 */
        private val shootWord = Regex(
            "촬영(?!모드|소리|기록|화면|설정)|찍(어(?!둔|놓)|자|기(?!모드|설정)|을게|을래)|김치(?!찌개|볶음|전|찜|국|냉면|만두|우동|말이)|치즈(?!케|버|돈|볼|스틱|피자|라면|김밥|떡)",
        )

        /** 물건을 꾸미는 말('노란 꽃', '시원한 바다')은 색을 바꾸라는 말이 아니다 */
        private const val asked = "(?!한(?!느낌|색|톤|빛|분위기|필터|사진))"
        private val warmWord = Regex("(따뜻|따듯|포근)$asked|노랗게|노란(?=느낌|빛|톤|색감|색으로|필터|$)")
        private val coolWord = Regex("(차갑|차게|시원)$asked|파랗게|푸르게")

        private fun less(stem: String) = Regex("(덜|안)($stem)|($stem)(하?게)?하?지(않|말|마)")
        private val lessWarm = less("따뜻|따듯|노랗|포근")
        private val lessCool = less("차갑|차게|시원|파랗")
        private val lessBright = Regex("(덜|안)(밝게|환하게)|(밝|환하)(게하)?지(않게|말|마)")
        private val lessDark = Regex("(덜|안)어둡게|어둡(게하)?지(않게|말|마)")
        private val brightWord = Regex("밝게|밝은느낌|밝혀|밝아지게|밝아져|환하게(?!웃)")

        private val digitWords = mapOf(
            "영" to 0, "일" to 1, "이" to 2, "삼" to 3, "사" to 4, "오" to 5, "육" to 6, "칠" to 7, "팔" to 8, "구" to 9,
        )
        private val decimalZoom = Regex("(영|일|이|삼|사|오)점(일|이|삼|사|오|육|칠|팔|구)$times")

        /** '프로필', '프로그램' 은 프로 모드가 아니다 */
        private val proWord = Regex("프로(?!필|그램|젝트)")

        /** '이 초점', '오 초밥' 처럼 초로 시작하는 다른 말은 시간이 아니다 */
        private const val notSecond = "초(?!점|록|밥|콜|상|대|원|광)"

        private val secWords = listOf("이십" to 20, "스무" to 20, "삼십" to 30, "삼" to 3, "세" to 3, "오" to 5, "다섯" to 5, "십" to 10, "열" to 10, "이" to 2, "두" to 2,
            // '일', '한', '구' 는 뺀다. '생일 초', '진한 초코', '친구 초대' 가 시간이 된다
            "네" to 4, "사" to 4, "여섯" to 6, "육" to 6, "일곱" to 7, "칠" to 7, "여덟" to 8, "팔" to 8, "아홉" to 9)
            .sortedByDescending { it.first.length }

        /** 타이머가 셀 수 있는 가장 긴 시간 */
        private const val MOST_SECONDS = 30

        private val native = mapOf("한" to 1, "두" to 2, "세" to 3, "네" to 4, "다섯" to 5, "여섯" to 6, "일곱" to 7, "여덟" to 8, "아홉" to 9)

        /** '십오', '이십오', '열두' 처럼 두 자리로 말한 수. 끝 글자만 읽으면 '십오 초' 가 5초가 된다. (수, 먹을 글자) */
        private fun compound(t: String, unit: String): Pair<Int, String>? {
            Regex("([이삼사오육칠팔구]?)십([일이삼사오육칠팔구]?)$unit").find(t)?.let {
                val (a, b) = it.destructured
                return (digitWords[a] ?: 1) * 10 + (digitWords[b] ?: 0) to it.value
            }
            Regex("(열|스물)(다섯|여섯|일곱|여덟|아홉|한|두|세|네)$unit").find(t)?.let {
                val (a, b) = it.destructured
                return (if (a == "열") 10 else 20) + native.getValue(b) to it.value
            }
            return null
        }

        /** (초, 먹을 글자) */
        fun findSeconds(t: String): Pair<Int, String>? {
            Regex("(?<!\\d)(\\d{1,3})초").find(t)?.let { return it.groupValues[1].toInt().coerceAtMost(MOST_SECONDS) to it.value }
            // '3분 찍어줘' 는 세 사람이다. 기다리라는 말일 때만 시간으로 읽는다
            Regex("(?<!\\d)(\\d{1,2})분(?=뒤|후|있다|타이머)|(?<=타이머)(\\d{1,2})분").find(t)?.let {
                val n = it.groupValues[1].ifEmpty { it.groupValues[2] }.toInt()
                return (n * 60).coerceAtMost(MOST_SECONDS) to it.value
            }
            compound(t, notSecond)?.let { return it.first.coerceAtMost(MOST_SECONDS) to it.second }
            for ((w, v) in secWords) {
                if (Regex(w + notSecond).containsMatchIn(t)) return v to (w + "초")
            }
            return null
        }
    }
}

/** 설정에 보이는 말의 예. 모두 알아듣는지 VoiceParserTest 가 본다 */
val VoiceExamples = listOf(
    "\"1970년대\", \"1880년 세피아\", \"옛날 일회용 카메라\"",
    "\"웨스 앤더슨\", \"왕가위 색감\", \"기생충\"",
    "\"따뜻하게\", \"덜 밝게\", \"원래대로\"",
    "\"야간 모드\", \"인물 모드 꺼\", \"두 배\", \"더 당겨\"",
    "\"정사각형\", \"3초 뒤 찍어\", \"플래시 꺼\"",
)

/** 듣는 동안 마이크 카드에 보이는 예 */
const val VOICE_HINT = "예: 1970년대 따뜻하게, 웨스 앤더슨, 야간 모드, 두 배, 3초 뒤 찍어"
