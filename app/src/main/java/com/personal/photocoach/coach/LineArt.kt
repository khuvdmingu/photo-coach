package com.personal.photocoach.coach

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 사진을 선 그림으로. 학습 모델 없이 색과 밝기만 본다.
 * 1. 결은 뭉개고 윤곽은 남긴다  2. 주인공 네모 안에서 주인공만 골라내 그 테두리를 따라 그린다
 * 3. 안쪽과 바깥은 또렷하고 긴 선만 조금 더한다.
 * 같은 일을 하는 파이썬 판과 견본은 work/photo-coach-assets/doodle-2026-12-31. 숫자를 바꾸면 거기서 먼저 본다.
 * 옷과 바닥의 색이 비슷하면 테두리가 어긋난다. 그래서 화면에서 선을 지우고 더 그릴 수 있게 한다.
 */
object LineArt {
    /** 이 크기로 줄인 그림에서 찾는다 (긴 변) */
    const val SIDE = 420

    /** 이보다 적게 찾으면 손으로 그려 보라고 알린다 */
    const val FEW = 4

    private const val INSIDE = 24
    private const val OUTSIDE = 6
    private const val ALONE = 30

    /** 이보다 흐린 윤곽만 있으면 선으로 보지 않는다. 빈 벽이나 하늘의 알갱이는 0.016 까지, 견본 사진들의 문턱은 0.19 부터 */
    private const val FLOOR = 0.1f

    /** 테두리 가까이에 이만한 윤곽도 거의 없으면 색으로 골라낸 것이 아니라 짐작한 모양일 뿐이다 */
    private const val BLANK = 0.03f

    /**
     * [px] 바로 선 그림. [who] 는 주인공과 일행([Spotlight.who]).
     * 돌려주는 선은 x, y 가 번갈아 든 점들이고 사진의 폭과 높이를 1로 본다. 앞의 것일수록 먼저 그린다.
     */
    fun find(px: IntArray, w: Int, h: Int, who: List<Subject>): List<FloatArray> {
        if (w < 64 || h < 64) return emptyList()
        val root = Array(3) { c -> FloatArray(px.size) { sqrt((px[it] shr (16 - 8 * c) and 255) / 255f) } }
        val weights = floatArrayOf(0.9f, 1.1f, 0.8f)
        val soft = flat(Array(3) { c -> FloatArray(px.size) { root[c][it] * weights[c] } }, w, h, 4, 0.0025f, 3)
        val (m, turn) = slope(soft.asList(), w, h)
        val around = box(m, w, h, 26)
        for (i in m.indices) m[i] /= sqrt(0.015f + around[i])

        val outline = ArrayList<FloatArray>()
        var mask = BooleanArray(px.size)
        if (who.isNotEmpty()) {
            val p = Cutout(flat(root, w, h, 3, 0.001f, 2), skin(px, w, h), w, h).find(who)
            mask = clean(p, w, h, who)
            val sharp = slope(listOf(box(p, w, h, 1)), w, h).first
            for (l in border(mask, w, h)) {
                val n = l.size / 2
                if ((0 until n).count { nearest(m, w, h, l[it * 2], l[it * 2 + 1]) > BLANK } < n / 4) continue
                val bad = BooleanArray(n) { l[it * 2] < 2 || l[it * 2 + 1] < 2 || l[it * 2] > w - 4 || l[it * 2 + 1] > h - 4 }
                val fuzzy = BooleanArray(n) { nearest(sharp, w, h, l[it * 2], l[it * 2 + 1]) < 0.045f }
                bridge(fuzzy, 14)
                outline += runs(l, BooleanArray(n) { bad[it] || fuzzy[it] }, max(12, SIDE / 20))
            }
            outline.sortByDescending { it.size }
        }

        // 테두리 바로 옆에는 겹선이 생기지 않게 비워 둔다
        val m01 = FloatArray(px.size) { if (mask[it]) 1f else 0f }
        val core = box(m01, w, h, 5).let { b -> BooleanArray(b.size) { b[it] > 0.999f } }
        val far = box(m01, w, h, 6).let { b -> BooleanArray(b.size) { b[it] <= 1e-6f } }
        val thin = thin(m, turn, w, h)
        for (i in thin.indices) if (!core[i] && !far[i]) thin[i] = false
        val inLevel = level(m, thin, core, 0.84f)
        val outLevel = level(m, thin, far, 0.88f)
        for (i in m.indices) m[i] = if (core[i]) m[i] / inLevel else if (far[i]) m[i] / outLevel else 0f

        val inside = ArrayList<Pair<Float, FloatArray>>()
        val outside = ArrayList<Pair<Float, FloatArray>>()
        for (l in join(trace(m, thin, w, h, 0.27f), 10f)) {
            val n = l.size / 2
            var strong = 0f
            var within = 0
            for (k in 0 until n) {
                val i = l[k * 2 + 1].toInt() * w + l[k * 2].toInt()
                strong += m[i]
                if (core[i]) within++
            }
            val score = n.toFloat().pow(0.9f) * strong / n * straight(l).pow(3)
            if (within > n / 2) {
                if (n >= SIDE * 0.055f) inside += score to l
            } else if (n >= SIDE * (if (who.isEmpty()) 0.1f else 0.16f)) outside += score to l
        }
        fun best(all: List<Pair<Float, FloatArray>>, count: Int) = all.sortedByDescending { it.first }.take(count).map { smooth(it.second, 2.4f) }
        val lines = outline.map { smooth(it, 3f) } + best(inside, INSIDE) + best(outside, if (who.isEmpty()) ALONE else OUTSIDE)
        return lines.map { tidy(it, w, h) }
    }

