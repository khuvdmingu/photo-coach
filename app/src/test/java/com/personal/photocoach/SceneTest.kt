package com.personal.photocoach

import com.personal.photocoach.coach.*
import com.personal.photocoach.ui.GuideSession
import com.personal.photocoach.ui.Series
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.random.Random

class SceneTest {
    private val w = 96
    private val h = 128

    /** 소실점 (vx, vy) 에서 아래로 벌어지는 길. 가운데 노란 선 하나 */
    private fun street(vx: Float, vy: Float, noise: Int = 6): IntArray {
        val r = Random(7)
        return IntArray(w * h) { i ->
            val x = i % w + 0.5f
            val y = i / w + 0.5f
            val t = (y - vy) / (h - vy)
            val base = when {
                t <= 0f -> 200
                abs(x - (vx + (w * 0.5f - vx + 6) * t)) < 5 * t -> 220
                x > vx + (-6 - vx) * t && x < vx + (w + 8 - vx) * t -> 90
                else -> 150
            }
            (base + r.nextInt(-noise, noise + 1)).coerceIn(0, 255)
        }
    }

    @Test fun findsWhereRoadMeets() {
        for ((vx, vy) in listOf(38f to 60f, 58f to 50f)) {
            val road = requireNotNull(RoadFinder.find(street(vx, vy), w, h)) { "$vx $vy" }
            assertEquals(vx / w, road.point.x, 0.06f)
            assertEquals(vy / h, road.point.y, 0.06f)
            assertTrue(road.left.x < road.point.x && road.right.x > road.point.x)
            assertTrue(road.left.y > road.point.y && road.right.y > road.point.y)
        }
    }

    @Test fun staysQuietWithoutRoad() {
        val r = Random(3)
        assertNull("벽", RoadFinder.find(IntArray(w * h) { 180 }, w, h))
        assertNull("잡음", RoadFinder.find(IntArray(w * h) { r.nextInt(100, 160) }, w, h))
        assertNull("수평선", RoadFinder.find(IntArray(w * h) { if (it / w < 60) 210 else 80 }, w, h))
        assertNull("창틀", RoadFinder.find(IntArray(w * h) { if (it % w % 24 < 3 || it / w % 30 < 3) 40 else 200 }, w, h))
        assertNull("빗금", RoadFinder.find(IntArray(w * h) { if ((it % w + it / w) % 20 < 10) 60 else 190 }, w, h))
        assertNull("공", RoadFinder.find(IntArray(w * h) {
            val dx = it % w - 48
            val dy = it / w - 64
            if (dx * dx + dy * dy < 900) 60 else 190
        }, w, h))
    }

    @Test fun roadNeedsTwoLooks() {
        val a = Road(Spot(.5f, .4f), Spot(0f, 1f), Spot(1f, 1f))
        val memory = RoadMemory()
        memory.add(a)
        assertNull(memory.road)
        memory.add(a)
        assertNotNull(memory.road)
        memory.add(null)
        assertNotNull(memory.road)
        memory.add(null)
        assertNull(memory.road)
    }

    /** 한 번 엉뚱하게 읽어도 선이 사라지지 않는다. 잇따라 두 번이면 지운다 */
    @Test fun roadSurvivesOneOddReading() {
        fun at(x: Float) = Road(Spot(x, .4f), Spot(0f, 1f), Spot(1f, 1f))
        val memory = RoadMemory()
        for (x in listOf(.5f, .5f, .8f)) memory.add(at(x))
        assertEquals(.5f, requireNotNull(memory.road).point.x, 0.001f)
        memory.add(at(.5f))
        assertNotNull(memory.road)
        memory.add(at(.8f))
        memory.add(at(.2f))
        assertNull(memory.road)
    }

    /** 멀리 있는 둘도 혼자일 때처럼 넓게 밝힌다 */
    @Test fun distantCoupleGlowsAsWideAsOne() {
        fun small(x: Float) = Subject(Subject.PERSON, .9f, Area(x, .5f, x + .05f, .65f))
        val one = requireNotNull(Spotlight.auto(listOf(small(.45f))))
        val two = requireNotNull(Spotlight.auto(listOf(small(.45f), small(.51f))))
        assertTrue(two.rx >= one.rx - 0.001f)
    }

