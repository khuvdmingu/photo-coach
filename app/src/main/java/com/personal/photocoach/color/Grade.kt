package com.personal.photocoach.color

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/** 만질 수 있는 값 하나. 값은 모두 -1..1, 0 이 그대로 */
enum class Knob(val id: String, val label: String, val low: String, val high: String) {
    EXPOSURE("exposure", "밝기", "어둡게", "밝게"),
    CONTRAST("contrast", "대비", "부드럽게", "또렷하게"),
    HIGHLIGHTS("highlights", "밝은 곳", "눌러요", "올려요"),
    SHADOWS("shadows", "어두운 곳", "눌러요", "올려요"),
    WHITES("whites", "흰색", "회색으로", "더 희게"),
    BLACKS("blacks", "검정", "더 까맣게", "바랜 듯"),
    TEMP("temp", "색온도", "차갑게", "따뜻하게"),
    TINT("tint", "색조", "초록", "분홍"),
    VIBRANCE("vibrance", "생생함", "차분하게", "연한 색만 진하게"),
    SATURATION("saturation", "채도", "흑백", "진하게"),
}

/** 색깔별로 따로 만지는 여덟 색. [hue] 는 색상환 각도 */
enum class Band(val id: String, val label: String, val hue: Float, val xmp: String) {
    RED("red", "빨강", 0f, "Red"),
    ORANGE("orange", "주황", 30f, "Orange"),
    YELLOW("yellow", "노랑", 60f, "Yellow"),
    GREEN("green", "초록", 120f, "Green"),
    AQUA("aqua", "청록", 180f, "Aqua"),
    BLUE("blue", "파랑", 220f, "Blue"),
    PURPLE("purple", "보라", 270f, "Purple"),
    MAGENTA("magenta", "분홍", 315f, "Magenta"),
}

/** 한 색깔에서 만지는 셋 */
enum class Part(val id: String, val label: String) {
    HUE("h", "색 옮기기"), SAT("s", "진하기"), LUM("l", "밝기")
}

/**
 * 라이트룸처럼 색을 만지는 값 묶음. 화면, 카메라와 상관없는 순수한 계산만 한다.
 * [v] 는 0 이 아닌 값만 담는다. 열쇠는 Knob.id 또는 "색깔.부분"(예: green.s), 색 입히기는 tone.*.
 * [curves] 는 곡선 점들(0..1 의 x, y 를 번갈아). 열쇠는 all, r, g, b. 가져온 프리셋에만 있다.
 * [cube] 는 가져온 색 표(.cube). 빛과 색을 다 만진 뒤 맨 끝에 입힌다.
 */
class Grade(
    val name: String = "", val v: Map<String, Float> = emptyMap(), val curves: Map<String, List<Float>> = emptyMap(), val cube: Cube? = null,
) {
    val isIdentity: Boolean get() = v.values.all { abs(it) < 0.001f } && curves.isEmpty() && cube == null

    operator fun get(k: Knob): Float = v[k.id] ?: 0f
    operator fun get(b: Band, p: Part): Float = v[key(b, p)] ?: 0f

    fun with(k: Knob, x: Float) = with(k.id, x)
    fun with(b: Band, p: Part, x: Float) = with(key(b, p), x)
    fun with(key: String, x: Float): Grade {
        val c = x.coerceIn(-1f, 1f)
        return Grade(name, if (abs(c) < 0.001f) v - key else v + (key to c), curves, cube)
    }
    fun named(n: String) = Grade(n, v, curves, cube)

    override fun equals(other: Any?) = other is Grade && other.name == name && other.v == v && other.curves == curves && other.cube == cube
    override fun hashCode() = (v.hashCode() * 31 + curves.hashCode()) * 31 + cube.hashCode()

    fun json(): JSONObject = JSONObject().put("name", name)
        .put("v", JSONObject().also { o -> v.forEach { (k, x) -> o.put(k, x.toDouble()) } })
        .put("curves", JSONObject().also { o ->
            curves.forEach { (k, l) -> o.put(k, JSONArray().also { a -> l.forEach { a.put(it.toDouble()) } }) }
        })
        .also { o -> cube?.let { o.put("cube", it.text()) } }

    /** 한 점의 색(0..1 세 개)을 바꿔 [c] 에 도로 적는다 */
    fun apply(c: FloatArray) = Baked(this).apply(c)

    companion object {
        val NONE = Grade()
        fun key(b: Band, p: Part) = b.id + "." + p.id

        fun parse(o: JSONObject): Grade {
            val v = HashMap<String, Float>()
            o.optJSONObject("v")?.let { m -> for (k in m.keys()) v[k] = m.getDouble(k).toFloat() }
            val c = HashMap<String, List<Float>>()
            o.optJSONObject("curves")?.let { m ->
                for (k in m.keys()) m.getJSONArray(k).let { a -> c[k] = List(a.length()) { a.getDouble(it).toFloat() } }
            }
            return Grade(o.optString("name", ""), v, c, o.optString("cube", "").takeIf { it.isNotEmpty() }?.let { Cube.parse(it) })
        }
        fun parse(text: String): Grade = runCatching { parse(JSONObject(text)) }.getOrDefault(NONE)
        fun list(text: String): List<Grade> = runCatching {
            JSONArray(text).let { a -> List(a.length()) { parse(a.getJSONObject(it)) } }
        }.getOrDefault(emptyList())
        fun list(l: List<Grade>): String = JSONArray().also { a -> l.forEach { a.put(it.json()) } }.toString()
    }
}

