package com.personal.photocoach.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.extensions.ExtensionMode
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.personal.photocoach.camera.BindConfig
import com.personal.photocoach.camera.CameraController
import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.coach.Coach
import com.personal.photocoach.coach.Inputs
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Flash
import com.personal.photocoach.data.LayoutStyle
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.Prefs
import com.personal.photocoach.data.Ratio
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Term
import com.personal.photocoach.data.TimerSteps
import com.personal.photocoach.data.TipAction
import com.personal.photocoach.data.TryKind
import com.personal.photocoach.device.S25Ultra
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.sensors.Motion
import com.personal.photocoach.voice.Voice
import com.personal.photocoach.voice.VoiceCmd
import com.personal.photocoach.voice.VoiceParser
import com.personal.photocoach.voice.VoiceState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 핀치 배율: 손가락을 떼고 잠깐 지나면 지금 배율에서 다시 시작 */
private class Pinch {
    var target = 1f
    var at = 0L
}

/**
 * 카메라 화면 (활동은 세로 고정, 폰을 가로로 들면 아이콘과 안내 카드만 돌린다).
 * 화면 모양 셋 (설정에서 고른다):
 *  열린 화면: 미리보기를 끝까지 펼치고 단추만 띄운다. 위아래만 살짝 어둡게.
 *  섞은 화면: 미리보기는 끝까지, 위아래 단추 자리만 유리처럼 흐리게.
 *  틀 있는 화면: 미리보기를 둥근 틀에 넣고 단추는 틀 밖에.
 */
