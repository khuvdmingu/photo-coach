package com.personal.photocoach

import com.personal.photocoach.camera.ColorJob
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.Receiving
import com.personal.photocoach.camera.ShotFiles
import com.personal.photocoach.camera.ShotNews
import com.personal.photocoach.camera.countSafely
import com.personal.photocoach.color.Grade
import com.personal.photocoach.data.Looks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 찍은 것을 잃었을 때 맞게 알리고, 못 입힌 색을 다음에 마저 입힐 수 있는지 */
class ShotFilesTest {
    private val looks by lazy { Looks.parse(File("src/main/assets/coach/looks.json").readText()) }

    @Test fun lateSuccessDoesNotHideLoss() {
        val news = ShotNews()
        // 첫 사진에 색을 입히는 사이에 둘째 사진을 잃었다. 첫 사진이 늦게 끝나도 "저장했어요" 로 덮지 않는다
        assertTrue(news.failed(2))
        assertFalse(news.saved(1))
        // 첫 사진의 색 입히기가 실패해도 "원래 사진은 저장했어요" 로 덮지 않는다
        assertFalse(news.failed(1))
        assertTrue(news.isLost(2))
        // 그다음에 찍은 것은 다시 알린다
        assertTrue(news.saved(3))
    }

    @Test fun olderPhotoDoesNotGoBack() {
        val news = ShotNews()
        assertTrue(news.saved(1))
        assertTrue(news.saved(3))
        assertFalse(news.saved(2))
        // 앞 사진의 색 입히기가 늦게 실패해도 나중 것을 잃은 것으로 치지 않는다
        news.failed(2)
        assertFalse(news.isLost(3))
    }

    @Test fun rawPairSaysWhatIsLeft() {
        val whole = ShotFiles(pair = true)
        assertFalse(whole.saved(isRaw = true))
        assertTrue(whole.saved(isRaw = false))
        assertFalse(whole.onlyPhoto || whole.onlyRaw)

        // RAW 를 먼저 잃고 사진이 온다. 이미 다 받은 것으로 쳤으니 또 받았다고 하지 않는다
        val rawLost = ShotFiles(pair = true).apply { failed() }
        assertFalse(rawLost.onlyPhoto)
        assertFalse(rawLost.saved(isRaw = false))
        assertTrue(rawLost.onlyPhoto)

        // 사진이 먼저 오고 RAW 를 잃는다
        assertTrue(ShotFiles(pair = true).apply { saved(isRaw = false); failed() }.onlyPhoto)
        assertTrue(ShotFiles(pair = true).apply { saved(isRaw = true); failed() }.onlyRaw)
    }

    @Test fun singlePhoto() {
        assertTrue(ShotFiles(pair = false).saved(isRaw = false))
        val lost = ShotFiles(pair = false).apply { failed() }
        assertFalse(lost.onlyPhoto || lost.onlyRaw)
    }

    @Test fun rawLossKeepsColorNote() {
        // 사진이 먼저 와서 색을 기다리는데 RAW 를 잃었다. 색 메모를 지우면 그 사이 앱이 꺼졌을 때 색이 빠진다
        assertFalse(ShotFiles(pair = true).apply { saved(isRaw = false); failed() }.noPhoto)
        // RAW 를 먼저 잃어도 사진은 뒤이어 올 수 있다
        assertFalse(ShotFiles(pair = true).apply { failed() }.noPhoto)
        assertTrue(ShotFiles(pair = false).apply { failed() }.noPhoto)
        assertFalse(ShotFiles(pair = false).noPhoto)
    }

    @Test fun oneMissingFileDoesNotStopTheRest() {
        assertEquals(1, listOf("사라진 사진", "깨진 RAW").countSafely { if (it == "사라진 사진") throw java.io.FileNotFoundException() else true })
    }

    @Test fun leftScreenDoesNotEndNewShot() {
        val r = Receiving()
        val left = Any()
        val now = Any()
        r.set(left, true)
        r.set(left, false)
        assertFalse(r.on.value)
        // 새 화면이 사진을 받는 중에, 떠난 화면의 색 입히기가 끝난다
        r.set(now, true)
        r.set(left, false)
        assertTrue(r.on.value)
        r.set(now, false)
        assertFalse(r.on.value)
    }

    @Test fun colorJobSurvivesRestart() {
        val look = looks.first { it.cinemaRatio != null }
        val grade = Grade("노을", mapOf("green.s" to 0.35f), mapOf("all" to listOf(0f, 0.1f, 1f, 0.9f)))
        val job = ColorJob(LookParams(look, 0.7f, -0.2f, 0.4f, grade, skin = true), look.cinemaRatio, true, look.id, "PhotoCoach_20261227_180533_2", 270, true)
        val back = ColorJob.parse(job.json().toString()) { id -> looks.find { it.id == id } }!!
        assertEquals(job.params, back.params)
        assertEquals(job.json().toString(), back.json().toString())
        assertEquals(job.cinema, back.cinema)
    }

    @Test fun colorJobWithoutLook() {
        val job = ColorJob(LookParams(null, 1f, 0.3f), null, false, "", "PhotoCoach_1", 0, false)
        val back = ColorJob.parse(job.json().toString()) { null }!!
        assertEquals(job.params, back.params)
        assertNull(back.cinema)
        // 앞 판에서 적은 메모에는 피부색 칸이 없다
        assertFalse(ColorJob.parse(job.json().apply { remove("skin") }.toString()) { null }!!.params.skin)
        // 쓰다 만 메모, 앱에서 빠진 색감은 하지 않는다
        assertNull(ColorJob.parse("{\"look\": \"y20", { null }))
        val gone = ColorJob(LookParams(looks[0], 1f, 0f), null, false, looks[0].id, "PhotoCoach_1", 0, false)
        assertNull(ColorJob.parse(gone.json().toString()) { null })
    }
}