    /** ([x], [y]) 에서 [reach] 안에 선이 지나가나. 네 값 모두 폭과 높이를 1로 본 것이고 [tall] 은 높이를 폭으로 나눈 값, [reach] 는 폭을 1로 본 거리 */
    fun touches(line: FloatArray, x: Float, y: Float, reach: Float, tall: Float): Boolean {
        val n = line.size / 2
        for (i in 0 until n) {
            val ax = line[i * 2]
            val ay = line[i * 2 + 1] * tall
            val j = min(i + 1, n - 1)
            val dx = line[j * 2] - ax
            val dy = line[j * 2 + 1] * tall - ay
            val long = dx * dx + dy * dy
            val t = if (long < 1e-12f) 0f else (((x - ax) * dx + (y * tall - ay) * dy) / long).coerceIn(0f, 1f)
            if (hypot(x - ax - t * dx, y * tall - ay - t * dy) <= reach) return true
        }
        return false
    }

    // ---- 흐림과 기울기 ----

    /** 한 변이 2[r]+1 인 네모의 평균. 가장자리 밖은 가장자리 값이 이어진다고 본다 */
    internal fun box(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val k = 1.0 / (2 * r + 1)
        val t = FloatArray(a.size)
        for (y in 0 until h) {
            val o = y * w
            var s = 0.0
            for (i in -r..r) s += a[o + i.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                t[o + x] = (s * k).toFloat()
                s += a[o + min(x + r + 1, w - 1)] - a[o + max(x - r, 0)]
            }
        }
        val out = FloatArray(a.size)
        val s = DoubleArray(w)
        for (i in -r..r) {
            val o = i.coerceIn(0, h - 1) * w
            for (x in 0 until w) s[x] += t[o + x].toDouble()
        }
        for (y in 0 until h) {
            val next = min(y + r + 1, h - 1) * w
            val gone = max(y - r, 0) * w
            for (x in 0 until w) {
                out[y * w + x] = (s[x] * k).toFloat()
                s[x] += (t[next + x] - t[gone + x]).toDouble()
            }
        }
        return out
    }

    /** 길잡이 그림의 윤곽을 따르는 흐림 (가이드 필터) */
    private class Guide(private val g: FloatArray, private val w: Int, private val h: Int, private val r: Int, eps: Float) {
        private val mean = box(g, w, h, r)
        private val spread = box(FloatArray(g.size) { g[it] * g[it] }, w, h, r).also { for (i in it.indices) it[i] = 1f / (it[i] - mean[i] * mean[i] + eps) }

