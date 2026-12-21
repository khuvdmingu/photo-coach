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

    /** 구도 문구가 하나라도 빠지면 카메라 화면이 멈추므로 여기서 막는다 */
    @Test fun framingCopyIsComplete() {
        val framing = JSONObject(asset("tips.json")).getJSONObject("framing")
        for (guide in LayoutGuide.entries) assertEquals(guide.name, 2, framing.getJSONArray(guide.name).length())
    }
}
