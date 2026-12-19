package com.personal.photocoach.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.personal.photocoach.camera.CameraController
import com.personal.photocoach.coach.Coach
import com.personal.photocoach.coach.Inputs
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Prefs
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Term
import com.personal.photocoach.data.Tip
import com.personal.photocoach.data.TipAction
import com.personal.photocoach.data.TryKind
import com.personal.photocoach.device.S25Ultra
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.sensors.Motion
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min

/**
 * 카메라 화면 (세로 고정).
 * 위: 장면 칩, 카메라가 지금 쓰는 ISO와 셔터
 * 가운데: 3:4 미리보기 + 격자, 수평선, 음식 각도 원, 맞춤 모서리, 안내 카드
 * 아래: 배율 칩, 셔터 단추, 용어 모음
 */
@Composable
fun CameraScreen(
    content: Content,
    prefs: Prefs,
    learned: Set<String>,
    onLearn: (String) -> Unit,
    onOpenGlossary: () -> Unit,
    onReplayOnboarding: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    if (!granted) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Txt("카메라를 허용해 주세요", Type.Display)
            VGap(12.dp)
            Txt("화면에 비친 장면을 보고 안내해요. 사진은 폰 밖으로 나가지 않아요.", Type.Body, color = Ink.TextSoft)
            VGap(24.dp)
            PillButton("카메라 허용하기", Modifier.fillMaxWidth(), tone = Tone.PRIMARY) {
                ask.launch(Manifest.permission.CAMERA)
            }
        }
        return
    }

    val owner = LocalLifecycleOwner.current
    val controller = remember { CameraController(context) }
    val motion = remember { Motion(context) }
    val coach = remember { Coach(content.tips) }
    val haze = rememberHazeState()
    val haptic = LocalHapticFeedback.current

    DisposableEffect(Unit) {
        motion.start()
        onDispose {
            motion.stop()
            controller.release()
        }
    }

    val info by controller.info.collectAsState()
    val stats by controller.stats.collectAsState()
    val zoom by controller.zoom.collectAsState()
    val zoomRange by controller.zoomRange.collectAsState()
    val exposure by controller.exposure.collectAsState()
    val evIndex by controller.exposureIndex.collectAsState()
    val manual by controller.manual.collectAsState()
    val wb by controller.wb.collectAsState()
    val m by motion.state.collectAsState()

    var scene by remember { mutableStateOf(prefs.scene) }
    var pick by remember { mutableStateOf(Coach.Pick(null, null)) }
    var openTerm by remember { mutableStateOf<Term?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var hintStep by remember { mutableIntStateOf(if (prefs.showCameraHints) 0 else -1) }

    val ev = (exposure?.step ?: 0f) * evIndex
    // 이 카메라가 허용하는 배율만 칩으로
    val stops = S25Ultra.zoomStops.filter { it >= zoomRange.start - 0.01f && it <= zoomRange.endInclusive + 0.01f }

    // 안내 고르기: 1초에 4번
    val inputsNow by rememberUpdatedState(Inputs(stats, info, m, scene, zoom, ev))
    val sceneNow by rememberUpdatedState(scene)
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            val i = inputsNow
            pick = coach.update(Signals.active(i), sceneNow)
        }
    }

    // 폰을 가로로 들면 사진도 가로로 저장
    LaunchedEffect(m.holdDeg) {
        val rot = when (m.holdDeg) {
            90 -> Surface.ROTATION_270
            180 -> Surface.ROTATION_180
            270 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
        controller.setTargetRotation(rot)
    }

    val good = pick.warning == null && stats != null
    // 맞춰지는 순간 한 번 톡
    LaunchedEffect(good) { if (good) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(1800)
            toast = null
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            // 위: 장면 칩
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (s in Scene.entries) Chip(s.label, s == scene) {
                    scene = s
                    prefs.scene = s
                }
            }
            // 위: 지금 카메라 값
            Readouts(
                iso = info.iso,
                exposureNs = info.exposureNs,
                ev = ev,
                lensName = S25Ultra.lensFor(zoom).name,
                onTerm = { id -> content.term(id)?.let { openTerm = it } },
            )

            // 가운데: 미리보기
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(remember { SquircleShape(Radii.Card, Radii.SMOOTHING) }),
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            // TextureView 방식이어야 위 유리 패널이 뒤를 흐리게 비출 수 있다
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }.also { controller.bind(owner, it) }
                    },
                    modifier = Modifier.fillMaxSize().hazeSource(haze),
                )

                Guides(
                    scene = scene,
                    tiltDeg = m.tiltDeg,
                    fromFlatDeg = m.fromFlatDeg,
                    good = good,
                )

                // 아래: 안내 카드 또는 '좋아요'
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
                    val w = pick.warning
                    AnimatedVisibility(visible = w != null, enter = fadeIn(), exit = fadeOut()) {
                        if (w != null) {
                            TipCard(
                                tip = w,
                                term = content.term(w.term),
                                isNewTerm = w.term != null && w.term !in learned,
                                haze = haze,
                                onAction = { a ->
                                    when (a) {
                                        is TipAction.Exposure -> controller.setExposureEv(a.ev)
                                        is TipAction.Zoom -> controller.setZoom(a.ratio)
                                    }
                                },
                                onTerm = { openTerm = it },
                                onSnooze = { coach.snooze(w.id) },
                            )
                        }
                    }
                    AnimatedVisibility(visible = good, enter = fadeIn(), exit = fadeOut()) {
                        GoodBadge(idle = pick.idle, haze = haze, onTerm = { id -> content.term(id)?.let { openTerm = it } })
                    }
                }

                toast?.let {
                    Box(
                        Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                            .glass(haze, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { Txt(it, Type.Label) }
                }
            }

            // 아래: 배율 칩
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                for (z in stops) Chip(zoomLabel(z), abs(z - zoom) < 0.05f) { controller.setZoom(z) }
            }

            Spacer(Modifier.weight(1f))

            // 아래: 용어 모음, 셔터, 처음 안내
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { LinkButton("용어 모음 " + learned.size, onClick = onOpenGlossary) }
                ShutterButton(good) {
                    controller.takePhoto(
                        onSaved = { toast = "저장했어요" },
                        onFail = { msg -> toast = msg },
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    LinkButton("처음 안내", color = Ink.TextSoft, onClick = onReplayOnboarding)
                }
            }
        }

        // 첫 실행 말풍선 (세 번 누르면 끝)
        if (hintStep >= 0) {
            CameraHints(hintStep) {
                if (hintStep >= 2) {
                    hintStep = -1
                    prefs.showCameraHints = false
                } else {
                    hintStep += 1
                }
            }
        }

        // 용어 카드
        val t = openTerm
        Sheet(
            visible = t != null,
            onDismiss = {
                if (t?.tryKind == TryKind.ISO || t?.tryKind == TryKind.SHUTTER) controller.clearManual()
                openTerm = null
            },
            haze = haze,
        ) {
            if (t != null) {
                LaunchedEffect(t.id) { onLearn(t.id) }
                val ex = exposure
                val mr = manual
                TermCard(
                    term = t,
                    controls = TryControls(
                        evIndex = evIndex,
                        evMin = ex?.minIndex ?: 0,
                        evMax = ex?.maxIndex ?: 0,
                        evStep = ex?.step ?: 0f,
                        onEvIndex = controller::setExposureIndex,
                        isoRange = mr?.let { it.iso.lower..it.iso.upper },
                        iso = info.iso,
                        onIso = controller::setManualIso,
                        shutterRangeNs = mr?.let { it.exposureNs.lower..it.exposureNs.upper },
                        shutterNs = info.exposureNs,
                        onShutter = controller::setManualExposure,
                        wb = wb,
                        onWb = controller::setWb,
                        zoom = zoom,
                        zoomStops = stops,
                        onZoom = controller::setZoom,
                        zoomLabel = ::zoomLabel,
                    ),
                    onClose = {
                        if (t.tryKind == TryKind.ISO || t.tryKind == TryKind.SHUTTER) controller.clearManual()
                        openTerm = null
                    },
                )
            }
        }
    }
}

