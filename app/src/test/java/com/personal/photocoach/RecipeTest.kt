package com.personal.photocoach

import com.personal.photocoach.coach.Habits
import com.personal.photocoach.coach.PhotoMeta
import com.personal.photocoach.coach.metaLine
import com.personal.photocoach.coach.recipeOf
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Tip
import com.personal.photocoach.device.S25Ultra
import com.personal.photocoach.device.zoomLabel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RecipeTest {
    private fun of(m: PhotoMeta, people: Boolean = false) = recipeOf(m, S25Ultra.zoomStops, 0.6f..30f, people, ::zoomLabel)
    private fun asset(name: String) = JSONObject(File("src/main/assets/coach/$name").readText(Charsets.UTF_8))

    @Test fun zoomSnapsToLens() {
        assertEquals(1f, of(PhotoMeta(equivMm = 24)).zoom!!, 0.001f)
        assertEquals(2f, of(PhotoMeta(equivMm = 50)).zoom!!, 0.001f)
        assertEquals(1.5f, of(PhotoMeta(equivMm = 35)).zoom!!, 0.001f)
        assertEquals(0.6f, of(PhotoMeta(equivMm = 13)).zoom!!, 0.001f)
        assertEquals(30f, of(PhotoMeta(equivMm = 1200)).zoom!!, 0.001f)
        assertTrue(of(PhotoMeta(equivMm = 1200)).notes.any { it.key == "zoom_far" })
    }

    @Test fun bigSensorBlur() {
        val m = PhotoMeta(iso = 100, exposureNs = 8_000_000L, fNumber = 1.8f, equivMm = 50, focalMm = 50f)
        assertEquals("portrait", of(m, people = true).mode)
        assertNull(of(m).mode)
        assertTrue(of(m).notes.any { it.key == "blur_note" })
        // 폰은 조리개 숫자가 작아도 배경이 크게 흐려지지 않는다
        assertNull(of(PhotoMeta(fNumber = 1.7f, equivMm = 67, focalMm = 7f), people = true).mode)
    }

    @Test fun darkGoesNight() {
        val r = of(PhotoMeta(iso = 3200, exposureNs = 100_000_000L))
        assertEquals("night", r.mode)
        assertTrue(r.notes.none { it.key == "slow" })
        assertEquals(3200 to 100_000_000L, r.exact)
    }

    @Test fun emptyPhoto() {
        assertTrue(PhotoMeta(camera = "x").isEmpty)
        val r = of(PhotoMeta())
        assertTrue(r.changes.isEmpty() && r.notes.isEmpty())
        assertNull(r.exact)
    }

    @Test fun line() = assertEquals("ISO 200, 1/125초, f/1.8, 50mm", metaLine(PhotoMeta(200, 8_000_000L, 1.8f, 50)))

    @Test fun wordsAndTermsExist() {
        val words = asset("tips.json").getJSONObject("recipe")
        val terms = asset("terms.json").getJSONArray("terms")
        val ids = (0 until terms.length()).map { terms.getJSONObject(it).getString("id") }.toSet()
        val photos = listOf(
            PhotoMeta(3200, 1_000_000L, 1.4f, 1200, 800f, 1f, true),
            PhotoMeta(100, 500_000_000L, 1.4f, 50, 50f, -1f, false),
        )
        for (m in photos) for (people in listOf(false, true)) {
            val r = of(m, people)
            for (s in r.changes + r.notes) {
                assertTrue(s.key, words.getString(s.key).isNotBlank())
                s.term?.let { assertTrue(it, it in ids) }
            }
        }
        for (k in listOf("empty", "changes", "notes", "nothing", "color", "exact")) assertTrue(k, words.getString(k).isNotBlank())
    }

    private fun tip(id: String, signal: String) = Tip(id, signal, Scene.entries.toSet(), 90, id, "", null, null, null)

    @Test fun habits() {
        val tips = listOf(tip("tilted", "tilted"), tip("obj_tilted", "tilted"), tip("sky", "sky"))
        var log = ""
        repeat(6) { log = Habits.add(log, null) }
        repeat(2) { log = Habits.add(log, "tilted") }
        assertNull(Habits.top(log, tips))
        log = Habits.add(Habits.add(log, "obj_tilted"), "sky")
        val top = Habits.top(log, tips)!!
        assertEquals("tilted", top.tip.signal)
        assertEquals(3, top.count)
        assertEquals(10, top.shots)
        repeat(40) { log = Habits.add(log, null) }
        assertNull(Habits.top(log, tips))
        assertEquals(Habits.KEEP, log.split(",").size)
    }
}
