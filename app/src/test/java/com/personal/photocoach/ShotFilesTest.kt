package com.personal.photocoach

import com.personal.photocoach.camera.ColorJob
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.ShotFiles
import com.personal.photocoach.camera.ShotNews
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

    @Test fun colorJobSurvivesRestart() {
        val look = looks.first { it.cinemaRatio != null }
        val grade = Grade("노을", mapOf("green.s" to 0.35f), mapOf("all" to listOf(0f, 0.1f, 1f, 0.9f)))
        val job = ColorJob("content://media/external/images/media/7", LookParams(look, 0.7f, -0.2f, 0.4f, grade), look.cinemaRatio, true, look.id, "PhotoCoach_20261227_180533_2", 270, true)
        val back = ColorJob.parse(job.json().toString()) { id -> looks.find { it.id == id } }!!
        assertEquals(job.params, back.params)
        assertEquals(job.json().toString(), back.json().toString())
        assertEquals(job.cinema, back.cinema)
    }

    @Test fun colorJobWithoutLook() {
        val job = ColorJob("content://media/7", LookParams(null, 1f, 0.3f), null, false, "", "PhotoCoach_1", 0, false)
        val back = ColorJob.parse(job.json().toString()) { null }!!
        assertEquals(job.params, back.params)
        assertNull(back.cinema)
        // 쓰다 만 메모, 앱에서 빠진 색감은 하지 않는다
        assertNull(ColorJob.parse("{\"uri\": \"content", { null }))
        val gone = ColorJob("content://media/7", LookParams(looks[0], 1f, 0f), null, false, looks[0].id, "PhotoCoach_1", 0, false)
        assertNull(ColorJob.parse(gone.json().toString()) { null })
    }
}
