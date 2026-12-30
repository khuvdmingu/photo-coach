package com.personal.photocoach.camera

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.toArgb
import com.personal.photocoach.ui.Photo

/** 펜 색. [label] 은 화면 읽기가 읽는 이름. 색 값은 [Photo] 에 있다 */
enum class Pen(val label: String) { ORANGE("주황 펜"), CREAM("흰 펜"), INK("검은 펜"), PINK("분홍 펜"), BLUE("파란 펜") }

/** 펜 색과 굵기. [width] 는 사진의 긴 변을 1로 본 값 */
data class Nib(val pen: Pen, val width: Float)

/** 선 하나. [points] 는 사진의 폭과 높이를 1로 본 x, y. [nib] 이 null 이면 저절로 찾은 선이고 [Sketch.outline] 으로 그린다 */
class InkLine(val points: FloatArray, val nib: Nib?)

/** 저장할 선 그림. [paper] 면 사진 대신 종이 위에 그린다 */
class Sketch(val lines: List<InkLine>, val outline: Nib, val paper: Boolean)

/** 선 그림을 그린다. 화면과 저장하는 사진이 같은 길을 쓰므로 본 대로 저장된다 */
class LinePainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var paths = HashMap<InkLine, Path>()
    private var w = 0
    private var h = 0

    /**
     * [w] x [h] 자리에 그린다.
     * @param shown 저절로 찾은 선을 어디까지 그렸나 0..1. 하나씩 이어서 그려지는 것처럼 보이게
     * @param live 지금 긋고 있는 선
     */
    fun draw(c: Canvas, sketch: Sketch, w: Int, h: Int, shown: Float = 1f, live: InkLine? = null) {
        if (w != this.w || h != this.h) {
            paths.clear()
            this.w = w
            this.h = h
        }
        // 지운 선의 길은 버린다
        if (paths.size > sketch.lines.size + KEEP) paths.keys.retainAll(sketch.lines.toSet())
        var left = if (shown >= 1f) Int.MAX_VALUE else (sketch.lines.sumOf { if (it.nib == null) it.points.size / 2 else 0 } * shown).toInt()
        for (l in sketch.lines) {
            val n = l.points.size / 2
            if (l.nib != null || left >= n) {
                stroke(c, paths.getOrPut(l) { path(l.points, n) }, l.nib ?: sketch.outline, sketch.paper)
                if (l.nib == null && left != Int.MAX_VALUE) left -= n
            } else if (left > 0) {
                stroke(c, path(l.points, left), sketch.outline, sketch.paper)
                left = 0
            }
        }
        if (live != null) stroke(c, path(live.points, live.points.size / 2), live.nib ?: sketch.outline, sketch.paper)
    }

    private fun stroke(c: Canvas, path: Path, nib: Nib, paper: Boolean) {
        paint.color = Photo.pen(nib.pen, paper).toArgb()
        paint.strokeWidth = nib.width * maxOf(w, h)
        c.drawPath(path, paint)
    }

    /** 점과 점의 가운데를 지나는 곡선. 점 하나는 동그란 점이 된다 */
    private fun path(p: FloatArray, count: Int): Path = Path().apply {
        if (count < 1) return@apply
        fun x(i: Int) = p[i * 2] * w
        fun y(i: Int) = p[i * 2 + 1] * h
        moveTo(x(0), y(0))
        for (i in 1 until count - 1) quadTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2)
        lineTo(x(count - 1) + if (count == 1) 0.1f else 0f, y(count - 1))
    }

    private companion object {
        const val KEEP = 20
    }
}