        fun on(p: FloatArray): FloatArray {
            val mp = box(p, w, h, r)
            val k = box(FloatArray(p.size) { g[it] * p[it] }, w, h, r)
            for (i in k.indices) k[i] = (k[i] - mean[i] * mp[i]) * spread[i]
            for (i in mp.indices) mp[i] -= k[i] * mean[i]
            val slope = box(k, w, h, r)
            val base = box(mp, w, h, r)
            for (i in base.indices) base[i] += slope[i] * g[i]
            return base
        }
    }

    private fun gray(a: Array<FloatArray>) = FloatArray(a[0].size) { (a[0][it] + a[1][it] + a[2][it]) / 3f }

    private fun flat(a: Array<FloatArray>, w: Int, h: Int, r: Int, eps: Float, times: Int): Array<FloatArray> {
        var now = a
        repeat(times) {
            val guide = Guide(gray(now), w, h, r, eps)
            now = Array(3) { guide.on(now[it]) }
        }
        return now
    }

    /** 색까지 본 기울기의 크기와 방향 */
    private fun slope(channels: List<FloatArray>, w: Int, h: Int): Pair<FloatArray, FloatArray> {
        var xx = FloatArray(w * h)
        var yy = FloatArray(w * h)
        var xy = FloatArray(w * h)
        val gx = FloatArray(w * h)
        val gy = FloatArray(w * h)
        for (a in channels) {
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                gx[i] = if (x == 0 || x == w - 1) 0f else (a[i + 1] - a[i - 1]) / 2
                gy[i] = if (y == 0 || y == h - 1) 0f else (a[i + w] - a[i - w]) / 2
            }
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                val up = if (y == 0) i else i - w
                val down = if (y == h - 1) i else i + w
                val sx = (gx[up] + 2 * gx[i] + gx[down]) / 4
                val left = if (x == 0) i else i - 1
                val right = if (x == w - 1) i else i + 1
                val sy = (gy[left] + 2 * gy[i] + gy[right]) / 4
                xx[i] += sx * sx
                yy[i] += sy * sy
                xy[i] += sx * sy
            }
        }
        xx = box(xx, w, h, 1)
        yy = box(yy, w, h, 1)
        xy = box(xy, w, h, 1)
        val size = FloatArray(w * h) {
            val d = xx[it] - yy[it]
            sqrt(max(0f, (xx[it] + yy[it] + sqrt(d * d + 4 * xy[it] * xy[it])) / 2))
        }
        return size to FloatArray(w * h) { 0.5f * atan2(2 * xy[it], xx[it] - yy[it]) }
    }

    // ---- 주인공만 골라내기 ----

    /** 살빛처럼 보이는 정도 0..1. 배경과 색이 비슷한 얼굴을 놓치지 않게 */
    private fun skin(px: IntArray, w: Int, h: Int): FloatArray = box(FloatArray(px.size) {
        val r = (px[it] shr 16 and 255).toFloat()
        val b = (px[it] and 255).toFloat()
        val y = 0.299f * r + 0.587f * (px[it] shr 8 and 255) + 0.114f * b
        val cb = 128 + (b - y) * 0.564f
        val cr = 128 + (r - y) * 0.713f
        if (cr > 136 && cr < 175 && cb > 85 && cb < 124 && y > 45) 1f else 0f
    }, w, h, 2)

    /**
     * 네모 안에서 주인공인 정도(0..1)를 구한다. 처음에는 사람 모양으로 짐작하고, 안쪽과 바깥쪽의 색을 세어
     * 어느 쪽에 가까운지 되풀이해 고친다. 색은 높이에 따라 네 띠로 나눠 센다(머리, 옷, 다리).
     */
    private class Cutout(private val a: Array<FloatArray>, private val skin: FloatArray, private val w: Int, private val h: Int) {
        private val light = gray(a)
        private val bin = IntArray(light.size) {
            val y = light[it]
            (slot(y, 0f, 1f) * BINS + slot(a[0][it] - y, -0.2f, 0.2f)) * BINS + slot(a[2][it] - y, -0.2f, 0.2f)
        }

        private fun slot(v: Float, lo: Float, hi: Float) = ((v - lo) / (hi - lo) * BINS).toInt().coerceIn(0, BINS - 1)

        fun find(who: List<Subject>): FloatArray {
            val out = FloatArray(w * h)
            val guesses = who.map(::guess)
            for ((n, s) in who.withIndex()) {
                val b = s.box
                val x0 = ((b.left - b.width * 0.5f) * w).toInt().coerceIn(0, w - 1)
                val x1 = (((b.right + b.width * 0.5f) * w).toInt() + 1).coerceIn(x0 + 1, w)
                val y0 = ((b.top - b.height * 0.25f) * h).toInt().coerceIn(0, h - 1)
                val y1 = (((b.bottom + b.height * 0.25f) * h).toInt() + 1).coerceIn(y0 + 1, h)
                val cw = x1 - x0
                val at = IntArray(cw * (y1 - y0)) { (y0 + it / cw) * w + x0 + it % cw }
                val first = FloatArray(at.size) { guesses[n][at[it]] }
                // 일행의 자리는 배경 색으로 세지 않는다
                val other = BooleanArray(at.size) { i -> guesses.any { it[at[i]] > 0f && it[at[i]] > first[i] } }
                val color = IntArray(at.size) {
                    val band = (((y0 + it / cw).toFloat() / h - b.top) / b.height * BANDS).toInt().coerceIn(0, BANDS - 1)
                    band * BINS * BINS * BINS + bin[at[it]]
                }
                val guide = Guide(FloatArray(at.size) { light[at[it]] }, cw, y1 - y0, 8, 0.0006f)
                var p = FloatArray(at.size) { chance(first[it]) }
                repeat(TURNS) { turn ->
                    val mine = FloatArray(BANDS * BINS * BINS * BINS)
                    val back = FloatArray(mine.size)
                    for (i in p.indices) {
                        mine[color[i]] += p[i]
                        if (!other[i]) back[color[i]] += 1 - p[i]
                    }
                    val lean = lean(spread(mine), spread(back))
                    val trust = if (turn < 3) 1f else 0.7f
                    p = guide.on(FloatArray(p.size) { lean[color[it]] + first[it] * trust })
                    for (i in p.indices) p[i] = chance(p[i])
                }
                for (i in at.indices) out[at[i]] = max(out[at[i]], p[i])
            }
            return out
        }

        private fun chance(v: Float) = 1f / (1f + exp(-v.coerceIn(-20f, 20f) * 1.5f))

        /** 색마다 주인공 쪽이면 +, 배경 쪽이면 - */
        private fun lean(mine: FloatArray, back: FloatArray): FloatArray {
            val a = max(mine.sum(), 1e-6f)
            val b = max(back.sum(), 1e-6f)
            return FloatArray(mine.size) { ln((mine[it] / a + 1e-5f) / (back[it] / b + 1e-5f)).coerceIn(-3.5f, 3.5f) }
        }

        /** 센 것을 이웃 칸으로 조금 번지게 한다. 비슷한 색이 칸 하나 차이로 갈리지 않게 */
        private fun spread(count: FloatArray): FloatArray {
            var now = count
            for ((step, size) in listOf(BINS * BINS * BINS to BANDS, BINS * BINS * BINS to BANDS, BINS * BINS to BINS, BINS to BINS, 1 to BINS)) {
                val from = now
                now = FloatArray(from.size) {
                    val k = it / step % size
                    ((if (k == 0) from[it] else from[it - step]) + 2 * from[it] + (if (k == size - 1) from[it] else from[it + step])) / 4
                }
            }
            return now
        }

        /** 색을 보기 전의 짐작. 사람은 머리와 몸 모양이고 서 있으면 다리 쪽이 좁다. 나머지는 둥근 네모 */
        private fun guess(s: Subject): FloatArray {
            val b = s.box
            val tall = b.height * h / (b.width * w)
            val person = s.kind == Subject.PERSON
            val head = if (tall < 1.9f) 0.3f else 0.3f * 1.9f / tall
            val headW = min(0.8f, head * tall * 0.8f) * 1.35f
            // 사진 아래에서 잘린 사람은 다리가 보이지 않으니 좁히지 않는다
            val bust = tall < 1.9f || b.bottom > 0.97f
            return FloatArray(w * h) { i ->
                val x = abs(((i % w + 0.5f) / w - b.left) / b.width * 2 - 1)
                val y = ((i / w + 0.5f) / h - b.top) / b.height
                if (x > 1.06f || y < -0.03f || y > 1.03f) return@FloatArray OUT
                if (!person) {
                    val round = (x.pow(3) + abs(y * 2 - 1).pow(3)).pow(1 / 3f)
                    return@FloatArray ((1 - round) * 6).coerceIn(-4f, 2.2f)
                }
                val face = (1 - hypot(x / headW, (y - head * 0.5f) / (head * 0.6f))) * 0.8f
                val half = if (bust) 0.95f else if (y < 0.45f) 0.9f else max(0.9f - (y - 0.45f) * 3, 0.5f)
                val body = min(1 - x / half, (y - head * 0.9f) / 0.12f + 0.1f)
                (max(face, body) * 6).coerceIn(-4f, 2.2f) + if (y > 0 && y < 0.5f && x < 0.8f) skin[i] * 1.6f else 0f
            }
        }

        private companion object {
            const val BINS = 12
            const val BANDS = 4
            const val TURNS = 8
            const val OUT = -8f
        }
    }

    /** 골라낸 자리를 매끈하게: 부스러기를 버리고 작은 구멍을 메운다 */
    private fun clean(p: FloatArray, w: Int, h: Int, who: List<Subject>): BooleanArray {
        var now = FloatArray(p.size) { if (p[it] > 0.5f) 1f else 0f }
        repeat(2) { now = box(now, w, h, 3).let { b -> FloatArray(b.size) { if (b[it] > 0.5f) 1f else 0f } } }
        val out = BooleanArray(p.size) { now[it] > 0.5f }
        // 아주 작은 주인공은 뭉개면 사라지니 그대로 둔다
        for (s in who) if (s.box.width * w < 30) {
            for (y in (s.box.top * h).toInt().coerceAtLeast(0)..(s.box.bottom * h).toInt().coerceAtMost(h - 1)) {
                for (x in (s.box.left * w).toInt().coerceAtLeast(0)..(s.box.right * w).toInt().coerceAtMost(w - 1)) out[y * w + x] = p[y * w + x] > 0.5f
            }
        }
        val parts = pieces(out, w, h)
        val biggest = parts.maxOfOrNull { it.size } ?: return out
        for (c in parts) if (c.size <= biggest * 0.12f) for (i in c) out[i] = false
        val full = out.count { it }
        for (c in pieces(BooleanArray(out.size) { !out[it] }, w, h)) if (c.size < full * 0.03f) for (i in c) out[i] = true
        return out
    }

    /** 상하좌우로 이어진 덩어리들 */
    private fun pieces(z: BooleanArray, w: Int, h: Int): List<IntArray> {
        val seen = BooleanArray(z.size)
        val stack = IntArray(z.size)
        val out = ArrayList<IntArray>()
        for (from in z.indices) {
            if (!z[from] || seen[from]) continue
            // 앞은 다 본 것, 뒤는 볼 것. 넣은 순서대로 남으므로 끝나면 덩어리가 그대로 들어 있다
            var size = 0
            var next = 0
            stack[size++] = from
            seen[from] = true
            while (next < size) {
                val i = stack[next++]
                val x = i % w
                val y = i / w
                if (x > 0 && z[i - 1] && !seen[i - 1]) { seen[i - 1] = true; stack[size++] = i - 1 }
                if (x < w - 1 && z[i + 1] && !seen[i + 1]) { seen[i + 1] = true; stack[size++] = i + 1 }
                if (y > 0 && z[i - w] && !seen[i - w]) { seen[i - w] = true; stack[size++] = i - w }
                if (y < h - 1 && z[i + w] && !seen[i + w]) { seen[i + w] = true; stack[size++] = i + w }
            }
            out += stack.copyOf(size)
        }
        return out
    }

    /** 덩어리의 둘레를 한 바퀴씩 따라간 점들. 첫 점과 끝 점이 같다 */
    private fun border(z: BooleanArray, w: Int, h: Int): List<FloatArray> {
        // 칸의 귀퉁이마다 나가는 방향을 적는다: 1 오른쪽, 2 아래, 4 왼쪽, 8 위. 주인공을 오른손에 두고 돈다
        val vw = w + 1
        val ways = IntArray(vw * (h + 1))
        for (y in 0 until h) for (x in 0 until w) {
            if (!z[y * w + x]) continue
            val v = y * vw + x
            if (y == 0 || !z[(y - 1) * w + x]) ways[v] = ways[v] or 1
            if (x == w - 1 || !z[y * w + x + 1]) ways[v + 1] = ways[v + 1] or 2
            if (y == h - 1 || !z[(y + 1) * w + x]) ways[v + vw + 1] = ways[v + vw + 1] or 4
            if (x == 0 || !z[y * w + x - 1]) ways[v + vw] = ways[v + vw] or 8
        }
        val out = ArrayList<FloatArray>()
        for (from in ways.indices) while (ways[from] != 0) {
            val l = Points()
            var v = from
            l.add(v % vw - 0.5f, v / vw - 0.5f)
            while (ways[v] != 0) {
                val way = ways[v] and -ways[v]
                ways[v] = ways[v] xor way
                v += when (way) { 1 -> 1; 2 -> vw; 4 -> -1; else -> -vw }
                l.add(v % vw - 0.5f, v / vw - 0.5f)
            }
            out += l.done()
        }
        return out
    }

    /** 둘레 두 칸 안에서 가장 큰 값 */
    private fun nearest(a: FloatArray, w: Int, h: Int, x: Float, y: Float): Float {
        var best = 0f
        for (dy in -2..2 step 2) for (dx in -2..2 step 2) {
            best = max(best, a[(y.roundToInt() + dy).coerceIn(0, h - 1) * w + (x.roundToInt() + dx).coerceIn(0, w - 1)])
        }
        return best
    }

    /** 짧게 흐린 곳은 이어 그린다 */
    private fun bridge(bad: BooleanArray, gap: Int) {
        var i = 0
        while (i < bad.size) {
            if (!bad[i]) { i++; continue }
            var j = i
            while (j < bad.size && bad[j]) j++
            if (j - i <= gap && i > 0 && j < bad.size) bad.fill(false, i, j)
            i = j
        }
    }

    /** 닫힌 고리에서 [bad] 를 뺀 이어진 조각들 */
    private fun runs(l: FloatArray, bad: BooleanArray, least: Int): List<FloatArray> {
        val from = bad.indexOf(true)
        if (from < 0) return listOf(l)
        val n = bad.size - 1
        val out = ArrayList<FloatArray>()
        var now = Points()
        for (k in 0..n) {
            val i = (from + k) % n
            if (bad[i] || k == n) {
                if (now.count >= least) out += now.done()
                now = Points()
            } else now.add(l[i * 2], l[i * 2 + 1])
        }
        return out
    }

    // ---- 선 따라가기 ----

    /** 기울기가 가장 큰 가운데 점만 남긴다 */
    private fun thin(m: FloatArray, turn: FloatArray, w: Int, h: Int): BooleanArray {
        val out = BooleanArray(m.size)
        for (y in 3 until h - 3) for (x in 3 until w - 3) {
            val i = y * w + x
            val step = when (Math.floorMod((turn[i] / (PI.toFloat() / 4)).roundToInt(), 4)) { 0 -> 1; 1 -> w + 1; 2 -> w; else -> w - 1 }
            out[i] = m[i] >= m[i + step] && m[i] > m[i - step]
        }
        return out
    }

    /** [where] 안의 선에서 아래로부터 [part] 만큼 되는 세기. 선이 거의 없으면 아무것도 넘지 못할 값 */
    private fun level(m: FloatArray, thin: BooleanArray, where: BooleanArray, part: Float): Float {
        val v = FloatArray(m.indices.count { thin[it] && where[it] })
        var n = 0
        for (i in m.indices) if (thin[i] && where[i]) v[n++] = m[i]
        if (n <= 50) return 1e9f
        v.sort()
        return max(v[(n * part).toInt()], FLOOR)
    }

    private val NEAR_X = intArrayOf(1, 0, -1, 0, 1, -1, 1, -1)
    private val NEAR_Y = intArrayOf(0, 1, 0, -1, 1, 1, -1, -1)

    /** 세기가 1 을 넘는 점에서 시작해 [low] 까지 양쪽으로 따라간다 */
    private fun trace(m: FloatArray, thin: BooleanArray, w: Int, h: Int, low: Float): List<FloatArray> {
        val alive = BooleanArray(m.size) { thin[it] && m[it] > low }

        fun walk(fromX: Int, fromY: Int, toX: Float, toY: Float): Points {
            var x = fromX
            var y = fromY
            var px = toX
            var py = toY
            val out = Points()
            while (true) {
                var best = -1
                var top = 0f
                val going = hypot(px, py)
                for (k in 0 until 8) {
                    val a = x + NEAR_X[k]
                    val b = y + NEAR_Y[k]
                    if (a !in 0 until w || b !in 0 until h || !alive[b * w + a]) continue
                    val bend = if (going == 0f) 0f else (NEAR_X[k] * px + NEAR_Y[k] * py) / (hypot(NEAR_X[k].toFloat(), NEAR_Y[k].toFloat()) * going)
                    if (going != 0f && bend < -0.1f) continue
                    val s = bend + m[b * w + a] * 0.3f
                    if (best < 0 || s > top) { best = k; top = s }
                }
                if (best < 0) return out
                val dx = NEAR_X[best]
                val dy = NEAR_Y[best]
                alive[(y + dy) * w + x + dx] = false
                // 옆에 나란한 점은 지워 겹선을 막는다
                for (k in 0 until 8) {
                    val a = x + NEAR_X[k]
                    val b = y + NEAR_Y[k]
                    if (k == best || a !in 0 until w || b !in 0 until h) continue
                    if (NEAR_Y[k] * dx != NEAR_X[k] * dy && NEAR_Y[k] * dy + NEAR_X[k] * dx <= 0) alive[b * w + a] = false
                }
                x += dx
                y += dy
                out.add(x.toFloat(), y.toFloat())
                px = px * 0.6f + dx
                py = py * 0.6f + dy
            }
        }

        val lines = ArrayList<FloatArray>()
        for (i in m.indices.filter { thin[it] && m[it] > 1f }.sortedByDescending { m[it] }) {
            if (!alive[i]) continue
            alive[i] = false
            val x = i % w
            val y = i / w
            val one = walk(x, y, 0f, 0f)
            val k = min(3, one.count - 1)
            val two = if (k < 0) walk(x, y, 0f, 0f) else walk(x, y, x - one.x(k), y - one.y(k))
            if (one.count + two.count + 1 < 5) continue
            val l = Points()
            for (j in two.count - 1 downTo 0) l.add(two.x(j), two.y(j))
            l.add(x.toFloat(), y.toFloat())
            for (j in 0 until one.count) l.add(one.x(j), one.y(j))
            lines += l.done()
        }
        return lines
    }

    /** 선의 한쪽 끝과, 거기서 바깥으로 나가는 방향 */
    private class End(l: FloatArray, tail: Boolean) {
        val x: Float
        val y: Float
        val dx: Float
        val dy: Float

        init {
            val n = l.size / 2
            val i = if (tail) n - 1 else 0
            val j = if (tail) n - min(8, n) else min(7, n - 1)
            x = l[i * 2]
            y = l[i * 2 + 1]
            val d = hypot(x - l[j * 2], y - l[j * 2 + 1]).takeIf { it > 0f } ?: 1f
            dx = (x - l[j * 2]) / d
            dy = (y - l[j * 2 + 1]) / d
        }
    }

    /** 끝과 끝이 [gap] 안에서 같은 쪽을 보면 한 선으로 잇는다 */
    private fun join(lines: List<FloatArray>, gap: Float): List<FloatArray> {
        val all = lines.sortedByDescending { it.size }
        val ends = all.map { arrayOf(End(it, false), End(it, true)) }
        val used = BooleanArray(all.size)
        val out = ArrayList<FloatArray>()
        for (from in all.indices) {
            if (used[from]) continue
            used[from] = true
            var a = all[from]
            var go = true
            while (go) {
                go = false
                for (tail in booleanArrayOf(true, false)) {
                    val e = End(a, tail)
                    var best = -1
                    var side = 0
                    var near = Float.MAX_VALUE
                    for (i in all.indices) if (!used[i]) for (s in 0..1) {
                        val o = ends[i][s]
                        val gx = o.x - e.x
                        val gy = o.y - e.y
                        val d = hypot(gx, gy)
                        if (d > gap || d >= near) continue
                        if (-(e.dx * o.dx + e.dy * o.dy) < 0.5f || d > 2 && (gx * e.dx + gy * e.dy) / d < 0.6f) continue
                        best = i
                        side = s
                        near = d
                    }
                    if (best < 0) continue
                    used[best] = true
                    // 이을 쪽 끝이 앞에 오게 놓는다
                    val b = if (side == 1) reversed(all[best]) else all[best]
                    a = if (tail) a + b else reversed(b) + a
                    go = true
                }
            }
            out += a
        }
        return out
    }

    private fun reversed(l: FloatArray): FloatArray {
        val n = l.size / 2
        return FloatArray(l.size) { l[(n - 1 - it / 2) * 2 + it % 2] }
    }

    /** 곧은 정도 0..1. 나뭇잎처럼 꼬불꼬불한 선을 뒤로 미룬다 */
    private fun straight(l: FloatArray): Float {
        val n = l.size / 2
        val step = min(16, n - 1)
        var sum = 0f
        for (i in 0 until n - step) sum += hypot(l[(i + step) * 2] - l[i * 2], l[(i + step) * 2 + 1] - l[i * 2 + 1]) / step
        return min(1f, sum / (n - step))
    }

    /** 점들을 부드럽게. 닫힌 선은 닫힌 채로, 열린 선은 두 끝의 자리를 지킨다 */
    private fun smooth(l: FloatArray, sigma: Float): FloatArray {
        val n = l.size / 2
        val r = (sigma * 2.5f).toInt()
        if (n <= r + 1) return l
        val shut = n > 30 && hypot(l[0] - l[(n - 1) * 2], l[1] - l[(n - 1) * 2 + 1]) < 6
        val k = FloatArray(2 * r + 1) { exp(-(it - r) * (it - r) / (2 * sigma * sigma)) }
        val sum = k.sum()
        fun at(i: Int, c: Int): Float = when {
            i in 0 until n -> l[i * 2 + c]
            shut -> l[Math.floorMod(i, n - 1) * 2 + c]
            i < 0 -> 2 * l[c] - l[-i * 2 + c]
            else -> 2 * l[(n - 1) * 2 + c] - l[(2 * (n - 1) - i) * 2 + c]
        }
        val out = FloatArray(l.size) { j ->
            var s = 0f
            for (d in -r..r) s += at(j / 2 + d, j % 2) * k[d + r]
            s / sum
        }
        return if (shut) out + floatArrayOf(out[0], out[1]) else out
    }

    /** 점을 셋에 하나만 남기고 폭과 높이를 1로 바꾼다. 사이는 그릴 때 곡선으로 잇는다 */
    private fun tidy(l: FloatArray, w: Int, h: Int): FloatArray {
        val n = l.size / 2
        val count = ceil((n - 1) / 3f).toInt() + 1
        return FloatArray(count * 2) {
            val v = l[min(it / 2 * 3, n - 1) * 2 + it % 2] + 0.5f
            (v / if (it % 2 == 0) w else h).coerceIn(0f, 1f)
        }
    }

    /** 늘어나는 점 목록 */
    private class Points {
        private var a = FloatArray(64)
        var count = 0
            private set

        fun add(x: Float, y: Float) {
            if (count * 2 == a.size) a = a.copyOf(a.size * 2)
            a[count * 2] = x
            a[count * 2 + 1] = y
            count++
        }

        fun x(i: Int) = a[i * 2]
        fun y(i: Int) = a[i * 2 + 1]
        fun done(): FloatArray = a.copyOf(count * 2)
    }
}