/** 지운 필터를 있던 자리에 되돌린다. 그 사이 목록이 짧아졌으면 맨 뒤에 */
fun List<Grade>.putBack(at: Int, g: Grade): List<Grade> = toMutableList().apply { add(at.coerceIn(0, size), g) }

/** 값을 미리 꺼내 둔 계산기. 색 표 한 장을 만들 때 만 번 넘게 부르니 지도 찾기를 줄인다 */
private class Baked(g: Grade) {
    private val gain = 2f.pow(g[Knob.EXPOSURE] * 2f)
    private val con = g[Knob.CONTRAST]
    // 이웃한 둘을 끝까지 맞서게 밀면(어두운 곳은 내리고 검정은 올리고) 검정이 짙은 회색보다 밝아진다. 그때만 함께 줄인다
    private val dark = against(g[Knob.SHADOWS], g[Knob.BLACKS])
    private val light = against(g[Knob.HIGHLIGHTS], g[Knob.WHITES])
    private val hi = g[Knob.HIGHLIGHTS] * light
    private val sh = g[Knob.SHADOWS] * dark
    private val wh = g[Knob.WHITES] * light
    private val bk = g[Knob.BLACKS] * dark
    private val temp = g[Knob.TEMP]
    private val tint = g[Knob.TINT]
    private val vib = g[Knob.VIBRANCE]
    private val sat = g[Knob.SATURATION]
    private val bands = Array(Band.entries.size) { i -> Part.entries.map { g[Band.entries[i], it] }.toFloatArray() }
    private val mix = bands.any { b -> b.any { it != 0f } }
    private val shadowTone = tone(g, "tone.sh")
    private val lightTone = tone(g, "tone.hi")
    private val curve = listOf("all", "r", "g", "b").map { k -> g.curves[k]?.let { Curve(it) } }
    private val cube = g.cube
    private val hsl = FloatArray(3)

    private fun against(near: Float, end: Float): Float =
        if (near * end >= 0f) 1f else 1f / max(1f, 0.8f * abs(near) + 0.6f * abs(end))

    private fun tone(g: Grade, key: String): FloatArray? {
        val s = g.v["$key.s"] ?: return null
        val rgb = floatArrayOf((g.v["$key.h"] ?: 0f) * 360f, 1f, 0.5f)
        toRgb(rgb)
        val l = luma(rgb)
        return FloatArray(3) { (rgb[it] - l) * s * 0.35f }
    }

    fun apply(c: FloatArray) {
        if (gain != 1f) for (i in 0..2) c[i] = (c[i].pow(2.2f) * gain).pow(1f / 2.2f).coerceAtMost(1f)
        c[0] *= 1f + 0.2f * temp + 0.06f * tint
        c[1] *= 1f + 0.02f * temp - 0.12f * tint
        c[2] *= 1f - 0.2f * temp + 0.06f * tint
        clamp(c)

        // 밝고 어두운 곳: 양 끝(검정, 흰색)은 그대로 두고 그 사이만 휜다. 순서가 뒤집히지 않는 세기로 묶었다
        val l = luma(c)
        val move = 0.8f * hi * l * l * (1f - l) + 0.8f * sh * l * (1f - l) * (1f - l) +
            0.2f * wh * l * l * l + 0.2f * bk * (1f - l) * (1f - l) * (1f - l)
        for (i in 0..2) {
            c[i] += move
            c[i] = if (con >= 0f) c[i].coerceIn(0f, 1f).let { x -> x + (x * x * (3f - 2f * x) - x) * con } else 0.5f + (c[i] - 0.5f) * (1f + 0.5f * con)
        }
        clamp(c)
        for (i in 0..2) {
            curve[0]?.let { c[i] = it.at(c[i]) }
            curve[i + 1]?.let { c[i] = it.at(c[i]) }
        }

        if (mix || vib != 0f || sat != 0f) {
            toHsl(c, hsl)
            if (mix) mixBands(hsl)
            var s = hsl[1]
            // 생생함: 이미 진한 색은 덜 건드린다
            s *= 1f + vib * (if (vib > 0f) (1f - s) * 0.9f else 0.7f)
            s *= 1f + sat * (if (sat > 0f) 0.8f else 1f)
            hsl[1] = s.coerceIn(0f, 1f)
            toRgb(hsl)
            for (i in 0..2) c[i] = hsl[i]
        }
        if (shadowTone != null || lightTone != null) {
            val y = luma(c)
            for (i in 0..2) c[i] += (shadowTone?.get(i) ?: 0f) * (1f - y) + (lightTone?.get(i) ?: 0f) * y
        }
        clamp(c)
        cube?.apply(c)
    }

