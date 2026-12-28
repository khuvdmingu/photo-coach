package com.personal.photocoach.camera

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Gainmap
import android.os.Build
import androidx.annotation.RequiresApi
import com.personal.photocoach.coach.Cut
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** 밝기 지도 셈. 안드로이드 없이 시험할 수 있게 따로 둔다 */
object HdrMath {
    /** 0~255 밝기를 빛의 세기(선형 0~1)로 */
    val linear = FloatArray(256) { (it / 255f).pow(2.2f) }

    /** 지도에 적힌 값(0~255)이 뜻하는 배수의 로그 */
    fun boostOf(code: Int, min: Float, max: Float, gamma: Float): Float {
        val t = (code / 255f).pow(1f / gamma.coerceAtLeast(0.01f))
        val lo = ln(min.coerceAtLeast(0.001f))
        return lo + t * (ln(max.coerceAtLeast(0.001f)) - lo)
    }

    /**
     * 고친 사진에서 남길 배수(로그). 어두워진 만큼 덜 빛나고, 밝아졌다고 더 빛나지는 않는다.
     * 바랜 흰색이 다시 번쩍이거나, 주인공 살리기에서 눌러 둔 배경이 주인공보다 튀지 않게
     */
    fun follow(boost: Float, before: Float, after: Float): Float =
        boost * ((after + FLOOR) / (before + FLOOR)).coerceIn(0f, 1f)

    /** 거의 검은 곳에서 나눗셈이 튀지 않게 더하는 값 */
    private const val FLOOR = 0.02f
}

