package com.personal.photocoach.camera

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.VibrationEffect
import android.os.VibratorManager
import com.personal.photocoach.data.Feedback
import com.personal.photocoach.data.SoundLevel
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * 찍는 순간 알림: 진동, 소리, 무음.
 *
 * 무음을 고르면 정말 아무 소리도 내지 않는다 (12-20 사용자 결정: 시험용 앱이고, 나라 셔터 소리 규정은 권고라서).
 * 그래서 시스템 셔터 소리(MediaActionSound)는 쓰지 않는다. 그 소리는 한국 판 폰에서 볼륨을 무시하고 크게 난다.
 * 소리는 짧은 기계식 셔터 '찰칵'을 직접 만들어 [SoundLevel] 크기로 낸다.
 * 시스템 소리 볼륨을 따르니 폰이 무음이나 진동 모드면 안 난다.
 */
class ShutterFeedback(context: Context) {
    private val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    private val click: AudioTrack? = track(shutterPcm())
    private val beep: AudioTrack? = track(beepPcm())

    fun shot(pref: Feedback, level: SoundLevel) {
        when (pref) {
            Feedback.SOUND -> play(click, level)
            Feedback.HAPTIC -> vibrate(VibrationEffect.EFFECT_HEAVY_CLICK)
            Feedback.NONE -> Unit
        }
    }

    /** 타이머 한 칸 */
    fun tick(pref: Feedback, level: SoundLevel) {
        when (pref) {
            Feedback.SOUND -> play(beep, level)
            Feedback.HAPTIC -> vibrate(VibrationEffect.EFFECT_TICK)
            Feedback.NONE -> Unit
        }
    }

    /** 맞춰지는 순간 가볍게 한 번 (진동을 골랐을 때만) */
    fun good(pref: Feedback) {
        if (pref == Feedback.HAPTIC) vibrate(VibrationEffect.EFFECT_TICK)
    }

    /** 배율을 끌다가 칩 배율을 지날 때 톡 */
    fun step(pref: Feedback) = good(pref)

    fun release() {
        click?.release()
        beep?.release()
    }

    private fun vibrate(effect: Int) {
        try {
            vibrator?.vibrate(VibrationEffect.createPredefined(effect))
        } catch (_: RuntimeException) {
        }
    }

    private fun play(t: AudioTrack?, level: SoundLevel) {
        t ?: return
        try {
            // 한 번 다 울린 정적 트랙은 멈추고 처음으로 되감아야 다시 울린다
            if (t.playState != AudioTrack.PLAYSTATE_STOPPED) t.stop()
            t.reloadStaticData()
            t.setVolume(level.volume)
            t.play()
        } catch (_: IllegalStateException) {
        }
    }

    private fun track(pcm: ShortArray): AudioTrack? = try {
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
            .also { it.write(pcm, 0, pcm.size) }
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val RATE = 44100

        /** 기계식 셔터: 열리는 딸깍과 닫히는 딸깍 두 번 (부드럽게 깎은 잡음 + 낮은 울림) */
        fun shutterPcm(): ShortArray {
            val n = (RATE * 0.11).toInt()
            val out = FloatArray(n)
            val rnd = Random(7)
            fun clickAt(startSec: Double, gain: Float, body: Double) {
                val s0 = (startSec * RATE).toInt()
                var lp = 0f
                for (i in 0 until (RATE * 0.035).toInt()) {
                    val k = s0 + i
                    if (k >= n) break
                    val t = i.toDouble() / RATE
                    val env = exp(-t / 0.004).toFloat()
                    lp += 0.35f * ((rnd.nextFloat() * 2f - 1f) - lp)
                    val thump = (sin(2 * PI * body * t) * exp(-t / 0.009)).toFloat()
                    out[k] += gain * (0.75f * lp * env + 0.45f * thump)
                }
            }
            clickAt(0.0, 1f, 170.0)
            clickAt(0.055, 0.7f, 140.0)
            return toPcm(out)
        }

        /** 타이머 똑딱: 짧은 높은 음 */
        fun beepPcm(): ShortArray {
            val n = (RATE * 0.07).toInt()
            val fade = (RATE * 0.006).toInt()
            val out = FloatArray(n) { i ->
                val e = minOf(1f, i.toFloat() / fade, (n - i).toFloat() / fade)
                sin(2 * PI * 1200.0 * i / RATE).toFloat() * 0.5f * e
            }
            return toPcm(out)
        }

        fun toPcm(f: FloatArray): ShortArray = ShortArray(f.size) { i ->
            (f[i].coerceIn(-1f, 1f) * 32000f).toInt().toShort()
        }
    }
}
