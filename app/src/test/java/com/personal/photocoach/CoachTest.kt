package com.personal.photocoach

import com.personal.photocoach.camera.CaptureInfo
import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.camera.inTopThird
import com.personal.photocoach.coach.Coach
import com.personal.photocoach.coach.Inputs
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Tip
import com.personal.photocoach.sensors.MotionState
import org.junit.Assert.*
import org.junit.Test

class CoachTest {
    private val base = Inputs(null, CaptureInfo(null, null, null), MotionState(), Scene.LANDSCAPE, 1f, 0f)

    @Test fun topFollowsRotation() {
        for ((deg, point) in listOf(0 to (4 to 0), 90 to (0 to 6), 180 to (4 to 11), 270 to (8 to 6))) {
            assertTrue(inTopThird(point.first, point.second, 9, 12, deg))
            assertFalse(inTopThird(4, 6, 9, 12, deg))
            assertFalse(inTopThird(8 - point.first, 11 - point.second, 9, 12, deg))
        }
    }

    @Test fun levelThresholdMatchesGuide() {
        fun tilted(a: Float, elevation: Float = 90f) =
            "tilted" in Signals.active(base.copy(motion = MotionState(a, elevation)))
        assertFalse(tilted(0.9f))
        assertTrue(tilted(1f))
        assertTrue(tilted(-6f))
        assertFalse(tilted(6f, 10f))
    }

    @Test fun correctedSkyDoesNotAskForSameExposure() {
        val sky = base.copy(stats = FrameStats(0.6f, 0.1f, 0f, 0.95f, 0.2f, 0.6f, 0.6f))
        assertTrue("sky_clipped" in Signals.active(sky))
        assertFalse("sky_clipped" in Signals.active(sky.copy(ev = -2f / 3)))
        assertFalse("highlights_clipped" in Signals.active(sky.copy(ev = -0.5f)))
    }

    @Test fun noRepeatPortraitMode() {
        val person = base.copy(scene = Scene.PEOPLE)
        assertTrue("people_bokeh" in Signals.active(person))
        assertFalse("people_bokeh" in Signals.active(person.copy(mode = "portrait")))
    }

    @Test fun snoozeIsPerTipAndExpires() {
        val tip = Tip("level", "tilted", setOf(Scene.LANDSCAPE), 95, "", "", null, null, null)
        val coach = Coach(listOf(tip), holdTicks = 1)
        fun pick(now: Long) = coach.update(setOf("tilted"), Scene.LANDSCAPE, now).warning
        assertEquals(tip, pick(10))
        coach.snooze("level", 20)
        assertNull(pick(60_019))
        assertEquals(tip, pick(60_021))
    }
}
