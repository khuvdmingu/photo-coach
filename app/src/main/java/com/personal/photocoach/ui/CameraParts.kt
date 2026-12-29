package com.personal.photocoach.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.data.LabelStyle
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Term
import com.personal.photocoach.data.Tip
import com.personal.photocoach.data.TipAction
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.voice.VoiceState
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlinx.coroutines.delay

/**
 * 90도 단위로 돌리면서 가로세로 자리도 바꿔 잡는다.
 * 폰을 가로로 들었을 때 안내 카드를 사람 눈 기준 아래쪽에 바로 세워 보이게 한다.
 * @param quarter 시계 방향 90도 몇 번
 */
fun Modifier.rotateLayout(quarter: Int): Modifier = layout { measurable, constraints ->
    val q = ((quarter % 4) + 4) % 4
    val swap = q % 2 == 1
    val c = if (swap) {
        Constraints(
            minWidth = constraints.minHeight,
            maxWidth = constraints.maxHeight,
            minHeight = constraints.minWidth,
            maxHeight = constraints.maxWidth,
        )
    } else {
        constraints
    }
    val p = measurable.measure(c)
    val w = if (swap) p.height else p.width
    val h = if (swap) p.width else p.height
    layout(w, h) {
        p.placeWithLayer((w - p.width) / 2, (h - p.height) / 2) { rotationZ = q * 90f }
    }
}

/** 둥근 불투명 아이콘 단추. [rot] 만큼 돌려 폰을 가로로 들어도 바로 서 보이게. 켜져 있으면 크림색 */
@Composable
fun IconBtn(
    icon: ImageVector?,
    rot: Float,
    description: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    text: String? = null,
    badge: String? = null,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    onClick: () -> Unit,
) {
    // 바탕은 서서히, 그림은 반을 넘을 때 한 번에. 둘 다 서서히 바꾸면 중간에 그림이 묻힌다
    val lit by animateFloatAsState(if (active) 1f else 0f, tween(140), label = "lit")
    val tint = if (lit > 0.5f) Ink.OnPrimary else Ink.Text
    Box(
        modifier
            .popIn()
            .semantics { contentDescription = description }
            .press(onClick)
            .size(size)
            .clip(CircleShape).background(lerp(over(), Ink.Primary, lit))
            .upright(rot),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Swap(icon) { Icon(it, tint = tint, size = 24.dp) }
        if (text != null) Swap(text) { Txt(it, Type.Label.copy(fontSize = 13.sp), color = tint, maxLines = 1) }
        if (badge != null) {
            Txt(
                badge,
                Type.Meta.copy(fontSize = 11.sp, lineHeight = 11.sp),
                color = tint,
                // 동그라미 끝에 잘리지 않게 안쪽에 두고, 그림과 겹치는 곳은 버튼 바탕으로 가린다
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 8.dp)
                    .clip(CircleShape).background(lerp(over(), Ink.Primary, lit)).padding(horizontal = 2.dp),
            )
        }
    }
}

/** ISO, 셔터, 밝기, 렌즈. 숫자를 누르면 그 용어 카드가 열린다. 삼성 처리 모드에서는 숫자가 안 올 수 있다 */
@Composable
fun Readouts(iso: Int?, exposureNs: Long?, ev: Float, lensName: String, modifier: Modifier = Modifier, onTerm: (String) -> Unit) {
    Row(
        modifier.padding(horizontal = 12.dp).clip(TrackShape).background(over())
            .horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReadoutItem("ISO", iso?.toString() ?: "-") { onTerm("iso") }
        ReadoutItem("셔터", exposureNs?.let { shutterLabel(it) } ?: "-") { onTerm("shutter") }
        ReadoutItem("밝기", signed(ev)) { onTerm("exposure") }
        Box(Modifier.semantics { contentDescription = "$lensName. 누르면 설명이 열려요" }.press { onTerm("lens") }.heightIn(min = 44.dp), contentAlignment = Alignment.Center) { Txt(lensName, Type.Meta, color = Ink.Text) }
    }
}

@Composable
private fun ReadoutItem(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.semantics { contentDescription = "$label $value. 누르면 설명이 열려요" }.press(onClick).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, Type.Meta, color = if (Ink.plain) Ink.Text else Ink.Text.copy(alpha = 0.85f))
        Spacer(Modifier.size(4.dp))
        Txt(value, Type.Readout)
    }
}

/** 바꿔 둔 밝기. 누르면 0 으로 돌아간다. 보이는 알약은 작아도 누르는 높이는 48dp */
@Composable
fun EvChip(ev: Float, modifier: Modifier = Modifier, onReset: () -> Unit) {
    Box(
        modifier.padding(horizontal = 12.dp).press(onReset).heightIn(min = 48.dp)
            .semantics { contentDescription = "밝기 " + signed(ev) + ". 누르면 0으로 돌아가요" },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.clip(TrackShape).background(over()).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("밝기", Type.Meta, color = if (Ink.plain) Ink.Text else Ink.Text.copy(alpha = 0.85f))
            Spacer(Modifier.size(4.dp))
            Txt(signed(ev), Type.Readout)
            Spacer(Modifier.size(8.dp))
            Icon(Ic.Close, tint = if (Ink.plain) Ink.Text else Ink.TextSoft, size = 16.dp)
        }
    }
}

