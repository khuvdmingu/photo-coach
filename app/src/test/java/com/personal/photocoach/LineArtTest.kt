package com.personal.photocoach

import com.personal.photocoach.coach.Area
import com.personal.photocoach.coach.LineArt
import com.personal.photocoach.coach.Spotlight
import com.personal.photocoach.coach.Subject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** 선 그림: 코드로 그린 그림에서 선이 제자리에 나오는지 */
class LineArtTest {
    private val w = 320
    private val h = 420

    private fun rgb(r: Int, g: Int, b: Int) = 0xFF shl 24 or (r shl 16) or (g shl 8) or b

    /** 점마다 색을 정하고, 카메라처럼 조금 거친 알갱이를 더한다 */
    private fun picture(color: (Int, Int) -> Int): IntArray {
        val r = Random(3)
        return IntArray(w * h) {
            val c = color(it % w, it / w)
            val n = r.nextInt(-6, 7)
            rgb(((c shr 16 and 255) + n).coerceIn(0, 255), ((c shr 8 and 255) + n).coerceIn(0, 255), ((c and 255) + n).coerceIn(0, 255))
        }
    }

    /** 그릇 하나: 둥근 테두리 */
    private val bowl = picture { x, y -> if (hypot(x - 170f, y - 220f) < 90) rgb(220, 90, 60) else rgb(90, 110, 130) }
    private val bowlBox = Subject(50, 0.9f, Area(80f / w, 130f / h, 260f / w, 310f / h))

    private fun off(l: FloatArray): Float = (0 until l.size / 2).map { abs(hypot(l[it * 2] * w - 170.5f, l[it * 2 + 1] * h - 220.5f) - 90) }.max()

    @Test fun subjectGetsOneClosedOutline() {
        val lines = LineArt.find(bowl, w, h, listOf(bowlBox))
        val first = lines.first()
        assertTrue("테두리에서 벗어난 거리 ${off(first)}", off(first) < 4f)
        val n = first.size / 2
        assertTrue("닫힌 선", hypot((first[0] - first[n * 2 - 2]) * w, (first[1] - first[n * 2 - 1]) * h) < 4f)
        // 한 바퀴가 다 있다: 위, 아래, 왼쪽, 오른쪽
        for ((x, y) in listOf(170f to 130f, 170f to 310f, 80f to 220f, 260f to 220f)) assertTrue("$x $y", LineArt.touches(first, x / w, y / h, 6f / w, h.toFloat() / w))
        assertTrue("겹선 ${lines.size}", lines.size <= 3)
    }

    @Test fun linesAreFoundWithoutASubject() {
        // 하늘, 산, 땅
        val land = picture { x, y -> if (y < 150 + x / 8) rgb(150, 190, 230) else if (y < 280) rgb(70, 100, 70) else rgb(170, 150, 110) }
        val lines = LineArt.find(land, w, h, emptyList())
        assertTrue("${lines.size}", lines.size in 2..6)
        for (x in listOf(60, 160, 260)) {
            assertTrue("산 $x", lines.any { LineArt.touches(it, x / w.toFloat(), (150 + x / 8f) / h, 4f / w, h.toFloat() / w) })
            assertTrue("땅 $x", lines.any { LineArt.touches(it, x / w.toFloat(), 280f / h, 4f / w, h.toFloat() / w) })
        }
    }

    @Test fun emptyOrTinyPictureIsNotACrash() {
        assertTrue(LineArt.find(IntArray(w * h) { rgb(128, 128, 128) }, w, h, emptyList()).size < LineArt.FEW)
        assertTrue(LineArt.find(IntArray(w * h) { rgb(0, 0, 0) }, w, h, listOf(bowlBox)).size < LineArt.FEW)
        // 빈 벽이나 하늘의 알갱이를 선으로 잇지 않는다. 주인공이라고 해도 윤곽이 없으면 짐작한 모양을 그리지 않는다
        val wall = picture { _, _ -> rgb(128, 128, 128) }
        assertEquals(0, LineArt.find(wall, w, h, emptyList()).size)
        assertEquals(0, LineArt.find(wall, w, h, listOf(bowlBox)).size)
        assertTrue(LineArt.find(IntArray(400) { 0 }, 20, 20, emptyList()).isEmpty())
        // 네모가 사진 밖으로 나가거나, 아주 작거나, 사진 전체여도
        for (a in listOf(Area(-0.2f, -0.1f, 1.3f, 1.2f), Area(0.5f, 0.5f, 0.505f, 0.51f), Area(0.98f, 0.98f, 1f, 1f))) for (kind in listOf(Subject.PERSON, 50)) {
            for (l in LineArt.find(bowl, w, h, listOf(Subject(kind, 0.9f, a), bowlBox))) for (v in l) assertTrue("$a", v in 0f..1f)
        }
        // 파노라마처럼 아주 긴 사진
        LineArt.find(IntArray(420 * 64) { if (it % 420 < 200) rgb(200, 60, 60) else rgb(40, 40, 90) }, 420, 64, emptyList())
    }

    @Test fun boxIsAMean() {
        val r = Random(1)
        val a = FloatArray(30 * 20) { r.nextFloat() }
        val b = LineArt.box(a, 30, 20, 3)
        for ((x, y) in listOf(0 to 0, 29 to 19, 12 to 7, 2 to 18)) {
            var s = 0f
            for (dy in -3..3) for (dx in -3..3) s += a[(y + dy).coerceIn(0, 19) * 30 + (x + dx).coerceIn(0, 29)]
            assertEquals(s / 49, b[y * 30 + x], 1e-5f)
        }
    }

    @Test fun eraserTouchesWhatItCrosses() {
        val line = floatArrayOf(0.1f, 0.5f, 0.9f, 0.5f)
        // 세로로 긴 사진에서 같은 0.05 라도 높이 쪽이 더 멀다
        assertTrue(LineArt.touches(line, 0.5f, 0.52f, 0.05f, 2f))
        assertFalse(LineArt.touches(line, 0.5f, 0.54f, 0.05f, 2f))
        assertTrue(LineArt.touches(line, 0.93f, 0.5f, 0.05f, 2f))
        assertFalse(LineArt.touches(line, 0.97f, 0.5f, 0.05f, 2f))
        assertTrue("점 하나", LineArt.touches(floatArrayOf(0.3f, 0.3f), 0.31f, 0.3f, 0.02f, 1f))
    }

    @Test fun companionsAreDrawnTogether() {
        fun person(l: Float, t: Float, r: Float, b: Float) = Subject(Subject.PERSON, 0.9f, Area(l, t, r, b))
        val a = person(0.1f, 0.2f, 0.45f, 0.9f)
        val b = person(0.5f, 0.25f, 0.85f, 0.9f)
        assertEquals(setOf(a, b), Spotlight.who(listOf(a, b, person(0.9f, 0.4f, 0.95f, 0.5f))).toSet())
        assertTrue(Spotlight.who(emptyList()).isEmpty())
    }
}
