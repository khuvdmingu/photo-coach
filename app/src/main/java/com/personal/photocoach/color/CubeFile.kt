package com.personal.photocoach.color

import java.io.BufferedInputStream
import java.io.InputStream
import java.util.Base64

/**
 * 가져온 색 표 한 장. 원래 크기가 얼마든 17칸으로 줄여 들고 있는다(필터 하나에 글자로 20KB 쯤).
 * [rgb] 는 빨강이 가장 빨리 도는 차례로 N*N*N 칸, 칸마다 빨강, 초록, 파랑 한 바이트씩.
 */
class Cube(val rgb: ByteArray) {
    private val hash = rgb.contentHashCode()
    override fun equals(other: Any?) = other === this || other is Cube && other.hash == hash && other.rgb.contentEquals(rgb)
    override fun hashCode() = hash

    fun apply(c: FloatArray) = mix(N, c[0], c[1], c[2], c) { (rgb[it].toInt() and 0xFF) / 255f }

    fun text(): String = Base64.getEncoder().encodeToString(rgb)

    companion object {
        const val N = 17

        fun parse(text: String): Cube? =
            runCatching { Base64.getDecoder().decode(text) }.getOrNull()?.takeIf { it.size == N * N * N * 3 }?.let { Cube(it) }

        /** 색 표에서 둘레 여덟 칸을 거리만큼 섞어 [out] 에 적는다. [at] 은 (칸 번호 * 3 + 색) 의 값 */
        internal inline fun mix(n: Int, r: Float, g: Float, b: Float, out: FloatArray, at: (Int) -> Float) {
            val x = r.coerceIn(0f, 1f) * (n - 1)
            val y = g.coerceIn(0f, 1f) * (n - 1)
            val z = b.coerceIn(0f, 1f) * (n - 1)
            val x0 = x.toInt().coerceAtMost(n - 2)
            val y0 = y.toInt().coerceAtMost(n - 2)
            val z0 = z.toInt().coerceAtMost(n - 2)
            for (ch in 0..2) {
                var sum = 0f
                for (i in 0..7) {
                    val dx = i and 1
                    val dy = (i shr 1) and 1
                    val dz = i shr 2
                    val w = (if (dx == 1) x - x0 else 1f - (x - x0)) *
                        (if (dy == 1) y - y0 else 1f - (y - y0)) *
                        (if (dz == 1) z - z0 else 1f - (z - z0))
                    if (w > 0f) sum += w * at((x0 + dx + (y0 + dy) * n + (z0 + dz) * n * n) * 3 + ch)
                }
                out[ch] = sum
            }
        }
    }
}

/**
 * 영상 편집 프로그램들이 같이 쓰는 색 표 파일(.cube). 3차원 표와 1차원 표를 읽는다.
 * 색 표가 아니면 null. 사진이나 프리셋 파일을 넣어도 앞부분만 보고 바로 돌아온다.
 */
object CubeFile {
    private const val HEAD = 4096
    private const val MAX_3D = 65
    private const val MAX_1D = 4096
    private const val MAX_WORDS = 60

    fun read(input: InputStream): Cube? {
        val s = BufferedInputStream(input, HEAD * 2)
        s.mark(HEAD)
        val head = ByteArray(HEAD)
        val got = s.readNBytes(head, 0, HEAD)
        s.reset()
        // 글이 아닌 파일(DNG, 사진)은 앞쪽에 0 바이트가 있다
        if (got <= 0 || (0 until got).any { head[it] == 0.toByte() }) return null

        var n3 = 0
        var n1 = 0
        val lo = floatArrayOf(0f, 0f, 0f)
        val hi = floatArrayOf(1f, 1f, 1f)
        var data: FloatArray? = null
        var k = 0
        var unknown = 0
        for (raw in s.bufferedReader(Charsets.UTF_8).lineSequence()) {
            val line = raw.removePrefix("\uFEFF").trim()
            if (line.isEmpty() || line[0] == '#') continue
            if (line[0] == '<') return null // XMP
            val w = line.split(' ', '\t').filter { it.isNotEmpty() }
            fun num(i: Int): Float? = w.getOrNull(i)?.toFloatOrNull()?.takeIf { it.isFinite() }
            when (w[0].uppercase()) {
                "TITLE" -> Unit
                "LUT_3D_SIZE" -> n3 = w.getOrNull(1)?.toIntOrNull()?.takeIf { it in 2..MAX_3D } ?: return null
                "LUT_1D_SIZE" -> n1 = w.getOrNull(1)?.toIntOrNull()?.takeIf { it in 2..MAX_1D } ?: return null
                "DOMAIN_MIN" -> for (i in 0..2) lo[i] = num(i + 1) ?: return null
                "DOMAIN_MAX" -> for (i in 0..2) hi[i] = num(i + 1) ?: return null
                "LUT_3D_INPUT_RANGE", "LUT_1D_INPUT_RANGE" -> {
                    lo.fill(num(1) ?: return null)
                    hi.fill(num(2) ?: return null)
                }
                else -> {
                    if (num(0) == null) {
                        if (++unknown > MAX_WORDS) return null
                        continue
                    }
                    // 두 표가 한 파일에 든 것(셰이퍼)은 흔하지 않아 읽지 않는다
                    if ((n3 > 0) == (n1 > 0)) return null
                    val all = data ?: FloatArray((if (n3 > 0) n3 * n3 * n3 else n1) * 3).also { data = it }
                    if (k + 3 > all.size) return null
                    for (i in 0..2) all[k++] = num(i) ?: return null
                }
            }
        }
        val all = data ?: return null
        if (k != all.size || (0..2).any { hi[it] <= lo[it] }) return null

        val n = Cube.N
        val out = ByteArray(n * n * n * 3)
        val c = FloatArray(3)
        var at = 0
        for (b in 0 until n) for (g in 0 until n) for (r in 0 until n) {
            c[0] = r / (n - 1f); c[1] = g / (n - 1f); c[2] = b / (n - 1f)
            for (i in 0..2) c[i] = ((c[i] - lo[i]) / (hi[i] - lo[i])).coerceIn(0f, 1f)
            if (n3 > 0) Cube.mix(n3, c[0], c[1], c[2], c) { all[it] }
            else for (i in 0..2) {
                val x = c[i] * (n1 - 1)
                val x0 = x.toInt().coerceAtMost(n1 - 2)
                c[i] = all[x0 * 3 + i] * (1f - (x - x0)) + all[(x0 + 1) * 3 + i] * (x - x0)
            }
            for (i in 0..2) out[at++] = (c[i].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        }
        return Cube(out)
    }
}