    /** 색상이 걸친 이웃 두 색깔의 값을 거리만큼 섞어 쓴다. 회색에 가까울수록 덜 바뀐다 */
    private fun mixBands(p: FloatArray) {
        val h = p[0]
        val n = Band.entries.size
        var a = n - 1
        for (i in 0 until n) if (h >= Band.entries[i].hue) a = i
        val b = (a + 1) % n
        val from = Band.entries[a].hue
        val to = if (b == 0) 360f else Band.entries[b].hue
        val t = ((h - from) / (to - from)).coerceIn(0f, 1f)
        fun m(k: Int) = bands[a][k] * (1f - t) + bands[b][k] * t
        val grey = (p[1] * 4f).coerceAtMost(1f)
        p[0] = (h + m(0) * 30f + 360f) % 360f
        val s = m(1)
        p[1] = (if (s > 0f) p[1] + (1f - p[1]) * p[1] * s else p[1] * (1f + s)).coerceIn(0f, 1f)
        p[2] = (p[2] + m(2) * 0.6f * p[2] * (1f - p[2]) * 2f * p[1].coerceAtLeast(0.2f) * grey).coerceIn(0f, 1f)
    }
}

/** 점을 지나는 부드러운 곡선. 점 사이에서 값이 튀지 않게 기울기를 묶는다 */
internal class Curve(points: List<Float>) {
    private val x: FloatArray
    private val y: FloatArray
    private val m: FloatArray

    init {
        val p = points.chunked(2).filter { it.size == 2 }.sortedBy { it[0] }.distinctBy { it[0] }
        x = FloatArray(p.size) { p[it][0] }
        y = FloatArray(p.size) { p[it][1] }
        val n = p.size
        m = FloatArray(n)
        if (n > 1) {
            val d = FloatArray(n - 1) { (y[it + 1] - y[it]) / (x[it + 1] - x[it]) }
            m[0] = d[0]
            m[n - 1] = d[n - 2]
            for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0f) 0f else 2f * d[i - 1] * d[i] / (d[i - 1] + d[i])
        }
    }

    fun at(v: Float): Float {
        if (x.isEmpty()) return v
        if (v <= x.first()) return y.first()
        if (v >= x.last()) return y.last()
        var i = 0
        while (v > x[i + 1]) i++
        val h = x[i + 1] - x[i]
        val t = (v - x[i]) / h
        val t2 = t * t
        val t3 = t2 * t
        return ((2 * t3 - 3 * t2 + 1) * y[i] + (t3 - 2 * t2 + t) * h * m[i] + (-2 * t3 + 3 * t2) * y[i + 1] + (t3 - t2) * h * m[i + 1]).coerceIn(0f, 1f)
    }
}

private fun clamp(c: FloatArray) { for (i in 0..2) c[i] = c[i].coerceIn(0f, 1f) }
private fun luma(c: FloatArray) = 0.299f * c[0] + 0.587f * c[1] + 0.114f * c[2]

private fun toHsl(c: FloatArray, out: FloatArray) {
    val hi = maxOf(c[0], c[1], c[2])
    val lo = minOf(c[0], c[1], c[2])
    val d = hi - lo
    val l = (hi + lo) / 2f
    val h = when {
        d < 1e-5f -> 0f
        hi == c[0] -> 60f * (((c[1] - c[2]) / d + 6f) % 6f)
        hi == c[1] -> 60f * ((c[2] - c[0]) / d + 2f)
        else -> 60f * ((c[0] - c[1]) / d + 4f)
    }
    out[0] = h
    out[1] = if (d < 1e-5f) 0f else d / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-5f)
    out[2] = l
}

/** HSL 세 값을 그 자리에서 RGB 로 */
private fun toRgb(p: FloatArray) {
    val (h, s, l) = p
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val i = (h / 60f).toInt().coerceIn(0, 5)
    p[0] = m + when (i) { 0, 5 -> c; 1, 4 -> x; else -> 0f }
    p[1] = m + when (i) { 1, 2 -> c; 0, 3 -> x; else -> 0f }
    p[2] = m + when (i) { 3, 4 -> c; 2, 5 -> x; else -> 0f }
}

/** 셰이더에 꽂을 색 표. 파랑 한 칸마다 (빨강 x 초록) 그림 한 장씩 가로로 늘어놓은 ARGB 픽셀 */
object LutBaker {
    const val N = 25

    fun pixels(g: Grade): IntArray {
        val b = Baked(g)
        val out = IntArray(N * N * N)
        val c = FloatArray(3)
        for (bi in 0 until N) for (gi in 0 until N) for (ri in 0 until N) {
            c[0] = ri / (N - 1f); c[1] = gi / (N - 1f); c[2] = bi / (N - 1f)
            b.apply(c)
            out[gi * N * N + bi * N + ri] = (0xFF shl 24) or ((c[0] * 255f + 0.5f).toInt() shl 16) or
                ((c[1] * 255f + 0.5f).toInt() shl 8) or (c[2] * 255f + 0.5f).toInt()
        }
        return out
    }
}
