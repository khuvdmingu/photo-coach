package com.personal.photocoach.data

import org.json.JSONArray
import org.json.JSONObject

/** 색감 묶음: 사진술 시대(연도) 와 영화 */
enum class LookGroup(val id: String, val label: String) {
    ERA("era", "시대"),
    /** 필름과 카메라 회사의 색 (후지, 라이카) */
    STOCK("stock", "필름과 카메라"),
    FILM("film", "영화"),
    ;

    companion object {
        fun of(id: String?): LookGroup = entries.firstOrNull { it.id == id } ?: ERA
    }
}

/**
 * 색감 하나. 글과 숫자는 assets/coach/looks.json 에 있다.
 * 숫자는 미리보기(AGSL 셰이더)와 저장(같은 셰이더를 GPU 로 한 번 더) 에 똑같이 쓴다 (camera/LookShader.kt).
 */
data class Look(
    val id: String,
    val group: LookGroup,
    /** 이 색감의 해. 이름 맨 앞에도 붙고, 음성으로 '1970년대' 라고 하면 이 숫자로 찾는다 */
    val year: Int,
    /** 1972 즉석 사진 */
    val title: String,
    /** 부제: 그때 쓰던 필름, 영화 이름 */
    val sub: String,
    val desc: String,
    /** 찍는 요령 (구도, 빛, 설정) */
    val tips: List<String>,
    /** 조리개 느낌 (폰 조리개는 고정이라 설명과 추천 모드로 대신한다) */
    val aperture: String,
    /** 음성으로 부를 때 알아듣는 말 */
    val aliases: List<String>,

    // ---- 색 ----
    /** 흑백일 때 빨강, 초록, 파랑을 섞는 비율. null 이면 컬러 */
    val mono: List<Float>?,
    /** 채도. 1 이 그대로, 0 이 회색 */
    val sat: Float,
    /** 채널마다 곱하기 (색 씌우기) */
    val mul: List<Float>,
    /** 채널마다 더하기 */
    val add: List<Float>,
    val contrast: Float,
    /** 검정을 들어 올림 (바랜 느낌) */
    val lift: Float,
    /** 흰색을 눌러 내림 (부드러운 밝은 곳) */
    val roll: Float,
    /** 어두운 곳에 더할 색 */
    val shadow: List<Float>,
    /** 밝은 곳에 더할 색 */
    val highlight: List<Float>,
    /** 위 두 색을 얼마나 */
    val split: Float,

    // ---- 렌즈와 필름 흉내 ----
    val vignette: Float,
    val grain: Float,
    /** 알갱이 크기 (사진 높이 1000 픽셀 기준 픽셀) */
    val grainSize: Float,
    /** 0 이면 회색 알갱이, 1 이면 색 알갱이 */
    val grainColor: Float,
    /** 흐림 반경 (사진 높이 1000 픽셀 기준) */
    val soft: Float,
    /** 밝은 곳 둘레가 붉게 번짐 (영화 필름) */
    val halation: Float,
    /** 빨강만 남기기 (흑백 위) */
    val keepRed: Float,

    // ---- 질감 (색 말고 표면과 렌즈, 모두 0~1) ----
    /** 먼지와 짧은 털 자국 (인화지, 필름) */
    val dust: Float,
    /** 세로로 긁힌 자국 (영사기 필름). 미리보기에서는 깜빡인다 */
    val scratch: Float,
    /** 종이 결과 얼룩 (인화지, 즉석 사진) */
    val paper: Float,
    /** 옆에서 새어 든 주황 빛 (싼 카메라, 즉석 사진) */
    val leak: Float,
    /** 가장자리 색 번짐 (싼 렌즈, 옛 디지털) */
    val chroma: Float,
    /** 또렷하게 (디지털, 슬라이드). 흐림(soft)과 반대 */
    val sharp: Float,
    /** 판 사진 가장자리: 고르지 않은 테두리와 약품이 흐른 얼룩 */
    val plate: Float,
    /** 비네팅과 판 가장자리 색. 없으면 검정 */
    val edge: List<Float>,
    /** 질감 한 줄 설명 (색감 시트에 보인다) */
    val texNote: String,

    // ---- 추천 설정 ----
    /** "1:1", "2.39:1" 같은 비율 */
    val ratio: String?,
    /** 추천 촬영 모드 id */
    val mode: String?,
    val zoom: Float?,
    /** 안내선: center, onepoint, 없으면 3분할 */
    val guide: String?,
    /** 목록에 보일 색 셋 (0xFFRRGGBB) */
    val swatch: List<Long>,
) {
    /** 앞의 연도를 뗀 이름. 문장 안에 넣을 때 쓴다 */
    val shortTitle: String get() = title.replace(Regex("^\\d{4} "), "")

    /**
     * 색 행렬 3 x 4 (행마다 r, g, b 계수 + 더하기).
     * 채도 → 흑백 → 채널 곱하기 순서를 한 행렬로 합친다.
     */
    fun matrix(): FloatArray {
        val lr = 0.299f
        val lg = 0.587f
        val lb = 0.114f
        val m = Array(3) { FloatArray(3) }
        val w = mono
        if (w != null && w.size == 3) {
            val sum = (w[0] + w[1] + w[2]).takeIf { it > 0f } ?: 1f
            for (r in 0..2) {
                m[r][0] = w[0] / sum
                m[r][1] = w[1] / sum
                m[r][2] = w[2] / sum
            }
        } else {
            val s = sat
            m[0][0] = lr * (1 - s) + s; m[0][1] = lg * (1 - s); m[0][2] = lb * (1 - s)
            m[1][0] = lr * (1 - s); m[1][1] = lg * (1 - s) + s; m[1][2] = lb * (1 - s)
            m[2][0] = lr * (1 - s); m[2][1] = lg * (1 - s); m[2][2] = lb * (1 - s) + s
        }
        val out = FloatArray(12)
        for (r in 0..2) {
            val k = mul.getOrElse(r) { 1f }
            out[r * 4] = m[r][0] * k
            out[r * 4 + 1] = m[r][1] * k
            out[r * 4 + 2] = m[r][2] * k
            out[r * 4 + 3] = add.getOrElse(r) { 0f }
        }
        return out
    }

    /** 흑백이 아니어서 피부색을 지킬 수 있나 */
    val colorful: Boolean get() = mono == null

    /** 가로로 든 사진만 자르는 영화 비율 (예: 2.39) */
    val cinemaRatio: Float?
        get() {
            val r = ratio ?: return null
            val parts = r.split(":")
            if (parts.size != 2) return null
            val a = parts[0].toFloatOrNull() ?: return null
            val b = parts[1].toFloatOrNull() ?: return null
            val v = a / b
            return if (v > 1.5f) v else null
        }
}

