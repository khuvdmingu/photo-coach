package com.personal.photocoach.coach

import com.personal.photocoach.camera.FrameStats
import kotlin.math.log2

/** 카메라가 보는 하늘 */
enum class Sky { CLEAR, OVERCAST, HAZE }

/** 이보다 어두우면 낮의 바깥이 아니다. 흐린 낮은 12 안팎, 밝은 실내는 8 안팎 (EV100) */
const val OUTDOOR_EV = 10f

/**
 * ISO, 셔터, 조리개로 어림한 빛의 양(EV100). 값을 모르면 null.
 * 조리개를 모르면 S25 Ultra 1배의 f/1.7 로 본다 (3배 f/2.4, 5배 f/3.4 는 1~2 EV 어둡게 잡혀 흐린 날을 실내로 볼 수 있다)
 */
fun lightEv(iso: Int?, exposureNs: Long?, fNumber: Float? = null): Float? {
    if (iso == null || exposureNs == null || iso <= 0 || exposureNs <= 0) return null
    val f = fNumber?.takeIf { it in 0.9f..32f } ?: 1.7f
    return log2(f * f / (exposureNs / 1e9f)) - log2(iso / 100f)
}

/**
 * 화면 위 1/3(하늘이 있을 곳)의 밝기와 색으로 지금 하늘을 어림한다. 인터넷 없이.
 * 폰이 거의 수평이거나 조금 올려다볼 때, 낮일 때만 본다. 기준값은 S25 Ultra 로 찍어 보며 고칠 자리다.
 * 실내의 하얀 벽은 흐린 하늘과 색이 같아서 빛의 양([light])으로 가른다. 빛의 양을 모르면 파란 하늘만 말한다.
 */
fun skyOf(s: FrameStats?, elevDeg: Float, light: Float?): Sky? {
    if (s == null || elevDeg !in -10f..50f || s.topMean < 0.45f) return null
    if (light != null && light < OUTDOOR_EV) return null
    return when {
        s.topBlue > 0.05f && s.topSat > 0.07f -> Sky.CLEAR
        light == null -> null
        s.spread < 0.42f && s.mean > 0.35f && s.topSat < 0.06f -> Sky.HAZE
        s.topMean > 0.6f && s.topSat < 0.04f -> Sky.OVERCAST
        else -> null
    }
}
