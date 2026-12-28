package com.personal.photocoach.data

/** 카메라 화면 모양. 설정에서 바꾼다 */
enum class LayoutStyle(val id: String, val label: String, val desc: String) {
    OPEN("open", "열린 화면", "카메라 화면을 끝까지 펼치고 버튼만 위에 올려요."),
    FRAMED("framed", "틀 있는 화면", "화면을 둥근 틀 안에 넣고 버튼은 틀 밖에 둬요."),
    CAMERA("camera", "필름 카메라", "검은 카메라 몸체처럼 버튼을 아래에 모아요. 색감을 카메라 그림으로 고르고, 찍으면 사진이 인화되듯 나타나요."),
    PLAIN("plain", "투명한 화면", "색과 상자를 빼고 셔터, 배율, 색감, 마지막 사진만 남겨요. 나머지는 오른쪽 위의 점 셋을 누르면 나와요."),
    ;

    companion object {
        /** 예전 「섞은 화면」(mixed)을 고른 사람도 열린 화면으로 온다 */
        fun of(id: String?): LayoutStyle = entries.firstOrNull { it.id == id } ?: OPEN
    }
}

/** 화면에 버튼을 얼마나 꺼내 둘지. 카메라 화면 위 버튼과 설정에서 바꾼다 */
enum class UiLevel(val id: String, val label: String, val desc: String) {
    SIMPLE("simple", "간단", "무엇을 찍는지, 배율, 색감, 셔터만 보여요. 나머지는 앱이 알아서 맞춰요."),
    MIDDLE("middle", "중간", "촬영 모드, 타이머, 비율, 구도 버튼과 용어 모음까지 보여요."),
    ADVANCED("advanced", "심화", "ISO와 셔터 숫자, 프로 모드까지 다 보여요."),
    ;

    fun next(): UiLevel = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(id: String?): UiLevel = entries.firstOrNull { it.id == id } ?: MIDDLE
    }
}

/** 찍는 순간 알림 */
enum class Feedback(val id: String, val label: String, val haptic: Boolean, val sound: Boolean) {
    HAPTIC("haptic", "진동", true, false),
    SOUND("sound", "소리", false, true),
    BOTH("both", "소리와 진동", true, true),
    NONE("none", "무음", false, false),
    ;

    companion object {
        fun of(id: String?): Feedback = entries.firstOrNull { it.id == id } ?: HAPTIC
    }
}

/** 사진 비율. FULL 은 폰 화면 비율 그대로 */
enum class Ratio(val id: String, val label: String, val w: Int, val h: Int) {
    R3_4("3:4", "3:4", 3, 4),
    R9_16("9:16", "9:16", 9, 16),
    R1_1("1:1", "1:1", 1, 1),
    FULL("full", "전체", 0, 0),
    ;

    fun next(): Ratio = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(id: String?): Ratio = entries.firstOrNull { it.id == id } ?: R3_4
    }
}

/** 플래시 */
enum class Flash(val id: String, val label: String) {
    OFF("off", "끔"),
    AUTO("auto", "자동"),
    ON("on", "켬"),
    ;

    fun next(): Flash = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(id: String?): Flash = entries.firstOrNull { it.id == id } ?: OFF
    }
}

/** 카메라 버튼(장면, 모드, 색감)에 이름을 얼마나 보일지 */
enum class LabelStyle(val id: Int, val label: String, val desc: String) {
    AUTO(3, "화면 단계에 맞추기", "간단과 중간에서는 이름을 모두 보여 주고, 심화에서는 고른 것만 보여 줘요."),
    BOTH(1, "모두 보기", "아이콘 옆에 이름을 같이 적어요. 처음 쓸 때 편해요."),
    FEW(2, "고른 것만 보기", "지금 고른 버튼에만 이름을 적어요."),
    ICON(0, "숨기기", "아이콘만 보여요. 화면이 가장 넓게 보여요."),
    ;

    /** 단계에 맞추기를 골랐으면 [level] 에 맞는 것으로 바꾼다 */
    fun at(level: UiLevel): LabelStyle = when {
        this != AUTO -> this
        level == UiLevel.ADVANCED -> FEW
        else -> BOTH
    }

    companion object {
        fun of(id: Int): LabelStyle = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

/** 셔터 소리 크기 (소리를 골랐을 때) */
enum class SoundLevel(val id: Int, val label: String, val volume: Float) {
    LOW(0, "작게", 0.12f),
    MID(1, "보통", 0.3f),
    HIGH(2, "크게", 0.6f),
    ;

    companion object {
        fun of(id: Int): SoundLevel = entries.firstOrNull { it.id == id } ?: LOW
    }
}

/** 셔터 진동 세기 */
enum class HapticLevel(val id: Int, val label: String) {
    LIGHT(0, "가볍게"),
    MID(1, "보통"),
    DEEP(2, "묵직하게"),
    ;

    companion object {
        fun of(id: Int): HapticLevel = entries.firstOrNull { it.id == id } ?: DEEP
    }
}

/** 셔터 손맛: 무엇으로 알릴지와 그 세기 */
class Feel(val pref: Feedback, val sound: SoundLevel, val haptic: HapticLevel)

/** 타이머(초) 차례 */
val TimerSteps = listOf(0, 3, 10)
