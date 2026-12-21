package com.personal.photocoach

import com.personal.photocoach.coach.PlaceBook
import com.personal.photocoach.data.Looks
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

class PlacesTest {
    private fun asset(n: String) = File("src/main/assets/coach/$n").readText(Charsets.UTF_8)
    private val book = PlaceBook(asset("places.json"), asset("nudges.json"))
    private val looks = Looks.parse(asset("looks.json")).associateBy { it.id }
    private val seoul = ZoneId.of("Asia/Seoul")
    private fun ms(t: String) = LocalDateTime.parse(t).atZone(seoul).toInstant().toEpochMilli()
    private fun city(lat: Double, lon: Double) = book.find(lat, lon)?.let { it.cc + " " + it.label }
    private fun ask(lat: Double, lon: Double, t: String, placeDone: Boolean = false, goldenDone: Boolean = false) =
        book.nudge(book.find(lat, lon)!!, ms(t), seoul, placeDone, goldenDone) { looks[it]?.shortTitle }

    @Test fun knowsKoreaAndJapanOnly() {
        assertEquals("KR 서울", city(37.498, 127.028))
        assertEquals("KR 수원", city(37.266, 127.0))
        assertEquals("KR 제주", city(33.25, 126.56))
        assertEquals("KR 부산", city(35.158, 129.16))
        assertEquals("JP 후쿠오카", city(33.59, 130.40))
        assertEquals("JP 가마쿠라", city(35.306, 139.5))
        assertEquals("JP 교토", city(34.967, 135.773))
        // 부산과 가깝지만 일본인 쓰시마
        assertEquals("JP", book.find(34.2, 129.29)?.cc)
        for ((lat, lon) in listOf(48.8566 to 2.3522, 25.03 to 121.56, 31.23 to 121.47, 43.12 to 131.89, 37.4 to 131.0 + 1.5)) {
            assertNull("$lat $lon", book.find(lat, lon))
        }
    }

    /** 2024 년 천문연구원과 일본 국립천문대가 알리는 때와 몇 분 안쪽이어야 한다 (서울 하지 05:11 19:57, 동지 07:43 17:17) */
    @Test fun sunsetIsCloseEnough() {
        fun near(want: String, got: Long) = assertTrue("$want ${(got - ms(want)) / 60000}", abs(got - ms(want)) < 4 * 60_000)
        val june = PlaceBook.sunTimes(37.566, 126.978, ms("2024-06-21T12:00:00"))!!
        near("2024-06-21T05:11:00", june.rise); near("2024-06-21T19:57:00", june.set)
        val dec = PlaceBook.sunTimes(37.566, 126.978, ms("2024-12-21T01:00:00"))!!
        near("2024-12-21T07:43:00", dec.rise); near("2024-12-21T17:17:00", dec.set)
        assertEquals(dec, PlaceBook.sunTimes(37.566, 126.978, ms("2024-12-21T23:00:00")))
    }

    @Test fun suggestsByPlaceAndTime() {
        assertEquals("y2026", ask(33.59, 130.40, "2026-12-22T20:00:00")?.lookId)
        assertEquals("후쿠오카에 있네요. 강가와 카페에 " + looks["s_cneg"]!!.shortTitle + " 어때요?", ask(33.59, 130.40, "2026-12-22T13:00:00")?.text)
        // 해 지기 전이면 노을이 먼저, 이미 했으면 장소
        val golden = ask(37.566, 126.978, "2026-12-22T16:50:00")!!
        assertTrue(golden.golden)
        assertTrue(golden.text, Regex("^2[5-9]분 뒤").containsMatchIn(golden.text))
        assertFalse(ask(37.566, 126.978, "2026-12-22T16:50:00", goldenDone = true)!!.golden)
        assertNull(ask(37.566, 126.978, "2026-12-22T13:00:00", placeDone = true))
        // 이름난 여행지가 아닌 한국 도시는 철이나 노을만
        assertNull(ask(37.266, 127.0, "2026-12-22T13:00:00"))
        assertEquals("s_pro400h", ask(37.266, 127.0, "2026-04-05T13:00:00")?.lookId)
    }

    @Test fun textsAreComplete() {
        for (id in book.lookIds) assertNotNull(id, looks[id])
        assertEquals("도시의 초록", looks["y2026"]!!.shortTitle)
        assertFalse(asset("nudges.json").contains("·"))
    }
}