/**
 * 밝기 그래프. 왼쪽이 어두운 곳, 오른쪽이 밝은 곳. 끝이 뭉개지면 끝 막대가 노래지고 옆에 글로도 알린다.
 * 색감을 입히기 전 카메라 화면을 잰 값이다.
 */
@Composable
fun Histogram(stats: FrameStats, onClick: () -> Unit) {
    val note = when {
        stats.whiteOut && stats.blackOut -> "밝은 곳과 어두운 곳이 뭉개져요"
        stats.whiteOut -> "밝은 곳이 하얗게 뭉개져요"
        stats.blackOut -> "어두운 곳이 까맣게 뭉개져요"
        else -> null
    }
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).press(onClick)
            .clip(SquircleShape(Radii.Item, Radii.SMOOTHING)).background(over())
            .semantics { contentDescription = "밝기 그래프. " + (note ?: "뭉개진 곳이 거의 없어요") }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 96.dp, height = 40.dp)) {
            val n = stats.bars.size
            if (n == 0) return@Canvas
            val w = size.width / n
            stats.bars.forEachIndexed { i, v ->
                val h = maxOf(v * size.height, 1.dp.toPx())
                val hot = (i == n - 1 && stats.whiteOut) || (i == 0 && stats.blackOut)
                val at = Offset(i * w, size.height - h)
                val bar = androidx.compose.ui.geometry.Size(w + 0.5f, h)
                drawRect(if (hot) Ink.Warn else Ink.Mark.copy(alpha = 0.8f), at, bar)
            }
        }
        if (note != null) {
            Spacer(Modifier.size(8.dp))
            Txt(note, Type.Meta, color = Ink.Text)
        }
    }
}

fun sceneIcon(s: Scene): ImageVector = when (s) {
    Scene.LANDSCAPE -> Ic.Landscape
    Scene.PEOPLE -> Ic.Person
    Scene.FULLBODY -> Ic.AccessibilityNew
    Scene.FOOD -> Ic.Restaurant
    Scene.TRAVEL -> Ic.Luggage
    Scene.OBJECT -> Ic.Category
}

fun modeIcon(m: CaptureMode): ImageVector = when (m) {
    CaptureMode.PHOTO -> Ic.PhotoCamera
    CaptureMode.NIGHT -> Ic.Bedtime
    CaptureMode.PORTRAIT -> Ic.Portrait
    CaptureMode.HDR -> Ic.HdrOn
    CaptureMode.RETOUCH -> Ic.FaceRetouchingNatural
    CaptureMode.PRO -> Ic.Aperture
}

/** 카메라 위 버튼의 바탕을 바꿔 끼운다. 비치는 장면([Backdrop]) 위에서는 그 자체가 어두우니 바탕이 없다 */
val LocalOver = compositionLocalOf<Color?> { null }

/** 카메라 위 버튼과 띠의 바탕 */
@Composable
fun over(): Color = LocalOver.current ?: Ink.Over

private val TrackShape = RoundedCornerShape(24.dp)

/**
 * 고르기 띠. 불투명한 알약 하나 안에 칸을 나란히 두고, 고른 칸만 크림색으로 채운다 (iOS 카메라의 모드 띠처럼).
 * 칸이 넘치면 옆으로 민다.
 */
