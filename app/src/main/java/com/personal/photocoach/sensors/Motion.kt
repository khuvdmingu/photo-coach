package com.personal.photocoach.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 폰 자세와 흔들림 */
data class MotionState(
    /** 수평에서 기운 각도(도). 세로든 가로든 가까운 쪽 기준. +면 폰이 반시계로 돌아감 = 화면 속 수평선은 시계 방향으로 기울어 보임 */
    val tiltDeg: Float = 0f,
    /** 폰이 바닥과 평평한 데서 몇 도 들렸나. 0 = 카메라가 바로 아래(음식 위에서 찍기) */
    val fromFlatDeg: Float = 90f,
    /** 지금 폰을 든 방향(시계 방향 각도, OrientationEventListener 와 같은 기준): 0(세로), 90, 180, 270 */
    val holdDeg: Int = 0,
    /** 최근 흔들림 세기(라디안/초) */
    val shake: Float = 0f,
    /** 렌즈가 수평보다 몇 도 위를 보나. +면 올려다봄(로우 앵글), -면 내려다봄, -90 이면 바로 아래 */
    val elevDeg: Float = 0f,
)

/**
 * 가속도로 기울기를, 자이로로 흔들림을 잰다.
 * 수평선, 음식 각도, 셔터가 느릴 때 흔들림 안내가 쓴다.
 */
class Motion(context: Context) : SensorEventListener {
    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val grav = FloatArray(3)
    private var shakeAvg = 0f

    private val _state = MutableStateFlow(MotionState())
    val state: StateFlow<MotionState> = _state

    fun start() {
        sm.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
            ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = sm.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                // 가속도는 손떨림이 섞이니 천천히 따라가게 거른다
                val k = if (e.sensor.type == Sensor.TYPE_GRAVITY) 1f else 0.15f
                for (i in 0..2) grav[i] += k * (e.values[i] - grav[i])
                val gx = grav[0]
                val gy = grav[1]
                val gz = grav[2]
                val g = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.001f)
                // 화면 기준 '아래' 방향 각도. 세로로 똑바로 들면 0
                val angle = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                val nearest = (angle / 90f).roundToInt() * 90
                val tilt = angle - nearest
                val hold = ((-nearest % 360) + 360) % 360
                // 화면이 하늘을 보고 카메라가 바닥을 볼 때 gz 가 +g
                val fromFlat = Math.toDegrees(acos((gz / g).coerceIn(-1f, 1f).toDouble())).toFloat()
                // 뒤 렌즈는 -z 를 본다. 렌즈 방향과 '위' 방향의 각도
                val elev = Math.toDegrees(asin((-gz / g).coerceIn(-1f, 1f).toDouble())).toFloat()
                _state.value = _state.value.copy(tiltDeg = tilt, fromFlatDeg = fromFlat, holdDeg = hold, elevDeg = elev)
            }
            Sensor.TYPE_GYROSCOPE -> {
                val m = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
                shakeAvg += 0.1f * (m - shakeAvg)
                if (abs(shakeAvg - _state.value.shake) > 0.01f) _state.value = _state.value.copy(shake = shakeAvg)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
