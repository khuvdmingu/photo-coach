package com.personal.photocoach

import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.camera.spreadOf
import com.personal.photocoach.coach.Sky
import com.personal.photocoach.coach.skyOf
import com.personal.photocoach.sensors.Barometer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkyTest {
    private fun stats(topMean: Float, sat: Float, blue: Float, spread: Float = 0.8f, mean: Float = 0.5f) =
        FrameStats(mean, 0f, 0f, topMean, 0f, mean, mean, topSat = sat, topBlue = blue, spread = spread)

    @Test fun clearSky() = assertEquals(Sky.CLEAR, skyOf(stats(0.7f, 0.12f, 0.1f), 10f))
    @Test fun overcast() = assertEquals(Sky.OVERCAST, skyOf(stats(0.8f, 0.02f, 0f), 10f))
    @Test fun haze() = assertEquals(Sky.HAZE, skyOf(stats(0.6f, 0.03f, 0f, spread = 0.3f), 5f))
    @Test fun nightOrGroundIsNothing() {
        assertNull(skyOf(stats(0.2f, 0.12f, 0.1f), 10f))
        assertNull(skyOf(stats(0.7f, 0.12f, 0.1f), -40f))
    }

    @Test fun spreadNarrowWhenFlat() {
        val c = IntArray(32); c[15] = 100; c[16] = 100
        assertEquals(2f / 32f, spreadOf(c), 0.001f)
    }

    @Test fun pressureTrend() {
        val now = 10 * 3_600_000L
        val old = listOf((now - 3 * 3_600_000L) to 1013f, (now - 30 * 60_000L) to 1012f)
        assertEquals(-3f, Barometer.trend(old, now, 1010f)!!, 0.01f)
        assertNull(Barometer.trend(listOf((now - 60_000L) to 1013f), now, 1010f))
        assertEquals(listOf(5L to 1.5f), Barometer.samples("5:1.5;bad;x:y"))
    }
}