@Composable
private fun ChoiceTrack(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val pill = remember { Pill() }
    val slide = pill.slide
    // 새 칸으로 옮길 때만 미끄러진다. 처음 자리를 잡거나 글자가 바뀌어 칸 넓이만 달라지면 바로 맞춘다
    LaunchedEffect(pill.moves) {
        if (pill.moves == 0) return@LaunchedEffect
        slide.snapTo(0f)
        pill.started = pill.moves
        slide.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 420f))
    }
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalPill provides pill) {
            Row(
                Modifier.clip(TrackShape).background(over()).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)
                    .onPlaced { pill.track = it }
                    .drawBehind {
                        val to = pill.at ?: return@drawBehind
                        // 움직임이 시작되기 전 한 프레임은 앞자리에 그린다
                        val r = lerp(pill.from ?: to, to, if (pill.started == pill.moves) slide.value else 0f)
                        // 투명한 화면에서는 고른 칸을 칠하지 않고 가는 테두리를 두른다
                        drawRoundRect(Ink.Primary, r.topLeft, r.size, CornerRadius(r.minDimension / 2f), style = if (Ink.plain) Stroke(1.dp.toPx()) else Fill)
                    },
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/** 고르기 띠에서 고른 칸이 있는 자리. 띠가 바탕을 그 자리에 그린다 */
private class Pill {
    var track: LayoutCoordinates? = null
    var key: Any? = null
    val slide = Animatable(1f)
    var from by mutableStateOf<Rect?>(null)
    var at by mutableStateOf<Rect?>(null)
    var moves by mutableIntStateOf(0)
    var started by mutableIntStateOf(0)

    fun tell(who: Any, item: LayoutCoordinates) {
        val t = track?.takeIf { it.isAttached && item.isAttached } ?: return
        val r = t.localBoundingBoxOf(item, clipBounds = false)
        if (key != null && key != who) {
            // 미끄러지는 중에 또 바뀌면 지금 보이는 자리에서 이어 간다. 자리를 재는 중이라 움직이는 값을 지켜보지는 않는다
            from = Snapshot.withoutReadObservation { at?.let { now -> lerp(from ?: now, now, if (started == moves) slide.value else 0f) } }
            moves++
        }
        key = who
        if (at != r) at = r
    }
}

private val LocalPill = compositionLocalOf<Pill?> { null }

/**
 * 옆으로 미는 줄에서 고른 칸이 끝에 잘려 있으면 보이는 곳까지 민다. [key] 는 칸 넓이가 달라지는 것(글자 표시, 든 방향).
 * 위아래로 미는 화면 안의 칸에는 쓰지 않는다. 그 화면까지 따라 움직인다.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.keepInView(on: Boolean, key: Any? = null): Modifier {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(on, key) {
        if (!on) return@LaunchedEffect
        // 자리가 정해진 다음에
        withFrameNanos { }
        view.bringIntoView()
    }
    return bringIntoViewRequester(view)
}

/** 장면 고르기. 글자는 [labels] 설정대로. 폰을 가로로 들면([quarter] 1, 3) 한 칸 한 칸을 바로 세운다 */
@Composable
fun SceneChips(scene: Scene, labels: LabelStyle, modifier: Modifier = Modifier, quarter: Int = 0, onScene: (Scene) -> Unit) {
    ChoiceTrack(modifier.padding(vertical = 4.dp)) {
        for (s in Scene.entries) {
            FloatChoice(s.label, s == scene, Modifier.keepInView(s == scene, labels to quarter).rotateLayout(quarter), icon = sceneIcon(s), labels = labels) { onScene(s) }
        }
    }
}

/** 띠 안의 한 칸. 누르는 자리는 48dp, 보이는 알약은 40dp */
@Composable
fun FloatChoice(
    label: String,
    on: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    labels: LabelStyle = LabelStyle.BOTH,
    /** 화면 읽기가 읽을 말 */
    say: String = label,
    onClick: () -> Unit,
) {
    val wordy = icon === Ic.HdrOn
    val showText = icon == null || when (labels) {
        LabelStyle.ICON -> false
        LabelStyle.BOTH, LabelStyle.AUTO -> true
        LabelStyle.FEW -> on
    }
    // 띠 안에서는 띠가 고른 칸의 바탕을 그린다
    val pill = LocalPill.current
    val fill by animateColorAsState(if (!on) over() else Ink.Primary, label = "choice")
    val color by animateColorAsState(if (Ink.plain) Ink.Text else if (on) Ink.OnPrimary else Ink.TextIdle, tween(160), label = "choice text")
    Row(
        modifier.semantics {
            selected = on
            if (!showText || say != label) contentDescription = say
        }.press(onClick).defaultMinSize(minWidth = 48.dp).height(48.dp).padding(vertical = 4.dp)
            .then(if (pill == null) Modifier.clip(CircleShape).background(fill) else if (on) Modifier.onPlaced { pill.tell(label, it) } else Modifier)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // HDR 그림은 글자라서 이름과 나란히 두면 같은 말이 두 번 보인다
        val drawn = icon?.takeUnless { wordy && showText }
        if (drawn != null) Icon(drawn, tint = color, size = 20.dp)
        if (drawn != null && showText) Spacer(Modifier.size(4.dp))
        if (showText) {
            Txt(
                label,
                Type.Label.copy(fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
                color = color,
                maxLines = 1,
            )
        }
    }
}

/**
 * 격자, 수평선, 음식 각도 원, 맞춤 모서리, 색감 안내선(가운데, 소실점), 영화 비율 선.
 * [holdDeg] 가 90, 270 이면 폰을 가로로 든 것이라 수평선도 세로로 눕혀 그린다.
 * [tilt] 와 [fromFlat] 은 1초에 50번 바뀐다. 값이 아니라 읽는 법을 받아, 화면을 다시 만들지 않고 선만 다시 그린다.
 */
@Composable
fun Guides(
    scene: Scene,
    tilt: () -> Float,
    fromFlat: () -> Float,
    holdDeg: Int,
    good: Boolean,
    grid: Boolean,
    level: Boolean,
    lookGuide: String?,
    cinema: Float?,
    /** 하늘을 향해 올려다볼 때: 가운데로 모이는 선 */
    radial: Boolean = false,
    /** 맞춤 모서리를 그린다. 끄면 수평선도 맞았을 때 사라진다 (투명한 화면) */
    marks: Boolean = true,
) {
    val corner by animateColorAsState(if (good) Ink.Good else Ink.Mark.copy(alpha = 0.5f), label = "corner")
    // 다 맞으면 모서리가 안으로 조여든다
    val inset by animateDpAsState(if (good) 20.dp else 16.dp, spring(dampingRatio = 0.5f, stiffness = 420f), label = "inset")
    val levelOk by remember(tilt) { derivedStateOf { abs(tilt()) < Signals.LEVEL_OK_DEG } }
    // 수평이 맞으면 끊긴 선이 가운데로 이어진다
    val joined by animateFloatAsState(if (levelOk) 1f else 0f, spring(stiffness = 600f), label = "joined")
    val levelInk by animateColorAsState(if (levelOk) Ink.Good else Ink.Warn, label = "level")
    val flat by remember(fromFlat) { derivedStateOf { fromFlat() < 35f } }
    val landscape = holdDeg == 90 || holdDeg == 270
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val stroke = 1.dp.toPx()

        // 영화 비율: 가로로 든 사진만 위아래(폰 기준 양옆)를 잘라 저장한다.
        // 검은 띠로 가리면 화면이 좁아 보여서, 잘리는 자리에 가는 점선만 긋는다
        if (cinema != null && landscape) {
            val keep = h / cinema
            if (keep < w) {
                val bar = (w - keep) / 2f
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
                drawLine(Ink.Mark.copy(alpha = 0.4f), Offset(bar, 0f), Offset(bar, h), stroke, pathEffect = dash)
                drawLine(Ink.Mark.copy(alpha = 0.4f), Offset(w - bar, 0f), Offset(w - bar, h), stroke, pathEffect = dash)
            }
        } else if (cinema != null && w > h) {
            // 화면이 폰을 따라 도는 아이폰판에서는 가로로 들면 칸 자체가 가로다. 그때는 위아래가 잘린다
            val keep = w / cinema
            if (keep < h) {
                val bar = (h - keep) / 2f
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
                drawLine(Ink.Mark.copy(alpha = 0.4f), Offset(0f, bar), Offset(w, bar), stroke, pathEffect = dash)
                drawLine(Ink.Mark.copy(alpha = 0.4f), Offset(0f, h - bar), Offset(w, h - bar), stroke, pathEffect = dash)
            }
        }

        when (if (radial) "radial" else lookGuide) {
            "radial" -> {
                // 가운데 한 점에서 사방으로 퍼지는 선 여덟 개. 건물 끝을 이 점으로 모은다
                val c = Offset(w / 2f, h / 2f)
                val r = 10.dp.toPx()
                for (k in 0 until 8) {
                    val a = Math.PI * k / 4.0 + Math.PI / 8.0
                    val dx = kotlin.math.cos(a).toFloat()
                    val dy = kotlin.math.sin(a).toFloat()
                    val far = maxOf(w, h)
                    drawLine(Ink.Grid, Offset(c.x + dx * r, c.y + dy * r), Offset(c.x + dx * far, c.y + dy * far), stroke)
                }
                drawCircle(Ink.Grid, r, c, style = Stroke(stroke))
            }
            "center" -> {
                // 가운데 십자와 가운데 칸 (대칭 구도)
                drawLine(Ink.Grid, Offset(w / 2f, 0f), Offset(w / 2f, h), stroke)
                drawLine(Ink.Grid, Offset(0f, h / 2f), Offset(w, h / 2f), stroke)
                val bw = w * 0.36f
                val bh = h * 0.36f
                drawRect(
                    Ink.Grid,
                    Offset((w - bw) / 2f, (h - bh) / 2f),
                    androidx.compose.ui.geometry.Size(bw, bh),
                    style = Stroke(stroke),
                )
            }
            "onepoint" -> {
                // 네 귀퉁이에서 가운데로 모이는 선 (소실점 하나)
                val c = Offset(w / 2f, h / 2f)
                for (o in listOf(Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h))) drawLine(Ink.Grid, o, c, stroke)
                drawCircle(Ink.Grid, 6.dp.toPx(), c, style = Stroke(stroke))
            }
            else -> if (grid) {
                for (k in 1..2) {
                    drawLine(Ink.Grid, Offset(w * k / 3f, 0f), Offset(w * k / 3f, h), stroke)
                    drawLine(Ink.Grid, Offset(0f, h * k / 3f), Offset(w, h * k / 3f), stroke)
                }
            }
        }

        // 맞춤 모서리 (네 귀퉁이)
        val pad = inset.toPx()
        val len = 24.dp.toPx()
        val cw = 2.dp.toPx()
        val cs = listOf(
            Triple(Offset(pad, pad), 1f, 1f),
            Triple(Offset(w - pad, pad), -1f, 1f),
            Triple(Offset(pad, h - pad), 1f, -1f),
            Triple(Offset(w - pad, h - pad), -1f, -1f),
        )
        if (marks) for ((o, sx, sy) in cs) {
            drawLine(corner, o, Offset(o.x + sx * len, o.y), cw)
            drawLine(corner, o, Offset(o.x, o.y + sy * len), cw)
        }

        val c = Offset(w / 2f, h / 2f)
        if (level && !flat && scene != Scene.FOOD) {
            // 수평선: 세상의 수평을 따라 기울어 보이는 선 + 가운데 고정 짧은 선
            val half = min(w, h) * 0.32f
            val gap = half * 0.3f * (1f - joined)
            val seen = if (marks) 1f else 1f - joined
            rotate(-holdDeg.toFloat(), c) {
                drawLine(Ink.Mark.copy(alpha = 0.6f * seen), Offset(c.x - half * 0.25f, c.y), Offset(c.x + half * 0.25f, c.y), 2.dp.toPx())
            }
            rotate(tilt() - holdDeg, c) {
                drawLine(levelInk.copy(alpha = seen), Offset(c.x - half, c.y), Offset(c.x - gap, c.y), 2.dp.toPx())
                drawLine(levelInk.copy(alpha = seen), Offset(c.x + gap, c.y), Offset(c.x + half, c.y), 2.dp.toPx())
            }
        }
        if ((scene == Scene.FOOD || scene == Scene.OBJECT) && flat) {
            // 음식, 물건 위에서 찍기: 기운 만큼 점이 원 밖으로 밀려난다
            val r = 36.dp.toPx()
            val fromFlatDeg = fromFlat()
            val ok = fromFlatDeg < 6f
            val col = if (ok) Ink.Good else Ink.Warn
            drawCircle(col, r, c, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
            val push = (fromFlatDeg / 35f).coerceIn(0f, 1f) * r * 1.6f
            drawCircle(col, 7.dp.toPx(), Offset(c.x, c.y + push))
        }
    }
}

/**
 * 고쳐 볼 것 하나.
 * [compact] 면 한 줄 카드 (폰을 가로로 들었을 때 화면을 덜 가리게): 문장 두 줄까지, (i), 단추, 닫기만.
 * [haze] 가 null 이면 흐림 없이 진한 반투명 바탕 (돌린 화면 안에서는 흐림 자리가 어긋나서).
 */
@Composable
fun TipCard(
    tip: Tip,
    term: Term?,
    isNewTerm: Boolean,
    haze: HazeState?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onAction: (TipAction) -> Unit,
    onTerm: (Term) -> Unit,
    onSnooze: () -> Unit,
) {
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    if (compact) {
        Row(
            modifier.widthIn(max = 560.dp).fillMaxWidth().glass(haze, shape)
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Ink.Warn))
            Spacer(Modifier.size(8.dp))
            Txt(tip.text, Type.Body.copy(fontSize = 15.sp, lineHeight = 22.sp), modifier = Modifier.weight(1f), maxLines = 3)
            if (term != null) {
                Spacer(Modifier.size(8.dp))
                InfoDot(term.id) { onTerm(term) }
            }
            val a = tip.action
            if (a != null) {
                Spacer(Modifier.size(8.dp))
                PillButton(tip.actionLabel ?: "고치기", tone = Tone.PRIMARY, height = 44.dp) { onAction(a) }
            }
            Box(Modifier.semantics { contentDescription = "이 안내 1분간 숨기기" }.press(onSnooze).size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Ic.Close, tint = Ink.TextSoft, size = 20.dp)
            }
        }
        return
    }
    var expanded by remember(tip.id) { mutableStateOf(false) }
    Column(modifier.widthIn(max = 440.dp).fillMaxWidth().glass(haze, shape).animateContentSize(spring(stiffness = 700f))
        .padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(tip.text, Type.Label, Modifier.weight(1f))
            Box(Modifier.semantics { contentDescription = "이 안내 1분간 숨기기" }
                .press(onSnooze).size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Ic.Close, tint = Ink.TextSoft, size = 20.dp)
            }
        }
        if (expanded) Txt(tip.why, Type.Soft, Modifier.padding(end = 12.dp, bottom = 8.dp), color = Ink.Text)
        Row(Modifier.fillMaxWidth().padding(end = 8.dp).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically) {
            if (term != null) {
                Row(Modifier.press { onTerm(term) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.Info, tint = if (isNewTerm) Ink.Primary else Ink.TextSoft, size = 20.dp)
                    HGap(4.dp)
                    Txt(term.name, Type.Meta, color = Ink.Text)
                }
            }
            if (tip.why.isNotBlank()) LinkButton(if (expanded) "접기" else "왜요?") { expanded = !expanded }
            tip.action?.let { action ->
                PillButton(tip.actionLabel ?: "고치기", tone = Tone.PRIMARY, height = 44.dp) { onAction(action) }
            }
        }
    }
}

