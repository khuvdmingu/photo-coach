package com.personal.photocoach.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 가장 크게 키우는 배수. 이보다 크면 점만 보인다 */
private const val MOST = 8f

/** 키운 사진을 한쪽으로 끌 수 있는 끝. 사진이 화면보다 작은 쪽으로는 움직이지 않는다 */
internal fun panEnd(photo: Float, box: Float, scale: Float): Float = ((photo * scale - box) / 2f).coerceAtLeast(0f)

/**
 * 찍은 사진을 화면 가득 크게 보며 또렷한지 확인한다.
 * 두 손가락으로 벌리거나 두 번 눌러 키우고, 키우지 않았을 때 위아래로 끌면 닫힌다.
 */
@Composable
fun PhotoZoom(uri: Uri?, quarter: Int, hint: String, onClose: () -> Unit) {
    val shown = keepLast(uri)
    BackHandler(uri != null, onClose)
    AnimatedVisibility(uri != null, enter = fadeIn(), exit = fadeOut()) {
        if (shown != null) Zoomed(shown, quarter, hint, onClose)
    }
}

@Composable
private fun Zoomed(uri: Uri, quarter: Int, hint: String, onClose: () -> Unit) {
    val image by rememberPhoto(uri, 3200)
    val close by rememberUpdatedState(onClose)
    val scope = rememberCoroutineScope()
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var off by remember(uri) { mutableStateOf(Offset.Zero) }
    var pull by remember(uri) { mutableFloatStateOf(0f) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val moving = remember { arrayOfNulls<Job>(1) }

    fun inside(o: Offset, s: Float): Offset {
        val b = image ?: return Offset.Zero
        val fit = min(box.width / b.width.toFloat(), box.height / b.height.toFloat())
        val x = panEnd(b.width * fit, box.width.toFloat(), s)
        val y = panEnd(b.height * fit, box.height.toFloat(), s)
        return Offset(o.x.coerceIn(-x, x), o.y.coerceIn(-y, y))
    }

    /** [at] 은 화면 가운데에서 잰 자리. 그 자리가 손가락 밑에 그대로 있게 키운다 */
    fun zoomTo(next: Float, at: Offset, drag: Offset = Offset.Zero) {
        val s = next.coerceIn(1f, MOST)
        off = inside((off - at) * (s / scale) + at + drag, s)
        scale = s
    }

    Box(
        Modifier.fillMaxSize().background(Ink.Bg)
            // 뒤에 있는 카메라와 시트가 눌리지 않게
            .pointerInput(Unit) { detectTapGestures { } }
            .semantics { paneTitle = "사진 크게 보기"; isTraversalGroup = true },
    ) {
        Box(Modifier.fillMaxSize().then(if (quarter % 2 != 0) Modifier.rotateLayout(quarter) else Modifier)) {
            Box(
                Modifier.fillMaxSize().onSizeChanged {
                    box = it
                    // 폰을 돌리면 밀 수 있는 끝도 달라진다
                    off = inside(off, scale)
                }
                    .pointerInput(uri) {
                        detectTapGestures(onDoubleTap = { p ->
                            val at = p - Offset(size.width / 2f, size.height / 2f)
                            val from = scale
                            val to = if (from > 1.05f) 1f else 3f
                            moving[0]?.cancel()
                            moving[0] = scope.launch { animate(from, to, animationSpec = spring(stiffness = 380f)) { v, _ -> zoomTo(v, at) } }
                        })
                    }
                    .pointerInput(uri) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            moving[0]?.cancel()
                            var pinched = false
                            do {
                                val e = awaitPointerEvent()
                                val fingers = e.changes.count { it.pressed }
                                if (fingers >= 2) {
                                    // 끌다가 벌리면 키우려는 것이다. 놓을 때 닫히지 않게 끈 만큼을 지운다
                                    pinched = true
                                    pull = 0f
                                }
                                val drag = e.calculatePan()
                                if (fingers >= 2 || scale > 1f) {
                                    val c = e.calculateCentroid()
                                    if (c != Offset.Unspecified) zoomTo(scale * e.calculateZoom(), c - Offset(size.width / 2f, size.height / 2f), drag)
                                } else if (!pinched) {
                                    pull += drag.y
                                }
                                if (pinched || scale > 1f || abs(pull) > viewConfiguration.touchSlop) e.changes.forEach { if (it.positionChanged()) it.consume() }
                            } while (e.changes.any { it.pressed })
                            if (abs(pull) > 96.dp.toPx()) close()
                            else if (pull != 0f) moving[0] = scope.launch { animate(pull, 0f) { v, _ -> pull = v } }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                image?.let {
                    Image(it, "크게 보는 사진", Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = off.x
                        translationY = off.y + pull
                        alpha = 1f - (abs(pull) / size.height.coerceAtLeast(1f)).coerceIn(0f, 0.6f)
                    }, contentScale = ContentScale.Fit)
                }
            }
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
                Box(Modifier.align(Alignment.TopStart)) { CloseButton(onClose) }
                androidx.compose.animation.AnimatedVisibility(scale <= 1.05f, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                    Txt(hint, Type.Label, Modifier.background(Ink.GlassSolid, CircleShape).padding(horizontal = 20.dp, vertical = 12.dp))
                }
            }
        }
    }
}
