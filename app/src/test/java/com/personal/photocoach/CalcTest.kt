package com.personal.photocoach

import android.view.KeyEvent
import androidx.camera.core.CameraState
import androidx.compose.ui.geometry.Offset
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.ShutterKeys
import com.personal.photocoach.camera.Trouble
import com.personal.photocoach.coach.Aim
import com.personal.photocoach.coach.LayoutGuide
import com.personal.photocoach.coach.Limits
import com.personal.photocoach.coach.Spot
import com.personal.photocoach.color.Grade
import com.personal.photocoach.color.Knob
import com.personal.photocoach.color.XmpPreset
import com.personal.photocoach.data.LookMemory
import com.personal.photocoach.data.Looks
import com.personal.photocoach.device.S25Ultra
import com.personal.photocoach.device.phoneName
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.ui.crossedStop
import com.personal.photocoach.ui.panEnd
import com.personal.photocoach.ui.pullCloses
import com.personal.photocoach.ui.DragWay
import com.personal.photocoach.ui.dragWay
import com.personal.photocoach.ui.upward
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** 화면 없이 계산만 하는 작은 것들 */
class CalcTest {
    @Test fun favoritesKeepNewestFirst() {
        val one = LookMemory.toggle("", "a")
        val two = LookMemory.toggle(one, "b")
        assertEquals(listOf("b", "a"), LookMemory.favorites(two))
        assertEquals(listOf("a"), LookMemory.favorites(LookMemory.toggle(two, "b")))
        assertEquals("", LookMemory.toggle(one, "a"))
    }

    @Test fun eachLookKeepsItsStrength() {
        var text = LookMemory.remember("", "a", 0.4f)
        text = LookMemory.remember(text, "b", 0.75f)
        assertEquals(0.4f, LookMemory.amountOf(text, "a"), 0.001f)
        assertEquals(1f, LookMemory.amountOf(text, "처음 보는 것"), 0f)
        // 0 으로 내려 둔 색감을 다시 고르면 안 입혀진 것처럼 보이지 않게 끝까지 올린다
        assertEquals(1f, LookMemory.amountOf(LookMemory.remember(text, "a", 0f), "a"), 0f)
        assertEquals("b=0.75", LookMemory.remember(text, "a", 1f))
        assertEquals(1f, LookMemory.amountOf("깨진 글,a=NaN,=3", "a"), 0f)
    }

    @Test fun sliderEndsNeverCross() {
        val s25 = Limits.iso(12..12800)
        assertEquals(50f, s25.lo, 0f)
        assertEquals(6400f, s25.hi, 0f)
        // 쓸 만한 범위와 겹치지 않는 기기에서도 끝이 뒤집히지 않는다
        val odd = Limits.kelvin(10500..12000)
        assertEquals(10500f, odd.fit(5500f), 0f)
        assertEquals(12000f, odd.hi, 0f)
        assertEquals(1_000_000_000f, Limits.shutter(12_000L..10_000_000_000L).hi, 0f)
    }

    private val looks = Looks.parse(File("src/main/assets/coach/looks.json").readText(Charsets.UTF_8))
    private fun look(id: String) = looks.first { it.id == id }

    // ---- 색 ----

    /** 흑백 색감은 회색을 회색으로, 하얀색을 하얗게 둔다. 행렬 한 줄의 합이 곧 하얀색의 밝기다 */
    @Test fun monoLooksKeepGrey() {
        val mono = looks.filter { it.mono != null }
        assertTrue(mono.isNotEmpty())
        for (l in mono) {
            val m = l.matrix()
            for (r in 0..2) assertEquals(l.id, l.mul.getOrElse(r) { 1f }, m[r * 4] + m[r * 4 + 1] + m[r * 4 + 2], 0.001f)
        }
    }

    /** 채도를 바꿔도 회색은 회색이다: 세 줄의 합이 저마다 곱한 값과 같다 */
    @Test fun saturationKeepsGrey() {
        for (l in looks.filter { it.mono == null }) {
            val m = l.matrix()
            for (r in 0..2) assertEquals(l.id, l.mul.getOrElse(r) { 1f }, m[r * 4] + m[r * 4 + 1] + m[r * 4 + 2], 0.001f)
        }
    }

    /** 따뜻한 색감은 이름대로 하얀 곳과 피부가 노란 쪽으로 간다 */
    @Test fun iphoneWarmIsWarm() {
        val l = look("s_iphone")
        val m = l.matrix()
        fun on(c: FloatArray) = FloatArray(3) { r -> m[r * 4] * c[0] + m[r * 4 + 1] * c[1] + m[r * 4 + 2] * c[2] + m[r * 4 + 3] + l.highlight[r] * l.split }
        val white = on(floatArrayOf(0.8f, 0.8f, 0.8f))
        assertTrue("하얀 곳: " + white.toList(), white[0] > white[2])
        val skin = on(floatArrayOf(0.85f, 0.62f, 0.5f))
        assertTrue("피부: " + skin.toList(), skin[0] - skin[2] > 0.35f && skin[0] > skin[1] && skin[1] > skin[2])
    }

