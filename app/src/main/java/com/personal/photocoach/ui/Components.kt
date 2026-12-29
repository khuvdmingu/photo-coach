package com.personal.photocoach.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentWithReceiverOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 값이 걸리는 자리(막대의 끝과 가운데)나 켜고 끌 때 손끝에 톡. 진동을 꺼 두었으면 아무것도 하지 않는다. 카메라 화면이 채운다 */
val LocalTap = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * 눌렀다 떼면 살짝 눌렸다 튕기는 공통 누름 효과 (Duo, Scribe 와 같은 느낌).
 * 크기에 맞춰 줄인다. 같은 비율로 줄이면 작은 버튼은 눌린 줄 모르고 넓은 줄은 크게 출렁인다.
 */
@Composable
fun Modifier.press(onClick: () -> Unit): Modifier = press(onClick, null)

/** [held] 는 손가락이 닿고(true) 떨어지는(false) 때를 알린다 */
@Composable
fun Modifier.press(onClick: () -> Unit, held: ((Boolean) -> Unit)?): Modifier {
    val hold by rememberUpdatedState(held)
    // 0 그대로, 1 다 눌림
    val down = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val click by rememberUpdatedState(onClick)
    return this
        .semantics(mergeDescendants = true) {
            role = Role.Button
            this.onClick { click(); true }
        }
        .graphicsLayer {
            val k = 1f - down.value * pressDepth(size.maxDimension, 4.dp.toPx())
            scaleX = k
            scaleY = k
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    hold?.invoke(true)
                    val going = scope.launch { down.animateTo(1f, tween(80)) }
                    tryAwaitRelease()
                    hold?.invoke(false)
                    scope.launch {
                        // 톡 치고 바로 떼도 눌린 것이 보이게, 다 눌린 다음에 돌아온다
                        going.join()
                        down.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 500f))
                    }
                },
                onTap = { click() },
            )
        }
}

/** 누를 때 줄어드는 비율. 어느 크기든 [depth] 만큼 줄어 보이되 2~8% 안에서 */
fun pressDepth(longSide: Float, depth: Float): Float = if (longSide <= 0f) 0f else (depth / longSide).coerceIn(0.02f, 0.08f)

/**
 * 줄이 바뀔 때 마지막 줄에 "보세요." 처럼 짧은 낱말 하나만 남지 않게, 문단의 끝 두 낱말을 붙여 둔다.
 * 한 줄에 드는 글은 그대로 보인다
 */
fun keepLastWords(text: String): String = text.split('\n').joinToString("\n") { line ->
    val at = line.lastIndexOf(' ')
    if (line.length < 16 || at <= 0 || line.length - at - 1 > 5) return@joinToString line
    // 앞 낱말까지 길면 붙인 덩어리가 커져 오른쪽이 휑하게 빈다
    var before = line.lastIndexOf(' ', at - 1)
    if (at - before - 1 > 8) return@joinToString line
    // "가 봐요." 처럼 붙여도 짧으면 하나 더 붙인다
    if (line.length - before - 1 < 6 && before > 0) before = line.lastIndexOf(' ', before - 1)
    line.substring(0, before + 1) + line.substring(before + 1).replace(' ', '\u00A0')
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
    // 글씨를 아주 크게 쓰면 붙인 두 낱말이 줄보다 길어져 낱말 가운데에서 끊긴다
    val big = LocalDensity.current.fontScale > 1.3f
    BasicText(
        text = if (maxLines == 1 || big) text else remember(text) { keepLastWords(text) },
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
    enabled: Boolean = true,
    /** 하던 일이 끝나기를 기다리는 중. 이름 앞에 도는 표시가 나온다 */
    busy: Boolean = false,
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
    val shade by animateFloatAsState(if (!enabled && !busy) 0.4f else 1f, tween(160), label = "pill")
    Row(
        modifier
            .then(if (enabled) Modifier else Modifier.semantics { disabled() })
            .graphicsLayer { alpha = shade }
            .press { if (enabled && !busy) onClick() }
            .height(height)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, Ink.Mark.copy(alpha = if (tone == Tone.GHOST) 0f else 0.05f), CircleShape)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        // 도는 표시가 끼어들 때 이름이 툭 밀리지 않고 비켜난다
        AnimatedVisibility(busy, enter = fadeIn(tween(160)) + expandHorizontally(tween(160)), exit = fadeOut(tween(100)) + shrinkHorizontally(tween(160))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spinner(fg)
                HGap(8.dp)
            }
        }
        Txt(label, Type.Label, color = fg, maxLines = 1)
    }
}

