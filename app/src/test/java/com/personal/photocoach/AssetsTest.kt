package com.personal.photocoach

import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Looks
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Term
import com.personal.photocoach.data.TryKind
import com.personal.photocoach.data.findTerms
import com.personal.photocoach.data.partOfDay
import com.personal.photocoach.ui.nextLook
import com.personal.photocoach.ui.stripOrder
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 문장, 용어, 색감, 우표 파일이 서로 빠짐없이 이어지는지. 하나가 빠지면 앱에서는 조용히 안 보일 뿐이라 놓치기 쉽다 */
class AssetsTest {
    private val assets = File("src/main/assets")
    private fun json(name: String) = JSONObject(File(assets, "coach/$name").readText(Charsets.UTF_8))
    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
    private fun JSONArray.texts() = List(length()) { getString(it) }
    private fun JSONObject.keyNames() = keys().asSequence().toSet()

    private val looks = Looks.parse(File(assets, "coach/looks.json").readText(Charsets.UTF_8))
    private val lookIds = looks.map { it.id }
    private val terms = json("terms.json").getJSONArray("terms").objects().map { it.getString("id") }
    private val root = json("tips.json")
    private val tips = root.getJSONArray("tips").objects()

    @Test fun everyLookHasBothStamps() {
        assertEquals(lookIds.size, lookIds.toSet().size)
        for (dir in listOf("stamps", "scenes")) {
            val files = File(assets, dir).list().orEmpty().map { it.substringBeforeLast('.') }.toSet()
            assertEquals(dir, emptySet<String>(), lookIds.toSet() - files)
        }
    }

    @Test fun tipsPointToRealThings() {
        assertEquals(terms.size, terms.toSet().size)
        assertEquals(tips.size, tips.map { it.getString("id") }.toSet().size)
        val sceneIds = Scene.entries.map { it.id }.toSet() + "all"
        val modes = CaptureMode.entries.map { it.id }.toSet()
        for (t in tips) {
            val id = t.getString("id")
            t.optString("term").takeIf { it.isNotBlank() }?.let { assertTrue("$id 용어 $it", it in terms) }
            assertTrue("$id 장면", sceneIds.containsAll(t.getJSONArray("scenes").texts()))
            val action = t.optJSONObject("action") ?: continue
            assertTrue("$id 버튼 이름", action.getString("label").isNotBlank())
            if (action.getString("type") == "mode") assertTrue("$id 모드", action.getString("value") in modes)
        }
    }

    @Test fun picksAreRealLooks() {
        val picks = root.getJSONObject("picks")
        assertEquals(Scene.entries.map { it.id }.toSet(), picks.keyNames())
        for (k in picks.keyNames()) assertEquals(k, emptySet<String>(), picks.getJSONArray(k).texts().toSet() - lookIds.toSet())
    }

    /** 처음 안내에서 장면마다 한 줄씩 있다. 빠지면 빈 줄로 보인다 */
    @Test fun everySceneSaysWhatItTeaches() {
        val about = root.getJSONObject("scenes")
        assertEquals(Scene.entries.map { it.id }.toSet(), about.keyNames())
        for (k in about.keyNames()) assertTrue(k, about.getString(k).isNotBlank())
    }

    /** 색감 띠에는 원래 색이 맨 앞이고 모든 색감이 한 번씩만 있다. 끝에서 더 밀어도 넘치지 않는다 */
    @Test fun lookStripHasEveryLookOnce() {
        val fav = listOf(lookIds.last(), "앱에서 빠진 색감")
        val order = stripOrder(looks, fav, listOf(lookIds[3], lookIds.last()))
        assertNull(order[0])
        assertEquals(listOf(lookIds.last(), lookIds[3]), order.subList(1, 3).map { it?.id })
        assertEquals(lookIds.toSet(), order.drop(1).map { it?.id }.toSet())
        assertEquals(looks.size + 1, order.size)
        assertNull(nextLook(order, null, -1))
        assertEquals(order[1], nextLook(order, null, 1))
        assertEquals(order.last(), nextLook(order, order.last(), 1))
    }

    @Test fun cutHasEveryWord() {
        assertEquals(setOf("title", "reading", "broken", "ask", "sensor", "found", "none", "saved", "saved_small", "failed"), root.getJSONObject("cut").keyNames())
        assertTrue(root.getJSONObject("review").getString("leaning").isNotBlank())
    }

    @Test fun linesHasEveryWord() {
        assertEquals(setOf("title", "opening", "reading", "broken", "ask", "few", "erase", "saved", "failed"), root.getJSONObject("lines").keyNames())
    }

    @Test fun recolorHasEveryWord() {
        assertEquals(setOf("title", "reading", "broken", "ask", "keep", "edited", "saved", "failed"), root.getJSONObject("recolor").keyNames())
    }

