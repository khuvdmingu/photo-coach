package com.personal.photocoach.coach

import com.personal.photocoach.camera.CaptureInfo
import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Tip
import com.personal.photocoach.sensors.MotionState
import kotlin.math.abs

/** 안내를 고르는 데 쓰는 지금 상황 */
data class Inputs(
    val stats: FrameStats?,
    val info: CaptureInfo,
    val motion: MotionState,
    val scene: Scene,
    val zoom: Float,
    /** 지금 걸어 둔 밝기(EV). 이미 낮췄는데 또 낮추라고 하지 않게 */
    val ev: Float,
    /** 지금 촬영 모드 id (photo, night, portrait, hdr, retouch, pro) */
    val mode: String = "photo",
    /** 기압이 3시간에 바뀐 양(hPa). 기압계가 없거나 기록이 모자라면 null */
    val pressure3h: Float? = null,
    /** 주인공 뒤에 눈길을 뺏을 사람이 있나 (Spotlight.crowd) */
    val crowd: Boolean = false,
    /** 설정에서 날씨 보기를 켰나 */
    val weather: Boolean = true,
)

/**
 * 상황 이름(signal)을 켜고 끈다. 문장은 tips.json 에 있고, 여기는 '언제'만 정한다.
 * 기준값은 S25 Ultra 로 찍어 보며 고칠 자리다 (지시서 9절 확인 목록).
 */
object Signals {
    /** 수평이 맞았다고 보는 범위(도) */
    const val LEVEL_OK_DEG = 1.0f

    /** 이보다 더 올려다보면 방사형 구도로 본다(도) */
    const val RADIAL_DEG = 60f

    /** 1배에서 손에 들고 찍기에 느린 셔터(1/30초) */
    const val SLOW_NS = 33_000_000L