/** 버튼 안의 도는 표시 */
@Composable
private fun Spinner(color: Color) {
    val turn by rememberInfiniteTransition(label = "busy").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "busy")
    Canvas(Modifier.size(16.dp)) {
        val w = 2.dp.toPx()
        drawArc(color, turn, 270f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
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
        Txt(label, Type.Label, color = color, maxLines = 1)
    }
}

/** 고르기 칩 (장면, 배율, 색 프리셋) */
@Composable
fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, /** 이미 해낸 것이면 화면 읽기가 읽을 말. 귀퉁이에 체크도 붙는다 */ done: String? = null, onClick: () -> Unit) {
    // 색이 툭 바뀌지 않고 옮겨 간다. 누른 것이 늦게 보이지 않을 만큼 짧게
    val picked by animateFloatAsState(if (selected) 1f else 0f, tween(140), label = "chip")
    val fill = lerp(Ink.Muted, Ink.Primary, picked)
    // 글자색까지 서서히 바꾸면 중간에 바탕과 같은 색이 되어 글자가 사라진다. 반을 넘을 때 한 번에 바꾼다
    val ink = if (picked > 0.5f) Ink.OnPrimary else Ink.Text
    // 보이는 칩은 36dp 쯤이지만 누르는 자리는 44dp 다
    Box(modifier.semantics {
        this.selected = selected
        if (done != null) stateDescription = done
    }.press(onClick).heightIn(min = 44.dp).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, if (selected) Color.Transparent else Ink.GlassLine, CircleShape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, Type.Label, color = ink, maxLines = 1)
    }
    if (done != null) Box(Modifier.align(Alignment.TopEnd).size(16.dp).clip(CircleShape).background(Ink.Good), contentAlignment = Alignment.Center) {
        Icon(Ic.Check, tint = Ink.Bg, size = 12.dp)
    }
    }
}

/** 한 줄 글 칸. [icon] 이 있으면 찾기 칸처럼 지우기 버튼도 나온다 */
@Composable
fun TextBox(value: String, onChange: (String) -> Unit, name: String, hint: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val focus = LocalFocusManager.current
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().semantics { contentDescription = name },
        textStyle = Type.Body,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = if (icon == null) ImeAction.Done else ImeAction.Search),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        cursorBrush = SolidColor(Ink.Primary),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SquircleShape(Radii.Item, Radii.SMOOTHING)).background(Ink.Muted).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(icon, tint = Ink.TextSoft, size = 20.dp)
                    HGap(8.dp)
                }
                Box(Modifier.weight(1f).padding(end = 12.dp)) {
                    if (value.isEmpty()) Txt(hint, Type.Body, color = Ink.TextFaint, maxLines = 1)
                    inner()
                }
                if (icon != null && value.isNotEmpty()) Box(
                    Modifier.semantics { contentDescription = "지우기" }.press { onChange("") }.size(44.dp), contentAlignment = Alignment.Center,
                ) { Icon(Ic.Close, tint = Ink.TextSoft, size = 20.dp) }
            }
        },
    )
}

/** 용어의 이름. (i) 가 한 화면에 둘 있어도 화면 읽기가 어느 용어인지 말하게 한다. 카메라 화면이 채운다 */
val LocalTermName = staticCompositionLocalOf<(String) -> String?> { { null } }

/** 용어 옆 (i). 누르면 [termId] 의 용어 카드가 열린다 */
@Composable
fun InfoDot(termId: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val name = LocalTermName.current(termId)
    Box(
        modifier
            .press(onClick)
            .semantics { contentDescription = if (name == null) "용어 설명 열기" else "$name 설명 열기" }
            .padding(12.dp)
            .size(24.dp)
            .clip(CircleShape)
            .border(1.5.dp, Ink.TextSoft, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Txt("i", Type.Meta.copy(fontSize = 12.sp, lineHeight = 12.sp), color = Ink.Text)
    }
}

/** 글머리 점. 글씨를 키워도 [style] 의 첫 줄 가운데에 온다 */
@Composable
fun Dot(style: TextStyle = Type.Soft) {
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    Box(Modifier.padding(top = ((line - 6.dp) / 2).coerceAtLeast(0.dp)).size(6.dp).clip(CircleShape).background(Ink.TextSoft))
}

/** 얇은 나눔 줄 */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
}

