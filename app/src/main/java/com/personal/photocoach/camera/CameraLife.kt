package com.personal.photocoach.camera

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/**
 * 카메라가 따라가는 화면 상태. 앱 화면([screen])을 그대로 따라가고, 사진을 받는 중이면 멈추는 것만 잠깐 미룬다.
 * 셔터를 누르고 바로 홈으로 나가거나 전화가 오거나 화면이 꺼져도 그 사진은 저장되게 하려는 것이다.
 * 안드로이드가 화면을 떠난 앱의 카메라를 곧 막으므로 [HOLD_MS] 를 넘겨 붙잡지 않는다.
 * [shown] 에는 앱 화면이 앞에 나왔는지를 알린다.
 */
internal class CameraLife(val screen: Lifecycle, private val receiving: () -> Boolean, private val shown: (Boolean) -> Unit) : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    private val main = Handler(Looper.getMainLooper())
    private var held = false
    private val letGo = Runnable { received() }
    private val watch = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) shown(true) else if (event == Lifecycle.Event.ON_PAUSE) shown(false)
        when {
            event == Lifecycle.Event.ON_DESTROY -> end()
            event == Lifecycle.Event.ON_STOP && receiving() -> {
                held = true
                main.postDelayed(letGo, HOLD_MS)
            }
            else -> {
                main.removeCallbacks(letGo)
                held = false
                registry.currentState = event.targetState
            }
        }
    }

    init {
        registry.currentState = Lifecycle.State.CREATED
        screen.addObserver(watch)
    }

    /** 사진을 다 받았다. 미뤄 둔 멈춤이 있으면 지금 멈춘다 */
    fun received() {
        main.removeCallbacks(letGo)
        if (!held) return
        held = false
        registry.currentState = Lifecycle.State.CREATED
    }

    fun end() {
        main.removeCallbacks(letGo)
        held = false
        screen.removeObserver(watch)
        registry.currentState = Lifecycle.State.DESTROYED
    }

    private companion object {
        const val HOLD_MS = 10_000L
    }
}
