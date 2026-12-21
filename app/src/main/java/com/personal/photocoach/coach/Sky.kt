package com.personal.photocoach.coach

import com.personal.photocoach.camera.FrameStats

/** 카메라가 보는 하늘 */
enum class Sky { CLEAR, OVERCAST, HAZE }

/**
 * 화면 위 1/3(하늘이 있을 곳)의 밝기와 색으로 지금 하늘을 어림한다. 인터넷 없이.
 * 폰이 거의 수평이거나 조금 올려다볼 때, 낮일 때만 본다. 기준값은 S25 Ultra 로 찍어 보며 고칠 자리다.
 */
fun skyOf(s: FrameStats?, elevDeg: Float): Sky? {
    if (s == null || elevDeg !in -10f..50f || s.topMean < 0.45f) return null
    return when {
        s.topBlue > 0.05f && s.topSat > 0.07f -> Sky.CLEAR
        s.spread < 0.42f && s.mean > 0.35f && s.topSat < 0.06f -> Sky.HAZE
        s.topMean > 0.6f && s.topSat < 0.04f -> Sky.OVERCAST
        else -> null
    }
}
