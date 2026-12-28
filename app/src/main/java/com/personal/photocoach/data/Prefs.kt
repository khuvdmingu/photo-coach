package com.personal.photocoach.data

import android.content.Context
import com.personal.photocoach.coach.SpotMood

/** 작은 설정과 기록. 기기 밖으로 나가지 않는다 (백업 꺼 둠) */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("coach", Context.MODE_PRIVATE)

    private fun str(key: String, v: String) = sp.edit().putString(key, v).apply()
    private fun bool(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = bool("onboarded", v)

    /** 온보딩에서 고른 '주로 찍는 것'. 카메라를 열 때 처음 장면 */
    var scene: Scene
        get() = Scene.of(sp.getString("scene", null))
        set(v) = str("scene", v.id)

    /** 초점을 잡고 위아래로 끌면 밝기가 바뀐다는 것을 한 번 알렸나 */
    var lightTold: Boolean
        get() = sp.getBoolean("lightTold", false)
        set(v) = bool("lightTold", v)

    /** 볼륨 버튼으로 찍기. 끄면 볼륨 버튼은 소리 크기를 바꾼다 */
    var volumeKeys: Boolean
        get() = sp.getBoolean("volumeKeys", true)
        set(v) = bool("volumeKeys", v)

    /** 타이머로 찍을 때 잇달아 세 장 */
    var timerThree: Boolean
        get() = sp.getBoolean("timerThree", false)
        set(v) = bool("timerThree", v)

    /** 2초 영상에 깔 배경음악 (vlog/Music.kt 의 id) */
    var vlogMusic: String
        get() = sp.getString("vlogMusic", "") ?: ""
        set(v) = str("vlogMusic", v)

    /** 끝까지 해 본 사진 연습 (용어 id, 구도 찾기는 quiz). 카메라에서 찍어 본 것은 앞에 shot: 이 붙어 따로 들어간다 */
    val practiced: Set<String>
        get() = sp.getStringSet("practiced", emptySet())?.toSet() ?: emptySet()

    fun addPracticed(id: String) {
        if (id !in practiced) sp.edit().putStringSet("practiced", practiced + id).apply()
    }

    /** 한 번이라도 카드를 본 용어 (배운 용어 모음) */
    val learned: Set<String>
        get() = sp.getStringSet("learned", emptySet())?.toSet() ?: emptySet()

    fun learn(termId: String) {
        val now = learned + termId
        sp.edit().putStringSet("learned", now).apply()
    }

    /** 지금까지 찍은 수. 색감과 음성을 처음 몇 장 뒤에 한 번씩 알리는 데 쓴다 */
    var shots: Int
        get() = sp.getInt("shots", 0)
        set(v) = sp.edit().putInt("shots", v).apply()

    /** 최근 사진마다 찍는 순간 떠 있던 안내 이름 (coach/Habits.kt) */
    var habits: String
        get() = sp.getString("habits", "") ?: ""
        set(v) = str("habits", v)

    // ---- 화면과 촬영 설정 (v0.2) ----

    var layout: LayoutStyle
        get() = LayoutStyle.of(sp.getString("layout", null))
        set(v) = str("layout", v.id)

    var uiLevel: UiLevel
        get() = UiLevel.of(sp.getString("ui_level", null))
        set(v) = str("ui_level", v.id)

    var feedback: Feedback
        get() = Feedback.of(sp.getString("feedback", null))
        set(v) = str("feedback", v.id)

    /** 카메라 버튼 이름 표시 (처음은 화면 단계에 맞춤) */
    var labelStyle: LabelStyle
        get() = LabelStyle.of(sp.getInt("label_style", 3))
        set(v) = sp.edit().putInt("label_style", v.id).apply()

    /** 셔터 소리 크기 (처음은 작게) */
    var soundLevel: SoundLevel
        get() = SoundLevel.of(sp.getInt("sound_level", 0))
        set(v) = sp.edit().putInt("sound_level", v.id).apply()

    /** 셔터 진동 세기 (처음은 묵직하게) */
    var hapticLevel: HapticLevel
        get() = HapticLevel.of(sp.getInt("haptic_level", 2))
        set(v) = sp.edit().putInt("haptic_level", v.id).apply()

    val feel: Feel get() = Feel(feedback, soundLevel, hapticLevel)

    var grid: Boolean
        get() = sp.getBoolean("grid", true)
        set(v) = bool("grid", v)

    var level: Boolean
        get() = sp.getBoolean("level", true)
        set(v) = bool("level", v)

    /** 밝기 그래프(히스토그램). 화면을 단순하게 두려고 기본은 끔 */
    var histogram: Boolean
        get() = sp.getBoolean("histogram", false)
        set(v) = bool("histogram", v)

    /** 하늘 색과 기압으로 날씨 어림. 기압 기록은 이 폰 안에만 12시간 */
    var weather: Boolean
        get() = sp.getBoolean("weather", true)
        set(v) = bool("weather", v)

    /** 있는 곳에 맞춘 제안. 켤 때 대략적인 위치 권한을 묻는다 */
    var placeNudge: Boolean
        get() = sp.getBoolean("place_nudge", false)
        set(v) = bool("place_nudge", v)

    /** 제안을 마지막으로 띄운 날(하루 한 번만). 날짜만 적고 어디였는지는 적지 않는다 */
    var placeNudgeDay: Long
        get() = sp.getLong("place_nudge_day", 0)
        set(v) = sp.edit().putLong("place_nudge_day", v).apply()
    var goldenNudgeDay: Long
        get() = sp.getLong("golden_nudge_day", 0)
        set(v) = sp.edit().putLong("golden_nudge_day", v).apply()

    /** 코치 안내 카드 */
    var coach: Boolean
        get() = sp.getBoolean("coach", true)
        set(v) = bool("coach", v)

    var ultraHdr: Boolean
        get() = sp.getBoolean("ultra_hdr", true)
        set(v) = bool("ultra_hdr", v)

    var raw: Boolean
        get() = sp.getBoolean("raw", false)
        set(v) = bool("raw", v)

    /** 색감 목록 그림을 우표 대신 지금 카메라 화면으로 */
    var liveThumbs: Boolean
        get() = sp.getBoolean("live_thumbs", false)
        set(v) = bool("live_thumbs", v)

    /** 색감을 입힐 때 원본도 따로 남기나 */
    var keepOriginal: Boolean
        get() = sp.getBoolean("keep_original", false)
        set(v) = bool("keep_original", v)

    /** 사진 오른쪽 아래에 찍은 날짜와 시각을 넣나 */
    var stamp: Boolean
        get() = sp.getBoolean("stamp", false)
        set(v) = bool("stamp", v)

    /** 2초 영상을 4K 로 찍나 */
    var vlogSharp: Boolean
        get() = sp.getBoolean("vlog_sharp", false)
        set(v) = bool("vlog_sharp", v)

    var ratio: Ratio
        get() = Ratio.of(sp.getString("ratio", null))
        set(v) = str("ratio", v.id)

    var flash: Flash
        get() = Flash.of(sp.getString("flash", null))
        set(v) = str("flash", v.id)

    var timer: Int
        get() = sp.getInt("timer", 0)
        set(v) = sp.edit().putInt("timer", v).apply()

    /** 촬영 모드 id (camera/Modes.kt 의 CaptureMode) */
    var mode: String
        get() = sp.getString("mode", "photo") ?: "photo"
        set(v) = str("mode", v)

    /** 고른 색감 id. 빈 글자면 원래 색 */
    /** 색 만들기: 지금 값과 저장한 내 필터들 (color/Grade.kt 의 JSON) */
    var grade: String
        get() = sp.getString("grade", "") ?: ""
        set(v) = str("grade", v)
    var myGrades: String
        get() = sp.getString("my_grades", "") ?: ""
        set(v) = str("my_grades", v)

    var lookId: String
        get() = sp.getString("look", "") ?: ""
        set(v) = str("look", v)

    /** 색감의 질감 세기 (알갱이, 먼지, 긁힘, 종이 결) */
    var lookTexture: Float
        get() = sp.getFloat("look_texture", 1f)
        set(v) = sp.edit().putFloat("look_texture", v).apply()

    /** 색감 세기 0..1 */
    var lookAmount: Float
        get() = sp.getFloat("look_amount", 1f)
        set(v) = sp.edit().putFloat("look_amount", v).apply()

    /** 즐겨 쓰는 색감과 색감마다의 세기 ([LookMemory]) */
    var favoriteLooks: String
        get() = sp.getString("favorite_looks", "") ?: ""
        set(v) = str("favorite_looks", v)
    var lookAmounts: String
        get() = sp.getString("look_amounts", "") ?: ""
        set(v) = str("look_amounts", v)

    /** 한 줄 설명을 이미 보인 촬영 모드 */
    val toldModes: Set<String>
        get() = sp.getStringSet("told_modes", emptySet())?.toSet() ?: emptySet()

    /** 처음 보이는 모드면 true 를 돌려주고 적어 둔다 */
    fun tellMode(id: String): Boolean {
        if (id in toldModes) return false
        sp.edit().putStringSet("told_modes", toldModes + id).apply()
        return true
    }

    /** 색온도 느낌 -1(차갑게)..1(따뜻하게) */
    var lookWarmth: Float
        get() = sp.getFloat("look_warmth", 0f)
        set(v) = sp.edit().putFloat("look_warmth", v).apply()

    /** 색감을 입혀도 피부색은 원래 색에 가깝게 */
    var keepSkin: Boolean
        get() = sp.getBoolean("keep_skin", false)
        set(v) = sp.edit().putBoolean("keep_skin", v).apply()

    /** 주인공 살리기에서 마지막으로 고른 분위기 */
    var spotMood: SpotMood
        get() = SpotMood.of(sp.getString("spot_mood", null))
        set(v) = sp.edit().putString("spot_mood", v.key).apply()
}
