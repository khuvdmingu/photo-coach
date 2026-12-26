package com.personal.photocoach

import com.personal.photocoach.coach.Area
import com.personal.photocoach.coach.Spot
import com.personal.photocoach.coach.SpotMood
import com.personal.photocoach.coach.Spotlight
import com.personal.photocoach.coach.Subject
import com.personal.photocoach.ui.Series
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SpotlightTest {
    private fun person(l: Float, t: Float, r: Float, b: Float) = Subject(Subject.PERSON, 0.9f, Area(l, t, r, b))
    private fun asset(n: String) = JSONObject(File("src/main/assets/coach/$n").readText(Charsets.UTF_8))

    @Test
    fun standingPersonGlowsAtFaceAndChest() {
        val g = Spotlight.of(person(0.4f, 0.1f, 0.6f, 0.9f))
        assertEquals(0.5f, g.x, 0.001f)
        assertTrue(g.y in 0.2f..0.35f)
        // 밝은 자리가 무릎까지 내려가지 않는다
        assertTrue(g.y + g.ry < 0.6f)
    }

    @Test
    fun objectGlowsAtItsCenter() {
        val g = Spotlight.of(Subject(46, 0.8f, Area(0.2f, 0.4f, 0.4f, 0.6f)))
        assertEquals(0.3f, g.x, 0.001f)
        assertEquals(0.5f, g.y, 0.001f)
        assertTrue(g.rx >= 0.2f && g.ry >= 0.2f)
    }

    @Test
    fun friendsGlowTogether() {
        val a = person(0.0f, 0.18f, 0.38f, 1f)
        val b = person(0.38f, 0.31f, 0.68f, 1f)
        val c = person(0.68f, 0.38f, 1f, 1f)
        val g = Spotlight.auto(listOf(a, b, c))!!
        assertEquals(0.5f, g.x, 0.02f)
        // 세 사람의 얼굴 높이 사이에 있고 양 끝 얼굴까지 닿는다
        assertTrue(g.y in 0.35f..0.55f)
        assertTrue(g.x - g.rx < 0.19f && g.x + g.rx > 0.84f)
        // 눌러서 고르면 그 사람만
        assertEquals(Spotlight.of(c), Spotlight.at(listOf(a, b, c), Spot(0.8f, 0.5f)))
    }

    @Test
    fun passersbyDoNotMoveTheGlow() {
        val main = person(0.42f, 0.02f, 0.96f, 1f)
        val behind = listOf(person(0.06f, 0.36f, 0.14f, 0.62f), person(0.26f, 0.37f, 0.31f, 0.6f))
        assertEquals(Spotlight.of(main), Spotlight.auto(behind + main))
        assertEquals(null, Spotlight.auto(emptyList()))
        // 멀리 있는 작은 사람 둘은 묶지 않는다
        val far = listOf(person(0.1f, 0.5f, 0.15f, 0.7f), person(0.8f, 0.5f, 0.85f, 0.7f))
        assertTrue(Spotlight.auto(far)!!.x.let { it < 0.2f || it > 0.8f })
        // 멀리 있으면 넓게 밝혀 하늘에 둥근 자국이 남지 않게 한다
        assertTrue(Spotlight.of(far[0]).rx > Spotlight.of(person(0.45f, 0.2f, 0.55f, 0.9f)).rx)
    }

    @Test
    fun tapPicksThePersonUnderIt() {
        val a = person(0.1f, 0.2f, 0.3f, 0.9f)
        val b = person(0.6f, 0.2f, 0.8f, 0.9f)
        assertEquals(Spotlight.of(b), Spotlight.at(listOf(a, b), Spot(0.7f, 0.5f)))
        val free = Spotlight.at(listOf(a, b), Spot(0.45f, 0.05f))
        assertEquals(0.45f, free.x, 0.001f)
        assertEquals(0.05f, free.y, 0.001f)
    }

    @Test
    fun crowdMeansSmallerPeopleBehind() {
        val main = person(0.35f, 0.1f, 0.65f, 0.95f)
        assertFalse(Spotlight.crowd(emptyList()))
        assertFalse(Spotlight.crowd(listOf(main)))
        assertTrue(Spotlight.crowd(listOf(main, person(0.75f, 0.3f, 0.88f, 0.75f))))
        // 비슷한 크기는 일행
        assertFalse(Spotlight.crowd(listOf(main, person(0.02f, 0.1f, 0.3f, 0.95f))))
        // 멀리 있는 점 같은 사람은 풍경
        assertFalse(Spotlight.crowd(listOf(main, person(0.8f, 0.4f, 0.83f, 0.5f))))
        // 사람 아닌 것
        assertFalse(Spotlight.crowd(listOf(main, Subject(2, 0.9f, Area(0.7f, 0.3f, 0.95f, 0.6f)))))
    }

    @Test
    fun moodIsRememberedByName() {
        for (m in SpotMood.entries) assertEquals(m, SpotMood.of(m.key))
        // 처음이거나 모르는 이름이면 전부터 있던 것
        assertEquals(SpotMood.STAGE, SpotMood.of(null))
        assertEquals(SpotMood.STAGE, SpotMood.of("없는 이름"))
    }

    @Test
    fun wordsAndPracticeAreComplete() {
        val words = asset("tips.json").getJSONObject("spotlight")
        for (k in listOf("reading", "broken", "none", "crowd", "saved", "failed")) assertTrue(k, words.getString(k).isNotBlank())
        for (m in SpotMood.entries) for (k in listOf(m.key, "found_" + m.key)) assertTrue(k, words.getString(k).isNotBlank())
        val terms = asset("terms.json").getJSONArray("terms")
        val byId = (0 until terms.length()).map { terms.getJSONObject(it) }.associateBy { it.getString("id") }
        val stand = listOf("thirds", "leading_lines", "natural_frame", "foreground", "negative_space")
        val more = listOf("headroom", "dof", "angle", "golden_hour", "flash", "symmetry", "flat_lay", "scale", "keystone", "triangle", "lens", "night")
        for (id in listOf("distortion", "low_angle", "joints", "clean_bg", "side_light", "motion_blur") + stand + more) {
            if (id in stand + more) assertTrue(id, byId.getValue(id).getString("ask").isNotBlank())
            assertEquals(id, 2, byId.getValue(id).getJSONArray("lesson").length())
            assertEquals(id, 2, byId.getValue(id).getJSONArray("choices").length())
        }
        val quiz = asset("tips.json").getJSONObject("quiz")
        for (k in listOf("title", "tile", "ask")) assertTrue(k, quiz.getString(k).isNotBlank())
        for (photo in listOf("sea", "gate", "snow")) for (k in stand + listOf("photo", "done")) {
            assertTrue(photo + k, quiz.getString(photo + "_" + k).isNotBlank())
        }
        assertEquals(3, byId.getValue("wb").getJSONArray("lesson").length())
        assertEquals(3, byId.getValue("wb").getJSONArray("choices").length())
    }

    @Test
    fun seriesAndCardWordsAreComplete() {
        val words = asset("tips.json").getJSONObject("series").let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
        for (id in Series.all) for (k in listOf("_name", "_why")) assertTrue(id + k, words.getValue(id + k).isNotBlank())
        for (k in Series.steps + listOf("title", "ask", "stopped")) assertTrue(k, words.getValue(k).isNotBlank())
        // 돌아보던 사진 한 장에서 시작해 세 장을 더 찍는다
        assertTrue(Series.say(words, 1).startsWith("3장 가운데 1번째.") && Series.say(words, 1).endsWith(words.getValue("near")))
        assertTrue(Series.say(words, 3).endsWith(words.getValue("height")))
        for (k in listOf("saved", "failed")) assertTrue(k, asset("tips.json").getJSONObject("card").getString(k).isNotBlank())
    }

    @Test
    fun everyLookHasASceneStamp() {
        val looks = asset("looks.json").getJSONArray("looks")
        for (i in 0 until looks.length()) {
            val id = looks.getJSONObject(i).getString("id")
            assertTrue(id, File("src/main/assets/scenes/$id.webp").isFile)
        }
    }
}