    @Test fun cinemaRatioOnlyForWide() {
        for (l in looks) l.cinemaRatio?.let { assertTrue(l.id, it > 1.5f && it < 3f) }
        assertNull(looks.first { it.ratio == "1:1" }.cinemaRatio)
        assertTrue(looks.any { it.cinemaRatio != null })
    }

    @Test fun identityMeansNothingToDo() {
        val l = looks.first()
        assertTrue(LookParams(null, 1f, 0f).isIdentity)
        assertTrue(LookParams(l, 0f, 0f).isIdentity)
        assertFalse(LookParams(l, 0.5f, 0f).isIdentity)
        assertFalse(LookParams(null, 1f, 0.3f).isIdentity)
        assertFalse(LookParams(null, 1f, 0f, grade = Grade.NONE.with(Knob.TEMP, 0.2f)).isIdentity)
    }

    /** 색감 이름은 연도로 시작하고, 말로 부를 때 쓰는 해와 같다 */
    @Test fun titlesStartWithTheirYear() {
        for (l in looks) {
            assertTrue(l.title, l.title.startsWith(l.year.toString() + " "))
            assertFalse(l.title, l.shortTitle.first().isDigit() && l.shortTitle.startsWith(l.year.toString()))
        }
        assertEquals(looks.size, looks.map { it.title }.toSet().size)
    }

    /** 망가진 숫자가 든 프리셋은 그 값만 건너뛰고, 저장했다 읽어도 같다 */
    @Test fun presetWithBadNumbers() {
        val x = """<x:xmpmeta><rdf:Description crs:Exposure2012="NaN" crs:Contrast2012="500" crs:Saturation="abc" crs:Vibrance="10"/></x:xmpmeta>"""
        val g = XmpPreset.parse(x, "이름")
        assertNotNull(g)
        assertEquals(0f, g!![Knob.EXPOSURE], 0f)
        assertEquals(1f, g[Knob.CONTRAST], 0f)
        assertEquals(0f, g[Knob.SATURATION], 0f)
        assertEquals("이름", g.name)
        assertEquals(g, Grade.parse(g.json().toString()))
        assertNull(XmpPreset.parse("""<x:xmpmeta><rdf:Description crs:Version="15"/></x:xmpmeta>""", "빈 것"))
    }

    // ---- 구도 ----

    /** 주인공이 오른쪽에 있으면 폰을 오른쪽으로 돌려야 가운데로 온다 */
    @Test fun aimSaysWhichWay() {
        fun say(x: Float, y: Float) = Aim(LayoutGuide.CENTER, Spot(x, y), 1f, 1f).direction
        assertEquals("폰을 오른쪽으로", say(0.8f, 0.5f))
        assertEquals("폰을 왼쪽으로", say(0.2f, 0.45f))
        assertEquals("폰을 아래로", say(0.5f, 0.9f))
        assertEquals("폰을 위로", say(0.55f, 0.1f))
        assertEquals("구도가 맞았어요", say(0.52f, 0.49f))
    }

    /** 가로로 든 화면의 좌표로 갔다가 돌아오면 제자리다 */
    @Test fun uprightGoesAndComesBack() {
        val s = Spot(0.2f, 0.7f)
        fun near(a: Spot, b: Spot) = assertTrue("$a $b", abs(a.x - b.x) < 1e-5f && abs(a.y - b.y) < 1e-5f)
        near(s, s.upright(1).upright(3))
        near(s, s.upright(3).upright(1))
        near(s, s.upright(0))
        assertNull(Spot(0.1f, 0.5f).zoomed(3f))
        near(Spot(0.5f, 0.5f), Spot(0.5f, 0.5f).zoomed(10f)!!)
    }

    // ---- 카메라 ----

    /** 카메라가 막힌 까닭마다 할 말이 있고, 저절로 풀리는 것은 알리지 않는다 */
    @Test fun everyCameraErrorHasWords() {
        assertEquals(Trouble.IN_USE, Trouble.of(CameraState.ERROR_CAMERA_IN_USE))
        assertEquals(Trouble.IN_USE, Trouble.of(CameraState.ERROR_MAX_CAMERAS_IN_USE))
        assertEquals(Trouble.BLOCKED, Trouble.of(CameraState.ERROR_CAMERA_DISABLED))
        assertEquals(Trouble.BROKEN, Trouble.of(CameraState.ERROR_CAMERA_FATAL_ERROR))
        assertEquals(Trouble.BROKEN, Trouble.of(CameraState.ERROR_STREAM_CONFIG))
        assertNull(Trouble.of(CameraState.ERROR_OTHER_RECOVERABLE_ERROR))
        for (t in Trouble.entries) assertTrue(t.text.endsWith("요.") && "·" !in t.text)
    }

