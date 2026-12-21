package com.personal.photocoach.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * 기압계(S25 Ultra 에 있다)로 날씨가 바뀌는 흐름을 본다. 인터넷 없이.
 * 카메라를 켤 때 한 번 재고, 잰 값과 시각만 이 폰 안에 12시간 남긴다(위치는 적지 않는다).
 * 기압이 3시간에 2hPa 넘게 떨어지면 구름이 몰려오거나 비가 올 수 있다.
 */
class Barometer(context: Context) : SensorEventListener {
    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sp = context.getSharedPreferences("pressure", Context.MODE_PRIVATE)

    /** 3시간 동안 바뀐 양(hPa). 기압계가 없거나 비교할 기록이 없으면 null */
    @Volatile var change3h: Float? = null
        private set

    fun start() {
        val s = sm.getDefaultSensor(Sensor.TYPE_PRESSURE) ?: return
        sm.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL)
    }

    fun stop() = sm.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        // 한 번만 재면 된다
        sm.unregisterListener(this)
        val now = System.currentTimeMillis()
        val hpa = e.values[0]
        val old = samples(sp.getString("s", "")).filter { now - it.first < KEEP_MS }
        change3h = trend(old, now, hpa)
        val keep = (old + (now to hpa)).takeLast(48)
        sp.edit().putString("s", keep.joinToString(";") { "${it.first}:${it.second}" }).apply()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        const val KEEP_MS = 12 * 3_600_000L

        fun samples(text: String?): List<Pair<Long, Float>> =
            text.orEmpty().split(';').mapNotNull { p ->
                val (t, v) = p.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val time = t.toLongOrNull() ?: return@mapNotNull null
                val value = v.toFloatOrNull() ?: return@mapNotNull null
                time to value
            }

        /** 1시간에서 6시간 전 기록 가운데 가장 오래된 것과 견줘 3시간 몫으로 고친다 */
        fun trend(old: List<Pair<Long, Float>>, now: Long, hpa: Float): Float? {
            val base = old.filter { now - it.first in 3_600_000L..6 * 3_600_000L }.minByOrNull { it.first } ?: return null
            val hours = (now - base.first) / 3_600_000f
            return (hpa - base.second) / hours * 3f
        }
    }
}
