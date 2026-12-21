package com.personal.photocoach.data

/** 카메라 화면 모양. 설정에서 바꾼다 */
enum class LayoutStyle(val id: String, val label: String, val desc: String) {
    OPEN("open", "열린 화면", "카메라 화면을 끝까지 펼치고 단추만 위에 올려요."),
    MIXED("mixed", "섞은 화면", "화면은 끝까지 펼치고, 위아래 단추 자리만 유리처럼 흐리게 깔아요."),
    FRAMED("framed", "틀 있는 화면", "화면을 둥근 틀 안에 넣고 단추는 틀 밖에 둬요."),
    CAMERA("camera", "필름 카메라", "검은 카메라 몸체처럼 단추를 아래에 모아요. 색감을 카메라 그림으로 고르고, 찍으면 사진이 인화되듯 나타나요."),
    ;

    companion object {
        fun of(id: String?): LayoutStyle = entries.firstOrNull { it.id == id } ?: OPEN
    }
}

/** 화면에 단추를 얼마나 꺼내 둘지. 카메라 화면 위 단추와 설정에서 바꾼다 */
enum class UiLevel(val id: String, val label: String, val desc: String) {
    SIMPLE("simple", "간단", "무엇을 찍는지, 배율, 색감, 셔터만 보여요. 나머지는 앱이 알아서 맞춰요."),
    MIDDLE("middle", "중간", "촬영 모드, 타이머, 비율, 구도 단추까지 보여요."),
    ADVANCED("advanced", "심화", "ISO와 셔터 숫자, 프로 모드, 용어 모음까지 다 보여요."),
    ;

    fun next(): UiLevel = entries[(ordinal + 1) % entries.size]

    companion object {
        fun of(id: String?): UiLevel = entries.firstOrNull { it.id == id } ?: MIDDLE
    }
}

/** 찍는 순간 알림 */
enum class Feedback(val id: String, val label: String) {
    HAPTIC("haptic", "진동"),
    SOUND("sound", "소리"),
    NONE("none", "무음"),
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

/** 카메라 단추(장면, 모드, 색감)의 글자를 얼마나 보일지 */
enum class LabelStyle(val id: Int, val label: String, val desc: String) {
    ICON(0, "아이콘만", "글자 없이 아이콘만 띄워요. 화면이 가장 넓게 보여요."),
    BOTH(1, "아이콘과 글자", "아이콘 아래에 이름을 같이 적어요. 처음 쓸 때 편해요."),
    FEW(2, "글자 조금만", "아이콘만 두고 지금 고른 것 하나만 이름을 적어요."),
    ;

    companion object {
        fun of(id: Int): LabelStyle = entries.firstOrNull { it.id == id } ?: BOTH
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

/** 타이머(초) 차례 */
val TimerSteps = listOf(0, 3, 10)