    @Test fun decodesModelOutput() {
        val a = SubjectDecoder.anchors
        assertEquals(19206 * 4, a.size)
        val scores = FloatArray(19206 * 90)
        val boxes = FloatArray(19206 * 4)
        // 가운데 근처 칸 하나와 그 옆 칸이 같은 것을 가리킨다
        val i = (0 until 19206).first { a[it * 4] == 164f && a[it * 4 + 1] == 164f }
        scores[i * 90] = 0.9f
        scores[(i + 9) * 90] = 0.6f
        boxes[(i + 9) * 4 + 1] = -8f / a[(i + 9) * 4 + 3]
        scores[5 * 90 + 2] = 0.3f // 흐릿한 것은 버린다
        scores[900 * 90 + 65] = 0.95f // 이름을 정하지 않은 것
        val out = SubjectDecoder.decode(FloatBuffer.wrap(scores), FloatBuffer.wrap(boxes), 240, 320, setOf(0, 2))
        assertEquals(1, out.size)
        assertEquals(0, out[0].kind)
        assertEquals((164f - 12f) / 240, out[0].box.left, 0.001f)
        assertEquals((164f + 12f) / 320, out[0].box.bottom, 0.001f)
    }

    /** 화면을 채운 것은 마지막 단계의 아홉 자리에서 찾는다. 128 로 띄우면 셋째 줄 가운데가 그림 끝(320)에 놓여 상자가 밀린다 */
    @Test fun largestCellsFillThePicture() {
        val a = SubjectDecoder.anchors
        val last = (19206 - 9 * 9 until 19206).map { a[it * 4 + 1] }.distinct()
        assertEquals(3, last.size)
        assertEquals(160f, last[1], 0.01f)
        assertEquals(last[0], 320f - last[2], 0.01f)
        // 앞 단계는 그대로다
        assertEquals(4f, a[0], 0f)
        assertEquals(24f, a[2], 0.001f)
    }

    @Test fun seriesTakesOnlyItsOwnPhotos() {
        val going = listOf("a")
        assertEquals(going, Series.joining(going, going))
        // 묶음을 시작하기 전에 찍은 사진, 그만두거나 새로 시작한 뒤에 끝난 사진
        assertNull(Series.joining(null, going))
        assertNull(Series.joining(going, null))
        assertNull(Series.joining(going, listOf("b")))
    }

    @Test fun rotatesLikeSpots() {
        val px = IntArray(6 * 4) { it }
        for (q in listOf(0, 1, 3)) {
            val up = Upright.of(px, 6, 4, q)
            val p = Spot(4.5f / 6, 1.5f / 4).upright(q)
            assertEquals(1 * 6 + 4, up.px[(p.y * up.h).toInt() * up.w + (p.x * up.w).toInt()])
            val back = p.upright((4 - q) % 4)
            assertEquals(4.5f / 6, back.x, 0.001f)
            assertEquals(1.5f / 4, back.y, 0.001f)
        }
    }

    private fun person(l: Float, t: Float, r: Float, b: Float) = Subject(0, 0.8f, Area(l, t, r, b))

    @Test fun picksGuideAndKeepsSubjectInside() {
        val road = Road(Spot(.5f, .45f), Spot(0f, 1f), Spot(1f, 1f))
        assertEquals(LayoutGuide.STREET, Advice.of(null, road)?.guide)
        assertEquals(LayoutGuide.STREET, Advice.of(person(.45f, .4f, .55f, .7f), road)?.guide)
        assertEquals(LayoutGuide.LEFT, Advice.of(person(.1f, .4f, .3f, .9f), road)?.guide)
        assertEquals(LayoutGuide.RIGHT, Advice.of(person(.7f, .4f, .9f, .9f), null)?.guide)
        assertEquals("big", Advice.of(person(.1f, .1f, .9f, .95f), road)?.reason)
        assertNull(Advice.of(null, null))
        for (box in listOf(Area(.4f, .3f, .6f, .6f), Area(.2f, .2f, .75f, .8f))) {
            val at = Spot((box.left + box.right) / 2, (box.top + box.bottom) / 2)
            val z = guideZoom(1f, 10f, LayoutGuide.LEFT, roomToZoom(LayoutGuide.LEFT, at, box))
            assertTrue(z == 1f || LayoutGuide.LEFT.target.x - z * (at.x - box.left) > 0f)
        }
    }

