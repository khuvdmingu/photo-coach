package com.personal.photocoach.color

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader

/** 색 표를 셰이더가 읽을 그림으로. 같은 값이면 다시 만들지 않는다 */
object LutShader {
    private var last: Pair<Grade, BitmapShader>? = null

    @Synchronized
    fun of(g: Grade): BitmapShader {
        last?.let { (k, s) -> if (k == g) return s }
        val n = LutBaker.N
        val bmp = Bitmap.createBitmap(LutBaker.pixels(g), n * n, n, Bitmap.Config.ARGB_8888)
        return BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
            it.filterMode = BitmapShader.FILTER_MODE_LINEAR
            last = g to it
        }
    }
}
