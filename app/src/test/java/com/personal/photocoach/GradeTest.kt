package com.personal.photocoach

import com.personal.photocoach.color.Band
import com.personal.photocoach.color.Grade
import com.personal.photocoach.color.Knob
import com.personal.photocoach.color.LutBaker
import com.personal.photocoach.color.Part
import com.personal.photocoach.color.XmpPreset
import com.personal.photocoach.color.putBack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeTest {
    private fun Grade.on(r: Float, g: Float, b: Float) = floatArrayOf(r, g, b).also { apply(it) }
    private val skin = floatArrayOf(0.85f, 0.62f, 0.5f)

    @Test
    fun nothingChangesNothing() {
        for (c in listOf(floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f), skin, floatArrayOf(0.1f, 0.4f, 0.8f))) {
            val o = Grade.NONE.on(c[0], c[1], c[2])
            for (i in 0..2) assertEquals(c[i], o[i], 0.002f)
        }
        val p = LutBaker.pixels(Grade.NONE)
        assertEquals(LutBaker.N * LutBaker.N * LutBaker.N, p.size)
        assertEquals(0xFF000000.toInt(), p.first())
        assertEquals(0xFFFFFFFF.toInt(), p.last())
    }

    /** 색깔별 조절은 그 색만 바꾼다: 초록을 빼도 피부와 회색은 그대로 */
    @Test
    fun bandTouchesOnlyItsColor() {
        val g = Grade.NONE.with(Band.GREEN, Part.SAT, -1f).with(Band.GREEN, Part.LUM, -1f)
        val leaf = g.on(0.2f, 0.7f, 0.2f)
        assertTrue(leaf[1] - leaf[0] < 0.05f)
        val s = g.on(skin[0], skin[1], skin[2])
        for (i in 0..2) assertEquals(skin[i], s[i], 0.01f)
        val grey = g.on(0.5f, 0.5f, 0.5f)
        for (x in grey) assertEquals(0.5f, x, 0.01f)
    }

    /** 끝까지 밀어도 밝고 어두운 차례가 뒤집히지 않고 0..1 을 벗어나지 않는다 */
    @Test
    fun toneKeepsOrder() {
        for (k in listOf(Knob.EXPOSURE, Knob.CONTRAST, Knob.HIGHLIGHTS, Knob.SHADOWS, Knob.WHITES, Knob.BLACKS)) for (x in listOf(-1f, 1f)) {
            val g = Grade.NONE.with(k, x)
            var before = -1f
            for (i in 0..50) {
                val o = g.on(i / 50f, i / 50f, i / 50f)[0]
                assertTrue("$k $x 에서 뒤집힘", o >= before - 0.001f && o in 0f..1f)
                before = o
            }
        }
    }

    /** 둘을 끝까지 맞서게 밀어도 어두운 것이 밝은 것보다 밝아지지 않는다 */
    @Test
    fun opposingKnobsKeepOrder() {
        for ((a, b) in listOf(Knob.SHADOWS to Knob.BLACKS, Knob.HIGHLIGHTS to Knob.WHITES)) for (x in -4..4) for (y in -4..4) {
            val g = Grade.NONE.with(a, x / 4f).with(b, y / 4f)
            var before = -1f
            for (i in 0..50) {
                val o = g.on(i / 50f, i / 50f, i / 50f)[0]
                assertTrue("$a $x $b $y 에서 뒤집힘", o >= before - 0.002f)
                before = o
            }
        }
    }

    /** 지운 필터는 있던 자리로 돌아온다 */
    @Test
    fun deletedFilterComesBack() {
        val all = listOf("가", "나", "다").map { Grade(it, mapOf("temp" to 0.3f)) }
        for (x in all) assertEquals(all, (all - x).putBack(all.indexOf(x), x))
        assertEquals(listOf(all[2]), emptyList<Grade>().putBack(2, all[2]))
    }

    @Test
    fun savesAndLoads() {
        val g = Grade("바다", mapOf("temp" to 0.3f, "blue.h" to -0.2f), mapOf("all" to listOf(0f, 0.1f, 1f, 0.9f)))
        assertEquals(listOf(g), Grade.list(Grade.list(listOf(g))))
        assertEquals(Grade.NONE, Grade.parse("망가진 글"))
    }

    @Test
    fun readsPreset() {
        val x = """앞에 붙은 사진 데이터 <x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF><rdf:Description crs:Exposure2012="+0.50" crs:Contrast2012="-20"
            crs:HueAdjustmentGreen="+40" crs:SplitToningShadowHue="180" crs:SplitToningShadowSaturation="20">
            <crs:Name><rdf:Alt><rdf:li xml:lang="x-default">Test One</rdf:li></rdf:Alt></crs:Name>
            <crs:Saturation>-10</crs:Saturation>
            <crs:MaskGroupBasedCorrections><rdf:Seq><rdf:li crs:Highlights2012="-90"/></rdf:Seq></crs:MaskGroupBasedCorrections>
            <crs:ToneCurvePV2012><rdf:Seq><rdf:li>0, 30</rdf:li><rdf:li>255, 240</rdf:li></rdf:Seq></crs:ToneCurvePV2012>
            </rdf:Description></rdf:RDF></x:xmpmeta> 뒤"""
        val g = XmpPreset.parse(XmpPreset.find(x.byteInputStream())!!, "파일")!!
        assertEquals("Test One", g.name)
        assertEquals(0.25f, g[Knob.EXPOSURE], 0.001f)
        assertEquals(-0.2f, g[Knob.CONTRAST], 0.001f)
        assertEquals(-0.1f, g[Knob.SATURATION], 0.001f)
        assertEquals(0f, g[Knob.HIGHLIGHTS], 0.001f)
        assertEquals(0.4f, g[Band.GREEN, Part.HUE], 0.001f)
        assertEquals(0.5f, g.v["tone.sh.h"]!!, 0.001f)
        assertTrue(g.on(0f, 0f, 0f)[2] > 0.05f) // 곡선이 검정을 띄운다
        assertNull(XmpPreset.find("보정 값이 없는 파일".byteInputStream()))
    }
}