/** 시트를 아래로 끌어 닫기. 안의 글이 맨 위까지 올라간 뒤에도 더 끌면 시트가 따라 내려온다 */
private class SheetPull(private val scope: CoroutineScope, private val flick: Float, private val dismiss: () -> Unit) : NestedScrollConnection {
    var y by mutableFloatStateOf(0f)
    var height = 0
    private var settling: Job? = null

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // 내려온 시트를 다시 밀어 올리는 동안에는 글보다 시트가 먼저 움직인다
        if (y <= 0f || available.y >= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
        settling?.cancel()
        val used = maxOf(available.y, -y)
        y += used
        return Offset(0f, used)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
        settling?.cancel()
        y += available.y
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (y <= 0f) return Velocity.Zero
        if (pullCloses(y, height, available.y, flick)) dismiss()
        else settling = scope.launch { animate(y, 0f, animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f)) { v, _ -> y = v } }
        return available
    }
}

/** 끌어내린 시트를 놓았을 때 닫을지: 4분의 1 넘게 내렸거나 아래로 빠르게 튕겼을 때. 위로 튕기면 닫지 않는다 */
fun pullCloses(y: Float, height: Int, speed: Float, flick: Float): Boolean =
    if (speed < -flick) false else speed > flick || height > 0 && y > height * 0.25f

/**
 * 아래에서 올라오는 유리 시트. 바깥을 누르거나, 아래로 끌어내리거나, 뒤로 가기를 하면 [onDismiss].
 * 화면 맨 위 Box 안에서 부른다. [haze] 가 있으면 뒤(카메라 화면)를 흐리게 비춘다.
 * [side] 가 1 이면 오른쪽, -1 이면 왼쪽에서 나오는 옆 시트 (폰을 가로로 들었을 때). 옆 시트는 안이 넘치면 굴린다.
 */
@Composable
fun BoxScope.Sheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    /** 화면 읽기가 시트가 열렸을 때 읽는 이름 */
    name: String,
    haze: HazeState? = null,
    side: Int = 0,
    /** 시트를 연 채로 다른 것을 보일 때 바꾼다. 바뀌면 맨 위부터 보인다 */
    page: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    BackHandler(enabled = visible) { dismiss() }
    // 연 채로 폰을 눕히면 시트가 옆으로 옮겨 간다. 맞추던 값과 움직임이 처음으로 돌아가지 않게 안의 것을 그대로 들고 옮긴다
    val body by rememberUpdatedState(content)
    val inside = remember { movableContentWithReceiverOf<ColumnScope> { body() } }
    val scope = rememberCoroutineScope()
    val flick = with(LocalDensity.current) { 700.dp.toPx() }
    val pull = remember { SheetPull(scope, flick) { dismiss() } }
    LaunchedEffect(visible) { if (visible) pull.y = 0f }
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier
                .fillMaxSize()
                // 끌어내린 만큼 뒤 화면이 밝아진다
                .drawBehind { drawRect(Ink.Stage, alpha = 0.35f * (1f - (pull.y / maxOf(pull.height, 1)).coerceIn(0f, 1f))) }
                .pointerInput(Unit) { detectTapGestures(onTap = { dismiss() }) }
                // 화면 읽기: 바깥을 눌러 닫을 수 있고, 화면을 다 덮는 이 칸이 뒤의 셔터와 모드를 읽기 순서에서 가린다
                .semantics {
                    contentDescription = "시트 닫기"
                    traversalIndex = 1f
                    onClick { dismiss(); true }
                },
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
        val scroll = key(page) { rememberScrollState() }
        val pane = Modifier.semantics {
            paneTitle = name
            isTraversalGroup = true
        }
        val shape = remember(side) { SquircleShape(if (side == 0) Radii.Sheet else Radii.Card, Radii.SMOOTHING) }
        if (side == 0) {
            DisposableEffect(Unit) { onDispose { pull.y = 0f } }
            Column(
                pane
                    .fillMaxWidth()
                    .offset { IntOffset(0, pull.y.roundToInt()) }
                    .onSizeChanged { pull.height = it.height }
                    .nestedScroll(pull)
                    .statusBarsPadding()
                    .glass(haze, shape, solid = haze == null)
                    // 시트 안 빈 곳을 눌러도 닫히지 않게 누름을 삼킨다
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .navigationBarsPadding()
                    // 글을 쓰는 시트(2초 영상 제목)가 자판에 가리지 않게
                    .imePadding()
                    // 사진을 다 읽거나 답이 나와 길이가 달라질 때 한 번에 튀지 않는다
                    .animateContentSize(spring(stiffness = 700f))
                    .verticalScroll(scroll)
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            ) {
                // 끌어내릴 수 있다는 표시
                Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(Ink.TextFaint.copy(alpha = 0.5f)))
                }
                inside()
            }
        } else {
            Column(
                pane
                    .padding(8.dp)
                    .fillMaxHeight()
                    .fillMaxWidth(0.55f)
                    // 0.55 로 정한 넓이를 풀어 줘야 420dp 상한이 듣는다 (S25 Ultra 가로에서 460dp 넘게 덮던 것)
                    .wrapContentWidth(if (side > 0) Alignment.End else Alignment.Start)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .glass(haze, shape, solid = haze == null)
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .verticalScroll(scroll)
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
            ) { inside() }
        }
    }
}

