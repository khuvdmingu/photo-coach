package com.personal.photocoach

import com.personal.photocoach.ui.pressDepth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PressTest {
    /** 작은 버튼은 눌린 것이 보이고, 넓은 줄은 출렁이지 않는다 */
    @Test fun shrinksByAboutTheSameAmount() {
        assertEquals(0.08f, pressDepth(48f, 4f), 0.001f)
        assertEquals(0.04f, pressDepth(100f, 4f), 0.001f)
        assertEquals(0.02f, pressDepth(360f, 4f), 0.001f)
        assertEquals(0f, pressDepth(0f, 4f), 0f)
    }

    @Test fun neverShrinksSmallButtonsTooMuch() {
        for (side in 1..2000) assertTrue(pressDepth(side.toFloat(), 4f) in 0.02f..0.08f)
    }
}
