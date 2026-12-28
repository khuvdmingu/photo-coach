package com.personal.photocoach.color

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader

/** 색 표를 셰이더가 읽을 그림으로. 같은 값이면 다시 만들지 않는다 */
object LutShader {
    /** 카메라의 색과 사진에 입혀 보는 색이 번갈아 쓰여도 서로 밀어내지 않게 넷까지 */
    private val kept = object : LinkedHashMap<Grade, BitmapShader>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Grade, BitmapShader>) = size > 4
    }

    /** 표를 만드는 데 15ms 쯤 걸린다. 화면을 그리는 중이면 미리 다른 스레드에서 불러 둔다 */
    fun of(g: Grade): BitmapShader {
        synchronized(kept) { kept[g] }?.let { return it }
        val n = LutBaker.N
        val bmp = Bitmap.createBitmap(LutBaker.pixels(g), n * n, n, Bitmap.Config.ARGB_8888)
        return BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
            it.filterMode = BitmapShader.FILTER_MODE_LINEAR
            synchronized(kept) { kept[g] = it }
        }
    }
}