/**
 * 투명한 화면의 안내 한 줄: 상자 없이 글, 용어 (i), 고치는 버튼 하나.
 * 까닭과 숨기기는 없다. 고치거나 맞추면 사라지고, 까닭은 (i)에 있다.
 */
@Composable
fun PlainTip(text: String, label: String?, term: Term?, onTerm: (Term) -> Unit, onAction: () -> Unit) {
    Row(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(TrackShape).background(over()).holdTaps().padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(text, Type.Label, Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
        if (term != null) InfoDot(term.id) { onTerm(term) }
        if (label != null) LinkButton(label, color = Ink.Text, onClick = onAction)
    }
}

/** 다 맞았을 때. 곁들인 한 줄에 단추가 있으면 같이 */
@Composable
fun GoodBadge(
    idle: Tip?,
    haze: HazeState?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onTerm: (String) -> Unit,
    onAction: (TipAction) -> Unit,
) {
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    if (compact) {
        Row(
            modifier.widthIn(max = 560.dp).glass(haze, shape).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Ink.Good))
            Spacer(Modifier.size(8.dp))
            Txt("좋아요, 찍으세요", Type.Label, color = Ink.Good, maxLines = 1)
            if (idle != null) {
                Spacer(Modifier.size(12.dp))
                Txt(idle.text, Type.Soft, modifier = Modifier.weight(1f, fill = false), maxLines = 3)
                idle.term?.let { id ->
                    Spacer(Modifier.size(8.dp))
                    InfoDot(id) { onTerm(id) }
                }
                val a = idle.action
                if (a != null) {
                    Spacer(Modifier.size(8.dp))
                    PillButton(idle.actionLabel ?: "해 보기", tone = Tone.SECONDARY, height = 44.dp) { onAction(a) }
                }
            }
        }
        return
    }
    Column(modifier.widthIn(max = 440.dp).fillMaxWidth().glass(haze, shape).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Ink.Good))
            Spacer(Modifier.size(8.dp))
            Txt("좋아요, 찍으세요", Type.Label, color = Ink.Good)
        }
        if (idle != null) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(idle.text, Type.Soft, modifier = Modifier.weight(1f).padding(start = 16.dp))
                idle.term?.let { id ->
                    Spacer(Modifier.size(8.dp))
                    InfoDot(id) { onTerm(id) }
                }
            }
            val a = idle.action
            if (a != null) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.padding(start = 16.dp)) {
                    PillButton(idle.actionLabel ?: "해 보기", tone = Tone.SECONDARY, height = 44.dp) { onAction(a) }
                }
            }
        }
    }
}

