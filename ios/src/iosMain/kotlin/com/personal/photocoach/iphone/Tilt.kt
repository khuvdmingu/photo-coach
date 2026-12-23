package com.personal.photocoach.iphone

import com.personal.photocoach.sensors.MotionState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 중력과 회전으로 기울기, 든 방향, 흔들림을 잰다. 식과 기준값은 안드로이드판 sensors/Motion.kt 와 같다.
 * 다른 점: 아이폰판은 화면이 폰을 따라 돌기 때문에 '화면이 지금 서 있는 방향'을 뺀 값을 쓴다.
 * 그래서 화면이 따라 돌면 든 방향은 0 이고, 화면 회전을 잠그고 눕혔을 때만 90, 270 이 된다.
 */
internal class Tilt {
    var state = MotionState()
        private set
    private var holdNow = 0
    private var shakeAvg = 0f

    /**
     * [ax] [ay] [az] 는 '위' 방향(안드로이드 중력 센서와 같은 부호. 아이폰 중력의 반대), 폰 몸체 기준.
     * [screenDeg] 는 화면이 폰 몸체에서 돌아간 각도: 0, 90(왼쪽으로 눕힘), 180, 270(오른쪽으로 눕힘).
     */
    fun gravity(ax: Double, ay: Double, az: Double, screenDeg: Int): MotionState {
        val (gx, gy) = when (screenDeg) {
            90 -> -ay to ax
            180 -> -ax to -ay
            270 -> ay to -ax
            else -> ax to ay
        }
        val g = sqrt(gx * gx + gy * gy + az * az).coerceAtLeast(0.001)
        val angle = (atan2(gx, gy) * 180 / PI).toFloat()
        val fromFlat = (acos((az / g).coerceIn(-1.0, 1.0)) * 180 / PI).toFloat()
        val elev = (asin((-az / g).coerceIn(-1.0, 1.0)) * 180 / PI).toFloat()
        var tilt = state.tiltDeg
        val flat = fromFlat < FLAT_DEG || fromFlat > 180f - FLAT_DEG
        if (!flat) {
            var d = wrap180(angle + holdNow)
            if (abs(d) > SWITCH_DEG) {
                val nearest = (angle / 90f).roundToInt() * 90
                holdNow = ((-nearest % 360) + 360) % 360
                d = wrap180(angle + holdNow)
            }
            tilt = d
        }
        state = state.copy(tiltDeg = round(tilt, 10f), fromFlatDeg = round(fromFlat, 2f), holdDeg = holdNow, elevDeg = round(elev, 2f))
        return state
    }

    /** [spin] 은 초당 회전(라디안) */
    fun spin(spin: Double): MotionState {
        shakeAvg += 0.1f * (spin.toFloat() - shakeAvg)
        if (abs(shakeAvg - state.shake) > 0.01f) state = state.copy(shake = shakeAvg)
        return state
    }

    private companion object {
        const val FLAT_DEG = 25f
        const val SWITCH_DEG = 55f
        fun wrap180(deg: Float): Float = (((deg + 180f) % 360f) + 360f) % 360f - 180f
        fun round(v: Float, per: Float): Float = (v * per).roundToInt() / per
    }
}
