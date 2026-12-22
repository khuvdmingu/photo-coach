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

        /**
         * 최근 6시간 기록에 곧은 선을 그어 3시간 몫의 변화를 본다. 두 시간 넘게, 30분 넘는 사이를 두고 세 번은 재야 한다.
         * 엘리베이터나 언덕을 오르면 기압이 한 번에 뚝 떨어진다(10m 에 약 1.2hPa). 선에서 크게 벗어난 점이 있으면
         * 날씨가 아니라 높이가 바뀐 것으로 보고 아무 말도 하지 않는다.
         */
        fun trend(old: List<Pair<Long, Float>>, now: Long, hpa: Float): Float? {
            val pts = mutableListOf(0f to hpa)
            for ((t, v) in old.sortedByDescending { it.first }) {
                val h = (now - t) / 3_600_000f
                if (h > 6f) break
                if (h - pts.last().first >= 0.5f) pts += h to v
            }
            if (pts.size < 3 || pts.last().first < 2f) return null
            val mx = pts.map { it.first }.average().toFloat()
            val my = pts.map { it.second }.average().toFloat()
            val slope = pts.map { (it.first - mx) * (it.second - my) }.sum() / pts.map { (it.first - mx) * (it.first - mx) }.sum()
            if (pts.any { kotlin.math.abs(it.second - (my + slope * (it.first - mx))) > MAX_OFF_LINE }) return null
            // 가로축이 '몇 시간 전'이라 부호를 뒤집는다
            return -slope * 3f
        }

        private const val MAX_OFF_LINE = 0.5f
    }
}