/**
 * 셔터. 손가락이 닿으면 가운데가 쑥 들어가고, 떼면 찍히며 튀어 오른다. 타이머가 돌면 남은 초와 줄어드는 고리.
 * 다 맞으면 고리가 초록으로 바뀌며 한 번 퍼진다. [shots] 가 늘면(볼륨 버튼, 타이머) 스스로 눌렸다 튀어 오른다.
 * @param slow 오래 여는 사진을 찍는 중. 다 찍을 때까지 눌린 채로 고리가 돈다
 * @param blocked 지금은 눌러도 찍지 못한다. 저장만 하는 중이면 다음 사진을 찍을 수 있다
 * @param saving 저장하는 중. 고리가 돈다
 * @param left 타이머가 남은 만큼 (0..1)
 * @param onPress 손가락이 닿은 순간
 */
@Composable
fun ShutterButton(
    good: Boolean, slow: Boolean, blocked: Boolean, saving: Boolean, countdown: Int, rot: Float = 0f, left: Float = 1f, shots: Int = 0,
    onPress: () -> Unit = {}, onClick: () -> Unit,
) {
    val ring by animateColorAsState(if (good) Ink.Good else Ink.Text, label = "ring")
    // 투명한 화면에는 초록이 없어 고리의 굵기로 알린다
    val disc = over()
    val thick by animateDpAsState(if (Ink.plain && !good) 2.dp else 4.dp, label = "ring width")
    val wave = remember { Animatable(1f) }
    LaunchedEffect(good) {
        if (!good) return@LaunchedEffect wave.snapTo(1f)
        wave.snapTo(0f)
        wave.animateTo(1f, tween(700, easing = LinearOutSlowInEasing))
    }
    var down by remember { mutableStateOf(false) }
    val first = remember { shots }
    val core = remember { Animatable(1f) }
    LaunchedEffect(down || slow) {
        if (down || slow) core.animateTo(CORE_IN, spring(dampingRatio = 1f, stiffness = 2400f))
        else core.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 480f))
    }
    LaunchedEffect(shots) {
        if (shots == first || slow) return@LaunchedEffect
        // 화면의 막이 닫힐 때 끝까지 들어갔다가, 열릴 때 튀어 오른다
        core.animateTo(CORE_IN, tween(ShutterFeedback.CLOSE_MS))
        core.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 480f))
    }
    // 금방 끝나는 저장에는 고리가 깜박이지 않게 한다
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(saving) {
        late = false
        if (saving) {
            delay(300)
            late = true
        }
    }
    val turning = slow || late
    val spin = if (turning) rememberInfiniteTransition(label = "saving").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "spin") else null
    val face by animateColorAsState(if (blocked && late && !slow) Ink.TextSoft else Ink.Text, label = "core")
    // 타이머 고리는 초가 바뀔 때마다 1초에 걸쳐 다음 자리까지 줄어든다
    val sweep by animateFloatAsState(if (countdown > 0) left else 1f, if (countdown > 0) tween(1000, easing = LinearEasing) else snap(), label = "timer")
    Box(
        Modifier.semantics {
            contentDescription = when {
                blocked -> "사진 저장 중"
                countdown > 0 -> "타이머 취소"
                else -> "사진 찍기"
            }
            if (blocked) disabled()
        }.press(onClick) {
            down = it
            if (it) onPress()
        }.size(76.dp).drawBehind {
            val w = thick.toPx()
            val r = size.minDimension / 2f
            if (wave.value < 1f) drawCircle(Ink.Good.copy(alpha = 0.7f * (1f - wave.value)), r + 12.dp.toPx() * wave.value, style = Stroke(w * (1f - wave.value * 0.5f)))
            if (Ink.plain) drawCircle(disc, r) else drawCircle(Ink.Bg, r)
            if (turning || countdown > 0) drawCircle(Ink.Line, r - w / 2f, style = Stroke(w)) else drawCircle(ring, r - w / 2f, style = Stroke(w))
            if (turning || countdown > 0) drawArc(
                Ink.Primary, -90f + (spin?.value ?: 0f), if (turning) 80f else 360f * sweep, false, Offset(w / 2f, w / 2f),
                androidx.compose.ui.geometry.Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round),
            )
        }.padding(8.dp).graphicsLayer {
            scaleX = core.value
            scaleY = core.value
        }.drawBehind { drawCircle(face) },
        contentAlignment = Alignment.Center,
    ) {
        if (countdown > 0) {
            AnimatedContent(countdown, contentAlignment = Alignment.Center, label = "count", transitionSpec = {
                (fadeIn(tween(160)) + scaleIn(tween(220, easing = LinearOutSlowInEasing), 1.5f)).togetherWith(fadeOut(tween(120)))
            }) { n -> Txt(n.toString(), Type.Display, color = Ink.OnPrimary, modifier = Modifier.upright(rot)) }
        }
    }
}

