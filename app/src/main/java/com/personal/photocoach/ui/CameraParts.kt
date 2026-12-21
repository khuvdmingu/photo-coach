package com.personal.photocoach.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.data.LabelStyle
import com.personal.photocoach.coach.Signals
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

/** 상자 없이 띄운 아이콘 뒤에 까는 부드러운 그림자 */
fun Modifier.halo(): Modifier = drawBehind {
    val r = size.maxDimension * 0.7f
    drawCircle(
        Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.4f), Color.Transparent), center = center, radius = r),
        radius = r,
        center = center,
    )
}

/** 둥근 아이콘 단추. [rot] 만큼 돌려 폰을 가로로 들어도 바로 서 보이게. [bg] 가 투명이면 상자 없이 띄운다 */
@Composable
fun IconBtn(
    icon: ImageVector?,
    rot: Float,
    description: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    bg: Color = Color.Black.copy(alpha = 0.28f),
    text: String? = null,
    badge: String? = null,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    onClick: () -> Unit,
) {
    val tint = if (active) Ink.Primary else Ink.Text
    val bare = bg.alpha == 0f
    Box(
        modifier
            .semantics { contentDescription = description }
            .press(onClick)
            .size(size)
            .then(if (bare) Modifier.halo() else Modifier.clip(CircleShape).background(bg))
            .graphicsLayer { rotationZ = rot },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, tint = tint, size = if (bare) 24.dp else 22.dp)
        if (text != null) Txt(text, Type.Label.copy(fontSize = 13.sp).floating(), color = tint, maxLines = 1)
        if (badge != null) {
            Txt(
                badge,
                Type.Meta.copy(fontSize = 10.sp, lineHeight = 10.sp).floating(),
                color = tint,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 4.dp),
            )
        }
    }
}

/** ISO, 셔터, 밝기, 렌즈. 숫자를 누르면 그 용어 카드가 열린다. 삼성 처리 모드에서는 숫자가 안 올 수 있다 */
@Composable
fun Readouts(iso: Int?, exposureNs: Long?, ev: Float, lensName: String, modifier: Modifier = Modifier, onTerm: (String) -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReadoutItem("ISO", iso?.toString() ?: "-") { onTerm("iso") }
        ReadoutItem("셔터", exposureNs?.let { shutterLabel(it) } ?: "-") { onTerm("shutter") }
        ReadoutItem("밝기", signed(ev)) { onTerm("exposure") }
        Box(Modifier.press { onTerm("lens") }.padding(vertical = 8.dp)) { Txt(lensName, Type.Meta.floating(), color = Ink.Text) }
    }
}

@Composable
private fun ReadoutItem(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.press(onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, Type.Meta.floating(), color = Ink.Text.copy(alpha = 0.85f))
        Spacer(Modifier.size(4.dp))
        Txt(value, Type.Readout.floating())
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
        Modifier.padding(horizontal = 16.dp).press(onClick)
            .semantics { contentDescription = "밝기 그래프. " + (note ?: "뭉개진 곳이 거의 없어요") }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(width = 96.dp, height = 40.dp)) {
            val n = stats.bars.size
            if (n == 0) return@Canvas
            // 흰 벽 앞에서도 막대가 보이게 아주 옅게만 깐다
            drawRect(Color.Black.copy(alpha = 0.25f))
            val w = size.width / n
            stats.bars.forEachIndexed { i, v ->
                val h = maxOf(v * size.height, 1.dp.toPx())
                val hot = (i == n - 1 && stats.whiteOut) || (i == 0 && stats.blackOut)
                val at = Offset(i * w, size.height - h)
                val bar = androidx.compose.ui.geometry.Size(w + 0.5f, h)
                drawRect(if (hot) Ink.Warn else Color.White.copy(alpha = 0.8f), at, bar)
            }
        }
        if (note != null) {
            Spacer(Modifier.size(8.dp))
            Txt(note, Type.Meta.floating(), color = Ink.Text)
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

/**
 * 장면 고르기. [boxed] 면 알약 칩(틀 있는 화면), 아니면 상자 없이 띄운다(카메라 앱처럼).
 * 글자는 [labels] 설정대로 (아이콘만, 아이콘과 글자, 고른 것만 글자).
 */
@Composable
fun SceneChips(scene: Scene, boxed: Boolean, labels: LabelStyle, modifier: Modifier = Modifier, onScene: (Scene) -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = if (boxed) 16.dp else 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(if (boxed) 8.dp else 0.dp),
        verticalAlignment = Alignment.Top,
    ) {
        for (s in Scene.entries) {
            FloatChoice(s.label, s == scene, icon = sceneIcon(s), labels = labels, boxed = boxed) { onScene(s) }
        }
    }
}