    /** 배율을 끌 때 칩 배율을 지나거나 닿을 때만 톡 알린다. 머물거나 사이에서 움직일 때는 조용하다 */
    @Test fun zoomTicksOnlyAtStops() {
        val stops = listOf(0.6f, 1f, 2f, 3f, 5f)
        assertTrue(crossedStop(0.95f, 1f, stops))
        assertTrue(crossedStop(1.9f, 2.1f, stops))
        assertTrue(crossedStop(2.1f, 1.9f, stops))
        assertFalse(crossedStop(1f, 1.2f, stops))
        assertFalse(crossedStop(1.2f, 1.8f, stops))
        assertFalse(crossedStop(2f, 2f, stops))
    }

    /** 시트는 넉넉히 끌어내렸거나 아래로 튕겼을 때만 닫힌다. 많이 내렸어도 위로 튕기면 되돌아간다 */
    @Test fun sheetClosesOnlyWhenPulledDown() {
        assertFalse(pullCloses(100f, 1000, 0f, 700f))
        assertTrue(pullCloses(300f, 1000, 0f, 700f))
        assertTrue(pullCloses(40f, 1000, 900f, 700f))
        assertFalse(pullCloses(600f, 1000, -900f, 700f))
        assertFalse(pullCloses(300f, 0, 0f, 700f))
    }

    /** 크게 본 사진은 화면을 넘친 만큼만 끌린다 */
    @Test fun zoomedPhotoStaysOnScreen() {
        assertEquals(0f, panEnd(1000f, 1000f, 1f), 0f)
        assertEquals(1000f, panEnd(1000f, 1000f, 3f), 0.01f)
        assertEquals(0f, panEnd(400f, 1000f, 2f), 0f)
        assertEquals(100f, panEnd(400f, 1000f, 3f), 0.01f)
    }

    /** 초점을 잡은 동안만 위아래가 밝기이고, 폰을 가로로 들어도 사람 눈 기준이다 */
    @Test fun dragMeansLightOrMode() {
        val up = Offset(4f, -40f)
        val left = Offset(-40f, 4f)
        assertEquals(DragWay.LIGHT, dragWay(up, 0, lit = true))
        assertEquals(DragWay.NONE, dragWay(up, 0, lit = false))
        assertEquals(DragWay.MODE, dragWay(left, 0, lit = true))
        assertEquals(DragWay.MODE, dragWay(left, 0, lit = false))
        // 가로로 들면 사람에게 위는 화면의 옆이다
        assertEquals(DragWay.LIGHT, dragWay(left, 3, lit = true))
        assertEquals(DragWay.MODE, dragWay(left, 3, lit = false))
        assertEquals(DragWay.NONE, dragWay(up, 1, lit = true))
        assertEquals(40f, upward(up, 0), 0f)
        assertEquals(40f, upward(left, 3), 0f)
        assertEquals(-40f, upward(left, 1), 0f)
        assertEquals(DragWay.NONE, dragWay(Offset(-30f, 30f), 0, lit = false))
    }

    /** 볼륨 버튼은 찍을 수 있을 때만 셔터가 되고, 꾹 눌러도 한 번만 찍는다 */
    @Test fun volumeKeyShootsOnce() {
        var shots = 0
        ShutterKeys.onPress = null
        assertFalse(ShutterKeys.handle(KeyEvent.KEYCODE_VOLUME_UP, true, 0))
        ShutterKeys.onPress = { shots++ }
        assertTrue(ShutterKeys.handle(KeyEvent.KEYCODE_VOLUME_DOWN, true, 0))
        assertTrue(ShutterKeys.handle(KeyEvent.KEYCODE_VOLUME_DOWN, true, 1))
        assertTrue(ShutterKeys.handle(KeyEvent.KEYCODE_VOLUME_DOWN, false, 0))
        assertFalse(ShutterKeys.handle(KeyEvent.KEYCODE_BACK, true, 0))
        assertEquals(1, shots)
        ShutterKeys.onPress = null
    }

    @Test fun lensAndZoomNames() {
        assertEquals("초광각", S25Ultra.lensFor(0.6f).name)
        assertEquals("광각(기본)", S25Ultra.lensFor(2.9f).name)
        assertEquals("5배 망원", S25Ultra.lensFor(10f).name)
        assertEquals("초광각", S25Ultra.lensFor(0.5f).name)
        assertEquals("2배", zoomLabel(2f))
        assertEquals("0.6배", zoomLabel(0.6f))
        assertEquals("Galaxy S25 Ultra", phoneName("samsung", "SM-S938N"))
        assertEquals("Galaxy SM-F966N", phoneName("samsung", "SM-F966N"))
        assertEquals("Pixel 9", phoneName("Google", "Pixel 9"))
    }
}
