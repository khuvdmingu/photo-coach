package com.personal.photocoach.vlog

import android.graphics.Bitmap
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader

/**
 * 사진 색감을 영상에 입힐 색 표(빨강, 초록, 파랑 → 새 색)로 바꾼다.
 * 모든 색을 늘어놓은 그림에 사진과 같은 셰이더를 한 번 돌려 얻으므로 색은 사진과 같다.
 * 자리나 이웃 픽셀에 따라 달라지는 것(비네팅, 번짐, 흐림, 알갱이, 먼지)은 색 표에 담을 수 없어 뺀다.
 */
object LookCube {
    const val N = 33

    /** 영상에서 쓸 수 있는 부분(색)만 남긴다. 미리보기도 이것으로 보여 준다 */
    fun colorOnly(p: LookParams): LookParams =
        p.copy(look = p.look?.copy(vignette = 0f, halation = 0f, soft = 0f), texture = 0f)

    /** 모든 색을 늘어놓은 그림의 픽셀: 가로는 파랑 칸마다 빨강 N 개, 세로는 초록 */
    fun identity(): IntArray = IntArray(N * N * N) { i ->
        val x = i % (N * N)
        pack(level(x % N), level(i / (N * N)), level(x / N))
    }

    /** 색이 입혀진 그림을 Media3 가 읽는 차례 cube[빨강][초록][파랑] 로 옮긴다 */
    fun cube(px: IntArray): Array<Array<IntArray>> = Array(N) { r ->
        Array(N) { g -> IntArray(N) { b -> px[g * N * N + b * N + r] } }
    }

    fun of(p: LookParams): Array<Array<IntArray>> {
        val src = Bitmap.createBitmap(identity(), N * N, N, Bitmap.Config.ARGB_8888)
        val out = LookShader.render(src, colorOnly(p))
        val px = IntArray(N * N * N)
        out.getPixels(px, 0, N * N, 0, 0, N * N, N)
        src.recycle()
        out.recycle()
        return cube(px)
    }

    private fun level(i: Int) = (i * 255f / (N - 1) + 0.5f).toInt()
    private fun pack(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
