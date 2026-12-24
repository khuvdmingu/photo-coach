package com.personal.photocoach.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/** 눌렀다 떼면 살짝 눌렸다 튕기는 공통 누름 효과 (Duo, Scribe 와 같은 느낌) */
@Composable
fun Modifier.press(onClick: () -> Unit): Modifier {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val click by rememberUpdatedState(onClick)
    return this
        .semantics(mergeDescendants = true) {
            role = Role.Button
            this.onClick { click(); true }
        }
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    scope.launch { scale.animateTo(0.96f, spring(stiffness = 900f)) }
                    tryAwaitRelease()
                    scope.launch { scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f)) }
                },
                onTap = { click() },
            )
        }
}

/** 글자. 넘치면 말줄임 */
@Composable
fun Txt(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = (if (color == Color.Unspecified) style else style.copy(color = color)).merge(KoreanWrap),
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
    )
}

enum class Tone { PRIMARY, SECONDARY, GHOST }

/** 큰 알약 단추. 뜻 모를 아이콘 대신 글자로 쓴다 */
@Composable
fun PillButton(
    label: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.SECONDARY,
    height: Dp = 56.dp,
    onClick: () -> Unit,
) {
    val bg = when (tone) {
        Tone.PRIMARY -> Ink.Primary
        Tone.SECONDARY -> Ink.Secondary
        Tone.GHOST -> Color.Transparent
    }
    val fg = when (tone) {
        Tone.PRIMARY -> Ink.OnPrimary
        Tone.SECONDARY -> Ink.OnSecondary
        Tone.GHOST -> Ink.TextSoft
    }
    Row(
        modifier
            .press(onClick)
            .height(height)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, Color.White.copy(alpha = if (tone == Tone.GHOST) 0f else 0.05f), CircleShape)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Txt(label, Type.Label, color = fg, maxLines = 1)
    }
}

/** 작은 글자 단추 (누르는 높이 48dp) */
@Composable
fun LinkButton(label: String, color: Color = Ink.OnSecondary, onClick: () -> Unit) {
    Box(
        Modifier
            .press(onClick)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Txt(label, Type.Label.copy(fontSize = 14.sp), color = color, maxLines = 1)
    }
}

/** 고르기 칩 (장면, 배율, 색 프리셋) */
@Composable
fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .press(onClick)
            .clip(CircleShape)
            .semantics { this.selected = selected }
            .background(if (selected) Ink.Primary else Ink.Muted)
            .border(1.dp, if (selected) Color.Transparent else Ink.GlassLine, CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, Type.Label.copy(fontSize = 14.sp), color = if (selected) Ink.OnPrimary else Ink.Text, maxLines = 1)
    }
}

/** 용어 옆 (i). 누르면 그 용어 카드가 열린다 */
@Composable
fun InfoDot(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .press(onClick)
            .semantics { contentDescription = "용어 설명 열기" }
            .padding(12.dp)
            .size(24.dp)
            .clip(CircleShape)
            .border(1.5.dp, Ink.TextSoft, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Txt("i", Type.Meta.copy(fontSize = 12.sp, lineHeight = 12.sp), color = Ink.Text)
    }
}

/** 얇은 나눔 줄 */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
}

/**
 * 아래에서 올라오는 유리 시트. 바깥을 누르거나 뒤로 가기를 하면 [onDismiss].
 * 화면 맨 위 Box 안에서 부른다. [haze] 가 있으면 뒤(카메라 화면)를 흐리게 비춘다.
 * [side] 가 1 이면 오른쪽, -1 이면 왼쪽에서 나오는 옆 시트 (폰을 가로로 들었을 때). 옆 시트는 안이 넘치면 굴린다.
 */
@Composable
fun BoxScope.Sheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    haze: HazeState? = null,
    side: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    BackHandler(enabled = visible) { dismiss() }
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .pointerInput(Unit) { detectTapGestures(onTap = { dismiss() }) },
        )
    }
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(
            when {
                side > 0 -> Alignment.CenterEnd
                side < 0 -> Alignment.CenterStart
                else -> Alignment.BottomCenter
            },
        ),
        enter = if (side == 0) slideInVertically(initialOffsetY = { it }) else slideInHorizontally(initialOffsetX = { if (side > 0) it else -it }),
        exit = if (side == 0) slideOutVertically(targetOffsetY = { it }) else slideOutHorizontally(targetOffsetX = { if (side > 0) it else -it }),
    ) {
        val shape = remember(side) { SquircleShape(if (side == 0) Radii.Sheet else Radii.Card, Radii.SMOOTHING) }
        if (side == 0) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .glass(haze, shape, solid = haze == null)
                    // 시트 안 빈 곳을 눌러도 닫히지 않게 누름을 삼킨다
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .navigationBarsPadding()
                    // 글을 쓰는 시트(2초 영상 제목)가 자판에 가리지 않게
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp),
                content = content,
            )
        } else {
            Column(
                Modifier
                    .padding(8.dp)
                    .fillMaxHeight()
                    .fillMaxWidth(0.55f)
                    // 0.55 로 정한 넓이를 풀어 줘야 420dp 상한이 듣는다 (S25 Ultra 가로에서 460dp 넘게 덮던 것)
                    .wrapContentWidth(if (side > 0) Alignment.End else Alignment.Start)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .glass(haze, shape, solid = haze == null)
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
                content = content,
            )
        }
    }
}

/** 시트가 내려가는 동안에도 내용이 남아 있게, 비워지기 전 마지막 값을 돌려준다 */
@Composable
fun <T : Any> keepLast(now: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (now != null) last[0] = now
    @Suppress("UNCHECKED_CAST")
    return now ?: last[0] as T?
}

/** [on] 인 동안 화면이 저절로 꺼지지 않게 한다 (긴 타이머, 영상 만들기) */
@Composable
fun KeepAwake(on: Boolean) {
    if (!on) return
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** 조금 흐리게 (못 쓰는 단추, 아직 안 본 용어) */
fun Modifier.dim(on: Boolean): Modifier = if (on) this.alpha(0.4f) else this

/** 가로 간격 */
@Composable
fun HGap(w: Dp) = Spacer(Modifier.width(w))

/** 세로 간격 */
@Composable
fun VGap(h: Dp) = Spacer(Modifier.height(h))
