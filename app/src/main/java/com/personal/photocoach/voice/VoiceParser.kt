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

        // 원래대로
        if (eatAny("원래대로", "원본으로", "기본색") || eatRe(clearLookWord)) {
            out += VoiceCmd.ClearLook
        }

        // 비율은 색감 이름보다 먼저 ('정사각' 이 들어간 색감이 있다)
        val ratio = when {
            eatAny("정사각형", "정사각", "1대1", "일대일", "1:1", "11비율") -> Ratio.R1_1
            eatAny("9대16", "구대십육", "9:16", "세로로길게") -> Ratio.R9_16
            eatAny("3대4", "삼대사", "3:4", "4대3", "사대삼") -> Ratio.R3_4
            eatAny("꽉채워", "꽉차게", "전체화면", "풀화면", "화면꽉") -> Ratio.FULL
            else -> null
        }

        // 색감: 부르는 말 (긴 것부터)
        val wantFilm = t.contains("영화") || t.contains("감독")
        var look: Look? = null
        if (out.none { it is VoiceCmd.ClearLook }) {
            for ((alias, l) in aliasIndex) {
                if (t.contains(alias)) {
                    look = l
                    eat(alias)
                    break
                }
            }
            if (look == null) {
                val y = findYear(t)
                if (y != null) {
                    look = byYear(y.first, y.second, if (wantFilm) LookGroup.FILM else LookGroup.ERA)
                    eat(y.third)
                }
            }
        }
        look?.let { out += VoiceCmd.SetLook(it) }

        // 모드
        val mode = when {
            eatAny("야간모드", "야간", "밤모드", "나이트", "야경", "밤사진") -> CaptureMode.NIGHT
            eatAny("인물모드", "배경흐림", "배경흐리게", "아웃포커스", "보케") -> CaptureMode.PORTRAIT
            eatAny("hdr", "에이치디알", "에이치디아르") -> CaptureMode.HDR
            eatAny("얼굴보정", "뽀샵", "피부보정") -> CaptureMode.RETOUCH
            eatAny("프로모드", "수동모드") || proWord.find(t)?.let { eat(it.value) } == true -> CaptureMode.PRO
            eatAny("사진모드", "자동모드", "일반모드", "기본모드") -> CaptureMode.PHOTO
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
        } else if (eat("망원")) {
            out += VoiceCmd.Zoom(3f)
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
            eatAny("따뜻", "따듯", "노랗게", "노란", "포근") -> out += VoiceCmd.Warm(1)
            eatAny("차갑", "차게", "시원", "파랗게", "푸르게") -> out += VoiceCmd.Warm(-1)
        }
        when {
            // '너무 밝아' 는 불평이라 반대로
            eatAny("너무밝", "눈부셔", "밝기낮", "밝기내려", "밝기줄") -> out += VoiceCmd.Bright(-1)
            eatAny("너무어두", "너무어둡", "밝기올려", "밝기높") -> out += VoiceCmd.Bright(1)
            eatAny("밝게", "밝혀", "환하게", "밝아") -> out += VoiceCmd.Bright(1)
            eatAny("어둡게", "어둡", "어두워") -> out += VoiceCmd.Bright(-1)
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
        if (eatAny("찍어", "치즈", "찰칵", "김치", "셔터눌러", "셔터쳐") || eatRe(shootWord)) out += VoiceCmd.Shoot
        return out
    }

    /** 할 일을 사람 말로 (화면 알림) */
    fun describe(cmds: List<VoiceCmd>): String = cmds.joinToString(", ") { c ->
        when (c) {
            is VoiceCmd.SetLook -> c.look.title
            VoiceCmd.ClearLook -> "원래 색"
            is VoiceCmd.Mode -> c.mode.label
            is VoiceCmd.Zoom -> trimZoom(c.ratio) + "배"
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
            Regex("(\\d+(?:\\.\\d+)?)배").find(t)?.let { return it.groupValues[1].toFloat() to it.value }
            // '일점오배', '영점육배' (단일 글자 '오배' 보다 먼저)
            decimalZoom.find(t)?.let {
                val v = digitWords.getValue(it.groupValues[1]) + digitWords.getValue(it.groupValues[2]) / 10f
                return v to it.value
            }
            for ((w, v) in zoomWords) {
                val i = t.indexOf(w + "배")
                if (i >= 0) return v to (w + "배")
            }
            return null
        }

        private val clearLookWord = Regex("(필터|색감).{0,2}(꺼|끄|없|빼)")
        private val timerOffWord = Regex("타이머.{0,3}(꺼|끄|없|안)")
        private val flashAutoWord = Regex("플래[시쉬].{0,3}자동")
        private val flashOffWord = Regex("플래[시쉬].{0,3}(꺼|끄|없|안)")
        private val shootWord = Regex("촬영(?!모드|소리|기록|화면|설정)")

        private val digitWords = mapOf(
            "영" to 0, "일" to 1, "이" to 2, "삼" to 3, "사" to 4, "오" to 5, "육" to 6, "칠" to 7, "팔" to 8, "구" to 9,
        )
        private val decimalZoom = Regex("(영|일|이|삼|사|오)점(일|이|삼|사|오|육|칠|팔|구)배")

        /** '프로필', '프로그램' 은 프로 모드가 아니다 */
        private val proWord = Regex("프로(?!필|그램|젝트)")

        /** '이 초점', '오 초밥' 처럼 초로 시작하는 다른 말은 시간이 아니다 */
        private const val notSecond = "초(?!점|록|밥|콜|상|대|원|광)"

        private val secWords = listOf("이십" to 20, "스무" to 20, "삼십" to 30, "삼" to 3, "세" to 3, "오" to 5, "다섯" to 5, "십" to 10, "열" to 10, "이" to 2, "두" to 2)
            .sortedByDescending { it.first.length }

        /** (초, 먹을 글자) */
        fun findSeconds(t: String): Pair<Int, String>? {
            Regex("(\\d{1,2})초").find(t)?.let { return it.groupValues[1].toInt() to it.value }
            for ((w, v) in secWords) {
                if (Regex(w + notSecond).containsMatchIn(t)) return v to (w + "초")
            }
            return null
        }
    }
}
