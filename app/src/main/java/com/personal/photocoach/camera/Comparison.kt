package com.personal.photocoach.camera

/** 미리보기 좌표를 사용자가 보는 가로축으로 바꾼다. 저장 렌더러에는 전달하지 않는다. */
data class Comparison(val quarter: Int, val fraction: Float) {
    val x = if (quarter == 0) 1f else 0f
    val y = when (quarter) { 1 -> 1f; 3 -> -1f; else -> 0f }
    val offset = if (quarter == 3) 1f else 0f
    val limit = fraction.coerceIn(0f, 1f)
}
