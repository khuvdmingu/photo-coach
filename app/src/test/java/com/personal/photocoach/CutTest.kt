package com.personal.photocoach

import com.personal.photocoach.coach.Cut
import com.personal.photocoach.coach.LevelFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class CutTest {
    @Test fun nothingChangedKeepsWholePhoto() {
        val f = Cut().frame(4000f, 3000f)
        assertEquals(2000f, f.cx, 0.5f)
        assertEquals(1500f, f.cy, 0.5f)
        assertEquals(2000f, f.halfW, 0.5f)
        assertEquals(1500f, f.halfH, 0.5f)
        assertTrue(Cut().isIdentity)
    }

    /** 어떻게 돌리고 끌고 벌려도 남길 네모의 네 귀퉁이가 사진 안에 있다 */
    @Test fun cornersNeverLeaveThePhoto() {
        val r = Random(7)
        repeat(4000) {
            val w = r.nextInt(300, 5000).toFloat()
            val h = r.nextInt(300, 5000).toFloat()
            var cut = Cut(r.nextFloat() * 30 - 15, listOf(null, 1f, 0.8f, 9f / 16, 16f / 9).random(r))
            repeat(3) { cut = cut.moved(r.nextFloat() * 4 - 2, r.nextFloat() * 4 - 2, 0.5f + r.nextFloat() * 2, w, h) }
            // 자리를 옮긴 다음에 각도를 바꿔도
            cut = cut.copy(turn = r.nextFloat() * 30 - 15)
            val f = cut.frame(w, h)
            val a = Math.toRadians(-cut.turn.toDouble())
            for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
                val x = f.cx + sx * f.halfW * cos(a) - sy * f.halfH * sin(a)
                val y = f.cy + sx * f.halfW * sin(a) + sy * f.halfH * cos(a)
                assertTrue("$cut $w $h $x $y", x > -1 && x < w + 1 && y > -1 && y < h + 1)
            }
            val ratio = cut.ratio ?: (w / h)
            assertEquals(ratio, f.halfW / f.halfH, ratio * 0.001f)
        }
    }

    @Test fun draggingRightShowsWhatWasOnTheLeft() {
        val zoomed = Cut(zoom = 2f)
        assertTrue(zoomed.moved(0.1f, 0f, 1f, 3000f, 4000f).cx < 0.5f)
        // 끝까지 간 뒤 더 끌어도 쌓이지 않아 바로 돌아온다
        val end = zoomed.moved(9f, 0f, 1f, 3000f, 4000f)
        assertEquals(0.25f, end.cx, 0.001f)
        assertTrue(end.moved(-0.1f, 0f, 1f, 3000f, 4000f).cx > 0.29f)
    }

    @Test fun sensorTiltTurnsTheOtherWay() {
        assertEquals(-4f, Cut.turnFor(4f, 90f)!!, 0.001f)
        assertNull("거의 바로 섰다", Cut.turnFor(0.6f, 90f))
        assertNull("눕혀 찍으면 기울기를 모른다", Cut.turnFor(4f, 10f))
        assertNull("일부러 기울였다", Cut.turnFor(25f, 90f))
    }

    /** 바다와 하늘, 건물 모서리가 있는 그림을 [deg] 만큼 시계 방향으로 돌려 그린다 */
    private fun scene(deg: Double, w: Int = 240, h: Int = 320): FloatArray {
        val a = Math.toRadians(-deg)
        return FloatArray(w * h) { i ->
            val x = i % w - w / 2.0
            val y = i / w - h / 2.0
            val u = x * cos(a) - y * sin(a)
            val v = x * sin(a) + y * cos(a)
            val sky = if (v < 20) 200f else 90f
            if (u in 30.0..70.0 && v in -60.0..20.0) 40f else sky
        }
    }

    @Test fun findsHowFarThePhotoLeans() {
        for (deg in listOf(-9.0, -4.0, 0.0, 2.5, 7.0)) {
            val got = LevelFinder.find(scene(deg), 240, 320)
            assertNotNull("$deg", got)
            assertEquals(-deg, got!!.toDouble(), 0.7)
        }
    }

    @Test fun saysNothingWhenThereAreNoLines() {
        assertNull(LevelFinder.find(FloatArray(240 * 320) { 128f }, 240, 320))
        val r = Random(3)
        assertNull(LevelFinder.find(FloatArray(240 * 320) { r.nextInt(256).toFloat() }, 240, 320))
        // 둥근 것 하나로는 알 수 없다
        assertNull(LevelFinder.find(FloatArray(240 * 320) { i -> if (Math.hypot(i % 240 - 120.0, i / 240 - 160.0) < 80) 220f else 60f }, 240, 320))
    }
}
