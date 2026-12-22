package com.personal.photocoach.coach

import kotlin.math.abs
import kotlin.math.roundToInt

/** 사진 파일에 남아 있는 촬영 값(EXIF). 없는 것은 null */
data class PhotoMeta(
    val iso: Int? = null,
    val exposureNs: Long? = null,
    val fNumber: Float? = null,
    /** 35mm 로 환산한 초점 거리 */
    val equivMm: Int? = null,
    /** 실제 초점 거리(mm). 환산 값과 견줘 센서가 큰 카메라인지 본다 */
    val focalMm: Float? = null,
    val ev: Float? = null,
    val flash: Boolean? = null,
    val camera: String = "",
) {
    val isEmpty: Boolean get() = iso == null && exposureNs == null && fNumber == null && equivMm == null
}

/** 맞출 것 하나. 문장은 tips.json 의 recipe 에 있고 {v} 자리에 [value] 가 들어간다 */
data class RecipeStep(val key: String, val value: String = "", val term: String? = null)

/**
 * 사진 값을 이 폰에서 할 수 있는 것으로 옮긴 결과.
 * ISO 와 셔터 숫자는 빛이 다르면 밝기가 틀어지므로 [exact] 로 따로 두고, 고를 때만 쓴다.
 */
data class Recipe(
    val zoom: Float?,
    val ev: Float?,
    /** 바꿀 촬영 모드 id. null 이면 그대로 */
    val mode: String?,
    val flash: Boolean,
    /** 실제로 바꾸는 것 */
    val changes: List<RecipeStep>,
    /** 이 폰에서 똑같이는 못 하거나 알아 둘 것 */
    val notes: List<RecipeStep>,
    val exact: Pair<Int, Long>?,
)

/** S25 Ultra 의 1배는 35mm 환산 23mm */
private const val ONE_X_MM = 23f

fun recipeOf(
    m: PhotoMeta,
    zooms: List<Float>,
    range: ClosedFloatingPointRange<Float>,
    people: Boolean,
    zoomText: (Float) -> String,
): Recipe {
    val changes = mutableListOf<RecipeStep>()
    val notes = mutableListOf<RecipeStep>()

    val zoom = m.equivMm?.takeIf { it > 0 }?.let { mm ->
        val raw = mm / ONE_X_MM
        // 렌즈가 바뀌는 배율 가까이면 그 배율로 (24mm 는 1배)
        val near = zooms.minByOrNull { abs(it - raw) }?.takeIf { abs(it - raw) / raw < 0.1f }
        val z = (near ?: ((raw * 10).roundToInt() / 10f)).coerceIn(range.start, range.endInclusive)
        changes += RecipeStep("zoom", zoomText(z), "lens")
        if (raw < range.start * 0.9f || raw > range.endInclusive * 1.1f) notes += RecipeStep("zoom_far")
        z
    }

    val ev = m.ev?.coerceIn(-2f, 2f)
    if (ev != null && abs(ev) >= 0.25f) changes += RecipeStep(if (ev > 0) "ev_up" else "ev_down", signedEv(ev), "exposure")

    var mode: String? = null
    val dark = m.iso != null && m.iso >= 1600
    if (dark) {
        mode = "night"
        changes += RecipeStep("night", m.iso.toString(), "night")
    }
    // 센서가 큰 카메라에서 조리개를 열고 찍어 배경이 흐린 사진
    val crop = if (m.equivMm != null && m.focalMm != null && m.focalMm > 0f) m.equivMm / m.focalMm else null
    if (crop != null && crop < 2.2f && m.fNumber != null && m.fNumber <= 2.8f && m.equivMm != null && m.equivMm >= 35) {
        if (people && mode == null) {
            mode = "portrait"
            changes += RecipeStep("portrait", fText(m.fNumber), "portrait_mode")
        } else {
            notes += RecipeStep("blur_note", fText(m.fNumber), "dof")
        }
    }
    val ns = m.exposureNs
    if (ns != null && ns in 1..2_000_000L) notes += RecipeStep("fast", shutterText(ns), "shutter")
    if (ns != null && ns >= 60_000_000L && !dark) notes += RecipeStep("slow", shutterText(ns), "shutter")

    val flash = m.flash == true
    if (flash) changes += RecipeStep("flash", term = "flash")

    val exact = if (m.iso != null && m.iso > 0 && ns != null && ns > 0) m.iso to ns else null
    return Recipe(zoom, ev, mode, flash, changes, notes, exact)
}

private fun signedEv(v: Float) = (if (v > 0) "+" else "") + "%.1f".format(java.util.Locale.US, v)

private fun fText(f: Float) = "f/" + "%.1f".format(java.util.Locale.US, f)

/** 사진 값 한 줄: ISO 200, 1/125초, f/1.8, 50mm */
fun metaLine(m: PhotoMeta): String = listOfNotNull(
    m.iso?.let { "ISO $it" },
    m.exposureNs?.takeIf { it > 0 }?.let { shutterText(it) },
    m.fNumber?.takeIf { it > 0f }?.let { fText(it) },
    m.equivMm?.takeIf { it > 0 }?.let { "${it}mm" },
).joinToString(", ")
