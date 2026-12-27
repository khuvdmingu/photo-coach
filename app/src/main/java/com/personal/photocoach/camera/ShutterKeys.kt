package com.personal.photocoach.camera

import android.view.KeyEvent

/**
 * 볼륨 버튼과 블루투스 리모컨(대개 볼륨 버튼 신호를 보낸다)을 셔터로 쓴다.
 * 찍을 수 있는 화면만 [onPress] 를 걸어 둔다. 비어 있으면 볼륨 버튼은 본래대로 소리 크기를 바꾼다.
 */
object ShutterKeys {
    var onPress: (() -> Unit)? = null

    /** 셔터로 썼으면 true. 꾹 누르고 있어도 한 번만 찍는다 */
    fun handle(code: Int, down: Boolean, repeat: Int): Boolean {
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN && code != KeyEvent.KEYCODE_CAMERA) return false
        val press = onPress ?: return false
        if (down && repeat == 0) press()
        return true
    }
}
