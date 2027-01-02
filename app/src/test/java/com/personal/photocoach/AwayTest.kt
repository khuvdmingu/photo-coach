package com.personal.photocoach

import com.personal.photocoach.camera.CameraSetup
import com.personal.photocoach.ui.CameraMemory
import org.junit.Assert.*
import org.junit.Test

/** 잠깐 다녀오면 쓰던 값 그대로, 오래 뒤에 열면 처음 켠 것과 같게 */
class AwayTest {
    private fun used() = CameraMemory().apply {
        mode = "night"
        setup = CameraSetup(5f, 2, null)
    }

    @Test fun shortTripKeepsEverything() {
        val m = used()
        m.leave(1_000L)
        assertFalse(m.backLate(1_000L + CameraMemory.LATE_MS - 1))
        assertEquals("night", m.mode)
        assertEquals(5f, m.setup!!.zoom)
        // 한 번 돌아왔으면 그때부터 다시 센다
        assertFalse(m.backLate(1_000_000_000L))
    }

    @Test fun longTripStartsOver() {
        val m = used()
        m.leave(1_000L)
        // 앱을 내린 다음 화면이 마저 닫혀도 처음 떠난 때부터 센다
        m.leave(1_000L + CameraMemory.LATE_MS / 2)
        assertTrue(m.backLate(1_000L + CameraMemory.LATE_MS))
        assertNull(m.mode)
        assertNull(m.setup)
        assertFalse(m.backLate(2_000_000_000L))
    }
}
