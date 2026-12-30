package com.personal.photocoach

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.personal.photocoach.ui.BackdropMath
import com.personal.photocoach.ui.DIM
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.Photo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 투명한 화면의 색 */
class PlainInkTest {
    @After fun back() {
        Ink.plain = false
    }

    private fun contrast(a: Color, b: Color): Float {
        val (x, y) = a.luminance() to b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    @Test fun noColorIsLeft() {
        Ink.plain = true
        for (c in listOf(Ink.Bg, Ink.Card, Ink.Muted, Ink.Line, Ink.Text, Ink.TextSoft, Ink.TextFaint, Ink.Primary, Ink.OnPrimary, Ink.Secondary, Ink.OnSecondary, Ink.Good, Ink.Warn, Ink.TextIdle)) {
            assertEquals(c.red, c.green, 0.001f)
            assertEquals(c.green, c.blue, 0.001f)
        }
    }

    /** 눈밭이나 흰 벽 위에서도 읽혀야 한다 */
    @Test fun readsOverAWhiteScene() {
        Ink.plain = true
        assertTrue(contrast(Ink.Text, Ink.Over.compositeOver(Color.White)) >= 4.5f)
        for (c in listOf(Ink.Text, Ink.TextSoft, Ink.TextFaint, Ink.Danger)) assertTrue(contrast(c, Ink.GlassSolid.compositeOver(Color.White)) >= 4.5f)
        for (c in listOf(Ink.TextSoft, Ink.TextFaint, Ink.OnSecondary)) assertTrue(contrast(c, Ink.Muted) >= 4.5f)
    }

    /** 시트는 두 가지 색 모두 하얀 장면 위에서 읽혀야 한다 */
    @Test fun sheetsReadOverAWhiteScene() {
        for (plain in listOf(false, true)) {
            Ink.plain = plain
            for (c in listOf(Ink.Text, Ink.TextSoft, Ink.TextFaint, Ink.Primary)) assertTrue("$plain $c", contrast(c, Ink.Glass.compositeOver(Color.White)) >= 4.5f)
        }
    }

    /** 비치는 장면 위에는 버튼 바탕이 없으니 장면의 어둡기만으로 읽혀야 한다 */
    @Test fun readsOverTheBackdrop() {
        Ink.plain = true
        assertTrue(contrast(Ink.Text, Ink.Stage.copy(alpha = DIM).compositeOver(Color.White)) >= 4.5f)
    }

    @Test fun backdropFollowsWithoutFlashing() {
        val black = IntArray(BackdropMath.W * BackdropMath.H) { 0xFF000000.toInt() }
        val white = IntArray(BackdropMath.W * BackdropMath.H) { 0xFFFFFFFF.toInt() }
        assertTrue(BackdropMath.soften(white).contentEquals(white))
        var now = BackdropMath.follow(black, white, 0.35f)
        assertTrue("한 번에 바뀌지 않는다", (now[0] and 255) in 60..120)
        repeat(40) { now = BackdropMath.follow(now, white, 0.35f) }
        assertTrue("끝까지 따라간다", now.contentEquals(white))
        // 반은 희고 반은 검은 그림의 경계가 뭉개진다
        val edge = BackdropMath.soften(IntArray(black.size) { if (it % BackdropMath.W < BackdropMath.W / 2) -1 else black[0] })
        assertTrue((edge[BackdropMath.W / 2] and 255) in 40..215)
    }

    /** 화면 모양을 바꿔도 사진에 남는 색은 그대로다 */
    @Test fun printsKeepTheirColor() {
        val before = listOf(Photo.Stamp, Photo.Paper, Photo.Small, Photo.Big)
        Ink.plain = true
        assertEquals(before, listOf(Photo.Stamp, Photo.Paper, Photo.Small, Photo.Big))
        assertEquals(Photo.Stamp, Color(0xFFF0B25A))
    }
}
