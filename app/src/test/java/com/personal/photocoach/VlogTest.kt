package com.personal.photocoach

import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.vlog.Band
import com.personal.photocoach.vlog.ExportDesk
import com.personal.photocoach.vlog.LookCube
import com.personal.photocoach.vlog.Music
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
        val song = desk.musicOf(first).apply { writeText("m") }
        val second = desk.open(tmp.root).apply { writeText("2") }
        assertTrue(first.exists() && song.exists())
        // 먼저 끝난 쪽이 뒤의 것을 지우거나 끝난 것으로 바꾸지 않는다
        desk.close(first)
        assertFalse(song.exists())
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

    /** 컷 차례를 바꾸면 남고, 지웠다 되돌린 컷은 옮겨 둔 자리로, 새로 찍은 컷은 맨 뒤로 온다 */
    @Test fun movedClipsStayMoved() {
        val s = VlogStore(tmp.root)
        for ((h, t) in listOf(9 to "a", 10 to "b", 11 to "c")) s.newFile(day, LocalTime.of(h, 0)).writeText(t)
        fun now() = VlogStore(tmp.root).clips(day).joinToString("") { it.file.readText() }
        assertTrue(s.move(s.clips(day)[2], -1))
        assertTrue(s.move(s.clips(day)[1], -1))
        assertEquals("cab", now())
        assertFalse("맨 앞에서 더 앞으로는 못 간다", s.move(s.clips(day)[0], -1))
        s.newFile(day, LocalTime.of(8, 0)).writeText("d")
        assertEquals("cabd", now())
        val a = s.clips(day)[1]
        s.delete(a)
        assertEquals("cbd", s.clips(day).joinToString("") { it.file.readText() })
        assertTrue(s.restore(a))
        assertEquals("cabd", now())
        // 다 지우면 차례를 적은 것도 남지 않는다
        s.clips(day).forEach { s.delete(it) }
        s.sweep()
        assertTrue(s.days().isEmpty() && !File(tmp.root, day.toString()).exists())
    }

    /** 배경음악: 영상 길이에 딱 맞고, 찢어지지 않고, 내내 들리다가 끝에서 잦아든다 */
    /** 지운 뒤에 다른 컷을 옮기고 되돌려도 제자리로 온다 */
    @Test fun restoredClipKeepsItsPlaceAfterAMove() {
        val store = VlogStore(tmp.root)
        for ((i, c) in "abcd".withIndex()) store.newFile(day, LocalTime.of(10, i)).writeText(c.toString())
        fun now() = store.clips(day).joinToString("") { it.file.readText() }
        val b = store.clips(day)[1]
        store.delete(b)
        assertTrue(store.move(store.clips(day).last(), -1))
        assertEquals("adc", now())
        assertTrue(store.restore(b))
        assertEquals("abdc", now())
        assertFalse(store.move(store.clips(day).first(), -1))
    }

    /** 시계가 뒤로 가도 방금 찍은 컷이 맨 뒤다. 보통 날에는 차례를 적지 않는다 */
    @Test fun newestClipIsLastWhenTheClockGoesBack() {
        val store = VlogStore(tmp.root)
        fun take(h: Int, c: String) = store.newFile(day, LocalTime.of(h, 0)).also { it.writeText(c); store.shot(it) }
        take(10, "a")
        take(11, "b")
        assertFalse(java.io.File(tmp.root, "$day/order.txt").exists())
        take(9, "c")
        take(12, "d")
        assertEquals("abcd", store.clips(day).joinToString("") { it.file.readText() })
    }

    @Test fun titleKeepsWholeLetters() {
        val face = "\uD83D\uDE00"
        assertEquals("a".repeat(19), VlogStore.titleOf("a".repeat(19) + face, 20))
        assertEquals("a".repeat(18) + face, VlogStore.titleOf("a".repeat(18) + face, 20))
    }

    @Test fun musicFitsTheMovie() {
        for (m in listOf(Music.CALM, Music.BRIGHT)) for (sec in listOf(1.95, 5.95, 23.95)) {
            val pcm = Band.play(m, sec)
            assertEquals((sec * Band.RATE).toInt(), pcm.size)
            assertTrue("$m 너무 큼", pcm.maxOf { kotlin.math.abs(it.toInt()) } < 28000)
            fun loud(from: Double, to: Double) = kotlin.math.sqrt((from * Band.RATE).toInt().until((to * Band.RATE).toInt()).map { pcm[it].toDouble() * pcm[it] }.average())
            // 반 초마다 재서 빈 곳이 없는지
            var at = 0.0
            while (at + 0.5 < sec - 1.2) {
                assertTrue("$m $at 초가 조용함", loud(at, at + 0.5) > 400)
                at += 0.5
            }
            assertTrue("끝이 뚝 끊기지 않음", loud(sec - 0.05, sec) < 300)
        }
        assertTrue(Band.play(Music.NONE, 2.0).all { it.toInt() == 0 })
        val f = File(tmp.root, "m.wav")
        Band.write(ShortArray(100) { 7 }, f)
        val b = f.readBytes()
        assertEquals(244, b.size)
        assertEquals("RIFF", String(b, 0, 4))
        assertEquals("data", String(b, 36, 4))
        assertEquals(7, b[44].toInt())
        assertEquals(Music.NONE, Music.of("없는 것"))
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
        for (k in listOf("wide", "again", "middle", "close", "past", "empty", "cut", "full", "not_ready", "done", "failed", "busy", "open_failed", "title_hint", "title_note", "sharp_note", "done_muted", "done_plain", "done_smaller", "done_plain_smaller", "done_muted_smaller")) assertTrue(k, w.getString(k).isNotBlank())
    }
}