    @Test fun aiMovesWithTrackerButRespectsTap() {
        val session = GuideSession()
        session.select(null)
        val one = person(.2f, .3f, .4f, .5f)
        session.place(Spot(.3f, .4f), false)
        session.read(listOf(one), null, Spot(.3f, .4f), 0)
        session.place(Spot(.35f, .4f), false)
        assertEquals(one.spot.x + .05f, requireNotNull(session.point).x, .001f)
        assertEquals(.25f, requireNotNull(session.box).left, .001f)
        // 추적기를 놓쳐도 AI 가 본 자리는 남는다
        session.place(null, false)
        assertEquals(one.spot, session.point)
        // 직접 누르면 AI 가 다른 것으로 바꾸지 않는다
        session.select(Spot(.8f, .8f))
        session.place(Spot(.8f, .8f), false)
        session.read(listOf(one), null, Spot(.8f, .8f), 0)
        assertEquals(.8f, requireNotNull(session.point).x, .001f)
        assertNull(session.box)
    }

    @Test fun findsHorizonAndAims() {
        val r = Random(5)
        fun sea(y: Int) = IntArray(w * h) { (if (it / w < y) 190 else 90) + r.nextInt(-5, 6) }
        assertEquals(0.4f, requireNotNull(HorizonFinder.find(sea(51), w, h)), 0.005f)
        assertNull("벽", HorizonFinder.find(IntArray(w * h) { 180 }, w, h))
        assertNull("블라인드", HorizonFinder.find(IntArray(w * h) { if (it / w % 30 < 15) 200 else 80 }, w, h))
        assertNull("공", HorizonFinder.find(IntArray(w * h) {
            val dx = it % w - 48
            val dy = it / w - 64
            if (dx * dx + dy * dy < 900) 60 else 190
        }, w, h))

        val session = GuideSession()
        session.select(null)
        session.read(emptyList(), null, null, 0, 0.4f)
        assertNull(session.target)
        session.read(emptyList(), null, null, 0, 0.41f)
        assertEquals(LayoutGuide.GROUND, session.guide)
        assertEquals(0.41f, requireNotNull(session.target).y, 0.001f)
        // 지평선이 1/3 보다 아래에 보이면 폰을 아래로 내려야 위로 올라간다
        val aim = Aim(session.guide, requireNotNull(session.target), 1f, guideZoom(1f, 10f, session.guide))
        assertEquals("폰을 아래로", aim.direction)
        assertEquals(1f, aim.scale, 0.001f)
        // 직접 누른 주인공이 먼저
        session.select(Spot(.2f, .5f))
        session.place(Spot(.2f, .5f), false)
        session.read(emptyList(), null, Spot(.2f, .5f), 0, 0.4f)
        session.read(emptyList(), null, Spot(.2f, .5f), 0, 0.4f)
        assertEquals(LayoutGuide.LEFT, session.guide)
        // 큰 주인공이나 길이 있으면 지평선은 쓰지 않는다
        assertEquals("side", Advice.of(person(.1f, .2f, .4f, .9f), null, 0.4f)?.reason)
    }

    @Test fun stampReadsExifTime() {
        assertEquals("2026. 12. 21. 18:30", com.personal.photocoach.camera.PostProcess.stampText("2026:12:21 18:30:05"))
        assertTrue(com.personal.photocoach.camera.PostProcess.stampText(null).length == 19)
    }

    @Test fun copyIsComplete() {
        val root = JSONObject(File("src/main/assets/coach/tips.json").readText(Charsets.UTF_8))
        for (g in LayoutGuide.entries) assertEquals(2, root.getJSONObject("framing").getJSONArray(g.name).length())
        val ids = File("src/main/assets/coach/looks.json").readText(Charsets.UTF_8)
        for (s in com.personal.photocoach.data.Scene.entries) {
            val a = root.getJSONObject("picks").getJSONArray(s.id)
            assertTrue(a.length() >= 3)
            for (i in 0 until a.length()) assertTrue(a.getString(i), Regex("\"id\":\\s*\"" + a.getString(i) + "\"").containsMatchIn(ids))
        }
        for (r in Advice.REASONS) assertTrue(r, root.getJSONObject("reasons").getString(r).isNotBlank())
        assertEquals("사람", root.getJSONObject("subjects").getString("0"))
        assertEquals("차", root.getJSONObject("subjects").getString("2"))
        val model = File("src/main/assets/models/subjects.tflite")
        assertEquals(4602795L, model.length())
    }
}
