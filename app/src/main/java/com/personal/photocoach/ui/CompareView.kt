package com.personal.photocoach.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

/** 같은 회전과 같은 영역을 기준으로 셰이더 경계와 손가락을 맞춘다. */
@Composable
fun CompareDivider(quarter: Int, fraction: Float, change: (Float) -> Unit) {
    Canvas(Modifier.fillMaxSize().rotateLayout(quarter)
        .semantics {
            contentDescription = "왼쪽 원본, 오른쪽 색감"
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            setProgress { change(it.coerceIn(0f, 1f)); true }
        }
        .pointerInput(quarter) { detectTapGestures { change((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(quarter) {
            detectHorizontalDragGestures { p, _ ->
                p.consume()
                change((p.position.x / size.width).coerceIn(0f, 1f))
            }
        }) {
        if (fraction <= 0f || fraction >= 1f) return@Canvas
        val x = size.width * fraction
        val y = size.height / 2f
        drawLine(Ink.GuideShadow, Offset(x, 0f), Offset(x, size.height), 4.dp.toPx())
        drawLine(Ink.Text, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
        drawCircle(Ink.Text, 16.dp.toPx(), Offset(x, y))
        for (sign in listOf(-1f, 1f)) {
            val tip = Offset(x + sign * 9.dp.toPx(), y)
            for (dy in listOf(-1f, 1f)) {
                drawLine(Ink.Bg, tip, Offset(x + sign * 4.dp.toPx(), y + dy * 5.dp.toPx()), 2.dp.toPx())
            }
        }
    }
}

@Composable
fun CompareControls(name: String, fraction: Float, change: (Float) -> Unit, back: () -> Unit, done: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.align(Alignment.TopCenter).widthIn(max = 520.dp).fillMaxWidth()
            .background(Ink.GlassSolid, CircleShape).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            LinkButton("색감 목록", onClick = back)
            Txt(name, Type.Label, Modifier.weight(1f), maxLines = 1)
            LinkButton("완료", onClick = done)
        }
        Row(Modifier.align(Alignment.BottomCenter).background(Ink.GlassSolid, CircleShape).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Chip("원본", fraction >= 1f) { change(1f) }
            Chip("나란히", fraction > 0f && fraction < 1f) { change(0.5f) }
            Chip("색감", fraction <= 0f) { change(0f) }
        }
    }
}