/**
 * 고르기 한 칸 (삼성 기본 카메라처럼 단순하게).
 * 상자 없으면: 아이콘 위, 글자 아래. 고른 것은 흰 글자 굵게와 옅은 동그라미, 나머지는 조금 흐리게.
 * [boxed] 면 알약 상자 안에 아이콘과 글자를 옆으로.
 */
@Composable
fun FloatChoice(
    label: String,
    on: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    labels: LabelStyle = LabelStyle.BOTH,
    boxed: Boolean = false,
    onClick: () -> Unit,
) {
    val showText = icon == null || when (labels) {
        LabelStyle.ICON -> false
        LabelStyle.BOTH -> true
        LabelStyle.FEW -> on
    }
    val choice = modifier.semantics {
        selected = on
        if (!showText) contentDescription = label
    }.press(onClick)
    if (boxed) {
        Row(
            choice.clip(CircleShape)
                .background(if (on) Ink.Primary else Ink.Glass)
                .padding(horizontal = if (showText) 14.dp else 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val c = if (on) Ink.OnPrimary else Ink.Text
            if (icon != null) Icon(icon, tint = c, size = 18.dp)
            if (icon != null && showText) Spacer(Modifier.size(6.dp))
            if (showText) Txt(label, Type.Label.copy(fontSize = 14.sp), color = c, maxLines = 1)
        }
        return
    }
    val color = if (on) Ink.Text else Ink.TextIdle
    Column(
        choice.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Box(
                Modifier.size(36.dp).halo().clip(CircleShape).background(if (on) Ink.Primary else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, tint = if (on) Ink.OnPrimary else color, size = 22.dp) }
        }
        if (showText) {
            if (icon != null) Spacer(Modifier.height(2.dp))
            Txt(
                label,
                Type.Label.copy(
                    fontSize = if (icon != null) 12.sp else 14.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                ).floating(),
                color = color,
                maxLines = 1,
            )
        }
    }
}

/**
 * 격자, 수평선, 음식 각도 원, 맞춤 모서리, 색감 안내선(가운데, 소실점), 영화 비율 선.
 * [holdDeg] 가 90, 270 이면 폰을 가로로 든 것이라 수평선도 세로로 눕혀 그린다.
 */
@Composable
fun Guides(
    scene: Scene,
    tiltDeg: Float,
    fromFlatDeg: Float,
    holdDeg: Int,
    good: Boolean,
    grid: Boolean,
    level: Boolean,
    lookGuide: String?,
    cinema: Float?,
) {
    val corner by animateColorAsState(if (good) Ink.Good else Color.White.copy(alpha = 0.5f), label = "corner")
    val levelOk = abs(tiltDeg) < Signals.LEVEL_OK_DEG
    val flat = fromFlatDeg < 35f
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
                drawLine(Color.White.copy(alpha = 0.4f), Offset(bar, 0f), Offset(bar, h), stroke, pathEffect = dash)
                drawLine(Color.White.copy(alpha = 0.4f), Offset(w - bar, 0f), Offset(w - bar, h), stroke, pathEffect = dash)
            }
        }

        when (lookGuide) {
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
        val pad = 16.dp.toPx()
        val len = 24.dp.toPx()
        val cw = 2.dp.toPx()
        val cs = listOf(
            Triple(Offset(pad, pad), 1f, 1f),
            Triple(Offset(w - pad, pad), -1f, 1f),
            Triple(Offset(pad, h - pad), 1f, -1f),
            Triple(Offset(w - pad, h - pad), -1f, -1f),
        )
        for ((o, sx, sy) in cs) {
            drawLine(corner, o, Offset(o.x + sx * len, o.y), cw)
            drawLine(corner, o, Offset(o.x, o.y + sy * len), cw)
        }

        val c = Offset(w / 2f, h / 2f)
        if (level && !flat && scene != Scene.FOOD) {
            // 수평선: 세상의 수평을 따라 기울어 보이는 선 + 가운데 고정 짧은 선
            val color = if (levelOk) Ink.Good else Ink.Warn
            val half = min(w, h) * 0.32f
            rotate(-holdDeg.toFloat(), c) {
                drawLine(Color.White.copy(alpha = 0.6f), Offset(c.x - half * 0.25f, c.y), Offset(c.x + half * 0.25f, c.y), 2.dp.toPx())
            }
            rotate(tiltDeg - holdDeg, c) {
                for (sign in listOf(-1f, 1f)) {
                    drawLine(Ink.GuideShadow, Offset(c.x + sign * half, c.y), Offset(c.x + sign * half * 0.3f, c.y), 4.dp.toPx())
                }
                drawLine(color, Offset(c.x - half, c.y), Offset(c.x - half * 0.3f, c.y), 2.dp.toPx())
                drawLine(color, Offset(c.x + half * 0.3f, c.y), Offset(c.x + half, c.y), 2.dp.toPx())
            }
        }
        if ((scene == Scene.FOOD || scene == Scene.OBJECT) && flat) {
            // 음식, 물건 위에서 찍기: 기운 만큼 점이 원 밖으로 밀려난다
            val r = 36.dp.toPx()
            val ok = fromFlatDeg < 6f
            val col = if (ok) Ink.Good else Ink.Warn
            drawCircle(col, r, c, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
            val push = (fromFlatDeg / 35f).coerceIn(0f, 1f) * r * 1.6f
            drawCircle(col, 7.dp.toPx(), Offset(c.x, c.y + push))
        }
    }
}

