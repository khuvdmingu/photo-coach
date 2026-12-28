package com.personal.photocoach.ui

import android.graphics.Bitmap
import android.net.Uri
import android.util.Size as PxSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.LookGroup
import com.personal.photocoach.device.zoomLabel
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.round
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 화면 모양 '필름 카메라'에서만 쓰는 부품들 (12-22).
 * 늘 보이는 배율 눈금자, 색감마다 다른 카메라 그림, 찍으면 나타나는 인화지.
 * 카메라 그림은 색감의 대표 색 셋으로 코드가 그린다. 진짜 카메라의 이름, 상표, 생김새를 본뜨지 않는다.
 */

/** 배율 눈금자. 눈금을 잡아끌듯 왼쪽으로 밀면 가까워지고, 큰 눈금 근처를 누르면 그 배율로 간다 */
@Composable
fun ZoomRuler(
    zoom: Float,
    range: ClosedFloatingPointRange<Float>,
    stops: List<Float>,
    rot: Float,
    modifier: Modifier = Modifier,
    /** 끌다가 큰 눈금을 지날 때 */
    onStep: () -> Unit = {},
    onZoom: (Float) -> Unit,
) {
    val step by rememberUpdatedState(onStep)
    val zoomNow by rememberUpdatedState(zoom)
    val rangeNow by rememberUpdatedState(range)
    val stopsNow by rememberUpdatedState(stops)
    val set by rememberUpdatedState(onZoom)
    val drag = remember { FloatArray(1) }
    Column(
        modifier.fillMaxWidth().height(56.dp)
            .semantics {
                contentDescription = "배율"
                stateDescription = zoomLabel(round(zoom * 10f) / 10f)
                val lo = ln(range.start)
                val hi = ln(range.endInclusive)
                if (hi > lo) {
                    progressBarRangeInfo = ProgressBarRangeInfo(((ln(zoom) - lo) / (hi - lo)).coerceIn(0f, 1f), 0f..1f)
                    setProgress { set(exp(lo + it.coerceIn(0f, 1f) * (hi - lo))); true }
                }
            }
            .pointerInput(Unit) {
                val unit = 96.dp.toPx()
                detectTapGestures { o ->
                    val z = zoomNow * exp((o.x - size.width / 2f) / unit)
                    stopsNow.minByOrNull { abs(ln(it) - ln(z)) }?.let { set(it) }
                }
            }
            .pointerInput(Unit) {
                val unit = 96.dp.toPx()
                detectHorizontalDragGestures(onDragStart = { drag[0] = zoomNow }) { change, dx ->
                    change.consume()
                    val r = rangeNow
                    val before = drag[0]
                    drag[0] = (before * exp(-dx / unit)).coerceIn(r.start, r.endInclusive)
                    if (crossedStop(before, drag[0], stopsNow)) step()
                    set(drag[0])
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Txt(
            zoomLabel(round(zoom * 10f) / 10f),
            Type.Label.copy(fontSize = 14.sp),
            Modifier.upright(rot),
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Canvas(Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 48.dp)) {
            val unit = 96.dp.toPx()
            val cx = size.width / 2f
            // 0.1배 눈금은 가까운 배율에서만, 멀어질수록 성기게
            var i = kotlin.math.ceil(range.start * 10f).toInt()
            val last = (range.endInclusive * 10f).toInt()
            while (i <= last) {
                val z = i / 10f
                val x = cx + (ln(z) - ln(zoom)) * unit
                if (x in 0f..size.width) {
                    val major = stops.any { abs(it - z) < 0.05f }
                    val h = if (major) size.height * 0.7f else size.height * 0.4f
                    val fade = 1f - abs(x - cx) / cx * 0.7f
                    drawLine(
                        Ink.Text.copy(alpha = (if (major) 0.95f else 0.5f) * fade),
                        Offset(x, (size.height - h) / 2f), Offset(x, (size.height + h) / 2f), 1.5.dp.toPx(),
                    )
                }
                i += if (i < 20) 1 else if (i < 100) 5 else 50
            }
            drawLine(Ink.Warn, Offset(cx, 0f), Offset(cx, size.height), 2.dp.toPx())
        }
    }
}

private enum class Body { BOX, SLR, RANGE, COMPACT, CINE }

private fun bodyOf(l: Look): Body = when {
    l.group == LookGroup.FILM -> Body.CINE
    l.year < 1905 -> Body.BOX
    else -> listOf(Body.SLR, Body.RANGE, Body.COMPACT)[abs(l.id.hashCode()) % 3]
}

/** 색감 하나를 카메라 한 대로 보여 주는 그림. 몸체, 윗판, 렌즈 색이 그 색감의 대표 색 */
@Composable
fun CameraGlyph(look: Look, modifier: Modifier = Modifier) {
    val c = look.swatch.map { Color(it) }
    val dark = c.getOrElse(0) { Ink.Line }
    val main = c.getOrElse(1) { Ink.TextSoft }
    val light = c.getOrElse(2) { Ink.Primary }
    val body = remember(look.id) { bodyOf(look) }
    Canvas(modifier) {
        // 가로 40, 세로 32 칸에 맞춰 그리고 칸 크기에 맞게 늘린다
        val k = minOf(size.width / 40f, size.height / 32f)
        val ox = (size.width - 40f * k) / 2f
        val oy = (size.height - 32f * k) / 2f
        fun at(x: Float, y: Float) = Offset(ox + x * k, oy + y * k)
        fun box(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) =
            drawRoundRect(color, at(x, y), Size(w * k, h * k), CornerRadius(r * k))
        fun lens(x: Float, y: Float, r: Float) {
            drawCircle(Ink.Text, r * k, at(x, y))
            drawCircle(Ink.Bg, (r - 1.2f) * k, at(x, y))
            drawCircle(dark, (r - 3f).coerceAtLeast(1.5f) * k, at(x, y), style = Stroke(1f * k))
            drawCircle(Ink.Text.copy(alpha = 0.7f), r * 0.16f * k, at(x - r * 0.28f, y - r * 0.3f))
        }
        when (body) {
            Body.BOX -> {
                box(main, 7f, 5f, 26f, 24f, 2f)
                box(dark, 7f, 5f, 26f, 4f, 2f)
                box(light, 17f, 1f, 6f, 5f, 1.5f)
                lens(20f, 18f, 7.5f)
            }
            Body.SLR -> {
                box(light, 13f, 3f, 14f, 9f, 3f)
                box(light, 3f, 8f, 34f, 9f, 3f)
                box(main, 3f, 13f, 34f, 15f, 3f)
                box(dark, 6f, 5.5f, 5f, 3f, 1f)
                lens(20f, 19f, 8.5f)
            }
            Body.RANGE -> {
                box(light, 3f, 6f, 34f, 10f, 3f)
                box(main, 3f, 12f, 34f, 16f, 3f)
                box(Ink.Bg, 6f, 8f, 5f, 3f, 0.8f)
                box(Ink.Bg, 28f, 8f, 6f, 3f, 0.8f)
                box(dark, 14f, 4f, 5f, 3f, 1f)
                lens(20f, 20f, 7f)
            }
            Body.COMPACT -> {
                box(main, 4f, 6f, 32f, 21f, 5f)
                box(light, 24f, 8.5f, 9f, 4.5f, 1f)
                box(dark, 4f, 22f, 32f, 2.5f, 0f)
                drawCircle(Ink.Danger, 1.2f * k, at(8.5f, 10.5f))
                lens(17f, 17f, 6.5f)
            }
            Body.CINE -> {
                for (x in listOf(12f, 24f)) {
                    drawCircle(light, 6f * k, at(x, 7f))
                    drawCircle(dark, 2f * k, at(x, 7f))
                }
                box(main, 5f, 12f, 24f, 16f, 2.5f)
                box(dark, 29f, 16f, 7f, 8f, 1.5f)
                lens(17f, 20f, 5.5f)
            }
        }
    }
}

/** 카메라 진열장 한 칸 */
@Composable
fun CameraCell(look: Look, selected: Boolean, modifier: Modifier = Modifier, onPick: () -> Unit) {
    Column(
        modifier.semantics {
            contentDescription = look.title + (if (selected) ", 고름" else "")
        }.press(onPick).clip(SquircleShape(Radii.Item, Radii.SMOOTHING))
            .background(if (selected) Ink.Secondary else Color.Transparent)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Stamp(look, Modifier.size(width = 76.dp, height = 60.dp))
        Spacer(Modifier.height(4.dp))
        Txt(
            look.shortTitle,
            Type.Meta.copy(fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center),
            color = if (selected) Ink.Primary else Ink.Text,
            maxLines = 2,
        )
    }
}

/** 방금 찍은 사진 */
class Print(val uri: Uri, val title: String)

/**
 * 찍으면 미리보기 자리에 사진이 인화되듯 서서히 나타났다가 저절로 사라진다.
 * 셔터는 가리지 않아서 바로 또 찍을 수 있다. 누르면 바로 닫힌다.
 */
@Composable
fun PrintCard(print: Print, quarter: Int, modifier: Modifier = Modifier, onOpen: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val close by rememberUpdatedState(onClose)
    val image by produceState<ImageBitmap?>(null, print.uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val b: Bitmap = context.contentResolver.loadThumbnail(print.uri, PxSize(1080, 1080), null)
                b.asImageBitmap()
            }.getOrNull()
        }
        // 사진을 못 읽으면 빈 화면으로 카메라를 가리지 않는다
        if (value == null) close()
    }
    val dev = remember(print.uri) { Animatable(0f) }
    // 화면 읽기를 쓰면 '사진 보기'에 닿을 때까지 기다린다
    val patience = LocalAccessibilityManager.current
    LaunchedEffect(image) {
        if (image == null) return@LaunchedEffect
        dev.animateTo(1f, tween(900))
        delay(patience?.calculateRecommendedTimeoutMillis(1600L, containsText = true, containsControls = true) ?: 1600L)
        close()
    }
    val img = image ?: return
    Box(
        modifier.fillMaxSize().background(Ink.Bg)
            .pointerInput(Unit) { detectTapGestures { close() } }
            .semantics { paneTitle = "방금 찍은 사진"; isTraversalGroup = true },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxSize().rotateLayout(quarter).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                img,
                contentDescription = "방금 찍은 사진",
                contentScale = ContentScale.Fit,
                modifier = Modifier.weight(1f).fillMaxWidth()
                    // 값은 그릴 때만 읽는다. 인화되는 동안 카드를 프레임마다 다시 짜지 않는다
                    .graphicsLayer {
                        alpha = 0.15f + 0.85f * dev.value
                        val r = (1f - dev.value) * 20.dp.toPx()
                        renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
                        clip = true
                    },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt(print.title, Type.Label.copy(fontSize = 14.sp), Modifier.weight(1f), color = Ink.Warn, maxLines = 1)
                LinkButton("사진 보기", onClick = onOpen)
            }
        }
    }
}
