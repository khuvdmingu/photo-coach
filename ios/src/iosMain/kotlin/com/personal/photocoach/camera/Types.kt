package com.personal.photocoach.camera

import kotlin.math.roundToInt

/** 촬영 모드. 아이폰판 첫 판은 사진 하나만 쓴다. 나머지는 같이 쓰는 코드(아이콘, 안내 조건)가 이름을 찾아서 남겨 둔다 */
enum class CaptureMode(val id: String, val label: String) {
    PHOTO("photo", "사진"),
    NIGHT("night", "야간"),
    PORTRAIT("portrait", "인물"),
    HDR("hdr", "HDR"),
    RETOUCH("retouch", "얼굴 보정"),
    PRO("pro", "프로"),
    ;

    companion object {
        fun of(id: String?): CaptureMode = entries.firstOrNull { it.id == id } ?: PHOTO
    }
}

/** 카메라가 알려 주는 지금 값 */
data class CaptureInfo(
    val iso: Int?,
    /** 셔터가 열린 시간(나노초) */
    val exposureNs: Long?,
    /** 아이폰은 거리(디옵터)를 알려 주지 않는다 */
    val focusDiopters: Float? = null,
    /** 지금 렌즈의 조리개(f 값) */
    val aperture: Float? = null,
)

/** 밝기(노출 보정) 범위 */
data class ExposureRange(val minIndex: Int, val maxIndex: Int, val step: Float) {
    fun indexFor(ev: Float): Int = (ev / step).roundToInt().coerceIn(minIndex, maxIndex)
    fun evOf(index: Int): Float = index * step
}

/** 화이트밸런스 프리셋. 아이폰에는 이름으로 고르는 기능이 없어 색온도(켈빈)로 맞춘다 */
enum class WbPreset(val label: String, val kelvin: Int) {
    AUTO("자동", 0),
    DAYLIGHT("햇빛", 5500),
    CLOUDY("흐림", 6500),
    SHADE("그늘", 7500),
    INCANDESCENT("전구", 2800),
    FLUORESCENT("형광등", 4000),
}