/** 누른 곳 초점 동그라미 */
@Composable
fun FocusRing(at: Offset) {
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Color.White.copy(alpha = 0.9f), 32.dp.toPx(), at, style = Stroke(2.dp.toPx()))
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
            Spacer(Modifier.size(10.dp))
            Txt(tip.text, Type.Body.copy(fontSize = 15.sp, lineHeight = 21.sp), modifier = Modifier.weight(1f), maxLines = 2)
            if (term != null) {
                Spacer(Modifier.size(8.dp))
                InfoDot { onTerm(term) }
            }
            val a = tip.action
            if (a != null) {
                Spacer(Modifier.size(8.dp))
                PillButton(tip.actionLabel ?: "고치기", tone = Tone.PRIMARY, height = 36.dp) { onAction(a) }
            }
            Box(Modifier.semantics { contentDescription = "이 안내 1분간 숨기기" }.press(onSnooze).size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Ic.Close, tint = Ink.TextSoft, size = 18.dp)
            }
        }
        return
    }
    var expanded by remember(tip.id) { mutableStateOf(false) }
    Column(modifier.widthIn(max = 440.dp).fillMaxWidth().glass(haze, shape)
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
                PillButton(tip.actionLabel ?: "고치기", tone = Tone.PRIMARY, height = 40.dp) { onAction(action) }
            }
        }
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
            modifier.widthIn(max = 560.dp).glass(haze, shape).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Ink.Good))
            Spacer(Modifier.size(10.dp))
            Txt("좋아요, 찍으세요", Type.Label, color = Ink.Good, maxLines = 1)
            if (idle != null) {
                Spacer(Modifier.size(12.dp))
                Txt(idle.text, Type.Soft, modifier = Modifier.weight(1f, fill = false), maxLines = 2)
                idle.term?.let { id ->
                    Spacer(Modifier.size(8.dp))
                    InfoDot { onTerm(id) }
                }
                val a = idle.action
                if (a != null) {
                    Spacer(Modifier.size(8.dp))
                    PillButton(idle.actionLabel ?: "해 보기", tone = Tone.SECONDARY, height = 36.dp) { onAction(a) }
                }
            }
        }
        return
    }
    Column(modifier.widthIn(max = 440.dp).fillMaxWidth().glass(haze, shape).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Ink.Good))
            Spacer(Modifier.size(10.dp))
            Txt("좋아요, 찍으세요", Type.Label, color = Ink.Good)
        }
        if (idle != null) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(idle.text, Type.Soft, modifier = Modifier.weight(1f).padding(start = 18.dp))
                idle.term?.let { id ->
                    Spacer(Modifier.size(8.dp))
                    InfoDot { onTerm(id) }
                }
            }
            val a = idle.action
            if (a != null) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.padding(start = 18.dp)) {
                    PillButton(idle.actionLabel ?: "해 보기", tone = Tone.SECONDARY, height = 36.dp) { onAction(a) }
                }
            }
        }
    }
}

