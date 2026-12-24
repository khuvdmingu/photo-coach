package com.personal.photocoach

import com.personal.photocoach.color.CubeFile
import com.personal.photocoach.color.Grade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CubeFileTest {
    private fun read(s: String) = CubeFile.read(s.byteInputStream())
    private fun Grade.on(r: Float, g: Float, b: Float) = floatArrayOf(r, g, b).also { apply(it) }

    /** 빨강이 가장 빨리 도는 [n] 칸 표 */
    private fun table(n: Int, head: String = "", f: (Float, Float, Float) -> Triple<Float, Float, Float>) = buildString {
        append("# 시험용\nTITLE \"시험\"\n").append(head).append("LUT_3D_SIZE $n\n\n")
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
            val m = n - 1f
            val (x, y, z) = f(r / m, g / m, b / m)
            append("$x $y $z\n")
        }
    }

    @Test fun sameTableChangesNothing() {
        val g = Grade(cube = read(table(5) { r, g, b -> Triple(r, g, b) }))
        for (c in listOf(floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f), floatArrayOf(0.85f, 0.62f, 0.5f), floatArrayOf(0.1f, 0.4f, 0.83f))) {
            val o = g.on(c[0], c[1], c[2])
            for (i in 0..2) assertEquals(c[i], o[i], 0.006f)
        }
    }

    /** 칸 차례를 거꾸로 읽으면 빨강과 파랑이 바뀐다 */
    @Test fun keepsChannelOrder() {
        val swap = Grade(cube = read(table(9) { r, g, b -> Triple(b, g, r) }))
        val o = swap.on(0.9f, 0.4f, 0.1f)
        assertEquals(0.1f, o[0], 0.01f)
        assertEquals(0.4f, o[1], 0.01f)
        assertEquals(0.9f, o[2], 0.01f)
    }

    @Test fun readsOneDimensionAndDomain() {
        val flip = Grade(cube = read("LUT_1D_SIZE 3\r\n1 0 0\r\n0.5 0.5 0.5\r\n0 1 1\r\n"))
        val o = flip.on(0.25f, 0.25f, 0.75f)
        assertEquals(0.75f, o[0], 0.01f)
        assertEquals(0.25f, o[1], 0.01f)
        assertEquals(0.75f, o[2], 0.01f)
        // 0..2 를 받는 표에서 1 은 가운데 칸이다
        val wide = Grade(cube = read(table(3, "DOMAIN_MIN 0 0 0\nDOMAIN_MAX 2 2 2\n") { r, g, b -> Triple(r, g, b) }))
        assertEquals(0.5f, wide.on(1f, 1f, 1f)[0], 0.01f)
    }

    @Test fun refusesOtherFiles() {
        assertNull(read(""))
        assertNull(read("그냥 글\n두 줄"))
        assertNull(read("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><a/></x:xmpmeta>"))
        assertNull(CubeFile.read(byteArrayOf(0x49, 0x49, 0x2A, 0, 8, 0, 0, 0).inputStream()))
        // 줄이 모자라거나 남거나, 표가 너무 큰 것
        assertNull(read("LUT_3D_SIZE 2\n0 0 0\n1 1 1\n"))
        assertNull(read("LUT_1D_SIZE 2\n0 0 0\n1 1 1\n1 1 1\n"))
        assertNull(read("LUT_3D_SIZE 256\n0 0 0\n"))
        assertNull(read("0 0 0\n1 1 1\n"))
        assertNull(read("LUT_1D_SIZE 2\n0 0 0\nNaN 1 1\n"))
    }

    @Test fun savesWithTheFilter() {
        val g = Grade("표", mapOf("temp" to 0.2f), cube = read(table(4) { r, g, b -> Triple(r * 0.5f, g, b) }))
        assertNotNull(g.cube)
        assertFalse(g.isIdentity)
        val back = Grade.list(Grade.list(listOf(g))).single()
        assertEquals(g, back)
        assertEquals(g.cube, back.cube)
        assertEquals(g.cube, back.with(com.personal.photocoach.color.Knob.CONTRAST, 0.3f).named("다른 이름").cube)
        assertFalse(g == Grade("표", mapOf("temp" to 0.2f)))
    }
}