    fun active(i: Inputs): Set<String> {
        val out = mutableSetOf<String>()
        val s = i.stats
        val iso = i.info.iso
        val expNs = i.info.exposureNs
        val m = i.motion
        val flatShot = m.fromFlatDeg < 35f

        // 수평: 폰을 세워 들었을 때만 (바닥을 내려다보면 수평선이 없다)
        // 하늘로 확 올려도(155도 넘게) Motion 이 기울기를 멈춰 두므로 그때도 뺀다 (멈춘 각도로 안내가 남고 방사형 구도를 가림)
        if (m.fromFlatDeg in 35f..145f && abs(m.tiltDeg) in LEVEL_OK_DEG..20f &&
            (i.scene == Scene.LANDSCAPE || i.scene == Scene.TRAVEL || i.scene == Scene.OBJECT)
        ) out += "tilted"

        // 어두워서 ISO 가 높음
        // 야간 모드로 바꾼 뒤에는 미리보기 ISO 가 그대로 높아도 다시 겁주지 않는다. 프로는 ISO 를 손으로 정한다
        if (i.mode != "night" && i.mode != "pro" &&
            iso != null && (iso >= 1600 || (s != null && s.mean < 0.25f && iso >= 800))
        ) out += "dark_noisy"

        // 셔터가 느린데 손이 흔들림. 당길수록 같은 떨림이 사진에 배율만큼 크게 남으므로, 밝은 곳이어도 배율에 맞춰 더 짧은 셔터부터 알린다
        if (expNs != null && m.shake > 0.15f) {
            if (expNs >= SLOW_NS) out += "slow_shaky"
            else if (i.zoom >= 2f && expNs >= SLOW_NS / i.zoom) out += "zoom_shaky"
        }

        // 야간 모드인데 밖에서도 낮만큼 밝다. 카메라가 이 모드에서 ISO 와 셔터를 알려 줄 때만 안다
        val light = lightEv(iso, expNs, i.info.aperture)
        if (i.mode == "night" && light != null && light >= OUTDOOR_EV && s != null && s.mean > 0.3f) out += "bright_night"

        // 어두운 주인공을 살리려고 밝기를 올려 둔 상태. 그때 창밖이나 전등이 하얀 것은 고른 결과다
        val liftedDark = s != null && i.ev >= 0.45f && (s.edgeMean - s.centerMean > 0.15f || s.mean < 0.4f)
        if (s != null) {
            // 밝은 곳과 어두운 곳이 같이 있으면 하나를 살릴 때 하나를 잃는다. 이미 한쪽을 골랐으면 반대로 가라고 하지 않는다.
            // (역광이라 밝기를 올렸더니 창밖이 하얗다고 낮추라 하고, 낮추면 다시 올리라 하던 것)
            val savedBright = i.ev <= -0.45f
            // 하늘이 하얗게 날아감 (위 1/3)
            if (s.topClip > 0.06f && s.topMean > 0.8f && i.ev > -0.5f && !liftedDark) out += "sky_clipped"
            // 전체에서 날아간 곳이 많음
            if (s.clipHigh > 0.08f && i.ev > -0.5f && !liftedDark) out += "highlights_clipped"
            // 역광: 가장자리는 밝고 가운데는 어두움
            if (!savedBright && s.edgeMean - s.centerMean > 0.28f && s.centerMean < 0.38f && i.ev < (if (i.scene == Scene.PEOPLE || i.scene == Scene.TRAVEL || i.scene == Scene.FULLBODY) 0.85f else 0.5f)) out += "backlit"
            // 전체가 너무 어두운데 ISO 는 아직 낮음 (밝기만 올리면 되는 경우)
            if (s.mean < 0.2f && (iso == null || iso < 800) && i.ev < 0.5f && !(savedBright && s.clipHigh > 0.02f)) out += "too_dark"
        }

        // 어두움: 야간 모드가 아니면 야간 모드를 권한다
        val veryDark = (iso != null && iso >= 3200) || (s != null && s.mean < 0.12f)
        // 프로에서 직접 맞추는 중에는 권하지 않는다. 모드를 바꾸면 맞춘 값이 지워진다
        val auto = i.mode != "night" && i.mode != "pro"
        if (auto && veryDark) out += "very_dark"
        if (auto && s != null && s.mean < 0.25f) out += "dark_hint"
        // 밝고 어두운 차이가 큼: HDR 권하기. 다른 모드를 골라 쓰고 있으면 바꾸라고 하지 않는다 (야간과 HDR 을 번갈아 권하던 것)
        if (i.mode == "photo" && s != null && s.clipHigh > 0.04f && s.clipLow > 0.08f) out += "high_contrast"

        val e = m.elevDeg
        val upright = !flatShot && e > -60f
        // 전신: 렌즈 각도로 다리 길이 안내
        if (i.scene == Scene.FULLBODY && upright) {
            if (e < -4f) out += "fb_looking_down"
            if (e > 22f) out += "fb_too_up"
            if (e in 2f..22f) out += "fb_good_angle"
        }
        if (i.scene == Scene.FULLBODY && i.zoom < 0.95f) out += "fb_ultrawide"
        // 인물을 위에서 내려다봄
        if (i.scene == Scene.PEOPLE && upright && e < -15f) out += "people_high_angle"
        // 풍경, 여행에서 폰이 위를 봄 (건물 세로선)
        if ((i.scene == Scene.LANDSCAPE || i.scene == Scene.TRAVEL) && e in 12f..60f) out += "pitched_up"
        // 일부러 하늘을 향해 확 올려다봄: 바로 세우라는 대신 선을 한 점으로 모으는 구도
        if ((i.scene == Scene.LANDSCAPE || i.scene == Scene.TRAVEL) && e > RADIAL_DEG) out += "look_up_radial"

        // 하늘과 기압으로 어림한 날씨 (인터넷 없이)
        if (i.weather) when (skyOf(s, e, light)) {
            Sky.CLEAR -> out += "sky_clear"
            Sky.OVERCAST -> out += "sky_overcast"
            Sky.HAZE -> out += "sky_haze"
            null -> Unit
        }
        if (i.weather) i.pressure3h?.let { if (it < -2f) out += "pressure_falling" }

        // 사람을 초광각으로 가까이
        if (i.scene == Scene.PEOPLE && i.zoom < 0.95f) out += "people_ultrawide"
        // 사람인데 1배: 배경 흐림 팁
        if (i.scene == Scene.PEOPLE && i.mode == "photo" && i.zoom in 0.95f..1.5f) out += "people_bokeh"

        if (i.crowd) out += "crowd"

        // 음식: 위에서 찍으려다 덜 눕힘 / 다 눕힘
        if (i.scene == Scene.FOOD) {
            if (m.fromFlatDeg in 6f..30f) out += "food_almost_top"
            if (m.fromFlatDeg < 6f) out += "food_top_ok"
            if (m.fromFlatDeg in 30f..70f) out += "food_angle"
        }

        // 오브제(물건, 소품): 배율, 위에서 내려다보기, 반짝임
        if (i.scene == Scene.OBJECT) {
            if (i.zoom < 0.95f) out += "obj_ultrawide"
            if (i.zoom in 0.95f..1.5f && upright) out += "obj_one_x"
            if (m.fromFlatDeg in 6f..25f) out += "obj_almost_top"
            if (m.fromFlatDeg < 6f) out += "obj_top_ok"
            if (s != null && s.clipHigh in 0.015f..0.08f && i.ev > -0.15f && !liftedDark) out += "obj_glare"
        }

        // 장면별 '알아 두면 좋은 것' (늘 켜져 있고 우선순위가 낮다)
        out += "idle"
        return out
    }
}

