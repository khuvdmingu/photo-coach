package com.personal.photocoach.data

import android.content.Context

/** 작은 설정과 기록. 기기 밖으로 나가지 않는다 (백업 꺼 둠) */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("coach", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()

    /** 온보딩에서 고른 '주로 찍는 것'. 카메라를 열 때 처음 장면 */
    var scene: Scene
        get() = Scene.of(sp.getString("scene", null))
        set(v) = sp.edit().putString("scene", v.id).apply()

    /** 카메라 첫 화면 말풍선 안내를 아직 안 봤나 */
    var showCameraHints: Boolean
        get() = sp.getBoolean("camera_hints", true)
        set(v) = sp.edit().putBoolean("camera_hints", v).apply()

    /** 한 번이라도 카드를 본 용어 (배운 용어 모음) */
    val learned: Set<String>
        get() = sp.getStringSet("learned", emptySet())?.toSet() ?: emptySet()

    fun learn(termId: String) {
        val now = learned + termId
        sp.edit().putStringSet("learned", now).apply()
    }
}
