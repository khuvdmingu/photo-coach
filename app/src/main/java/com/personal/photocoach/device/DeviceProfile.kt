package com.personal.photocoach.device

/**
 * 기준 기기: 갤럭시 S25 Ultra 뒤 카메라 넷.
 * 숫자는 삼성 공개 사양(35mm 환산 화각 포함). 용어 카드와 배율 칩이 이 값을 쓴다.
 *
 * 확인 못 한 것: 다른 회사 앱(이 앱)이 망원 둘까지 다 쓸 수 있는지는 기기에서 봐야 한다.
 * CameraX 는 뒤 카메라를 '하나의 논리 카메라'로 받고 배율(zoomRatio)을 바꾸면 기기가 렌즈를 고른다.
 * 그래서 칩은 카메라가 알려 준 최소, 최대 배율 안에 있는 것만 보여 준다.
 */
data class Lens(
    val zoom: Float,
    val name: String,
    val megapixels: Int,
    val aperture: String,
    val equivMm: Int,
)

object S25Ultra {
    const val MODEL = "Galaxy S25 Ultra"

    val lenses = listOf(
        Lens(0.6f, "초광각", 50, "f/1.9", 13),
        Lens(1f, "광각(기본)", 200, "f/1.7", 23),
        Lens(3f, "3배 망원", 10, "f/2.4", 67),
        Lens(5f, "5배 망원", 50, "f/3.4", 111),
    )

    /** 배율 칩. 2배, 10배는 렌즈가 아니라 기본, 5배 렌즈의 가운데를 잘라 쓴다 */
    val zoomStops = listOf(0.6f, 1f, 2f, 3f, 5f, 10f)

    /** 이 배율이 어느 렌즈를 쓰는지 (용어 카드의 '지금 쓰는 렌즈' 설명) */
    fun lensFor(zoom: Float): Lens = lenses.lastOrNull { zoom + 0.01f >= it.zoom } ?: lenses.first()
}

/** 결과 카드에 적을 폰 이름. 아는 기종만 판매 이름으로 바꾼다 */
fun phoneName(maker: String, model: String): String = when {
    model.startsWith("SM-S938") -> S25Ultra.MODEL
    maker.equals("samsung", ignoreCase = true) -> "Galaxy $model"
    else -> model
}

/** 칩 글자: 0.6, 1, 2, 3 ... 뒤에 '배' */
fun zoomLabel(z: Float): String {
    val s = if (z % 1f == 0f) z.toInt().toString() else String.format(java.util.Locale.US, "%.1f", z)
    return s + "배"
}