/**
 * 켜진 상황 가운데 지금 보여 줄 안내 하나를 고른다.
 * 깜박이지 않게: 새 안내는 [holdTicks] 번 연속 켜져야 나오고, 한 번 나오면 [minShowMs] 동안은 그대로 둔다.
 * 그 뒤에도 신호가 [holdTicks] 번 연속 꺼져야 내린다 (문턱 근처 손떨림으로 켜졌다 꺼졌다 하지 않게).
 */
class Coach(private val tips: List<Tip>, private val holdTicks: Int = 3, private val minShowMs: Long = 2000) {
    private val streak = mutableMapOf<String, Int>()
    private var current: Tip? = null
    private var shownAt = 0L
    private var offStreak = 0
    /** 곁들이는 한 줄도 문턱 근처에서 깜박이지 않게 같은 규칙으로 붙잡는다 */
    private var soft: Tip? = null
    private var softOff = 0
    private val snoozedUntil = mutableMapOf<String, Long>()

    /** '괜찮아요'를 누른 안내는 1분 동안 다시 안 띄운다 */
    fun snooze(tipId: String, now: Long = System.currentTimeMillis()) {
        snoozedUntil[tipId] = now + 60_000L
        if (current?.id == tipId) current = null
    }

    data class Pick(
        /** 고쳐 볼 것 (없으면 null) */
        val warning: Tip?,
        /** 고칠 것이 없을 때 곁들일 한 줄 */
        val idle: Tip?,
    )

    fun update(signals: Set<String>, scene: Scene, now: Long = System.currentTimeMillis()): Pick {
        val candidates = tips.filter { it.signal in signals && scene in it.scenes && (snoozedUntil[it.id] ?: 0L) < now }
        for (t in tips) streak[t.id] = if (t in candidates) (streak[t.id] ?: 0) + 1 else 0

        val ready = candidates.filter { it.isWarning && (streak[it.id] ?: 0) >= holdTicks }
        val best = ready.maxByOrNull { it.priority }

        val cur = current
        val curOn = cur != null && cur in candidates
        offStreak = if (cur != null && !curOn) offStreak + 1 else 0
        // 지금 안내는 더 급한 것이 없으면, 켜져 있는 동안 그리고 잠깐(holdTicks 번 미만) 꺼진 동안 그대로 둔다
        val grace = cur != null && (best == null || best.priority <= cur.priority) &&
            (curOn || (offStreak < holdTicks && (snoozedUntil[cur.id] ?: 0L) < now))
        val keepCur = cur != null && cur.isWarning && scene in cur.scenes && (now - shownAt < minShowMs || grace)
        val warning = when {
            keepCur -> cur
            best != null -> {
                if (best.id != cur?.id) shownAt = now
                best
            }
            else -> null
        }
        if (warning?.id != cur?.id) offStreak = 0
        current = warning

        // 곁들이는 한 줄: 상황에 맞는 것(우선순위 20 초과)이 먼저, 없으면 늘 켜진 요령을 8초마다 돌려 가며
        val calm = candidates.filter { !it.isWarning }
        val fit = calm.filter { it.priority > 20 && (streak[it.id] ?: 0) >= holdTicks }.maxByOrNull { it.priority }
        val was = soft
        softOff = if (was != null && was !in candidates) softOff + 1 else 0
        val stay = was != null && scene in was.scenes && softOff < holdTicks && (snoozedUntil[was.id] ?: 0L) < now && (fit == null || fit.priority <= was.priority)
        soft = if (stay) was else fit
        if (soft?.id != was?.id) softOff = 0
        val idle = if (warning == null) {
            soft ?: calm.filter { it.priority <= 20 }.takeIf { it.isNotEmpty() }?.let { list ->
                list[((now / 8000L) % list.size).toInt()]
            }
        } else null
        return Pick(warning, idle)
    }
}
