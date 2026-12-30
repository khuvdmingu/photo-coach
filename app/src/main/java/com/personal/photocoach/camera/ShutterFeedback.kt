package com.personal.photocoach.camera

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import com.personal.photocoach.data.Feedback
import com.personal.photocoach.data.Feel
import com.personal.photocoach.data.HapticLevel
import com.personal.photocoach.data.SoundLevel
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * 찍는 순간 알림: 진동, 소리, 무음.
 *
 * 진짜 셔터처럼 두 박자다. 손가락이 닿으면 톡([press]), 떼면 막이 닫히고 열리는 찰칵([shot]).
 * 오래 여는 사진(야간, 긴 셔터)은 열 때([open])와 다 찍었을 때([close])로 나눠, 언제까지 들고 있을지 손으로 안다.
 *
 * 무음을 고르면 정말 아무 소리도 내지 않는다 (12-20 사용자 결정: 시험용 앱이고, 나라 셔터 소리 규정은 권고라서).
 * 그래서 시스템 셔터 소리(MediaActionSound)는 쓰지 않는다. 그 소리는 한국 판 폰에서 볼륨을 무시하고 크게 난다.
 * 소리는 짧은 기계식 셔터 '찰칵'을 직접 만들어 [SoundLevel] 크기로 낸다.
 * 시스템 소리 볼륨을 따르니 폰이 무음이나 진동 모드면 안 난다.
 */
class ShutterFeedback(context: Context) {
    private val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator

