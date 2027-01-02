package com.personal.photocoach

import com.personal.photocoach.camera.CaptureInfo
import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.camera.barsOf
import com.personal.photocoach.camera.inTopThird
import com.personal.photocoach.coach.Coach
import com.personal.photocoach.coach.Inputs
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Tip
import com.personal.photocoach.sensors.MotionState
import org.junit.Assert.*
import org.junit.Test

class CoachTest {
    private val base = Inputs(null, CaptureInfo(null, null, null), MotionState(), Scene.LANDSCAPE, 1f, 0f)

    @Test fun topFollowsRotation() {
        for ((deg, point) in listOf(0 to (4 to 0), 90 to (0 to 6), 180 to (4 to 11), 270 to (8 to 6))) {
            assertTrue(inTopThird(point.first, point.second, 9, 12, deg))
            assertFalse(inTopThird(4, 6, 9, 12, deg))
            assertFalse(inTopThird(8 - point.first, 11 - point.second, 9, 12, deg))
        }
    }

    /** 문턱 근처에서 손이 떨려도 곁들이는 한 줄이 깜박이지 않는다 */
    @Test fun softTipDoesNotFlicker() {
        fun tip(id: String, priority: Int) = Tip(id, id, setOf(Scene.FULLBODY), priority, id, "", null, null, null)
        val coach = Coach(listOf(tip("fit", 40), tip("idle", 10)))
        val seen = (0 until 80).map { i ->
            coach.update(if (i % 2 == 0 || i in 10..14) setOf("fit", "idle") else setOf("idle"), Scene.FULLBODY, 1_000_000L + i * 250L).idle?.id
        }
        assertTrue(seen.zipWithNext().count { (a, b) -> a != b } <= 1)
        assertEquals("fit", seen.last())
        // 정말 꺼지면 내린다
        val after = (0 until 4).map { coach.update(setOf("idle"), Scene.FULLBODY, 1_100_000L + it * 250L).idle?.id }
        assertEquals("idle", after.last())
    }

    @Test fun levelThresholdMatchesGuide() {
        fun tilted(a: Float, elevation: Float = 90f) =
            "tilted" in Signals.active(base.copy(motion = MotionState(a, elevation)))
        assertFalse(tilted(0.9f))
        assertTrue(tilted(1f))
        assertTrue(tilted(-6f))
        assertFalse(tilted(6f, 10f))
    }

    /** 멀리 당기면 밝은 곳의 셔터에서도 떨림이 남는다. 1배에서 괜찮은 셔터로는 1배 사람에게 말하지 않는다 */
    @Test fun shakeWarningLooksAtZoom() {
        fun on(zoom: Float, ms: Float, shake: Float = 0.3f) = Signals.active(
            base.copy(zoom = zoom, info = CaptureInfo(100, (ms * 1_000_000).toLong(), null), motion = MotionState(shake = shake)),
        ).filter { it.endsWith("_shaky") }
        assertEquals(listOf("slow_shaky"), on(1f, 40f))
        assertEquals(emptyList<String>(), on(1f, 16f))
        assertEquals(listOf("zoom_shaky"), on(5f, 16f))
        assertEquals(listOf("zoom_shaky"), on(10f, 4f))
        assertEquals(emptyList<String>(), on(10f, 2f))
        // 어두운 것이 먼저다. 둘을 같이 말하지 않는다
        assertEquals(listOf("slow_shaky"), on(5f, 40f))
        assertEquals(emptyList<String>(), on(10f, 16f, shake = 0.05f))
    }

    /** 밝은 곳이라 사진 모드로 가라고 한 뒤에는 같은 자리에서 다시 야간 모드를 권하지 않는다 */
    @Test fun brightNightDoesNotComeBack() {
        val r = kotlin.random.Random(103)
        var said = 0
        repeat(20_000) {
            val mean = r.nextFloat()
            val here = base.copy(
                stats = FrameStats(mean, 0f, 0f, mean, 0f, mean, mean),
                info = CaptureInfo(50 shl r.nextInt(8), (100_000L shl r.nextInt(12)), null),
                mode = "night",
            )
            if ("bright_night" !in Signals.active(here)) return@repeat
            said++
            val after = Signals.active(here.copy(mode = "photo"))
            assertTrue("$here", after.none { it in setOf("very_dark", "dark_hint") })
        }
        assertTrue(said > 500)
        // 밤거리와, 이 모드에서 값을 알려 주지 않는 폰에서는 말하지 않는다
        val lit = FrameStats(0.45f, 0f, 0f, 0.45f, 0f, 0.45f, 0.45f)
        assertFalse("bright_night" in Signals.active(base.copy(stats = lit, info = CaptureInfo(800, 33_000_000L, null), mode = "night")))
        assertFalse("bright_night" in Signals.active(base.copy(stats = lit, mode = "night")))
    }

