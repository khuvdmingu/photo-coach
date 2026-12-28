package com.personal.photocoach

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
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

    /** 화면 모양을 바꿔도 사진에 남는 색은 그대로다 */
    @Test fun printsKeepTheirColor() {
        val before = listOf(Photo.Stamp, Photo.Paper, Photo.Small, Photo.Big)
        Ink.plain = true
        assertEquals(before, listOf(Photo.Stamp, Photo.Paper, Photo.Small, Photo.Big))
        assertEquals(Photo.Stamp, Color(0xFFF0B25A))
    }
}
