package com.personal.photocoach

import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.coach.LayoutGuide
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

    /** 구도 문구가 하나라도 빠지면 카메라 화면이 멈추므로 여기서 막는다 */
    @Test fun framingCopyIsComplete() {
        val framing = JSONObject(asset("tips.json")).getJSONObject("framing")
        for (guide in LayoutGuide.entries) assertEquals(guide.name, 2, framing.getJSONArray(guide.name).length())
    }
}
