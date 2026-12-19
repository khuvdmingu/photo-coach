package com.personal.photocoach.camera

import android.content.Context
import android.media.AudioManager
import android.media.MediaActionSound
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.VibratorManager
import com.personal.photocoach.data.Feedback

/**
 * 찍는 순간 알림: 진동, 소리, 없음.
 * 한국, 일본 판 폰처럼 셔터 소리를 꼭 내야 하는 기기([mustSound])는 무엇을 골라도 소리를 낸다.
 */
class ShutterFeedback(context: Context) {
    private val sound = MediaActionSound().apply { load(MediaActionSound.SHUTTER_CLICK) }
    private val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    private var tone: ToneGenerator? = null

    /** 이 기기는 셔터 소리를 끌 수 없나 (나라 규정) */
    val mustSound: Boolean = MediaActionSound.mustPlayShutterSound()

    fun shot(pref: Feedback) {
        if (pref == Feedback.SOUND || mustSound) sound.play(MediaActionSound.SHUTTER_CLICK)
        if (pref == Feedback.HAPTIC) vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
    }

    /** 타이머 한 칸 */
    fun tick(pref: Feedback) {
        when (pref) {
            Feedback.HAPTIC -> vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            Feedback.SOUND -> {
                val t = tone ?: try {
                    ToneGenerator(AudioManager.STREAM_SYSTEM, 60).also { tone = it }
                } catch (_: RuntimeException) {
                    null
                }
                t?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
            }
            Feedback.NONE -> Unit
        }
    }

    /** 맞춰지는 순간 가볍게 한 번 (진동을 골랐을 때만) */
    fun good(pref: Feedback) {
        if (pref == Feedback.HAPTIC) vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
    }

    fun release() {
        sound.release()
        tone?.release()
    }
}
