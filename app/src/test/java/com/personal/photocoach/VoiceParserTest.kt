package com.personal.photocoach

import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.coach.LayoutGuide
import com.personal.photocoach.data.Flash
import com.personal.photocoach.data.Looks
import com.personal.photocoach.data.Ratio
import com.personal.photocoach.voice.VoiceCmd
import com.personal.photocoach.voice.VoiceParser
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class VoiceParserTest {
    private fun asset(name: String) = File("src/main/assets/coach/$name").readText(Charsets.UTF_8)
    private val parser = VoiceParser(Looks.parse(asset("looks.json")))
    private fun lookOf(text: String) = parser.parse(text).filterIsInstance<VoiceCmd.SetLook>().firstOrNull()?.look

    @Test fun keepsCommandsThatWork() {
        assertEquals(1972, lookOf("1970년대 따뜻하게")?.year)
        assertTrue(VoiceCmd.Warm(1) in parser.parse("1970년대 따뜻하게"))
        assertEquals("f_wes", lookOf("웨스 앤더슨")?.id)
        assertEquals("y2026", lookOf("도시 초록으로 바꿔")?.id)
        assertEquals("f_matrix", lookOf("초록빛")?.id)
        assertEquals("s_gr", lookOf("리코 색감으로")?.id)
        assertEquals(
            listOf(VoiceCmd.Zoom(2f), VoiceCmd.Timer(3), VoiceCmd.Shoot),
            parser.parse("두배 줌하고 3초 뒤 찍어"),
        )
        assertEquals(listOf(VoiceCmd.Timer(10)), parser.parse("타이머 10초"))
        assertEquals(listOf(VoiceCmd.Timer(10)), parser.parse("십 초 타이머"))
        assertEquals(listOf(VoiceCmd.Timer(3)), parser.parse("삼 초"))
        assertEquals(listOf(VoiceCmd.SetRatio(Ratio.R1_1)), parser.parse("정사각형으로"))
        assertEquals(listOf(VoiceCmd.Mode(CaptureMode.PRO)), parser.parse("프로로 바꿔"))
    }

    /** 12-24: 색감을 부르는 말에 든 '따뜻' 은 색온도를 또 올리라는 말이 아니다 */
    @Test fun findsIphoneWarm() {
        for (text in listOf("아이폰", "아이폰 색감으로", "아이폰처럼 따뜻하게", "아이폰처럼 따듯한 색감", "아이폰 따뜻한 색")) {
            val cmds = parser.parse(text)
            assertEquals(text, "s_iphone", (cmds.singleOrNull() as? VoiceCmd.SetLook)?.look?.id)
        }
        assertEquals(listOf(VoiceCmd.Warm(1)), parser.parse("따뜻하게"))
    }

    @Test fun ignoresLookalikeWords() {
        for (text in listOf("이 초점 맞춰", "오 초밥 맛있겠다", "프로필 사진")) {
            assertEquals(text, emptyList<VoiceCmd>(), parser.parse(text))
        }
    }

    @Test fun understandsNightAndFilm() {
        assertEquals(listOf(VoiceCmd.Mode(CaptureMode.NIGHT)), parser.parse("야경"))
        assertEquals(listOf(VoiceCmd.Mode(CaptureMode.NIGHT)), parser.parse("밤 사진"))
        assertEquals("f_godard", lookOf("흑백 영화")?.id)
        assertEquals("y1930", lookOf("흑백")?.id)
        assertEquals(listOf(VoiceCmd.Warm(1)), parser.parse("노란 느낌"))
    }

    /** 12-24 QA: 조사가 끼거나 비슷한 말이 섞여도 반대로 하지 않는다 */
    @Test fun handlesParticlesAndLookalikes() {
        assertEquals(listOf(VoiceCmd.Timer(0), VoiceCmd.Shoot), parser.parse("바로 찍어"))
        for (text in listOf("플래시를 꺼", "플래시는 꺼줘", "플래시 좀 꺼", "플래시 꺼")) {
            assertEquals(text, listOf(VoiceCmd.SetFlash(com.personal.photocoach.data.Flash.OFF)), parser.parse(text))
        }
        assertEquals(listOf(VoiceCmd.SetFlash(com.personal.photocoach.data.Flash.ON)), parser.parse("플래시 켜"))
        assertEquals(listOf(VoiceCmd.Timer(0)), parser.parse("타이머를 꺼"))
        assertEquals(listOf(VoiceCmd.ClearLook), parser.parse("필터를 꺼"))
        assertEquals(listOf(VoiceCmd.ClearLook), parser.parse("색감을 빼줘"))
        assertEquals(listOf(VoiceCmd.Mode(CaptureMode.NIGHT)), parser.parse("야간 촬영 모드로"))
        assertFalse(VoiceCmd.Shoot in parser.parse("셔터 소리 꺼"))
        assertTrue(VoiceCmd.Shoot in parser.parse("촬영"))
        assertEquals(listOf(VoiceCmd.Zoom(1.5f)), parser.parse("일점오배"))
        assertEquals(listOf(VoiceCmd.Zoom(0.6f)), parser.parse("영점육배"))
        assertEquals(listOf(VoiceCmd.Timer(30)), parser.parse("삼십 초"))
        assertEquals(listOf(VoiceCmd.Timer(20)), parser.parse("이십 초"))
        assertEquals(listOf(VoiceCmd.Bright(-1)), parser.parse("너무 밝아"))
        assertEquals(listOf(VoiceCmd.Bright(1)), parser.parse("너무 어두워"))
    }

    private val on = VoiceCmd.SetFlash(com.personal.photocoach.data.Flash.ON)
    private val off = VoiceCmd.SetFlash(com.personal.photocoach.data.Flash.OFF)
    private val photo = VoiceCmd.Mode(CaptureMode.PHOTO)

    private fun same(want: List<VoiceCmd>, vararg texts: String) = texts.forEach { assertEquals(it, want, parser.parse(it)) }

    /** 12-28 검토: 끄라는 말에 켜지 않는다 */
    @Test fun turnsThingsOff() {
        same(listOf(off), "플래시 쓰지 마", "플래시 터뜨리지 마", "플래시 말고", "플래시 빼줘", "플래시 안 켜도 돼", "플래시 취소", "플래시 켜지 마", "플래시 자동 말고 꺼")
        same(listOf(on), "플래시 켜줘", "플래시 터뜨려", "플래시")
        same(listOf(VoiceCmd.Timer(0)), "타이머 취소", "타이머 쓰지 마", "타이머 빼줘", "타이머 해제", "타이머 그만")
        same(listOf(photo), "HDR 꺼줘", "야간 모드 꺼", "인물 모드 해제", "배경 흐림 꺼줘", "얼굴 보정 꺼", "프로 모드 끄기", "야간 모드 취소")
        same(listOf(photo, VoiceCmd.Shoot), "야간 모드 끄고 찍어")
        same(listOf(VoiceCmd.Mode(CaptureMode.PORTRAIT)), "야간 모드 말고 인물 모드")
        same(listOf(VoiceCmd.ClearLook), "흑백 꺼줘", "흑백 말고", "왕가위 색감 빼줘", "1970년대 취소", "필터 해제")
        assertEquals("f_wkw", lookOf("흑백 말고 왕가위")?.id)
        // 끄지 말라는 말에는 그대로 둔다
        same(listOf(VoiceCmd.Keep), "플래시 끄지 마", "타이머 끄지 마", "야간 모드 끄지 마", "필터 빼지 마")
        same(listOf(VoiceCmd.Shoot), "야간 모드 끄지 말고 찍어")
        // '엄마' 의 '마' 는 말라는 뜻이 아니다
        same(listOf(VoiceCmd.Mode(CaptureMode.PORTRAIT), VoiceCmd.Shoot), "인물 모드로 엄마 찍어줘", "인물 모드로 안경 찍어")
        same(listOf(VoiceCmd.Timer(3)), "타이머 10초 말고 3초")
        same(listOf(VoiceCmd.SetRatio(Ratio.R3_4)), "정사각형 말고 3대4")
        assertEquals(listOf(on, VoiceCmd.Shoot), parser.parse("플래시 켜고 마지막으로 찍어"))
    }

    @Test fun doesNotShootWhenToldNotTo() {
        same(emptyList(), "촬영하지 마", "촬영 취소", "촬영 그만", "찍어 주지 마", "찍지 마", "찍지 말고", "안 찍을래", "밤에는 어떻게 찍어?", "언제 찍어")
        same(emptyList(), "김치찌개 찍을 거야", "치즈케이크 맛있겠다")
        same(listOf(VoiceCmd.SetScene(com.personal.photocoach.data.Scene.FOOD)), "음식 모드로 김치찌개")
        same(listOf(VoiceCmd.Shoot), "찍자", "사진 찍자", "사진 찍기", "찍을게", "찍어 줘", "김치", "치즈", "하나 둘 셋 김치", "마지막으로 찍어")
    }

    @Test fun doesNotReadZoomInsideOtherWords() {
        same(listOf(VoiceCmd.Shoot), "이 배경으로 찍어줘", "세배하는 사진 찍어줘")
        same(emptyList(), "이 배경 좋아", "한 배경만", "이 배우 멋지다")
        same(listOf(VoiceCmd.Zoom(2f)), "두 배", "2배로", "이 배")
        same(listOf(VoiceCmd.Zoom(3f)), "세 배", "3배")
        same(listOf(VoiceCmd.Zoom(2f), VoiceCmd.Shoot), "두 배 하고 찍어")
        same(listOf(VoiceCmd.ZoomBy(1.5f)), "더 당겨", "확대", "줌 인")
        same(listOf(VoiceCmd.ZoomBy(1 / 1.5f)), "줌 빼줘", "축소")
    }

    @Test fun hearsLessAndNot() {
        same(listOf(VoiceCmd.Warm(-1)), "덜 따뜻하게", "따뜻하지 않게", "차갑게", "시원하게", "시원한 느낌")
        same(listOf(VoiceCmd.Warm(1)), "덜 차갑게", "따뜻한 색으로", "노랗게", "노란 색감")
        same(listOf(VoiceCmd.Bright(-1)), "조금 덜 밝게", "안 밝게", "밝지 않게", "어둡게", "너무 밝게 하지 마", "너무 밝아")
        same(listOf(VoiceCmd.Bright(1)), "너무 어둡게 하지 마", "덜 어둡게", "더 밝게", "어두워", "안 밝아", "너무 어두워 밝게 해줘")
        same(listOf(VoiceCmd.Shoot), "노란 꽃 찍어줘", "따뜻한 커피 찍어")
        same(listOf(VoiceCmd.SetScene(com.personal.photocoach.data.Scene.LANDSCAPE)), "시원한 바다")
    }

    /** 배율, 비율, 연도도 끄거나 바꾸라는 말을 알아듣는다 */
    @Test fun hearsOffForZoomRatioAndYear() {
        same(listOf(VoiceCmd.SetFlash(Flash.OFF)), "플래시 안 터지게", "플래시 안 터뜨리게", "플래시 터지지 않게")
        same(listOf(VoiceCmd.Timer(0)), "타이머 안 맞춰도 돼", "타이머 안 걸어도 돼")
        same(listOf(VoiceCmd.Keep), "확대하지 마", "당기지 마", "축소하지 마", "줌인 그만", "밝기 낮추지 마")
        same(listOf(VoiceCmd.Zoom(1f)), "광각 꺼", "망원 꺼줘", "줌 꺼", "넓게 말고 좁게", "확대 취소", "두 배 취소", "3배 꺼", "넓게 찍지 마")
        same(listOf(VoiceCmd.Zoom(3f)), "광각 말고 망원", "망원으로")
        same(listOf(VoiceCmd.ZoomBy(1 / 1.5f)), "줌 좀 빼줘", "줌 아웃")
        same(listOf(VoiceCmd.Shoot), "망원경 찍어줘", "망원동에서 찍어")
        same(parser.parse("1990년대"), "1970년대 말고 1990년대")
        same(listOf(VoiceCmd.ClearLook), "1970년대 말고")
        same(listOf(VoiceCmd.SetRatio(Ratio.R3_4)), "전체 화면 꺼", "정사각형 꺼", "전체 화면 말고 3대4")
        same(listOf(VoiceCmd.Bright(1)), "밝기 좀 올려줘", "밝기를 높여")
        same(listOf(VoiceCmd.Bright(-1)), "밝기 좀 내려줘", "밝기 줄여")
        // 앞에 말한 것이 아니라 바로 앞의 것을 끈다
        same(listOf(VoiceCmd.Mode(CaptureMode.NIGHT), VoiceCmd.SetFlash(Flash.OFF)), "야간 모드 플래시 꺼")
        same(listOf(VoiceCmd.Zoom(0.6f), VoiceCmd.Timer(0)), "광각 타이머 꺼")
        same(listOf(VoiceCmd.Timer(0), VoiceCmd.SetFlash(Flash.OFF)), "플래시랑 타이머 꺼")
    }

    /** 찍을 것이나 자리를 말했을 뿐인데 색감이 바뀌면 안 된다 */
    @Test fun doesNotPickLookFromThingsToShoot() {
        for (s in listOf("부모님 찍어줘", "계단에서 찍어", "초록 나무 찍어줘", "보라색 꽃 찍어줘", "후지산 찍어줘", "아이폰 찍어줘", "첫 사진 찍자", "모노레일 찍어줘", "파리에서 찍어줘"))
            assertEquals(s, listOf(VoiceCmd.Shoot), parser.parse(s))
        assertEquals(1999, lookOf("초록으로")?.year)
        assertEquals(2000, lookOf("홍콩 느낌으로 찍어줘")?.year)
        assertEquals(2016, lookOf("보라색으로 해줘")?.year)
        assertEquals("s_iphone", lookOf("아이폰처럼")?.id)
        assertEquals(1980, lookOf("복도")?.year)
        assertEquals(2001, lookOf("파리에서 찍은 것처럼")?.year)
        assertEquals(2026, lookOf("틸 색감으로")?.year)
        same(listOf(VoiceCmd.ClearLook), "초록 빼줘", "2011 정사각형 SNS 꺼줘")
    }

    /** 두 자리로 말한 수를 끝 글자만 읽지 않는다. 타이머는 30초까지만 센다 */
    @Test fun hearsWholeNumbers() {
        same(listOf(VoiceCmd.Timer(7), VoiceCmd.Shoot), "칠 초 뒤에 찍어", "일곱 초 뒤 찍어줘")
        same(listOf(VoiceCmd.Timer(15)), "타이머 십오 초", "타이머 열다섯 초", "타이머 15초")
        same(listOf(VoiceCmd.Timer(25)), "타이머 이십오 초")
        same(listOf(VoiceCmd.Timer(30)), "타이머 100초", "타이머 60초", "타이머 1분")
        same(listOf(VoiceCmd.Timer(30), VoiceCmd.Shoot), "1분 뒤에 찍어")
        same(listOf(VoiceCmd.Shoot), "3분 찍어줘", "생일 초 찍어줘")
        same(listOf(VoiceCmd.Zoom(15f)), "십오 배")
        same(listOf(VoiceCmd.Zoom(12f)), "열두 배")
        same(listOf(VoiceCmd.Zoom(25f)), "이십오 배")
        same(listOf(VoiceCmd.Zoom(50f)), "오십 배")
        same(listOf(VoiceCmd.Zoom(2f)), "많이 두 배")
        same(listOf(VoiceCmd.Zoom(20f)), "스무 배", "이십 배")
        same(listOf(VoiceCmd.Zoom(1.5f)), "일점오배")
    }

    @Test fun hearsWideRatioAndManual() {
        same(listOf(VoiceCmd.SetRatio(Ratio.R9_16)), "16대9로", "9대16")
        same(listOf(VoiceCmd.Mode(CaptureMode.PRO)), "수동으로", "프로 모드")
    }

    /** 화면에 적힌 예는 모두 알아듣는다 */
    @Test fun understandsEveryExampleItShows() {
        val shown = com.personal.photocoach.voice.VoiceExamples.flatMap { l -> Regex("\"([^\"]+)\"").findAll(l).map { it.groupValues[1] } } +
            com.personal.photocoach.voice.VOICE_HINT.removePrefix("예: ").split(", ") + listOf("두 배", "1970년대")
        assertTrue(shown.size > 15)
        for (s in shown) assertTrue(s, parser.parse(s).isNotEmpty())
        assertEquals(listOf(photo), parser.parse("인물 모드 꺼"))
    }

    /** 구도 문구가 하나라도 빠지면 카메라 화면이 멈추므로 여기서 막는다 */
    @Test fun framingCopyIsComplete() {
        val framing = JSONObject(asset("tips.json")).getJSONObject("framing")
        for (guide in LayoutGuide.entries) assertEquals(guide.name, 2, framing.getJSONArray(guide.name).length())
    }
}
