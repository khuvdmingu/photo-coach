package com.personal.photocoach

import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.data.Looks
import com.personal.photocoach.data.Scene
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