/**
 * Ultra HDR 사진에 들어 있는 밝기 지도(게인맵: 자리마다 몇 배 더 밝게 빛날지)를 고친 사진에 옮겨 싣는다.
 * 사진을 고치기 전에 [of] 로 집어 두고, 같은 방향, 같은 비율로 고친 사진에 [onto] 로 얹는다.
 * 지도는 늘 회색 하나로 만든다: 색마다 다른 지도를 그대로 얹으면 흑백 사진의 밝은 곳에 색이 되살아난다.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class HdrLight private constructor(
    private val w: Int,
    private val h: Int,
    /** 자리마다 배수의 로그 */
    private val boost: FloatArray,
    /** 고치기 전 빛의 세기 */
    private val before: FloatArray,
    private val from: Gainmap,
) {
    // 고치는 동안 원본 비트맵을 비우므로 지금 읽어 둔다
    private val epsilonSdr = from.epsilonSdr
    private val epsilonHdr = from.epsilonHdr
    private val full = from.displayRatioForFullHdr
    private val start = from.minDisplayRatioForHdrTransition

    /** [out] 에 밝기 지도를 얹는다. 더 빛날 곳이 하나도 없으면 보통 사진으로 둔다 */
    fun onto(out: Bitmap) {
        val after = light(out, w, h)
        var lo = 0f
        var hi = 0f
        val keep = FloatArray(boost.size) { i ->
            HdrMath.follow(boost[i], before[i], after[i]).also {
                if (it < lo) lo = it
                if (it > hi) hi = it
            }
        }
        if (hi < MIN_BOOST) {
            out.gainmap = null
            return
        }
        val map = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val row = IntArray(w)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val v = ((keep[y * w + x] - lo) / (hi - lo) * 255f).roundToInt()
                row[x] = Color.rgb(v, v, v)
            }
            map.setPixels(row, 0, w, 0, y, w, 1)
        }
        out.gainmap = Gainmap(map).apply {
            val min = exp(lo)
            val max = exp(hi)
            setRatioMin(min, min, min)
            setRatioMax(max, max, max)
            setGamma(1f, 1f, 1f)
            epsilonSdr.let { setEpsilonSdr(it[0], it[1], it[2]) }
            epsilonHdr.let { setEpsilonHdr(it[0], it[1], it[2]) }
            displayRatioForFullHdr = full
            minDisplayRatioForHdrTransition = start
        }
    }

    /** 사진을 바로 세우고 자른 자리에 맞춘 지도. [photoW], [photoH] 는 자르기 전 크기 */
    fun cut(cut: Cut, photoW: Int, photoH: Int): HdrLight {
        val f = cut.frame(photoW.toFloat(), photoH.toFloat())
        val nw = (2 * f.halfW * w / photoW).roundToInt().coerceAtLeast(1)
        val nh = (2 * f.halfH * h / photoH).roundToInt().coerceAtLeast(1)
        val a = Math.toRadians(-cut.turn.toDouble())
        val (c, s) = cos(a).toFloat() to sin(a).toFloat()
        val at = IntArray(nw * nh) { i ->
            val x = ((i % nw + 0.5f) / nw * 2 - 1) * f.halfW
            val y = ((i / nw + 0.5f) / nh * 2 - 1) * f.halfH
            val px = ((f.cx + x * c - y * s) * w / photoW).toInt().coerceIn(0, w - 1)
            val py = ((f.cy + x * s + y * c) * h / photoH).toInt().coerceIn(0, h - 1)
            py * w + px
        }
        return HdrLight(nw, nh, FloatArray(at.size) { boost[at[it]] }, FloatArray(at.size) { before[at[it]] }, from)
    }

    companion object {
        /** 가장 밝은 곳이 2% 도 더 빛나지 않으면 없는 것과 같다 */
        private const val MIN_BOOST = 0.02f

        /** 색마다 다른 지도를 하나로 모을 때의 무게 (밝기에 이바지하는 만큼) */
        private val WEIGHT = floatArrayOf(0.2126f, 0.7152f, 0.0722f)

        /** Ultra HDR 사진이 아니면 null */
        fun of(bmp: Bitmap): HdrLight? {
            val gain = bmp.gainmap ?: return null
            val raw = gain.gainmapContents
            val src = if (raw.config == Bitmap.Config.HARDWARE) raw.copy(Bitmap.Config.ARGB_8888, false) ?: return null else raw
            val w = src.width
            val h = src.height
            val single = src.config == Bitmap.Config.ALPHA_8
            val table = Array(3) { c ->
                FloatArray(256) { HdrMath.boostOf(it, gain.ratioMin[c], gain.ratioMax[c], gain.gamma[c]) * WEIGHT[c] }
            }
            val boost = FloatArray(w * h)
            val row = IntArray(w)
            for (y in 0 until h) {
                src.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val p = row[x]
                    boost[y * w + x] = if (single) {
                        val a = p ushr 24
                        table[0][a] + table[1][a] + table[2][a]
                    } else {
                        table[0][p shr 16 and 255] + table[1][p shr 8 and 255] + table[2][p and 255]
                    }
                }
            }
            if (src !== raw) src.recycle()
            return HdrLight(w, h, boost, light(bmp, w, h), gain)
        }

        /** [w] x [h] 로 줄여서 잰 빛의 세기. 알갱이에 흔들리지 않게 반씩 줄인다 */
        private fun light(b: Bitmap, w: Int, h: Int): FloatArray {
            var s = b
            while (s.width / 2 >= w && s.height / 2 >= h) s = smaller(s, s.width / 2, s.height / 2, b)
            if (s.width != w || s.height != h) s = smaller(s, w, h, b)
            val out = FloatArray(w * h)
            val row = IntArray(w)
            for (y in 0 until h) {
                s.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val p = row[x]
                    out[y * w + x] = WEIGHT[0] * HdrMath.linear[p shr 16 and 255] +
                        WEIGHT[1] * HdrMath.linear[p shr 8 and 255] + WEIGHT[2] * HdrMath.linear[p and 255]
                }
            }
            if (s !== b) s.recycle()
            return out
        }

        private fun smaller(s: Bitmap, w: Int, h: Int, keep: Bitmap): Bitmap {
            val r = Bitmap.createScaledBitmap(s, w, h, true)
            if (s !== keep && s !== r) s.recycle()
            return r
        }
    }
}