@Composable
fun CameraScreen(
    content: Content,
    prefs: Prefs,
    learned: Set<String>,
    onLearn: (String) -> Unit,
    onOpenGlossary: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    if (!granted) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Icon(Ic.PhotoCamera, tint = Ink.Primary, size = 40.dp)
            VGap(16.dp)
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
    val scope = rememberCoroutineScope()
    val controller = remember { CameraController(context) }
    val motion = remember { Motion(context) }
    val coach = remember { Coach(content.tips) }
    val shutterFx = remember { ShutterFeedback(context) }
    val voice = remember { Voice(context) }
    val parser = remember { VoiceParser(content.looks) }
    val haze = rememberHazeState()

    // 설정 화면에서 바꾸는 것 (이 화면에 들어올 때 한 번 읽는다)
    val layoutStyle = remember { prefs.layout }
    val feedback = remember { prefs.feedback }
    val showGrid = remember { prefs.grid }
    val showLevel = remember { prefs.level }
    val coachOn = remember { prefs.coach }
    val ultraHdr = remember { prefs.ultraHdr }
    val raw = remember { prefs.raw }
    val keepOriginal = remember { prefs.keepOriginal }

    DisposableEffect(Unit) {
        motion.start()
        onDispose {
            motion.stop()
            controller.release()
            shutterFx.release()
            voice.release()
        }
    }

    val info by controller.info.collectAsState()
    val stats by controller.stats.collectAsState()
    val zoom by controller.zoom.collectAsState()
    val zoomRange by controller.zoomRange.collectAsState()
    val exposure by controller.exposure.collectAsState()
    val evIndex by controller.exposureIndex.collectAsState()
    val manual by controller.manual.collectAsState()
    val manualOn by controller.manualOn.collectAsState()
    val wb by controller.wb.collectAsState()
    val kelvin by controller.kelvin.collectAsState()
    val focus by controller.focus.collectAsState()
    val pro by controller.pro.collectAsState()
    val bound by controller.bound.collectAsState()
    val busy by controller.busy.collectAsState()
    val voiceState by voice.state.collectAsState()
    val m by motion.state.collectAsState()

    var scene by remember { mutableStateOf(prefs.scene) }
    var mode by remember { mutableStateOf(CaptureMode.of(prefs.mode)) }
    var ratio by remember { mutableStateOf(prefs.ratio) }
    var flash by remember { mutableStateOf(prefs.flash) }
    var timer by remember { mutableIntStateOf(prefs.timer) }
    var look by remember { mutableStateOf(content.look(prefs.lookId)) }
    var amount by remember { mutableFloatStateOf(prefs.lookAmount) }
    var warmth by remember { mutableFloatStateOf(0f) }

    var pick by remember { mutableStateOf(Coach.Pick(null, null)) }
    var openTerm by remember { mutableStateOf<Term?>(null) }
    var showLooks by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var hintStep by remember { mutableIntStateOf(if (prefs.showCameraHints) 0 else -1) }
    var countdown by remember { mutableIntStateOf(0) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var focusAt by remember { mutableStateOf<Offset?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var voiceAsk by remember { mutableIntStateOf(0) }
    val pinch = remember { Pinch() }

    val ev = (exposure?.step ?: 0f) * evIndex
    val stops = S25Ultra.zoomStops.filter { it >= zoomRange.start - 0.01f && it <= zoomRange.endInclusive + 0.01f }
    val params = LookParams(look, amount, warmth)
    val landscape = m.holdDeg == 90 || m.holdDeg == 270

    // ---- 아이콘 돌리기: 가까운 쪽으로 돈다 (거꾸로 든 건 세로로 본다) ----
    var rotTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(m.holdDeg) {
        val want = when (m.holdDeg) {
            90 -> -90f
            270 -> 90f
            else -> 0f
        }
        var d = (want - rotTarget) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        rotTarget += d
    }
    val rot by animateFloatAsState(rotTarget, label = "rot")
    val quarter = when (m.holdDeg) {
        90 -> 3
        270 -> 1
        else -> 0
    }

    // ---- 카메라 묶기: 모드, 비율, 저장 형식이 바뀌면 다시 ----
    val cfg = BindConfig(mode, ratio, ultraHdr, raw)
    LaunchedEffect(previewView, cfg) {
        previewView?.let { controller.bind(owner, it, cfg) }
    }
    LaunchedEffect(flash) {
        controller.setFlash(flash)
        prefs.flash = flash
    }
    LaunchedEffect(bound) {
        val b = bound
        if (b.ready && b.mode.ext != ExtensionMode.NONE && b.mode != CaptureMode.PHOTO && !b.usingExtension) {
            toast = "이 폰이 " + b.mode.label + " 처리를 주지 않아서 기본 처리로 찍어요"
        }
    }

    // ---- 안내 고르기: 1초에 4번 ----
    val inputsNow by rememberUpdatedState(Inputs(stats, info, m, scene, zoom, ev, mode.id))
    val sceneNow by rememberUpdatedState(scene)
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            pick = coach.update(Signals.active(inputsNow), sceneNow)
        }
    }

    // 폰을 가로로 들면 사진도 가로로 저장
    LaunchedEffect(m.holdDeg) {
        val r = when (m.holdDeg) {
            90 -> Surface.ROTATION_270
            180 -> Surface.ROTATION_180
            270 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
        controller.setTargetRotation(r)
    }

    val good = pick.warning == null && stats != null
    LaunchedEffect(good) { if (good && coachOn) shutterFx.good(feedback) }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2200)
            toast = null
        }
    }
    LaunchedEffect(focusAt) {
        if (focusAt != null) {
            delay(1200)
            focusAt = null
        }
    }
    // 필름 알갱이가 움직이게
    var seed by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(look?.id, amount) {
        if ((look?.grain ?: 0f) > 0f && amount > 0f) {
            while (true) {
                delay(90)
                seed = (seed + 7.31f) % 997f
            }
        }
    }

    // ---- 바꾸기 ----
    fun setScene(s: Scene) {
        scene = s
        prefs.scene = s
    }

    fun setMode(next: CaptureMode) {
        if (mode == CaptureMode.PRO && next != CaptureMode.PRO) controller.resetPro()
        mode = next
        prefs.mode = next.id
    }

    fun setRatio(r: Ratio) {
        ratio = r
        prefs.ratio = r
    }

    fun setTimer(s: Int) {
        timer = s.coerceIn(0, 30)
        prefs.timer = timer
    }

    fun pickLook(l: Look?) {
        look = l
        prefs.lookId = l?.id ?: ""
        if (l != null && amount <= 0.05f) {
            amount = 1f
            prefs.lookAmount = 1f
        }
        // 정사각형 필름은 비율이 곧 그 시대 느낌이라 같이 바꾼다
        if (l?.ratio == "1:1") setRatio(Ratio.R1_1)
    }

    fun applySetup(l: Look) {
        l.mode?.let { setMode(CaptureMode.of(it)) }
        l.zoom?.let { controller.setZoom(it) }
        when (l.ratio) {
            "1:1" -> setRatio(Ratio.R1_1)
            "3:4" -> setRatio(Ratio.R3_4)
            "9:16" -> setRatio(Ratio.R9_16)
        }
        toast = "추천대로 바꿨어요"
    }

    fun onTipAction(a: TipAction) {
        when (a) {
            is TipAction.Exposure -> controller.setExposureEv(a.ev)
            is TipAction.Zoom -> controller.setZoom(a.ratio)
            is TipAction.Mode -> setMode(CaptureMode.of(a.id))
        }
    }

    fun takeNow() {
        shutterFx.shot(feedback)
        val l = look
        val p = LookParams(l, amount, warmth)
        controller.takePhoto(
            look = p,
            cinema = l?.cinemaRatio?.takeIf { amount > 0f },
            keepOriginal = keepOriginal,
            label = l?.id ?: "",
            onSaved = { toast = if (l != null && !p.isIdentity) l.title + " 색으로 저장했어요" else "저장했어요" },
            onFail = { msg -> toast = msg },
        )
    }

    fun shoot() {
        val running = timerJob
        if (running != null && running.isActive) {
            running.cancel()
            countdown = 0
            return
        }
        if (timer <= 0) {
            takeNow()
            return
        }
        timerJob = scope.launch {
            for (s in timer downTo 1) {
                countdown = s
                shutterFx.tick(feedback)
                delay(1000)
            }
            countdown = 0
            takeNow()
        }
    }

    fun runVoice(candidates: List<String>) {
        val cmds = candidates.asSequence().map { parser.parse(it) }.firstOrNull { it.isNotEmpty() }
        if (cmds == null) {
            toast = "\"" + candidates.first() + "\" 는 아직 못 알아들어요"
            return
        }
        for (c in cmds) {
            when (c) {
                is VoiceCmd.SetLook -> pickLook(c.look)
                VoiceCmd.ClearLook -> {
                    pickLook(null)
                    warmth = 0f
                }
                is VoiceCmd.Mode -> setMode(c.mode)
                is VoiceCmd.Zoom -> controller.setZoom(c.ratio)
                is VoiceCmd.Warm -> warmth = (warmth + 0.35f * c.dir).coerceIn(-1f, 1f)
                is VoiceCmd.Bright -> controller.setExposureEv(ev + 0.7f * c.dir)
                is VoiceCmd.Timer -> setTimer(c.seconds)
                is VoiceCmd.SetFlash -> flash = c.flash
                is VoiceCmd.SetRatio -> setRatio(c.ratio)
                is VoiceCmd.SetScene -> setScene(c.scene)
                VoiceCmd.Shoot -> Unit
            }
        }
        toast = parser.describe(cmds)
        if (cmds.any { it is VoiceCmd.Shoot }) {
            scope.launch {
                delay(700)
                shoot()
            }
        }
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) voiceAsk += 1 else toast = "마이크를 허용하면 말로 바꿀 수 있어요"
    }
    LaunchedEffect(voiceAsk) {
        if (voiceAsk > 0) voice.start { runVoice(it) }
    }
    LaunchedEffect(voiceState) {
        if (voiceState is VoiceState.Error) {
            delay(2500)
            voice.clearError()
        }
    }

    fun onMic() {
        when {
            voiceState is VoiceState.Listening -> voice.stop()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                voiceAsk += 1
            else -> askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun openTermById(id: String) {
        content.term(id)?.let { openTerm = it }
    }

    // ---- 화면 조각 ----
    val open = layoutStyle != LayoutStyle.FRAMED
    val iconBg = when (layoutStyle) {
        LayoutStyle.OPEN -> Color.Black.copy(alpha = 0.28f)
        LayoutStyle.MIXED -> Color.White.copy(alpha = 0.08f)
        LayoutStyle.FRAMED -> Ink.Muted
    }

    val topIcons: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconBtn(Ic.Settings, rot, bg = iconBg, onClick = onOpenSettings)
            IconBtn(
                when (flash) {
                    Flash.OFF -> Ic.FlashOff
                    Flash.AUTO -> Ic.FlashAuto
                    Flash.ON -> Ic.FlashOn
                },
                rot, bg = iconBg, active = flash != Flash.OFF,
            ) {
                flash = flash.next()
                toast = "플래시 " + flash.label
            }
            IconBtn(if (timer == 0) Ic.TimerOff else Ic.Timer, rot, bg = iconBg, active = timer > 0, badge = if (timer > 0) timer.toString() else null) {
                setTimer(TimerSteps.firstOrNull { it > timer } ?: 0)
                toast = if (timer == 0) "타이머 끔" else "타이머 " + timer + "초"
            }
            IconBtn(null, rot, bg = iconBg, text = ratio.label) {
                setRatio(ratio.next())
                toast = "비율 " + ratio.label
            }
            IconBtn(Ic.MenuBook, rot, bg = iconBg, badge = learned.size.toString(), onClick = onOpenGlossary)
        }
    }

    val readouts: @Composable () -> Unit = {
        Readouts(
            iso = info.iso,
            exposureNs = info.exposureNs,
            ev = ev,
            lensName = S25Ultra.lensFor(zoom).name,
            onTerm = ::openTermById,
        )
    }

    // 안내 카드 (세로면 아래, 가로면 사람 눈 기준 아래 = 폰의 옆)
    val tipArea: @Composable (Modifier) -> Unit = { mod ->
        Column(mod) {
            val w = pick.warning
            AnimatedVisibility(visible = coachOn && w != null && voiceState == VoiceState.Idle, enter = fadeIn(), exit = fadeOut()) {
                if (w != null) {
                    TipCard(
                        tip = w,
                        term = content.term(w.term),
                        isNewTerm = w.term != null && w.term !in learned,
                        haze = haze,
                        onAction = ::onTipAction,
                        onTerm = { openTerm = it },
                        onSnooze = { coach.snooze(w.id) },
                    )
                }
            }
            AnimatedVisibility(visible = coachOn && good && voiceState == VoiceState.Idle, enter = fadeIn(), exit = fadeOut()) {
                GoodBadge(idle = pick.idle, haze = haze, onTerm = ::openTermById, onAction = ::onTipAction)
            }
            AnimatedVisibility(visible = voiceState != VoiceState.Idle, enter = fadeIn(), exit = fadeOut()) {
                VoiceCard(voiceState, haze) { voice.stop() }
            }
        }
    }

    val zoomBar: @Composable () -> Unit = {
        ZoomBar(zoom = zoom, range = zoomRange, stops = stops, rot = rot, onZoom = controller::setZoom)
    }

    val proPanel: @Composable () -> Unit = {
        AnimatedVisibility(visible = mode == CaptureMode.PRO, enter = fadeIn(), exit = fadeOut()) {
            ProPanel(
                c = controller,
                v = ProValues(info, manual, manualOn, exposure, evIndex, wb, kelvin, focus, pro),
                haze = haze,
                modifier = Modifier.padding(horizontal = 12.dp),
                onTerm = ::openTermById,
            )
        }
    }

    val bottomRow: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                LookButton(look = look, active = !params.isIdentity, rot = rot, bg = iconBg) { showLooks = true }
            }
            ShutterButton(good = good && coachOn, busy = busy, countdown = countdown, onClick = ::shoot)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                IconBtn(Ic.Mic, rot, bg = iconBg, size = 52.dp, active = voiceState is VoiceState.Listening, onClick = ::onMic)
            }
        }
    }

    // 미리보기 (색감 셰이더, 누르면 초점, 두 손가락으로 배율)
    val preview: @Composable (Modifier) -> Unit = { mod ->
        Box(
            mod
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        controller.focusAt(o.x, o.y)
                        focusAt = o
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zc, _ ->
                        val now = System.currentTimeMillis()
                        if (now - pinch.at > 300) pinch.target = controller.zoom.value
                        pinch.at = now
                        val r = controller.zoomRange.value
                        pinch.target = (pinch.target * zc).coerceIn(r.start, r.endInclusive)
                        controller.setZoom(pinch.target)
                    }
                },
        ) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        // TextureView 방식이어야 위 유리 패널이 뒤를 흐리게 비추고, 색감 셰이더가 먹는다
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }.also { previewView = it }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(haze)
                    .graphicsLayer {
                        renderEffect = if (params.isIdentity) {
                            null
                        } else {
                            LookShader.previewEffect(params, size.width, size.height, seed).asComposeRenderEffect()
                        }
                    },
            )
            Guides(
                scene = scene,
                tiltDeg = m.tiltDeg,
                fromFlatDeg = m.fromFlatDeg,
                holdDeg = m.holdDeg,
                good = good && coachOn,
                grid = showGrid,
                level = showLevel,
                lookGuide = look?.guide?.takeIf { amount > 0f },
                cinema = look?.cinemaRatio?.takeIf { amount > 0f },
            )
            focusAt?.let { FocusRing(it) }
            // 가로로 들었을 때 안내 카드: 사람 눈 기준 아래쪽
            if (landscape) {
                Box(
                    Modifier.fillMaxSize().padding(12.dp),
                    contentAlignment = if (m.holdDeg == 90) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    tipArea(Modifier.rotateLayout(quarter).widthIn(max = 420.dp))
                }
            } else if (!open) {
                tipArea(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp))
            }
        }
    }

    val ar = if (ratio == Ratio.FULL) null else ratio.w.toFloat() / ratio.h

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (open) {
            // ---- 열린 화면, 섞은 화면 ----
            val pmod = if (ar == null) {
                Modifier.fillMaxSize()
            } else {
                Modifier.statusBarsPadding().padding(top = 56.dp).fillMaxWidth().aspectRatio(ar)
            }
            preview(pmod.align(Alignment.TopCenter))

            // 위
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .then(
                        if (layoutStyle == LayoutStyle.MIXED) {
                            Modifier.glass(haze, RectangleShape)
                        } else {
                            Modifier.background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                        },
                    )
                    .statusBarsPadding(),
            ) {
                topIcons()
                SceneChips(scene, onScene = ::setScene)
                readouts()
            }

            // 아래
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            ) {
                if (!landscape) tipArea(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
                proPanel()
                Column(
                    Modifier.fillMaxWidth()
                        .then(
                            if (layoutStyle == LayoutStyle.MIXED) {
                                Modifier.glass(haze, RectangleShape)
                            } else {
                                Modifier.background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                            },
                        )
                        .navigationBarsPadding()
                        .padding(top = 4.dp),
                ) {
                    zoomBar()
                    ModeBar(mode, onMode = ::setMode)
                    bottomRow()
                }
            }
        } else {
            // ---- 틀 있는 화면 ----
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                topIcons()
                SceneChips(scene, onScene = ::setScene)
                readouts()
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    val shape = remember { SquircleShape(Radii.Card, Radii.SMOOTHING) }
                    preview(
                        (if (ar == null) Modifier.fillMaxSize() else Modifier.aspectRatio(ar))
                            .clip(shape),
                    )
                }
                proPanel()
                Spacer(Modifier.height(4.dp))
                zoomBar()
                ModeBar(mode, onMode = ::setMode)
                bottomRow()
            }
        }

        // 알림 한 줄
        AnimatedVisibility(
            visible = toast != null,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                Modifier.rotateLayout(quarter).widthIn(max = 360.dp).glass(haze, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) { Txt(toast ?: "", Type.Label) }
        }

        // 첫 실행 말풍선
        if (hintStep >= 0) {
            CameraHints(hintStep) {
                if (hintStep >= CAMERA_HINT_COUNT - 1) {
                    hintStep = -1
                    prefs.showCameraHints = false
                } else {
                    hintStep += 1
                }
            }
        }

        // 색감 시트
        Sheet(visible = showLooks, onDismiss = { showLooks = false }, haze = haze) {
            LooksContent(
                looks = content.looks,
                current = look,
                amount = amount,
                warmth = warmth,
                onPick = ::pickLook,
                onAmount = { a ->
                    amount = a
                    prefs.lookAmount = a
                },
                onWarmth = { w -> warmth = w },
                onApplySetup = ::applySetup,
                onTerm = ::openTermById,
                onClose = { showLooks = false },
            )
        }

        // 용어 카드
        val t = openTerm
        val closeTerm = {
            if (mode != CaptureMode.PRO && (t?.tryKind == TryKind.ISO || t?.tryKind == TryKind.SHUTTER)) controller.clearManual()
            openTerm = null
        }
        Sheet(visible = t != null, onDismiss = closeTerm, haze = haze) {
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
                        kelvinRange = pro.kelvin,
                        kelvin = kelvin,
                        onKelvin = controller::setKelvin,
                    ),
                    onClose = closeTerm,
                )
            }
        }
    }
}

/** 왼쪽 아래 색감 단추: 팔레트 + 지금 색감 해 */
@Composable
private fun LookButton(look: Look?, active: Boolean, rot: Float, bg: Color, onClick: () -> Unit) {
    Row(
        Modifier.press(onClick).clip(CircleShape).background(if (active) Ink.Secondary else bg)
            .padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.graphicsLayer { rotationZ = rot }) {
            Icon(Ic.Palette, tint = if (active) Ink.Primary else Ink.Text, size = 22.dp)
        }
        Spacer(Modifier.size(6.dp))
        Txt(
            if (look != null && active) look.year.toString() else "색감",
            Type.Label,
            color = if (active) Ink.Primary else Ink.Text,
            maxLines = 1,
        )
    }
}