/** 셔터 가운데가 끝까지 들어갔을 때의 크기 */
private const val CORE_IN = 0.82f

/**
 * 촬영 모드 줄. 글자는 [labels] 설정대로.
 * 폰을 가로로 들면([quarter] 1, 3) 한 칸 한 칸을 바로 세운다. 줄은 그대로라 폰 기준 자리는 안 바뀐다.
 */
@Composable
fun ModeBar(
    modes: List<CaptureMode>, mode: CaptureMode, labels: LabelStyle, quarter: Int, modifier: Modifier = Modifier,
    /** 2초 영상은 모드가 아니라 다른 화면으로 간다 */
    onVlog: () -> Unit,
    onMode: (CaptureMode) -> Unit,
) {
    ChoiceTrack(modifier) {
        // 뒤에 두면 밀어야 보인다. iOS 카메라처럼 영상을 사진 앞에 둔다
        FloatChoice("2초 영상", false, Modifier.rotateLayout(quarter), icon = Ic.Movie, labels = labels, onClick = onVlog)
        for (m in modes) {
            FloatChoice(m.label, m == mode, Modifier.keepInView(m == mode, labels to quarter).rotateLayout(quarter), icon = modeIcon(m), labels = labels,
                say = m.label + " 모드") { onMode(m) } // 장면에도 '인물' 이 있다
        }
    }
}