/** ISO, 셔터, 밝기, 렌즈. 숫자를 누르면 그 용어 카드가 열린다 */
@Composable
private fun Readouts(iso: Int?, exposureNs: Long?, ev: Float, lensName: String, onTerm: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReadoutItem("ISO", iso?.toString() ?: "-") { onTerm("iso") }
        ReadoutItem("셔터", exposureNs?.let { shutterLabel(it) } ?: "-") { onTerm("shutter") }
        ReadoutItem("밝기", signed(ev)) { onTerm("exposure") }
        Spacer(Modifier.weight(1f))
        Box(Modifier.press { onTerm("lens") }.padding(vertical = 8.dp)) { Txt(lensName, Type.Meta) }
    }
}

@Composable
private fun ReadoutItem(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.press(onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, Type.Meta)
        HGap(4.dp)
        Txt(value, Type.Readout)
    }
}

/** 격자, 수평선, 음식 각도 원, 맞춤 모서리 */
@Composable
private fun Guides(scene: Scene, tiltDeg: Float, fromFlatDeg: Float, good: Boolean) {
    val corner by animateColorAsState(if (good) Ink.Good else Color.White.copy(alpha = 0.5f), label = "corner")
    val levelOk = abs(tiltDeg) < Signals.LEVEL_OK_DEG
    val flat = fromFlatDeg < 35f
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val stroke = 1.dp.toPx()
        // 3분할
        for (k in 1..2) {
            drawLine(Ink.Grid, Offset(w * k / 3f, 0f), Offset(w * k / 3f, h), stroke)
            drawLine(Ink.Grid, Offset(0f, h * k / 3f), Offset(w, h * k / 3f), stroke)
        }
        // 맞춤 모서리 (네 귀퉁이)
        val pad = 16.dp.toPx()
        val len = 28.dp.toPx()
        val cw = 3.dp.toPx()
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
        if (!flat && scene != Scene.FOOD) {
            // 수평선: 세상의 수평을 따라 기울어 보이는 선 + 가운데 고정 짧은 선
            val color = if (levelOk) Ink.Good else Ink.Warn
            val half = min(w, h) * 0.32f
            drawLine(Color.White.copy(alpha = 0.6f), Offset(c.x - half * 0.25f, c.y), Offset(c.x + half * 0.25f, c.y), 2.dp.toPx())
            rotate(tiltDeg, c) {
                drawLine(color, Offset(c.x - half, c.y), Offset(c.x - half * 0.3f, c.y), 2.dp.toPx())
                drawLine(color, Offset(c.x + half * 0.3f, c.y), Offset(c.x + half, c.y), 2.dp.toPx())
            }
        }
        if (scene == Scene.FOOD && fromFlatDeg < 35f) {
            // 음식 위에서 찍기: 기운 만큼 점이 원 밖으로 밀려난다
            val r = 36.dp.toPx()
            val ok = fromFlatDeg < 6f
            val col = if (ok) Ink.Good else Ink.Warn
            drawCircle(col, r, c, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
            val push = (fromFlatDeg / 35f).coerceIn(0f, 1f) * r * 1.6f
            drawCircle(col, 7.dp.toPx(), Offset(c.x, c.y + push))
        }
    }
}