    /** 용어마다 갈래가 있고, 갈래마다 용어가 있다 */
    @Test fun everyTermHasAKind() {
        val root = json("terms.json")
        val used = root.getJSONArray("terms").objects().map { it.getString("kind") }.toSet()
        assertEquals(root.getJSONObject("kinds").keyNames(), used)
    }

    /** 같이 보면 좋은 용어는 셋이고, 자기 자신이 아닌 진짜 용어다 */
    @Test fun everyTermLeadsToOthers() {
        for (o in json("terms.json").getJSONArray("terms").objects()) {
            val see = o.getJSONArray("see").texts()
            assertEquals(o.getString("id"), 3, see.toSet().size)
            assertTrue(o.getString("id"), terms.containsAll(see) && o.getString("id") !in see)
        }
    }

    /** 사진으로 연습하는 용어에는 카메라에서 해 볼 한 줄이 있고, 안내 카드 석 줄에 들어간다 */
    @Test fun everyPracticeCanBeTried() {
        val scenes = Scene.entries.map { it.id }.toSet()
        val modes = CaptureMode.entries.map { it.id }.toSet()
        for (o in json("terms.json").getJSONArray("terms").objects()) {
            val id = o.getString("id")
            val go = o.optString("go")
            assertEquals(id, o.has("lesson") || id == "horizon", go.isNotEmpty())
            if (go.isEmpty()) continue
            assertTrue(id, go.endsWith(".") && go.length in 20..56)
            assertTrue(id, !o.has("goScene") || o.getString("goScene") in scenes)
            assertTrue(id, !o.has("goMode") || o.getString("goMode") in modes)
            assertTrue(id, !o.has("goGuide") || o.getString("goGuide") in setOf("grid", "center", "level"))
        }
    }

    /** 때에 맞춰 권하는 연습은 모두 해 볼 수 있는 것이고, 남은 것 목록에는 빠짐없이 들어 있다 */
    @Test fun tryNowKnowsEveryPractice() {
        val root = json("terms.json")
        val can = root.getJSONArray("terms").objects().filter { it.has("go") }.map { it.getString("id") }.toSet()
        val now = Content.parseNow(root.getJSONObject("now"))
        assertEquals(setOf("night", "low", "meal", "day", "next"), now.keys)
        for ((key, list) in now) {
            assertTrue(key, can.containsAll(list.ids))
            assertEquals(key, list.ids.size, list.ids.toSet().size)
        }
        assertEquals(can, now.getValue("next").ids.toSet())
        val day = java.time.LocalDateTime.of(2026, 12, 27, 0, 0)
        for ((hour, part) in listOf(3 to "night", 6 to "night", 8 to "day", 12 to "meal", 16 to "low", 17 to "low", 18 to "night"))
            assertEquals(part, partOfDay(day.withHour(hour)))
        assertEquals("day", partOfDay(day.withMonth(6).withHour(6)))
        assertEquals("day", partOfDay(day.withMonth(6).withHour(17)))
        assertEquals("low", partOfDay(day.withMonth(6).withHour(19)))
    }

    /** 이름이 맞는 것이 앞에 오고, 덜 친 글자와 띄어쓰기가 있어도 찾는다 */
    @Test fun findsTermsByNameOrMeaning() {
        val all = json("terms.json").getJSONArray("terms").objects().map { o ->
            Term(o.getString("id"), o.getString("name"), o.optString("en"), o.optString("plain"), o.getString("oneLine"), "", "",
                o.optString("when"), TryKind.NONE, emptyList(), "", emptyList())
        }
        fun ids(q: String) = findTerms(all, q).map { it.id }
        assertEquals("aperture", ids("조리ㄱ").first())
        assertEquals("iso", ids("iso").first())
        assertEquals("dof", ids("배경흐림").first())
        assertEquals("thirds", ids(" 3 분할").first())
        assertTrue(ids("구도").size >= 6)
        assertEquals(all.size, ids("  ").size)
        assertEquals(emptyList<String>(), ids("ㅋㅋ"))
        assertEquals(emptyList<String>(), ids("없는말입니다"))
    }

    /** 화면 글 규칙: 가운뎃점 없이, '단추' 대신 '버튼', 앞뒤 빈칸 없이 */
    @Test fun wordsFollowTheRules() {
        fun check(where: String, v: Any?) {
            when (v) {
                is JSONObject -> for (k in v.keyNames()) if (!k.startsWith("_")) check("$where/$k", v.get(k))
                is JSONArray -> for (i in 0 until v.length()) check("$where/$i", v.get(i))
                is String -> {
                    assertFalse("$where: $v", '·' in v || "단추" in v || "  " in v)
                    assertEquals(where, v.trim(), v)
                }
            }
        }
        for (name in listOf("tips.json", "terms.json", "looks.json", "nudges.json")) check(name, json(name))
    }
}
