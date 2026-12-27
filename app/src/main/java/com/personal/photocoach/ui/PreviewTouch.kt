package com.personal.photocoach.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 미리보기를 한 손가락으로 끌 때 하는 일 */
enum class DragWay { NONE, LIGHT, MODE }

/** 끈 거리에서 사람 눈 기준 위쪽만. [quarter] 는 화면을 돌려 그리는 방향(0, 1, 3) */
fun upward(d: Offset, quarter: Int): Float = when (quarter) {
    1 -> d.x
    3 -> -d.x
    else -> -d.y
}

/**
 * 끌기 시작한 쪽으로 할 일을 정한다. 초점을 막 잡았으면([lit]) 위아래는 밝기다.
 * 옆으로 밀면 모드를 바꾸는데, 폰을 가로로 들어도 모드 띠가 놓인 쪽(화면의 좌우)을 따른다.
 * 가로로 들면 두 방향이 겹친다. 그때는 초점을 잡은 동안만 밝기가 먼저다.
 */
fun dragWay(d: Offset, quarter: Int, lit: Boolean): DragWay {
    val up = abs(upward(d, quarter))
    val other = if (quarter == 0) abs(d.x) else abs(d.y)
    return when {
        lit && up > other -> DragWay.LIGHT
        abs(d.x) > abs(d.y) * 1.5f -> DragWay.MODE
        else -> DragWay.NONE
    }
}

/**
 * 한 손가락 끌기. 두 손가락(배율)이나 누르기(초점)와 다투지 않게, 무엇을 할지 정해진 뒤에만 손가락을 가져간다.
 * [onLight] 는 밝기를 바꾸기 시작할 때부터 위로 끈 거리(dp), 손을 떼면 null.
 * [onMode] 는 왼쪽으로 밀었으면 1(다음 모드), 오른쪽이면 -1.
 */
suspend fun PointerInputScope.previewDrag(quarter: Int, lit: () -> Boolean, onLight: (Float?) -> Unit, onMode: (Int) -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false)
    var way: DragWay? = null
    var gone = Offset.Zero
    try {
        while (true) {
            val e = awaitPointerEvent()
            val finger = e.changes.firstOrNull { it.pressed } ?: break
            // 두 번째 손가락이 닿으면 배율을 바꾸려는 것이다. 한 손가락으로 하던 일은 그만둔다
            if (e.changes.count { it.pressed } > 1) return@awaitEachGesture
            gone += finger.positionChange()
            if (way == null) {
                if (gone.getDistance() <= viewConfiguration.touchSlop) continue
                way = dragWay(gone, quarter, lit())
                if (way == DragWay.NONE) return@awaitEachGesture
                // 밝기는 정해진 자리부터 센다. 옆으로 민 거리는 버리지 않는다: 빠르게 튕기면 한두 번 만에 다 움직여 남는 것이 없다
                if (way == DragWay.LIGHT) gone = Offset.Zero
            }
            if (way == DragWay.LIGHT) onLight(upward(gone, quarter).toDp().value)
            e.changes.forEach { it.consume() }
        }
        if (way == DragWay.MODE && abs(gone.x) > 64.dp.toPx()) onMode(if (gone.x < 0f) 1 else -1)
    } finally {
        if (way == DragWay.LIGHT) onLight(null)
    }
}

/** 밝기 한 단계(1 EV)를 바꾸는 데 끄는 거리 (dp) */
const val LIGHT_STEP = 64f

/**
 * 누른 곳 초점 동그라미. 넓게 나타나 조여들었다가 옅어진다.
 * [light] 는 지금 밝기를 -1..1 로. null 이면 해를 그리지 않는다. 위아래로 끌면 해가 따라 움직인다.
 * [held] 인 동안에는 옅어지지 않는다. [rot] 만큼 돌려 해가 사람 눈 기준 오른쪽에 온다.
 */
@Composable
fun FocusRing(at: Offset, light: Float?, held: Boolean, rot: Float) {
    val wide = remember(at) { Animatable(1.5f) }
    val fade = remember(at) { Animatable(0.9f) }
    LaunchedEffect(at) { wide.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 380f)) }
    LaunchedEffect(at, held) {
        if (held) return@LaunchedEffect fade.snapTo(0.9f)
        delay(FOCUS_MS - 300L)
        fade.animateTo(0f, tween(260))
    }
    val sun by animateFloatAsState(light ?: 0f, spring(stiffness = 900f), label = "sun")
    Canvas(Modifier.fillMaxSize()) {
        val r = 32.dp.toPx()
        val ink = Ink.Mark.copy(alpha = fade.value)
        drawCircle(ink, r * wide.value, at, style = Stroke(2.dp.toPx()))
        if (light == null) return@Canvas
        // 해가 화면 밖으로 나가면 반대쪽에 그린다
        val out = r + 24.dp.toPx()
        val turn = Math.toRadians(rot.toDouble())
        val edge = Offset(at.x + (cos(turn) * (out + r / 2f)).toFloat(), at.y + (sin(turn) * (out + r / 2f)).toFloat())
        val side = if (edge.x in 0f..size.width && edge.y in 0f..size.height) 1f else -1f
        rotate(rot, at) {
            val x = at.x + side * out
            val reach = 56.dp.toPx()
            val y = at.y - sun * reach
            val gap = 16.dp.toPx()
            val line = 2.dp.toPx()
            val gold = Ink.Primary.copy(alpha = fade.value)
            if (held) {
                if (y - gap > at.y - reach) drawLine(gold, Offset(x, at.y - reach), Offset(x, y - gap), line, StrokeCap.Round)
                if (y + gap < at.y + reach) drawLine(gold, Offset(x, y + gap), Offset(x, at.y + reach), line, StrokeCap.Round)
            }
            drawCircle(gold, 5.dp.toPx(), Offset(x, y))
            for (i in 0 until 8) rotate(i * 45f, Offset(x, y)) {
                drawLine(gold, Offset(x, y - 8.dp.toPx()), Offset(x, y - 11.dp.toPx()), line, StrokeCap.Round)
            }
        }
    }
}

/** 초점 동그라미가 떠 있는 시간. 그동안 위아래로 끌면 밝기가 바뀐다 */
const val FOCUS_MS = 2600L