/**
 * 배율: 칩을 누르면 그 배율로, 칩 줄을 옆으로 끌면 0.1배씩 곱해 가며 세밀하게.
 * 끄는 동안은 눈금자와 지금 배율(2.4배)이 보인다.
 */
@Composable
fun ZoomBar(
    zoom: Float,
    range: ClosedFloatingPointRange<Float>,
    stops: List<Float>,
    rot: Float,
    modifier: Modifier = Modifier,
    /** 끌다가 칩 배율을 지날 때 */
    onStep: () -> Unit = {},
    onZoom: (Float) -> Unit,
) {
    val step by rememberUpdatedState(onStep)
    val stopsNow by rememberUpdatedState(stops)
    var dragging by remember { mutableStateOf(false) }
    var target by remember { mutableFloatStateOf(zoom) }
    val zoomNow by rememberUpdatedState(zoom)
    val rangeNow by rememberUpdatedState(range)
    val set by rememberUpdatedState(onZoom)
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(Unit) {
                val unit = 160.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = {
                        target = zoomNow
                        dragging = true
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, dx ->
                    change.consume()
                    val r = rangeNow
                    // 오른쪽으로 끌면 가까이 (배율 올림)
                    val before = target
                    target = (target * exp(dx / unit)).coerceIn(r.start, r.endInclusive)
                    if (crossedStop(before, target, stopsNow)) step()
                    set(target)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (dragging) {
            ZoomDial(zoom = target, range = range, stops = stops)
            Box(
                Modifier.clip(CircleShape).background(Ink.Primary).padding(horizontal = 12.dp, vertical = 8.dp)
                    .upright(rot),
            ) { Txt(zoomLabel(round1(target)), Type.Label.copy(fontSize = 14.sp), color = Ink.OnPrimary) }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 칩 사이 배율이면 가장 가까운 칩 자리에 그 값을 보여 준다
                val nearest = stops.minByOrNull { abs(ln(it) - ln(zoom)) }
                for (z in stops) {
                    val exact = abs(z - zoom) < 0.05f
                    val label = if (!exact && z == nearest) zoomLabel(round1(zoom)) else zoomLabel(z).removeSuffix("배")
                    val on = exact || z == nearest && abs(z - zoom) >= 0.05f
                    val wide by animateDpAsState(if (on) 44.dp else 40.dp, spring(dampingRatio = 0.6f, stiffness = 500f), label = "stop")
                    val ink by animateColorAsState(if (on || Ink.plain) Ink.Primary else Ink.TextIdle, label = "stop")
                    Box(
                        Modifier.semantics {
                            selected = on
                            // 칩 사이 배율이면 보이는 글자는 2.4배인데 3배라고 읽지 않게
                            contentDescription = if (on && !exact) "지금 " + zoomLabel(round1(zoom)) + ". 누르면 " + zoomLabel(z) else zoomLabel(z)
                        }.press { onZoom(z) }.size(wide).clip(CircleShape)
                            .background(over())
                            .upright(rot),
                        contentAlignment = Alignment.Center,
                    ) {
                        Txt(
                            label,
                            Type.Label.copy(fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
                            color = ink,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun round1(z: Float): Float = (z * 10f).let { kotlin.math.round(it) } / 10f

/** 끄는 동안 보이는 눈금자 (로그 눈금) */
@Composable
private fun ZoomDial(zoom: Float, range: ClosedFloatingPointRange<Float>, stops: List<Float>) {
    Canvas(Modifier.padding(horizontal = 12.dp).clip(TrackShape).background(over()).fillMaxWidth().height(48.dp).padding(horizontal = 16.dp)) {
        val w = size.width
        val h = size.height
        val unit = 160.dp.toPx()
        val cx = w / 2f
        fun xOf(z: Float) = cx + (ln(z) - ln(zoom)) * unit
        // 0.1배 단위 눈금
        var z = (kotlin.math.ceil(range.start * 10f) / 10f)
        while (z <= range.endInclusive + 0.001f) {
            val x = xOf(z)
            if (x in 0f..w) {
                val major = stops.any { abs(it - z) < 0.01f }
                val th = if (major) h * 0.5f else h * 0.22f
                drawLine(Ink.Mark.copy(alpha = if (major) 0.9f else 0.45f), Offset(x, h - th), Offset(x, h), 1.5.dp.toPx())
            }
            z += if (z < 2f) 0.1f else if (z < 10f) 0.5f else 5f
        }
        drawLine(Ink.Primary, Offset(cx, 0f), Offset(cx, h), 2.dp.toPx())
    }
}

/** 소리 크기까지 여기서만 읽는다. 다 들어 카드가 사라지는 동안에는 마지막 모습을 그대로 둔다 */
@Composable
fun LiveVoiceCard(state: State<VoiceState>, onStop: () -> Unit) {
    val last = remember { arrayOfNulls<VoiceState>(1) }
    val now = state.value
    if (now != VoiceState.Idle) last[0] = now
    VoiceCard(last[0] ?: now, null, onStop = onStop)
}

/** 음성으로 바꾸는 중 */
@Composable
fun VoiceCard(state: VoiceState, haze: HazeState?, modifier: Modifier = Modifier, onStop: () -> Unit) {
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    Column(
        modifier.widthIn(max = 440.dp).fillMaxWidth().glass(haze, shape)
            .pointerInput(Unit) { detectTapGestures { onStop() } }
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val level = (state as? VoiceState.Listening)?.level ?: 0f
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Ink.Primary.copy(alpha = 0.25f + level * 0.6f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Ic.Mic, tint = Ink.Text, size = 20.dp) }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                when (state) {
                    is VoiceState.Listening -> {
                        Txt(if (state.partial.isBlank()) "듣고 있어요" else state.partial, Type.Label)
                        Spacer(Modifier.height(2.dp))
                        Txt(com.personal.photocoach.voice.VOICE_HINT, Type.Meta)
                    }
                    is VoiceState.Error -> Txt(state.message, Type.Label, color = Ink.Warn)
                    VoiceState.Idle -> Unit
                }
            }
        }
    }
}

/** 피사체 한가운데를 가리지 않고 기존 안내 한 칸을 쓴다. */
@Composable
fun StatusBar(text: String, haze: HazeState?, label: String? = null, action: () -> Unit = {}) {
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    Row(Modifier.widthIn(max = 440.dp).fillMaxWidth().then(if (Ink.plain) Modifier.clip(shape).background(over()).holdTaps() else Modifier.glass(haze, shape))
        .padding(start = 16.dp, end = if (label == null) 16.dp else 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Txt(text, Type.Label, Modifier.weight(1f).padding(vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite })
        if (label != null) LinkButton(label, onClick = action)
    }
}
