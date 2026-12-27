package com.personal.photocoach

import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.vlog.ExportDesk
import com.personal.photocoach.vlog.LookCube
import com.personal.photocoach.vlog.VlogStore
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class VlogTest {
    @get:Rule val tmp = TemporaryFolder()
    private val day = LocalDate.of(2026, 12, 22)

    @Test fun overlappingExportsKeepTheirFiles() {
        // 지난번에 만들다가 꺼진 것
        val old = File(tmp.root, "vlog_export.mp4").apply { writeText("old") }
        val desk = ExportDesk()
        val first = desk.open(tmp.root).apply { writeText("1") }
        assertFalse(old.exists())
        val second = desk.open(tmp.root).apply { writeText("2") }
        assertTrue(first.exists())
        // 먼저 끝난 쪽이 뒤의 것을 지우거나 끝난 것으로 바꾸지 않는다
        desk.close(first)
        assertEquals("2", second.readText())
        assertTrue(desk.busy.value)
        desk.close(second)
        assertFalse(desk.busy.value || second.exists())
    }

    @Test fun keepsClipsByDayInOrder() {
        val s = VlogStore(tmp.root)
        s.newFile(day, LocalTime.of(14, 5, 33)).writeText("b")
        s.newFile(day, LocalTime.of(9, 0, 1)).writeText("a")
        s.newFile(day.minusDays(1), LocalTime.of(23, 59, 59)).writeText("c")
        // 찍다 만 빈 파일은 컷이 아니다
        s.newFile(day, LocalTime.of(20, 0, 0)).writeText("")
        File(tmp.root, "junk").mkdirs()
        assertEquals(listOf("09:00", "14:05"), s.clips(day).map { it.label })
        assertEquals(listOf(day, day.minusDays(1)), s.days())
    }

    @Test fun sameSecondDoesNotOverwrite() {
        val s = VlogStore(tmp.root)
        val at = LocalTime.of(14, 5, 33)
        s.newFile(day, at).writeText("a")
        s.newFile(day, at).writeText("b")
        assertEquals(listOf("a", "b"), s.clips(day).map { it.file.readText() })
        // 방금 지워서 되돌릴 수 있는 컷의 자리도 비켜 간다
        s.delete(s.clips(day).last())
        s.newFile(day, at).writeText("c")
        assertTrue(File(tmp.root, "$day/140534.mp4.gone").exists())
        assertEquals(listOf("a", "c"), s.clips(day).map { it.file.readText() })
    }

    @Test fun deletingLastClipRemovesDay() {
        val s = VlogStore(tmp.root)
        s.newFile(day, LocalTime.of(9, 0, 1)).writeText("a")
        s.delete(s.clips(day).single())
        assertTrue(s.days().isEmpty())
        s.sweep()
        assertTrue(!File(tmp.root, day.toString()).exists())
    }

    /** 잘못 지운 컷은 되돌릴 수 있고, 다음 것을 지우거나 화면에 다시 들어오면 정말로 없어진다 */
    @Test fun deletedClipComesBack() {
        val s = VlogStore(tmp.root)
        s.newFile(day, LocalTime.of(9, 0, 1)).writeText("a")
        s.newFile(day, LocalTime.of(9, 0, 5)).writeText("b")
        val (a, b) = s.clips(day)
        s.delete(a)
        assertEquals(listOf(b), s.clips(day))
        assertTrue(s.restore(a))
        assertEquals(listOf(a, b), s.clips(day))
        assertEquals("a", a.file.readText())
        s.delete(a)
        s.delete(b)
        assertTrue(!s.restore(a))
        VlogStore(tmp.root)
        assertTrue(!s.restore(b))
        assertTrue(!File(tmp.root, day.toString()).exists())
    }

    @Test fun cubeKeepsColorOrder() {
        val n = LookCube.N
        val c = LookCube.cube(LookCube.identity())
        assertEquals(0xFFFF0000.toInt(), c[n - 1][0][0])
        assertEquals(0xFF00FF00.toInt(), c[0][n - 1][0])
        assertEquals(0xFF0000FF.toInt(), c[0][0][n - 1])
        assertEquals(0xFF000000.toInt(), c[0][0][0])
    }

    /** 사진 화면에서 고른 색온도 느낌은 영상에도 남고, 색 표에 못 담는 질감만 빠진다 */
    @Test fun videoKeepsWarmth() {
        val warm = LookCube.colorOnly(LookParams(null, 1f, 0.35f))
        assertEquals(0.35f, warm.warmth, 0f)
        assertEquals(0f, warm.texture, 0f)
        assertTrue(!warm.isIdentity)
        assertTrue(LookCube.colorOnly(LookParams(null, 1f, 0f)).isIdentity)
    }

    @Test fun shotOrderAndWords() {
        assertEquals(listOf("wide", "middle", "close", "again", "middle"), (0..4).map { VlogStore.nextShot(it) })
        val w = JSONObject(File("src/main/assets/coach/tips.json").readText(Charsets.UTF_8)).getJSONObject("vlog")
        for (k in listOf("wide", "again", "middle", "close", "past", "empty", "cut", "full", "not_ready", "done", "failed", "busy", "open_failed", "title_hint", "title_note", "sharp_note")) assertTrue(k, w.getString(k).isNotBlank())
    }
}
