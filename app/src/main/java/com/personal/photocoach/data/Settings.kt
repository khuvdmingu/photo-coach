package com.personal.photocoach.data

/** 카메라 화면 모양. 설정에서 바꾼다 */
enum class LayoutStyle(val id: String, val label: String, val desc: String) {
    OPEN("open", "열린 화면", "카메라 화면을 끝까지 펼치고 단추만 위에 띄워요."),
    MIXED("mixed", "섞은 화면", "화면은 끝까지 펼치고, 위아래 단추 자리만 유리처럼 흐리게 깔아요."),
    FRAMED("framed", "틀 있는 화면", "화면을 둥근 틀 안에 넣고 단추는 틀 밖에 둬요."),
    ;

    companion object {
        fun of(id: String?): LayoutStyle = entries.firstOrNull { it.id == id } ?: OPEN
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
    FULL("full", "꽉", 0, 0),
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