/** 빈 곳의 누름을 삼킨다. 안내 카드의 글을 눌렀을 때 뒤에 있는 카메라가 초점을 잡지 않게 */
fun Modifier.holdTaps(): Modifier = pointerInput(Unit) { detectTapGestures {} }

/** 저장 버튼 위에 적는, 저장하지 못했다는 말. 화면 읽기도 바로 읽어 준다 */
@Composable
fun Unsaved(why: String?) {
    if (why == null) return
    Txt(why, Type.Soft, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Danger)
    VGap(8.dp)
}

/** 시트를 닫는 동그란 버튼. 어느 시트든 왼쪽 위 같은 자리에 있다 */
@Composable
fun CloseButton(onClick: () -> Unit) {
    Box(
        Modifier.semantics { contentDescription = "닫기" }.press(onClick).size(44.dp).clip(CircleShape).background(Ink.Muted),
        contentAlignment = Alignment.Center,
    ) { Icon(Ic.Close, tint = Ink.TextIdle, size = 20.dp) }
}

/** 시트 맨 위 줄: 왼쪽에 닫기, 그다음 제목, 오른쪽 끝에 이 시트에서 할 일([actions]) */
@Composable
fun SheetHead(title: String, onClose: () -> Unit, style: TextStyle = Type.Title, actions: @Composable RowScope.() -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CloseButton(onClose)
        HGap(12.dp)
        Txt(title, style, Modifier.weight(1f))
        actions()
    }
}

/** 앞 화면으로 돌아가는 버튼. 화살표와 어디로 가는지를 같이 보인다 */
@Composable
fun BackButton(label: String, onBack: () -> Unit) {
    Row(
        Modifier.press(onBack).heightIn(min = 44.dp).clip(CircleShape).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.ArrowBack, tint = Ink.OnSecondary, size = 20.dp)
        HGap(4.dp)
        Txt(label, Type.Label, color = Ink.OnSecondary)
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

/**
 * 새 화면이 열릴 때 옆에서 살짝 미끄러져 온다. 들어갈 때는 오른쪽에서, 돌아올 때([back])는 왼쪽에서.
 * 앞 화면과 겹치지 않아 카메라를 두 번 켜지 않는다
 */
@Composable
fun Arrive(back: Boolean = false, content: @Composable () -> Unit) {
    val come = remember { Animatable(0f) }
    LaunchedEffect(Unit) { Lively.ask(); come.animateTo(1f, spring(dampingRatio = 1f, stiffness = 380f)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = come.value
            translationX = (if (back) -32 else 32).dp.toPx() * (1f - come.value)
        },
    ) { content() }
}

/** 조금 흐리게 (못 쓰는 단추, 아직 안 본 용어) */
fun Modifier.dim(on: Boolean): Modifier = if (on) this.alpha(0.4f) else this

/** 가로 간격 */
@Composable
fun HGap(w: Dp) = Spacer(Modifier.width(w))

/** 세로 간격 */
@Composable
fun VGap(h: Dp) = Spacer(Modifier.height(h))
