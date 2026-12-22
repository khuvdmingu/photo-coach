package com.personal.photocoach

import com.personal.photocoach.coach.lookBack
import com.personal.photocoach.coach.shutterText
import com.personal.photocoach.data.LabelStyle
import com.personal.photocoach.data.LayoutStyle
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Tip
import com.personal.photocoach.data.UiLevel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LookBackTest {
    private fun tip(id: String, p: Int) = Tip(id, id, Scene.entries.toSet(), p, id, "", null, null, "iso")
    private val words = JSONObject(File("src/main/assets/coach/tips.json").readText(Charsets.UTF_8)).getJSONObject("review")

    @Test fun warningComesFirst() {
        val l = lookBack(tip("w", 90), tip("i", 20), 100, 8_000_000L, "photo")
        assertEquals("fix", l.head)
        assertEquals("w", l.tip)
        assertFalse(l.good)
        assertEquals("light_enough", l.light)
        assertFalse(l.slow)
    }

    @Test fun coachOffSaysNothingAboutGood() {
        val l = lookBack(null, null, 1600, 50_000_000L, "photo")
        assertNull(l.head)
        assertFalse(l.good)
        assertEquals("light_low", l.light)
        assertTrue(l.slow)
    }

    @Test fun nightAndProSkipLight() {
        for (m in listOf("night", "pro")) assertNull(lookBack(null, tip("i", 20), 3200, 50_000_000L, m).light)
    }

    @Test fun everyWordExists() {
        for (k in listOf("fix", "more", "good", "light_enough", "light_some", "light_low", "slow")) assertTrue(k, words.getString(k).isNotBlank())
    }

    @Test fun shutter() {
        assertEquals("1/125초", shutterText(8_000_000L))
        assertEquals("0.5초", shutterText(500_000_000L))
    }

    @Test fun oldSettingsStillWork() {
        assertEquals(LayoutStyle.OPEN, LayoutStyle.of("mixed"))
        assertEquals(LabelStyle.FEW, LabelStyle.AUTO.at(UiLevel.ADVANCED))
        assertEquals(LabelStyle.BOTH, LabelStyle.AUTO.at(UiLevel.SIMPLE))
        assertEquals(LabelStyle.ICON, LabelStyle.of(0).at(UiLevel.SIMPLE))
    }
}
