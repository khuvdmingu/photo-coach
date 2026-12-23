package com.personal.photocoach

import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.camera.spreadOf
import com.personal.photocoach.coach.Sky
import com.personal.photocoach.coach.lightEv
import com.personal.photocoach.coach.skyOf
import com.personal.photocoach.sensors.Barometer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkyTest {
    private fun stats(topMean: Float, sat: Float, blue: Float, spread: Float = 0.8f, mean: Float = 0.5f) =
        FrameStats(mean, 0f, 0f, topMean, 0f, mean, mean, topSat = sat, topBlue = blue, spread = spread)

    @Test fun clearSky() = assertEquals(Sky.CLEAR, skyOf(stats(0.7f, 0.12f, 0.1f), 10f, null))
    @Test fun overcast() = assertEquals(Sky.OVERCAST, skyOf(stats(0.8f, 0.02f, 0f), 10f, 12f))
    @Test fun haze() = assertEquals(Sky.HAZE, skyOf(stats(0.6f, 0.03f, 0f, spread = 0.3f), 5f, 13f))
    @Test fun nightOrGroundIsNothing() {
        assertNull(skyOf(stats(0.2f, 0.12f, 0.1f), 10f, 12f))
        assertNull(skyOf(stats(0.7f, 0.12f, 0.1f), -40f, 12f))
    }

    @Test fun whiteWallIndoorsIsNotSky() {
        // 실내: ISO 400, 1/60초
        val indoor = lightEv(400, 16_666_667L)!!
        assertNull(skyOf(stats(0.8f, 0.02f, 0f), 10f, indoor))
        // 흐린 낮: ISO 50, 1/800초
        val cloudy = lightEv(50, 1_250_000L)!!
        assertEquals(Sky.OVERCAST, skyOf(stats(0.8f, 0.02f, 0f), 10f, cloudy))
        assertNull(skyOf(stats(0.8f, 0.02f, 0f), 10f, null))
    }

    @Test fun spreadNarrowWhenFlat() {
        val c = IntArray(32); c[15] = 100; c[16] = 100
        assertEquals(2f / 32f, spreadOf(c), 0.001f)
    }

    @Test fun pressureTrend() {
        val h = 3_600_000L
        val now = 10 * h
        assertEquals(-3f, Barometer.trend(listOf((now - 3 * h) to 1013f, (now - h) to 1011f), now, 1010f)!!, 0.01f)
        // 엘리베이터로 올라가 한 번에 떨어진 것은 날씨가 아니다
        assertNull(Barometer.trend(listOf((now - 3 * h) to 1013f, (now - 2 * h) to 1013f, (now - h) to 1013f), now, 1009f))
        // 두 번만 재서는 모른다
        assertNull(Barometer.trend(listOf((now - 3 * h) to 1013f), now, 1009f))
        assertNull(Barometer.trend(listOf((now - 60_000L) to 1013f), now, 1010f))
        assertEquals(listOf(5L to 1.5f), Barometer.samples("5:1.5;bad;x:y"))
    }

    /** 12-24 QA: 5배 망원(f/3.4)은 같은 ISO, 셔터에서 빛이 2 EV 더 많다 */
    @org.junit.Test fun apertureCounts() {
        val wide = lightEv(100, 4_000_000L)!!
        val tele = lightEv(100, 4_000_000L, 3.4f)!!
        org.junit.Assert.assertEquals(2f, tele - wide, 0.05f)
    }
}