/** 고쳐 볼 것 하나 */
@Composable
private fun TipCard(
    tip: Tip,
    term: Term?,
    isNewTerm: Boolean,
    haze: dev.chrisbanes.haze.HazeState,
    onAction: (TipAction) -> Unit,
    onTerm: (Term) -> Unit,
    onSnooze: () -> Unit,
) {
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    Column(Modifier.fillMaxWidth().glass(haze, shape).padding(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 8.dp).size(8.dp).clip(CircleShape).background(Ink.Warn))
            HGap(10.dp)
            Txt(tip.text, Type.Body, modifier = Modifier.weight(1f))
        }
        if (tip.why.isNotBlank()) {
            VGap(6.dp)
            Txt(tip.why, Type.Meta, modifier = Modifier.padding(start = 18.dp))
        }
        VGap(10.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (term != null) {
                Row(
                    Modifier.press { onTerm(term) }.clip(CircleShape)
                        .border(1.dp, if (isNewTerm) Ink.Primary else Ink.GlassLine, CircleShape)
                        .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt("(i)", Type.Meta, color = if (isNewTerm) Ink.Primary else Ink.TextSoft)
                    HGap(4.dp)
                    Txt(if (isNewTerm) term.name + " 새 용어" else term.name, Type.Meta, color = Ink.Text)
                }
            }
            Spacer(Modifier.weight(1f))
            LinkButton("괜찮아요", color = Ink.TextSoft, onClick = onSnooze)
            val a = tip.action
            if (a != null) {
                HGap(4.dp)
                PillButton(tip.actionLabel ?: "고치기", tone = Tone.PRIMARY, height = 40.dp) { onAction(a) }
            }
        }
    }
}

/** 다 맞았을 때 */
@Composable
private fun GoodBadge(idle: Tip?, haze: dev.chrisbanes.haze.HazeState, onTerm: (String) -> Unit) {
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    Column(Modifier.fillMaxWidth().glass(haze, shape).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Ink.Good))
            HGap(10.dp)
            Txt("좋아요, 찍으세요", Type.Label, color = Ink.Good)
        }
        if (idle != null) {
            VGap(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(idle.text, Type.Soft, modifier = Modifier.weight(1f).padding(start = 18.dp))
                idle.term?.let { id ->
                    HGap(8.dp)
                    InfoDot { onTerm(id) }
                }
            }
        }
    }
}

@Composable
private fun ShutterButton(good: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(if (good) Ink.Good else Color.White, label = "ring")
    Box(
        Modifier.press(onClick).size(76.dp).clip(CircleShape).border(4.dp, ring, CircleShape).padding(8.dp)
            .clip(CircleShape).background(Color.White),
    )
}

/** 첫 실행 말풍선 세 개. 아무 데나 누르면 다음 */
@Composable
private fun CameraHints(step: Int, onNext: () -> Unit) {
    val (text, align) = when (step) {
        0 -> "여기서 장면을 바꿔요. 장면마다 알려 주는 것이 달라요." to Alignment.TopStart
        1 -> "카메라가 지금 쓰는 값이에요. 숫자를 누르면 뜻이 나와요." to Alignment.TopStart
        else -> "안내는 여기 하나씩 떠요. 따라 하다가 모서리가 초록이 되면 찍으세요." to Alignment.Center
    }
    val top = when (step) {
        0 -> 64.dp
        1 -> 112.dp
        else -> 0.dp
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(step) { detectTapGestures { onNext() } }
            .safeDrawingPadding(),
    ) {
        Column(
            Modifier.align(align).padding(start = 16.dp, end = 16.dp, top = top)
                .clip(remember { SquircleShape(Radii.Field, Radii.SMOOTHING) })
                .background(Ink.Primary).padding(16.dp),
        ) {
            Txt(text, Type.Body, color = Ink.OnPrimary)
            VGap(8.dp)
            Txt("눌러서 다음 (" + (step + 1) + "/3)", Type.Meta, color = Ink.OnPrimary.copy(alpha = 0.7f))
        }
    }
}