/** 셔터. 타이머가 돌면 남은 초, 색을 입히는 중이면 테두리가 보라 */
@Composable
fun ShutterButton(good: Boolean, busy: Boolean, countdown: Int, rot: Float = 0f, onClick: () -> Unit) {
    val ring by animateColorAsState(
        when {
            busy -> Ink.Primary
            good -> Ink.Good
            else -> Color.White
        },
        label = "ring",
    )
    Box(
        Modifier.semantics {
            contentDescription = when {
                busy -> "사진 저장 중"
                countdown > 0 -> "타이머 취소"
                else -> "사진 찍기"
            }
            if (busy) disabled()
        }.press(onClick).size(76.dp).clip(CircleShape).border(4.dp, ring, CircleShape).padding(8.dp)
            .clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            Icon(Ic.PhotoCamera, tint = Ink.OnPrimary, modifier = Modifier.graphicsLayer { rotationZ = rot })
        } else if (countdown > 0) {
            Txt(countdown.toString(), Type.Display, color = Ink.OnPrimary, modifier = Modifier.graphicsLayer { rotationZ = rot })
        }
    }
}

/**
 * 촬영 모드 줄. 글자는 [labels] 설정대로.
 * 폰을 가로로 들면([quarter] 1, 3) 한 칸 한 칸을 바로 세운다. 줄은 그대로라 폰 기준 자리는 안 바뀐다.
 */
@Composable
fun ModeBar(mode: CaptureMode, boxed: Boolean, labels: LabelStyle, quarter: Int, modifier: Modifier = Modifier, onMode: (CaptureMode) -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (m in CaptureMode.entries) {
            FloatChoice(m.label, m == mode, Modifier.rotateLayout(quarter), icon = modeIcon(m), labels = labels, boxed = boxed) { onMode(m) }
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
    boxed: Boolean,
    modifier: Modifier = Modifier,
    onZoom: (Float) -> Unit,
) {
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
                    target = (target * exp(dx / unit)).coerceIn(r.start, r.endInclusive)
                    set(target)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (dragging) {
            ZoomDial(zoom = target, range = range, stops = stops)
            Box(
                Modifier.clip(CircleShape).background(Ink.Primary).padding(horizontal = 12.dp, vertical = 6.dp)
                    .graphicsLayer { rotationZ = rot },
            ) { Txt(zoomLabel(round1(target)), Type.Label.copy(fontSize = 14.sp), color = Ink.OnPrimary) }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 칩 사이 배율이면 가장 가까운 칩 자리에 그 값을 보여 준다
                val nearest = stops.minByOrNull { abs(ln(it) - ln(zoom)) }
                for (z in stops) {
                    val exact = abs(z - zoom) < 0.05f
                    val label = if (!exact && z == nearest) zoomLabel(round1(zoom)) else zoomLabel(z).removeSuffix("배")
                    val on = exact || z == nearest && abs(z - zoom) >= 0.05f
                    Box(
                        Modifier.semantics { selected = on; contentDescription = zoomLabel(z) }.press { onZoom(z) }.size(if (on) 44.dp else 40.dp).clip(CircleShape)
                            .background(
                                when {
                                    on -> Color.Black.copy(alpha = 0.32f)
                                    boxed -> Color.Black.copy(alpha = 0.24f)
                                    else -> Color.Transparent
                                },
                            )
                            .graphicsLayer { rotationZ = rot },
                        contentAlignment = Alignment.Center,
                    ) {
                        Txt(
                            label,
                            Type.Label.copy(fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium).floating(),
                            color = if (on) Ink.Text else Ink.TextIdle,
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
    Canvas(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp)) {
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
                drawLine(Color.White.copy(alpha = if (major) 0.9f else 0.45f), Offset(x, h - th), Offset(x, h), 1.5.dp.toPx())
            }
            z += if (z < 2f) 0.1f else if (z < 10f) 0.5f else 5f
        }
        drawLine(Ink.Primary, Offset(cx, 0f), Offset(cx, h), 2.dp.toPx())
    }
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
                        Txt("예: 1970년대 따뜻하게, 웨스 앤더슨, 야간 모드, 두 배, 3초 뒤 찍어", Type.Meta)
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
    Row(Modifier.widthIn(max = 440.dp).fillMaxWidth().glass(haze, shape)
        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Txt(text, Type.Label, Modifier.weight(1f).padding(vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite })
        if (label != null) LinkButton(label, onClick = action)
    }
}