object Looks {
    fun parse(json: String): List<Look> {
        val arr = JSONObject(json).getJSONArray("looks")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Look(
                id = o.getString("id"),
                group = LookGroup.of(o.optString("group")),
                year = o.optInt("year", 2026),
                title = o.getString("title"),
                sub = o.optString("sub", ""),
                desc = o.optString("desc", ""),
                tips = o.optJSONArray("tips").strings(),
                aperture = o.optString("aperture", ""),
                aliases = o.optJSONArray("aliases").strings(),
                mono = o.optJSONArray("mono")?.floats(),
                sat = o.f("sat", 1f),
                mul = o.optJSONArray("mul")?.floats() ?: listOf(1f, 1f, 1f),
                add = o.optJSONArray("add")?.floats() ?: listOf(0f, 0f, 0f),
                contrast = o.f("contrast", 1f),
                lift = o.f("lift", 0f),
                roll = o.f("roll", 0f),
                shadow = o.optJSONArray("shadow")?.floats() ?: listOf(0f, 0f, 0f),
                highlight = o.optJSONArray("highlight")?.floats() ?: listOf(0f, 0f, 0f),
                split = o.f("split", 0f),
                vignette = o.f("vignette", 0f),
                grain = o.f("grain", 0f),
                grainSize = o.f("grainSize", 1f),
                grainColor = o.f("grainColor", 0f),
                soft = o.f("soft", 0f),
                halation = o.f("halation", 0f),
                keepRed = o.f("keepRed", 0f),
                dust = o.f("dust", 0f),
                scratch = o.f("scratch", 0f),
                paper = o.f("paper", 0f),
                leak = o.f("leak", 0f),
                chroma = o.f("chroma", 0f),
                sharp = o.f("sharp", 0f),
                plate = o.f("plate", 0f),
                edge = o.optJSONArray("edge")?.floats() ?: listOf(0f, 0f, 0f),
                texNote = o.optString("texNote", ""),
                ratio = o.optString("ratio", "").takeIf { it.isNotBlank() },
                mode = o.optString("mode", "").takeIf { it.isNotBlank() },
                zoom = if (o.has("zoom")) o.getDouble("zoom").toFloat() else null,
                guide = o.optString("guide", "").takeIf { it.isNotBlank() },
                swatch = o.optJSONArray("swatch").strings().mapNotNull { hex ->
                    hex.removePrefix("#").toLongOrNull(16)?.let { 0xFF000000L or it }
                },
            )
        }
    }

    private fun JSONObject.f(key: String, def: Float): Float = if (has(key)) getDouble(key).toFloat() else def

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { getString(it) }

    private fun JSONArray.floats(): List<Float> = (0 until length()).map { getDouble(it).toFloat() }
}
