package com.personal.photocoach

import com.personal.photocoach.camera.CaptureInfo
import com.personal.photocoach.camera.ExposureRange
import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.coach.Inputs
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Tip
import com.personal.photocoach.data.TipAction
import com.personal.photocoach.sensors.MotionState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

/** 안내를 시키는 대로 따라가면 끝이 있어야 한다. 올리라고 했다가 다시 내리라고 하면 사용자는 어느 말도 못 믿는다 */
class AdviceLoopTest {
    private val tips: List<Tip> = Content.parseTips(JSONObject(File("src/main/assets/coach/tips.json").readText(Charsets.UTF_8)))
    private val range = ExposureRange(-12, 12, 1f / 3f)

    /** 빛의 양으로 적은 장면. 가운데, 가장자리, 위, 그리고 아주 밝은 곳(전등, 창)이 차지하는 넓이 */
    private data class World(val center: Float, val edge: Float, val top: Float, val lamp: Float, val iso: Int) {
        fun seen(ev: Float): FrameStats {
            fun v(light: Float) = (light * 2f.pow(ev)).coerceAtMost(1f).pow(1 / 2.2f)
            val c = v(center); val e = v(edge); val t = v(top)
            val parts = listOf(0.2f to c, 0.45f to e, 0.35f - lamp to t, lamp to 1f)
            return FrameStats(
                mean = parts.map { (w, x) -> w * x }.sum(),
                clipHigh = parts.filter { it.second >= 0.96f }.map { it.first }.sum(),
                clipLow = parts.filter { it.second <= 0.04f }.map { it.first }.sum(),
                topMean = t, topClip = if (t >= 0.96f) 0.5f else 0f,
                centerMean = c, edgeMean = e,
            )
        }
    }

    private data class Now(val ev: Float = 0f, val mode: String = "photo", val zoom: Float = 1f)

    private fun follow(world: World, scene: Scene): List<Pair<Tip, Now>> {
        val path = mutableListOf<Pair<Tip, Now>>()
        var now = Now()
        repeat(8) {
            val on = Signals.active(Inputs(world.seen(now.ev), CaptureInfo(world.iso, 10_000_000L, null), MotionState(), scene, now.zoom, now.ev, now.mode))
            val all = tips.filter { it.signal in on && scene in it.scenes }
            val tip = all.filter { it.isWarning }.maxByOrNull { it.priority } ?: all.filter { it.priority > 20 }.maxByOrNull { it.priority } ?: return path
            val next = when (val a = tip.action) {
                is TipAction.Exposure -> now.copy(ev = range.evOf(range.indexFor(a.ev)))
                is TipAction.Mode -> now.copy(mode = a.id)
                is TipAction.Zoom -> now.copy(zoom = a.ratio)
                null -> return path
            }
            // 이미 그 값이면 앱은 버튼을 내놓지 않는다
            if (next == now) return path
            path += tip to next
            now = next
        }
        return path
    }

    @Test fun followingAdviceComesToAnEnd() {
        val r = Random(1225)
        fun light(lo: Float) = lo * (1f / lo).pow(r.nextFloat())
        val bad = LinkedHashMap<String, String>()
        repeat(4000) {
            val w = World(light(0.002f), light(0.002f) * 1.6f, light(0.002f) * 1.6f, if (r.nextBoolean()) 0f else r.nextFloat() * 0.2f, listOf(50, 200, 1000, 4000)[r.nextInt(4)])
            for (scene in Scene.entries) {
                val path = follow(w, scene)
                val seen = listOf(Now()) + path.map { it.second }
                if (seen.distinct().size < seen.size || path.size >= 8) {
                    bad.putIfAbsent(path.take(4).joinToString(" > ") { it.first.id }, "$scene $w")
                }
            }
        }
        assertTrue("돌고 도는 안내 ${bad.size}가지:\n" + bad.entries.take(12).joinToString("\n") { it.key + "   " + it.value }, bad.isEmpty())
    }

    /** 창가의 사람: 얼굴을 살리려고 올린 뒤에는 창밖이 하얘도 내리라고 하지 않는다. 역광이 아닌 데로 옮기면 다시 말한다 */
    @Test fun keepsTheSideYouChose() {
        fun on(ev: Float, s: FrameStats, scene: Scene = Scene.PEOPLE) =
            Signals.active(Inputs(s, CaptureInfo(100, 5_000_000L, null), MotionState(), scene, 1f, ev))
        val window = FrameStats(0.62f, 0.3f, 0f, 0.98f, 0.5f, 0.45f, 0.95f)
        assertFalse("highlights_clipped" in on(1f, window))
        assertFalse("sky_clipped" in on(1f, window, Scene.TRAVEL))
        val beach = FrameStats(0.8f, 0.3f, 0f, 0.98f, 0.5f, 0.85f, 0.9f)
        assertTrue("highlights_clipped" in on(1f, beach))
        val lowered = FrameStats(0.4f, 0.05f, 0f, 0.7f, 0f, 0.2f, 0.6f)
        assertTrue("backlit" in on(0f, lowered))
        assertFalse("backlit" in on(-2f / 3, lowered))
    }

    /** 시킨 대로 한 뒤에는 같은 안내가 같은 화면에서 바로 다시 나오지 않는다 (버튼 값과 문턱이 어긋나지 않게) */
    @Test fun adviceStopsOnceDone() {
        for (t in tips) {
            val ev = (t.action as? TipAction.Exposure)?.let { range.evOf(range.indexFor(it.ev)) } ?: continue
            val s = when (t.signal) {
                "sky_clipped", "highlights_clipped" -> FrameStats(0.7f, 0.2f, 0f, 0.95f, 0.4f, 0.7f, 0.7f)
                "backlit" -> FrameStats(0.5f, 0f, 0f, 0.6f, 0f, 0.2f, 0.7f)
                "too_dark" -> FrameStats(0.15f, 0f, 0f, 0.15f, 0f, 0.15f, 0.15f)
                "obj_glare" -> FrameStats(0.5f, 0.05f, 0f, 0.5f, 0f, 0.5f, 0.5f)
                else -> error("시험에 없는 밝기 안내: " + t.signal)
            }
            for (scene in t.scenes) {
                fun on(x: Float) = t.signal in Signals.active(Inputs(s, CaptureInfo(100, 5_000_000L, null), MotionState(), scene, 2f, x))
                assertTrue(t.id + " " + scene, on(0f))
                assertFalse(t.id + " " + scene, on(ev))
            }
        }
    }

    @Test fun exposureSteps() {
        assertEquals(-2, range.indexFor(-0.7f))
        assertEquals(3, range.indexFor(1f))
        assertEquals(12, range.indexFor(9f))
        assertTrue(abs(range.evOf(range.indexFor(0.7f)) - 0.7f) < 0.05f)
        assertEquals(-1, ExposureRange(-4, 4, 0.5f).indexFor(-0.7f))
    }
}