    @Test fun correctedSkyDoesNotAskForSameExposure() {
        val sky = base.copy(stats = FrameStats(0.6f, 0.1f, 0f, 0.95f, 0.2f, 0.6f, 0.6f))
        assertTrue("sky_clipped" in Signals.active(sky))
        assertFalse("sky_clipped" in Signals.active(sky.copy(ev = -2f / 3)))
        assertFalse("highlights_clipped" in Signals.active(sky.copy(ev = -0.5f)))
    }

    /** 끝 막대가 치솟아도 가운데 모양이 납작해지지 않아야 한다 */
    @Test fun histogramKeepsMiddleReadable() {
        assertEquals(listOf(1f, 0.5f, 1f, 0f), barsOf(intArrayOf(900, 5, 10, 0)))
        assertEquals(listOf(0f, 0f, 0f, 1f), barsOf(intArrayOf(0, 0, 0, 7)))
        assertEquals(List(4) { 0f }, barsOf(IntArray(4)))
        val s = FrameStats(0.5f, 0.05f, 0f, 0.5f, 0f, 0.5f, 0.5f)
        assertTrue(s.whiteOut)
        assertFalse(s.blackOut)
    }

    /** 안내가 가리키는 용어가 용어 모음에 다 있어야 한다 */
    @Test fun everyTipTermExists() {
        fun read(n: String) = org.json.JSONObject(java.io.File("src/main/assets/coach/$n").readText(Charsets.UTF_8))
        val terms = read("terms.json").getJSONArray("terms").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("id") } }
        assertEquals(terms.size, terms.toSet().size)
        assertTrue("histogram" in terms)
        val tips = read("tips.json").getJSONArray("tips")
        for (i in 0 until tips.length()) {
            val t = tips.getJSONObject(i).optString("term", "")
            if (t.isNotBlank()) assertTrue(t, t in terms)
        }
    }

    @Test fun noRepeatPortraitMode() {
        val person = base.copy(scene = Scene.PEOPLE)
        assertTrue("people_bokeh" in Signals.active(person))
        assertFalse("people_bokeh" in Signals.active(person.copy(mode = "portrait")))
    }

    @Test fun snoozeIsPerTipAndExpires() {
        val tip = Tip("level", "tilted", setOf(Scene.LANDSCAPE), 95, "", "", null, null, null)
        val coach = Coach(listOf(tip), holdTicks = 1)
        fun pick(now: Long) = coach.update(setOf("tilted"), Scene.LANDSCAPE, now).warning
        assertEquals(tip, pick(10))
        coach.snooze("level", 20)
        assertNull(pick(60_019))
        assertEquals(tip, pick(60_021))
    }

    /** 12-24 QA: 문턱 근처에서 한 번 꺼졌다고 바로 내리지 않는다 */
    @Test fun warningDoesNotFlickerOff() {
        val tip = Tip("level", "tilted", setOf(Scene.LANDSCAPE), 95, "", "", null, null, null)
        val coach = Coach(listOf(tip), holdTicks = 3, minShowMs = 2000)
        fun pick(sig: Set<String>, now: Long) = coach.update(sig, Scene.LANDSCAPE, now).warning
        assertNull(pick(setOf("tilted"), 1000))
        assertNull(pick(setOf("tilted"), 1250))
        assertEquals(tip, pick(setOf("tilted"), 1500))
        assertEquals(tip, pick(emptySet(), 4000))
        assertEquals(tip, pick(emptySet(), 4250))
        assertNull(pick(emptySet(), 4500))
    }

    /** 켜짐, 꺼짐, 켜짐 이 섞여도 계속 보인다 */
    @Test fun warningSurvivesOnOffOn() {
        val tip = Tip("level", "tilted", setOf(Scene.LANDSCAPE), 95, "", "", null, null, null)
        val coach = Coach(listOf(tip), holdTicks = 3, minShowMs = 2000)
        fun pick(sig: Set<String>, now: Long) = coach.update(sig, Scene.LANDSCAPE, now).warning
        for (t in listOf(1000L, 1250L, 1500L)) pick(setOf("tilted"), t)
        assertEquals(tip, pick(setOf("tilted"), 4000))
        assertEquals(tip, pick(emptySet(), 4250))
        assertEquals(tip, pick(setOf("tilted"), 4500))
        assertEquals(tip, pick(setOf("tilted"), 4750))
        assertEquals(tip, pick(emptySet(), 5000))
    }
}
