package com.personal.photocoach

import com.personal.photocoach.camera.HdrMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ln

class HdrMathTest {
    @Test fun mapCodesMeanStops() {
        assertEquals(0f, HdrMath.boostOf(0, 1f, 4f, 1f), 1e-4f)
        assertEquals(ln(4f), HdrMath.boostOf(255, 1f, 4f, 1f), 1e-4f)
        assertEquals(ln(2f), HdrMath.boostOf(128, 1f, 4f, 1f), 0.01f)
        // 1배보다 작은 값에서 시작하는 지도도 있다
        assertTrue(HdrMath.boostOf(0, 0.5f, 4f, 1f) < 0f)
    }

    /** 그대로면 그대로, 어두워지면 덜, 밝아져도 더 빛나지는 않는다 */
    @Test fun darkerShinesLess() {
        val b = ln(3f)
        assertEquals(b, HdrMath.follow(b, 0.8f, 0.8f), 1e-5f)
        assertEquals(b, HdrMath.follow(b, 0.5f, 0.9f), 1e-5f)
        val dim = HdrMath.follow(b, 0.9f, 0.3f)
        assertTrue(dim > 0f && dim < b / 2)
        // 눌러 둔 배경은 배수를 곱해도 처음 흰색보다 어둡다
        assertTrue(0.3f * kotlin.math.exp(dim) < 1f)
        assertEquals(b, HdrMath.follow(b, 0f, 0f), 1e-5f)
    }
}
