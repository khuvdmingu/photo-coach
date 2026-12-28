package com.personal.photocoach.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * 버튼과 표시의 작은 움직임 (12-28). 눈에 띄려는 것이 아니라 무엇이 바뀌었는지 알리는 것만, 0.2초 안팎으로 둔다.
 * 값은 되도록 그리는 단계(graphicsLayer)에서만 읽는다. 120Hz 에서는 한 장을 8ms 안에 그려야 해서,
 * 움직이는 동안 화면을 다시 짜면 끊긴다.
 */

/** 손을 대지 않아도 움직임이 시작될 때 알린다. 안드로이드에서는 그동안 화면 주사율을 올린다 (MainActivity) */
object Lively {
    var onAsk: () -> Unit = {}
    fun ask() = onAsk()
}

/** 폰을 돌리면 [rot] 만큼 돌아 바로 선다. 도는 값은 그릴 때만 읽는다 */
@Composable
fun Modifier.upright(rot: Float): Modifier {
    val now = animateFloatAsState(rot, spring(dampingRatio = 0.8f, stiffness = 380f), label = "upright")
    return graphicsLayer { rotationZ = now.value }
}

/** 이 안에서 새로 생기는 아이콘 버튼은 톡 튀어나온다. 접혀 있던 버튼을 펼칠 때만 켠다 */
val LocalPop = compositionLocalOf { false }

/** [LocalPop] 이 켜진 채로 처음 나왔으면 작게 시작해 제 크기가 된다 */
@Composable
fun Modifier.popIn(): Modifier {
    val pop = LocalPop.current
    val come = remember { Animatable(if (pop) 0f else 1f) }
    LaunchedEffect(Unit) { if (come.value < 1f) come.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
    return graphicsLayer {
        alpha = come.value.coerceIn(0f, 1f)
        val k = 0.7f + 0.3f * come.value
        scaleX = k
        scaleY = k
    }
}

/** 같은 자리의 아이콘이나 짧은 글이 바뀔 때, 앞 것은 작아지며 사라지고 새 것이 커지며 나온다 */
@Composable
fun <T> Swap(value: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    AnimatedContent(
        value, modifier,
        transitionSpec = {
            (fadeIn(tween(140, delayMillis = 40)) + scaleIn(tween(160, delayMillis = 40), initialScale = 0.7f))
                .togetherWith(fadeOut(tween(80)) + scaleOut(tween(80), targetScale = 0.7f))
                .using(null)
        },
        contentAlignment = Alignment.Center,
        label = "swap",
    ) { content(it) }
}

/** 고른 것에 붙는 체크. 톡 튀어나오고, 풀면 바로 줄어든다. 자리는 늘 차지해 글이 밀리지 않는다 */
@Composable
fun Tick(on: Boolean, tint: Color, size: Dp = 20.dp) {
    val shown by animateFloatAsState(if (on) 1f else 0f, if (on) spring(dampingRatio = 0.5f, stiffness = 600f) else tween(90), label = "tick")
    Box(Modifier.size(size)) {
        if (shown > 0.01f) Icon(Ic.Check, Modifier.graphicsLayer {
            scaleX = shown
            scaleY = shown
            alpha = shown.coerceIn(0f, 1f)
        }, tint, size)
    }
}