    /**
     * 셔터 진동의 갈래. 아무것도 적지 않으면 자판 진동과 같은 '터치'로 묶여서, 폰에서 터치 진동을 끄거나 약하게 해 두면 셔터도 같이 죽는다.
     * 이 앱의 진동은 앱 설정에서 따로 고르니 '기계가 움직이는 진동'으로 낸다.
     */
    private val mechanical = VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_PHYSICAL_EMULATION).build()

    /** 박자를 맞춘다. 찍는 순간에는 화면 쪽이 바빠서 거기서 세면 늦는다 */
    private val beat = Executors.newSingleThreadScheduledExecutor()
    private val rest = ArrayList<ScheduledFuture<*>>()
    private val click: AudioTrack? = track(shutterPcm())
    private val beep: AudioTrack? = track(beepPcm())
    private val opening = lazy { track(shutterPcm(second = false)) }
    private val closing = lazy { track(shutterPcm(first = false)) }
    private val paper = lazy { track(paperPcm()) }

    /** 손가락이 셔터에 닿았다 */
    fun press(feel: Feel) {
        if (feel.pref.haptic && feel.haptic != HapticLevel.LIGHT) vibrate(0 to VibrationEffect.EFFECT_TICK)
    }

    /** 찰칵 */
    fun shot(feel: Feel) {
        if (feel.pref.sound) play(click, feel.sound)
        if (feel.pref.haptic) when (feel.haptic) {
            HapticLevel.LIGHT -> vibrate(0 to VibrationEffect.EFFECT_TICK)
            HapticLevel.MID -> vibrate(0 to VibrationEffect.EFFECT_CLICK, CLOSE_MS to VibrationEffect.EFFECT_TICK)
            HapticLevel.DEEP -> vibrate(0 to VibrationEffect.EFFECT_HEAVY_CLICK, CLOSE_MS to VibrationEffect.EFFECT_CLICK)
        }
    }

    /** 오래 여는 사진을 찍기 시작했다 */
    fun open(feel: Feel) = one(feel, opening)

    /** 오래 여는 사진을 다 찍었다. 이제 움직여도 된다 */
    fun close(feel: Feel) = one(feel, closing)

    private fun one(feel: Feel, sound: Lazy<AudioTrack?>) {
        if (feel.pref.sound) play(sound.value, feel.sound)
        if (feel.pref.haptic) vibrate(
            0 to when (feel.haptic) {
                HapticLevel.LIGHT -> VibrationEffect.EFFECT_TICK
                HapticLevel.MID -> VibrationEffect.EFFECT_CLICK
                HapticLevel.DEEP -> VibrationEffect.EFFECT_HEAVY_CLICK
            },
        )
    }

    /** 찍은 사진이 아래 작은 사진 자리에 내려앉았다 */
    fun land(feel: Feel) = press(feel)

    /** 필름 카메라 화면: 다음 장으로 필름이 감긴다. 드르륵 하고 탁 */
    fun wind(feel: Feel) {
        if (!feel.pref.haptic || feel.haptic == HapticLevel.LIGHT) return
        val teeth = List(5) { it * 34 to VibrationEffect.EFFECT_TICK }
        vibrate(*teeth.toTypedArray(), 200 to VibrationEffect.EFFECT_CLICK)
    }

    /** 봉투에서 카드가 나온다. 종이가 스치는 사락 소리와, 다 나왔을 때 톡 */
    fun paper(feel: Feel) {
        if (feel.pref.sound) play(paper.value, feel.sound)
        if (feel.pref.haptic) vibrate(160 to VibrationEffect.EFFECT_TICK, 1080 to VibrationEffect.EFFECT_TICK)
    }

    /** 타이머 한 칸 */
    fun tick(feel: Feel) {
        if (feel.pref.sound) play(beep, feel.sound)
        if (feel.pref.haptic) vibrate(0 to VibrationEffect.EFFECT_TICK)
    }

    /** 맞춰지는 순간 가볍게 한 번 (진동을 골랐을 때만) */
    fun good(pref: Feedback) {
        if (pref.haptic) vibrate(0 to VibrationEffect.EFFECT_TICK)
    }

    /** 배율을 끌다가 칩 배율을 지날 때 톡 */
    fun step(pref: Feedback) = good(pref)

    fun release() {
        beat.shutdownNow()
        click?.release()
        beep?.release()
        for (t in listOf(opening, closing, paper)) if (t.isInitialized()) t.value?.release()
    }

    /** [beats] 는 몇 ms 뒤에 어떤 진동인지. 새로 울리면 앞에서 남은 박자는 버린다 */
    private fun vibrate(vararg beats: Pair<Int, Int>) {
        val v = vibrator ?: return
        if (beat.isShutdown) return
        rest.forEach { it.cancel(false) }
        rest.clear()
        for ((at, effect) in beats) {
            val hit = Runnable {
                try {
                    v.vibrate(VibrationEffect.createPredefined(effect), mechanical)
                } catch (_: RuntimeException) {
                }
            }
            rest += beat.schedule(hit, at.toLong(), TimeUnit.MILLISECONDS)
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

    companion object {
        /** 찰과 칵 사이. 소리, 진동, 화면의 막(ShutterBlink)이 이 박자를 같이 쓴다 */
        const val CLOSE_MS = 55
        private const val RATE = 44100

        /** 기계식 셔터: 열리는 딸깍과 닫히는 딸깍 두 번 (부드럽게 깎은 잡음 + 낮은 울림). 하나만 고를 수도 있다 */
        private fun shutterPcm(first: Boolean = true, second: Boolean = true): ShortArray {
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
            if (first) clickAt(0.0, 1f, 170.0)
            if (second) clickAt(if (first) CLOSE_MS / 1000.0 else 0.0, 0.7f, 140.0)
            return toPcm(out)
        }

        /** 종이가 스치는 소리: 뚜껑이 젖혀지는 짧은 사락 뒤에 카드가 올라오는 긴 사락. 낮은 울림을 뺀 잡음을 잘게 떨게 한다 */
        private fun paperPcm(): ShortArray {
            val out = FloatArray((RATE * 1.0).toInt())
            val rnd = Random(11)
            fun rub(startSec: Double, sec: Double, gain: Float) {
                val s0 = (startSec * RATE).toInt()
                val len = (sec * RATE).toInt()
                var low = 0f
                var soft = 0f
                var grit = 0f
                for (i in 0 until len) {
                    val k = s0 + i
                    if (k >= out.size) break
                    if (i % 380 == 0) grit = 0.55f + 0.45f * rnd.nextFloat()
                    val n = rnd.nextFloat() * 2f - 1f
                    soft += 0.42f * (n - soft)
                    low += 0.08f * (soft - low)
                    val swell = sin(PI * i / len).toFloat()
                    out[k] += gain * swell * swell * grit * (soft - low)
                }
            }
            rub(0.16, 0.22, 0.30f)
            rub(0.44, 0.48, 0.38f)
            return toPcm(out)
        }

        /** 타이머 똑딱: 짧은 높은 음 */
        private fun beepPcm(): ShortArray {
            val n = (RATE * 0.07).toInt()
            val fade = (RATE * 0.006).toInt()
            val out = FloatArray(n) { i ->
                val e = minOf(1f, i.toFloat() / fade, (n - i).toFloat() / fade)
                sin(2 * PI * 1200.0 * i / RATE).toFloat() * 0.5f * e
            }
            return toPcm(out)
        }

        private fun toPcm(f: FloatArray): ShortArray = ShortArray(f.size) { i ->
            (f[i].coerceIn(-1f, 1f) * 32000f).toInt().toShort()
        }
    }
}
