package com.personal.photocoach.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.extensions.ExtensionMode
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.personal.photocoach.camera.BindConfig
import com.personal.photocoach.camera.BoundState
import com.personal.photocoach.camera.CameraController
import com.personal.photocoach.camera.CameraSetup
import com.personal.photocoach.camera.CaptureInfo
import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.camera.Comparison
import com.personal.photocoach.camera.ExposureRange
import com.personal.photocoach.camera.FrameStats
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.ManualRange
import com.personal.photocoach.camera.PhotoMetaReader
import com.personal.photocoach.camera.PostProcess
import com.personal.photocoach.camera.ProCaps
import com.personal.photocoach.camera.ShotNews
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.camera.ShutterKeys
import com.personal.photocoach.camera.Trouble
import com.personal.photocoach.camera.WbPreset
import com.personal.photocoach.camera.streaming
import com.personal.photocoach.camera.untilNewPicture
import com.personal.photocoach.coach.Aim
import com.personal.photocoach.coach.Coach
import com.personal.photocoach.coach.Cut
import com.personal.photocoach.coach.Glow
import com.personal.photocoach.coach.Habits
import com.personal.photocoach.coach.Inputs
import com.personal.photocoach.coach.PhotoMeta
import com.personal.photocoach.coach.Recipe
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.coach.Spot
import com.personal.photocoach.coach.SpotMood
import com.personal.photocoach.coach.guideZoom
import com.personal.photocoach.coach.lookBack
import com.personal.photocoach.coach.recipeOf
import com.personal.photocoach.coach.roomToZoom
import com.personal.photocoach.color.ColorLabPanel
import com.personal.photocoach.color.Grade
import com.personal.photocoach.color.LutShader
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Flash
import com.personal.photocoach.data.LabelStyle
import com.personal.photocoach.data.LayoutStyle
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.LookMemory
import com.personal.photocoach.data.Prefs
import com.personal.photocoach.data.Ratio
import com.personal.photocoach.data.Scene
import com.personal.photocoach.data.Term
import com.personal.photocoach.data.TimerSteps
import com.personal.photocoach.data.TipAction
import com.personal.photocoach.data.TryKind
import com.personal.photocoach.data.UiLevel
import com.personal.photocoach.device.S25Ultra
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.sensors.Motion
import com.personal.photocoach.voice.Voice
import com.personal.photocoach.voice.VoiceCmd
import com.personal.photocoach.voice.VoiceParser
import com.personal.photocoach.voice.VoiceState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 타이머로 세 장을 찍을 때 장과 장 사이. 눈을 한 번 깜박이고 다시 뜰 만큼 */
private const val BURST_MS = 900L

/** [ms] 를 비우면 버튼이 있는 알림은 5.5초, 글만 있는 알림은 읽을 만큼(짧아도 2.4초) 띄운다 */
private class Notice(val text: String, val label: String? = null, ms: Long? = null, val bad: Boolean = false, val action: (() -> Unit)? = null) {
    val ms: Long = ms ?: if (action != null) 5500L else maxOf(2400L, text.length * 120L)
}

/** 핀치 배율: 손가락을 떼고 잠깐 지나면 지금 배율에서 다시 시작 */
private class Pinch {
    var target = 1f
    var at = 0L
}

/** 설정이나 용어 모음에 다녀와도 이어지는 것. [MainActivity] 가 들고 있는다 */
class CameraMemory {
    /** 자리를 바꿔 더 찍는 중이면 지금까지 모은 사진 */
    var series by mutableStateOf<List<Uri>?>(null)
    /** 마지막으로 찍은 사진의 돌아보기 */
    var last: ShotInfo? = null
    /** 안내를 따라 잠깐 바꾼 촬영 모드. 직접 고른 것(prefs)이 아니라서 앱을 껐다 켜면 남지 않는다 */
    var mode: String? = null
    /** 다른 화면에 다녀오는 동안 들고 있는 배율, 밝기, 프로 값 */
    var setup: CameraSetup? = null
    private var leftAt = 0L

    /** 카메라 화면을 떠났다. 이미 떠나 있었으면 처음 떠난 때를 그대로 둔다 */
    fun leave(now: Long = SystemClock.elapsedRealtime()) {
        if (leftAt == 0L) leftAt = now
    }

    /** 돌아왔다. 떠난 지 오래됐으면 잠깐 바꿔 둔 것을 잊고 true 를 준다. 아까 일을 잊고 찍으면 사진이 엉뚱한 배율과 밝기로 나온다 */
    fun backLate(now: Long = SystemClock.elapsedRealtime()): Boolean {
        val late = leftAt != 0L && now - leftAt >= LATE_MS
        leftAt = 0L
        if (late) {
            mode = null
            setup = null
        }
        return late
    }

    companion object {
        /** 갤러리를 보거나 답장을 하고 돌아오는 시간보다 넉넉히 */
        const val LATE_MS = 10 * 60_000L
    }
}

/*
 * 카메라 화면의 상태를 묶어 둔 것들. 하나하나 화면 함수 안에 두면 함수가 너무 커져서, 도구가 만든 코드를
 * 안드로이드가 거부한다(앱이 켜지자마자 꺼진다. 12-28). 새 상태도 여기에 넣는다. 빌드가 tools/check_dex.py 로 잰다.
 */

/** 설정 화면에서 바꾸는 것. 카메라 화면에 들어올 때 한 번 읽는다 */
private class CameraOptions(prefs: Prefs) {
    val layoutStyle = prefs.layout
    val labelPref = prefs.labelStyle
    val feedback = prefs.feedback
    val feel = prefs.feel
    val showGrid = prefs.grid
    val showLevel = prefs.level
    val showHistogram = prefs.histogram
    val coachOn = prefs.coach
    val weatherOn = prefs.weather
    val ultraHdr = prefs.ultraHdr
    val raw = prefs.raw
    val keepOriginal = prefs.keepOriginal
    val liveThumbs = prefs.liveThumbs
    val placeOn = prefs.placeNudge
}

/** 카메라 화면 위에 무엇이 열려 있나 */
private class CameraSheets {
    var openTerm by mutableStateOf<Term?>(null)
    var showLooks by mutableStateOf(false)
    /** 색감 띠: 화면을 가리지 않고 옆으로 넘기며 고른다 */
    var strip by mutableStateOf(false)
    var review by mutableStateOf<ShotInfo?>(null)
    /** 돌아보기에서 연 고치기를 닫으면 돌아갈 곳. 다른 사진을 고르면 비운다 */
    var backTo by mutableStateOf<ShotInfo?>(null)
    /** 돌아보기에서 연 용어를 닫으면 돌아갈 곳 */
    var termFrom by mutableStateOf<ShotInfo?>(null)
    var picked by mutableStateOf<PickedPhoto?>(null)
    /** 주인공 살리기로 연 사진 */
    var spot by mutableStateOf<Uri?>(null)
    /** 색감을 입혀 볼 찍은 사진 */
    var recolor by mutableStateOf<Uri?>(null)
    /** 바로 세우고 자를 사진과, 센서로 아는 각도 */
    var cutting by mutableStateOf<Pair<Uri, Float?>?>(null)
    /** 방금 만든 결과 카드 */
    var made by mutableStateOf<Uri?>(null)
    var cutSaving by mutableStateOf(false)
    var recolorSaving by mutableStateOf(false)
    var spotSaving by mutableStateOf(false)
    var cardSaving by mutableStateOf(false)
    var compared by mutableStateOf<List<Uri>?>(null)
    /** 화면 가득 크게 보는 사진 */
    var zoomed by mutableStateOf<Uri?>(null)
    var comparing by mutableStateOf(false)
    var labOpen by mutableStateOf(false)
    /** 열린 시트에서 저장하지 못한 까닭. 알림은 시트에 가려 보이지 않으니 시트 안에 적는다. 다른 사진을 열거나 다시 저장하면 지운다 */
    var unsaved by mutableStateOf<String?>(null)
    /** 색감 시트에서 '원래대로'를 누른 다음 되살릴 것. 다른 것을 고르거나 시트를 닫으면 비운다 */
    var undoReset by mutableStateOf<(() -> Unit)?>(null)
    var opening by mutableStateOf(false)
    var split by mutableFloatStateOf(0.5f)
    /** 고친 사진을 저장하는 중 */
    val fixing get() = spotSaving || recolorSaving || cutSaving || cardSaving
    /** 다른 버튼을 모두 치우고 화면만 보이는 때 */
    val clear get() = comparing || labOpen
    /** 카메라를 가리는 것이 있나 */
    val covered get() = clear || showLooks || openTerm != null || review != null || picked != null || spot != null || compared != null || recolor != null || cutting != null || made != null || zoomed != null
}

/** 찍는 순간의 움직임과 마지막 사진 (Moves.kt) */
private class Roll {
    var shots by mutableIntStateOf(0)
    var lastShot by mutableStateOf<LastShot?>(null)
    var landed by mutableIntStateOf(0)
    var flying by mutableStateOf<LastShot?>(null)
    /** 오래 여는 사진(야간, 긴 셔터)을 찍는 중 */
    var slowShot by mutableStateOf(false)
    /** 셔터막이 다시 열린 사진의 차례 */
    var opened by mutableIntStateOf(0)
    var previewAt by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var lastAt by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var print by mutableStateOf<Print?>(null)
    /** 저장한 것과 못 한 것의 차례. 앞 사진의 색 입히기가 더 늦게 끝나도 화면이 뒤로 가지 않게 한다 */
    val news = ShotNews()
    /** 카메라가 앞 사진을 넘겨주는 사이에 또 누른 때 */
    val again = longArrayOf(0L)
    val heldLast = arrayOfNulls<LastShot>(1)
    /** 타이머로 세 장 가운데 둘째, 셋째 장을 찍는 중 */
    val bursting = booleanArrayOf(false)
}

/** 카메라가 알려 주는 지금 값 */
private class CameraNow(
    info: State<CaptureInfo>,
    stats: State<FrameStats?>,
    zoom: State<Float>,
    zoomRange: State<ClosedFloatingPointRange<Float>>,
    exposure: State<ExposureRange?>,
    evIndex: State<Int>,
    manual: State<ManualRange?>,
    manualOn: State<Boolean>,
    wb: State<WbPreset>,
    kelvin: State<Int?>,
    focus: State<Float?>,
    pro: State<ProCaps>,
    bound: State<BoundState>,
    trouble: State<Trouble?>,
    busy: State<Boolean>,
    capturing: State<Boolean>,
    ready: State<Boolean>,
) {
    val info by info
    val stats by stats
    val zoom by zoom
    val zoomRange by zoomRange
    val exposure by exposure
    val evIndex by evIndex
    val manual by manual
    val manualOn by manualOn
    val wb by wb
    val kelvin by kelvin
    val focus by focus
    val pro by pro
    val bound by bound
    val trouble by trouble
    val busy by busy
    val capturing by capturing
    val ready by ready
}

@Composable
private fun cameraNow(c: CameraController): CameraNow {
    val info = c.info.collectAsState()
    val stats = c.stats.collectAsState()
    val zoom = c.zoom.collectAsState()
    val zoomRange = c.zoomRange.collectAsState()
    val exposure = c.exposure.collectAsState()
    val evIndex = c.exposureIndex.collectAsState()
    val manual = c.manual.collectAsState()
    val manualOn = c.manualOn.collectAsState()
    val wb = c.wb.collectAsState()
    val kelvin = c.kelvin.collectAsState()
    val focus = c.focus.collectAsState()
    val pro = c.pro.collectAsState()
    val bound = c.bound.collectAsState()
    val trouble = c.trouble.collectAsState()
    val busy = c.busy.collectAsState()
    val capturing = c.capturing.collectAsState()
    val ready = c.ready.collectAsState()
    return remember(c) { CameraNow(info, stats, zoom, zoomRange, exposure, evIndex, manual, manualOn, wb, kelvin, focus, pro, bound, trouble, busy, capturing, ready) }
}

/**
 * 카메라 화면 (활동은 세로 고정).
 * 화면 모양 넷 (설정에서 고른다):
 *  열린 화면: 미리보기를 끝까지 펼치고 단추는 상자 없이 띄운다. 위아래만 살짝 어둡게.
 *  틀 있는 화면: 미리보기를 둥근 틀에 넣고 단추는 틀 밖 알약 상자에.
 *  필름 카메라: 단추를 모두 아래에 모은다 (FilmBody).
 *  투명한 화면: 열린 화면에서 색과 상자를 빼고 꼭 쓰는 것만 남긴다. 나머지는 '더 보기'를 눌러야 나온다.
 * 상자(유리 카드)는 안내 카드, 알림, 시트처럼 글을 읽는 것에만 쓴다.
 *
 * 폰을 가로로 들면 (기본 카메라처럼):
 *  셔터, 배율, 모드, 위 아이콘은 폰 기준 자리를 지키고 글자와 아이콘만 바로 세운다.
 *  장면 칩, 숫자, 안내 카드, 프로 패널은 위아래 단추 사이를 가로 화면으로 돌려 그 안에 다시 놓는다.
 *  색감, 용어 시트는 셔터 쪽 옆에서 나온다.
 */
@Composable
fun CameraScreen(
    content: Content,
    prefs: Prefs,
    learned: Set<String>,
    onLearn: (String) -> Unit,
    /** 카메라에서 해 보는 중인 용어. 다른 화면에 다녀와도 이어지게 밖에서 들고 있다 */
    mission: Term?,
    onMission: (Term?) -> Unit,
    memory: CameraMemory,
    onOpenGlossary: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVlog: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    if (!granted) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Icon(Ic.PhotoCamera, tint = Ink.Primary, size = 40.dp)
            VGap(16.dp)
            Txt("카메라를 허용해 주세요", Type.Display)
            VGap(12.dp)
            Txt("촬영하려면 카메라 권한이 필요해요. 허용 창이 뜨지 않으면 앱 설정의 권한에서 카메라를 켜 주세요.", Type.Body, color = Ink.TextSoft)
            VGap(24.dp)
            PillButton("카메라 허용하기", Modifier.fillMaxWidth(), tone = Tone.PRIMARY) {
                ask.launch(Manifest.permission.CAMERA)
            }
            VGap(8.dp)
            LinkButton("앱 설정 열기") { appSettings(context) }
        }
        return
    }
    CompositionLocalProvider(LocalTermName provides { id -> content.term(id)?.name }) {
        CameraStage(content, prefs, learned, onLearn, mission, onMission, memory, onOpenGlossary, onOpenSettings, onOpenVlog)
    }
}

private fun appSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
}

/** 카메라 화면을 떠날 때(다른 화면으로 가거나 앱을 내릴 때)와 앱으로 돌아왔을 때를 알린다 */
@Composable
private fun AwayWatch(owner: LifecycleOwner, onLeave: () -> Unit, onBack: () -> Unit) {
    val leave by rememberUpdatedState(onLeave)
    val back by rememberUpdatedState(onBack)
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_START) back() else if (e == Lifecycle.Event.ON_STOP) leave()
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            leave()
        }
    }
}

/** 카메라를 허락한 다음의 화면 */
@Composable
private fun CameraStage(
    content: Content,
    prefs: Prefs,
    learned: Set<String>,
    onLearn: (String) -> Unit,
    /** 카메라에서 해 보는 중인 용어. 다른 화면에 다녀와도 이어지게 밖에서 들고 있다 */
    mission: Term?,
    onMission: (Term?) -> Unit,
    memory: CameraMemory,
    onOpenGlossary: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVlog: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val controller = remember {
        CameraController(context).also {
            val late = memory.backLate()
            // 해 보기는 처음 값에서 시작한다
            val setup = memory.setup?.takeIf { !late && mission == null }
            if (setup != null && (setup.pro == null || prefs.mode == CaptureMode.PRO.id)) it.resume(setup)
            memory.setup = null
        }
    }
    val cam = cameraNow(controller)
    val opt = remember { CameraOptions(prefs) }
    val up = remember { CameraSheets() }
    val roll = remember { Roll() }
    val motion = remember { Motion(context) }
    val barometer = remember { com.personal.photocoach.sensors.Barometer(context) }
    val coach = remember { Coach(content.tips) }
    val shutterFx = remember { ShutterFeedback(context) }
    val voice = remember { Voice(context) }
    val parser = remember { VoiceParser(content.looks) }
    val haze = rememberHazeState()

    // 설정 화면에서 바꾸는 것 (이 화면에 들어올 때 한 번 읽는다)
    var uiLevel by remember { mutableStateOf(prefs.uiLevel) }
    val labelStyle = opt.labelPref.at(uiLevel)

    var countdown by remember { mutableIntStateOf(0) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var voiceJob by remember { mutableStateOf<Job?>(null) }
    fun cancelTimer() {
        voiceJob?.cancel()
        timerJob?.cancel()
        countdown = 0
    }
    /** 투명한 화면. '더 보기'([more])를 누르기 전에는 꼭 쓰는 것만([few]) */
    val bare = opt.layoutStyle == LayoutStyle.PLAIN
    var more by remember { mutableStateOf(false) }
    val few = bare && !more
    // 나중에 적은 뒤로 가기가 먼저 듣는다. 타이머나 구도처럼 하던 일을 먼저 멈추고, 버튼을 접는 것은 맨 나중이다
    BackHandler(enabled = bare && more) { more = false }
    BackHandler(countdown > 0) { cancelTimer() }
    // 해 보는 중에 뒤로 가면 앱이 닫히지 않고 해 보기만 그만둔다
    BackHandler(mission != null && countdown == 0) { onMission(null) }
    // 30초 타이머는 화면이 꺼지는 시간보다 길 수 있다
    KeepAwake(countdown > 0)

    // 센서는 화면이 보일 때만 (홈으로 나가면 끈다: 50Hz 로 계속 돌면 배터리를 먹는다)
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> {
                    motion.start()
                    if (opt.weatherOn) barometer.start()
                }
                Lifecycle.Event.ON_STOP -> {
                    cancelTimer()
                    motion.stop()
                    barometer.stop()
                    // 화면을 떠나면 듣기도 멈춘다 (안드로이드 11+ 는 뒤에서 마이크를 막는다)
                    voice.cancel()
                }
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            motion.stop()
            barometer.stop()
            controller.release()
            shutterFx.release()
            voice.release()
        }
    }

    // 밝기 값은 프레임마다 바뀐다. 화면 전체는 '들어왔는지'만 본다
    val hasStats by remember { derivedStateOf { cam.stats != null } }
    var notice by remember { mutableStateOf<Notice?>(null) }
    fun notifyUser(text: String) { notice = Notice(text) }
    // 저장 중 뒤로가기로 앱이 뒤로 가면 카메라가 닫혀 사진이 빠질 수 있다 (시트가 열려 있으면 시트가 먼저 닫힌다)
    // 타이머가 세는 동안에는 뒤로 가기가 타이머를 멈춘다
    BackHandler(cam.busy && countdown == 0) { notifyUser("사진을 저장하고 있어요. 잠깐만요.") }
    // 듣는 동안 소리 크기가 1초에도 여러 번 바뀐다. 화면 전체는 '듣고 있나'만 보고, 크기는 듣기 카드 안에서만 읽는다
    val voiceRaw = voice.state.collectAsState()
    val voiceIdle by remember { derivedStateOf { voiceRaw.value == VoiceState.Idle } }
    val listening by remember { derivedStateOf { voiceRaw.value is VoiceState.Listening } }
    val voiceError by remember { derivedStateOf { voiceRaw.value as? VoiceState.Error } }
    val motionState = motion.state.collectAsState()
    val hold by remember { derivedStateOf { motionState.value.holdDeg } }
    // 기울기는 손떨림만으로도 쉬지 않고 바뀐다. 수평선을 그릴 때만 읽는다 (Guides)
    val tilt = remember { derivedStateOf { motionState.value.tiltDeg } }
    val fromFlat = remember { derivedStateOf { motionState.value.fromFlatDeg } }
    val lookingUp by remember { derivedStateOf { motionState.value.elevDeg > Signals.RADIAL_DEG } }

    // 해 보는 중이면 처음부터 그 장면과 모드로 연다. 열고 나서 바꾸면 카메라를 두 번 켠다
    var scene by remember { mutableStateOf(mission?.goScene ?: prefs.scene) }
    var mode by remember { mutableStateOf(CaptureMode.of(mission?.goMode ?: memory.mode ?: prefs.mode)) }
    var ratio by remember { mutableStateOf(prefs.ratio) }
    var flash by remember { mutableStateOf(prefs.flash) }
    var timer by remember { mutableIntStateOf(prefs.timer) }
    var look by remember { mutableStateOf(content.look(prefs.lookId)) }
    var amount by remember { mutableFloatStateOf(prefs.lookAmount) }
    var texture by remember { mutableFloatStateOf(prefs.lookTexture) }
    var warmth by remember { mutableFloatStateOf(prefs.lookWarmth) }
    var keepSkin by remember { mutableStateOf(prefs.keepSkin) }
    fun warm(w: Float) {
        warmth = w.coerceIn(-1f, 1f)
        prefs.lookWarmth = warmth
    }

    var pick by remember { mutableStateOf(Coach.Pick(null, null)) }
    val framing = remember { GuideSession() }
    var favorites by remember { mutableStateOf(LookMemory.favorites(prefs.favoriteLooks)) }
    var spotMood by remember { mutableStateOf(prefs.spotMood) }
    BackHandler(up.fixing && countdown == 0) { notifyUser("사진을 저장하고 있어요. 잠깐만요.") }
    var crowd by remember { mutableStateOf(false) }
    val film = opt.layoutStyle == LayoutStyle.CAMERA
    // 찍는 순간의 움직임과 마지막 사진 (Moves.kt)
    /** 갤러리에서 지웠거나 새 사진(주인공 살리기, 결과 카드)이 생겼을 수 있으니 저장된 것 가운데 마지막 것으로 맞춘다 */
    suspend fun findLast() {
        val at = roll.shots
        val uri = newestPhoto(context)
        val same = uri != null && roll.lastShot?.uri?.lastPathSegment == uri.lastPathSegment
        if (same) return
        val image = uri?.let { smallPhoto(context, it) }
        // 찾는 사이에 새로 찍었으면 그 사진이 마지막이다
        if (at == roll.shots && !controller.busy.value) roll.lastShot = image?.let { LastShot(at, uri, it, memory.last?.takeIf { k -> k.uri.lastPathSegment == uri.lastPathSegment }) }
    }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { if (!controller.busy.value) findLast() }
    }
    // 지난번에 앱이 꺼져 못 입힌 색을 마저 입혔으면, 왼쪽 아래의 작은 사진도 그것으로 바꾼다
    val caughtUp by CameraController.caughtUp.collectAsState()
    LaunchedEffect(caughtUp) { if (caughtUp > 0) findLast() }
    BackHandler(framing.active && countdown == 0) { framing.toggle() }
    BackHandler(up.strip && countdown == 0) { up.strip = false }
    // 자리를 바꿔 찍는 중에 뒤로 가면 앱이 닫히며 모은 사진을 잃는다. 그것만 멈춘다
    BackHandler(memory.series != null && !cam.busy && countdown == 0) {
        memory.series = null
        notifyUser(content.series.getValue("stopped"))
    }
    // 색 만들기: 카메라 화면을 보며 만지도록 다른 단추를 모두 치운다
    var grade by remember { mutableStateOf(Grade.parse(prefs.grade)) }
    var mine by remember { mutableStateOf(Grade.list(prefs.myGrades)) }
    BackHandler(up.labOpen) { up.labOpen = false }
    LaunchedEffect(grade) {
        delay(400)
        prefs.grade = if (grade.isIdentity) "" else grade.json().toString()
    }
    // 만진 뒤 0.4초 안에 화면을 떠나면(2초 영상, 설정) 위 저장이 취소된다. 떠날 때 한 번 더 저장
    DisposableEffect(Unit) {
        onDispose { prefs.grade = if (grade.isIdentity) "" else grade.json().toString() }
    }
    val moveSplit: (Float) -> Unit = { up.opening = false; up.split = it }
    BackHandler(up.comparing) { up.comparing = false }
    // 색감 목록은 우표 그림이 기본. 설정에서 켜면 시트를 열 때 지금 화면 한 장을 작게 떠서 색감마다 입혀 본다
    val thumbs = remember { mutableStateMapOf<String, ImageBitmap>() }
    var proTab by rememberSaveable { mutableStateOf(ProTab.ISO) }
    var focusAt by remember { mutableStateOf<Offset?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var voiceAsk by remember { mutableIntStateOf(0) }
    val pinch = remember { Pinch() }
    // 가로로 들었을 때 가운데 칸을 잡으려고 재 두는 자리 (화면 맨 위 기준 픽셀)
    var topEdge by remember { mutableFloatStateOf(0f) }
    var bottomEdge by remember { mutableFloatStateOf(0f) }
    var rootH by remember { mutableFloatStateOf(0f) }

    // 밝기를 끄는 동안 화면 전체를 다시 짜지 않게, 쓰는 곳에서만 읽는다
    val evNow = remember { derivedStateOf { (cam.exposure?.step ?: 0f) * cam.evIndex } }
    // 같은 값이면 같은 것을 넘긴다. 새로 만들면 배율 띠와 배경이 쓸데없이 다시 그려진다
    val stops = remember(cam.zoomRange) { S25Ultra.zoomStops.filter { it >= cam.zoomRange.start - 0.01f && it <= cam.zoomRange.endInclusive + 0.01f } }
    val params = remember(look, amount, warmth, texture, grade, keepSkin) { LookParams(look, amount, warmth, texture, grade, keepSkin) }
    /** 미리보기에 입힌 만든 색. 색 표를 만드는 데 15ms 쯤 걸려, 다른 스레드에서 만든 다음에 바꿔 낀다. 막대를 끄는 동안 화면이 끊기지 않는다 */
    var shownGrade by remember { mutableStateOf(grade) }
    LaunchedEffect(Unit) {
        snapshotFlow { grade }.conflate().collect { g ->
            withContext(Dispatchers.Default) { LutShader.of(g) }
            shownGrade = g
        }
    }
    val canCompare = !params.isIdentity && (look == null || amount > 0.001f || !grade.isIdentity)
    LaunchedEffect(canCompare) { if (!canCompare) up.comparing = false }
    val landscape = hold == 90 || hold == 270

    // ---- 아이콘 돌리기: 가까운 쪽으로 돈다 (거꾸로 든 건 세로로 본다) ----
    var rotTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(hold) {
        val want = when (hold) {
            90 -> -90f
            270 -> 90f
            else -> 0f
        }
        var d = (want - rotTarget) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        rotTarget += d
    }
    // 도는 움직임은 버튼마다 그릴 때만 한다(upright). 여기서 하면 도는 동안 화면 전체를 프레임마다 다시 짠다
    val rot = rotTarget
    LaunchedEffect(rot) { Lively.ask() }
    val quarter = when (hold) {
        90 -> 3
        270 -> 1
        else -> 0
    }

    val guideVisible = framing.active && !up.showLooks && up.openTerm == null && up.review == null && up.picked == null && up.spot == null && up.compared == null && up.recolor == null && up.cutting == null && up.made == null
    val trackingView = previewView
    if (guideVisible && !framing.applied && trackingView != null && cam.bound.ready) {
        TrackSubject(framing, trackingView, quarter, scene == Scene.TRAVEL, cam.zoom, paused = cam.busy)
        ReadScene(framing, trackingView, quarter, paused = cam.busy, kinds = content.subjects.keys,
            wide = scene == Scene.LANDSCAPE || scene == Scene.TRAVEL)
    }
    if (opt.coachOn && !framing.active && trackingView != null && cam.bound.ready && (scene == Scene.PEOPLE || scene == Scene.FULLBODY || scene == Scene.TRAVEL)) {
        WatchCrowd(
            trackingView, quarter,
            paused = cam.busy || up.showLooks || up.openTerm != null || up.review != null || up.picked != null || up.spot != null || up.compared != null || up.recolor != null || up.cutting != null || up.made != null || up.clear,
            kinds = content.subjects.keys,
        ) { crowd = it }
    }
    val aim = if (guideVisible && !framing.applied) framing.target?.let { at ->
        val box = framing.box
        val room = if (box == null) 99f else roomToZoom(framing.guide, at, box)
        Aim(framing.guide, at, cam.zoom, guideZoom(cam.zoom, cam.zoomRange.endInclusive, framing.guide, room))
    } else null

    // ---- 카메라 묶기: 모드, 비율, 저장 형식이 바뀌면 다시 ----
    val cfg = BindConfig(mode, ratio, opt.ultraHdr, opt.raw)
    var veil by remember { mutableStateOf(Parting.take()) }
    /** 카메라에 실제로 묶인 모드와 비율. [cfg] 와 다르면 곧 다시 묶는다 */
    var boundCfg by remember { mutableStateOf<BindConfig?>(null) }
    LaunchedEffect(previewView, cfg) {
        val view = previewView ?: return@LaunchedEffect
        // 찍는 중에 모드나 비율을 바꾸면 사진을 다 받은 뒤에 다시 묶는다 (야간은 몇 초 걸린다)
        withTimeoutOrNull(20_000) { controller.capturing.first { !it } }
        veilFrame(view, params)?.let { veil = it }
        // 새 그림이 들어오면 걷는다. 못 열면 까닭이 보이게 4초 뒤에는 걷는다
        view.untilNewPicture(if (veil != null) 4_000 else 0) {
            controller.bind(owner, view, cfg)
            boundCfg = cfg
        }
        veil = null
    }
    LaunchedEffect(flash) {
        controller.setFlash(flash)
        prefs.flash = flash
    }
    // RAW 알림은 화면에 들어올 때 한 번만 (모드를 바꿀 때마다 같은 말이 나오지 않게)
    var rawWarned by remember { mutableStateOf(false) }
    LaunchedEffect(cam.bound) {
        val b = cam.bound
        if (b.ready && b.mode.ext != ExtensionMode.NONE && b.mode != CaptureMode.PHOTO && !b.usingExtension) {
            notifyUser("이 폰에서는 " + b.mode.label + " 처리를 쓸 수 없어서 기본 처리로 찍어요")
        } else if (b.ready && opt.raw && (!rawWarned || b.mode == CaptureMode.PRO) && b.format != androidx.camera.core.ImageCapture.OUTPUT_FORMAT_RAW_JPEG) {
            rawWarned = true
            // 프로 모드는 심화 화면에만 있다
            notifyUser(when {
                b.mode == CaptureMode.PRO -> "이 폰은 프로 모드에서도 RAW를 같이 남길 수 없어요"
                uiLevel == UiLevel.ADVANCED -> "RAW는 프로 모드에서만 같이 남겨요"
                else -> "RAW는 심화 화면의 프로 모드에서만 같이 남겨요"
            })
        }
    }

    // ---- 안내 고르기: 1초에 4번 ----
    val inputsNow by rememberUpdatedState {
        Inputs(cam.stats, cam.info, motion.state.value, scene, cam.zoom, evNow.value, mode.id, barometer.change3h, crowd = crowd, weather = opt.weatherOn)
    }
    val sceneNow by rememberUpdatedState(scene)
    LaunchedEffect(owner) {
        // 화면이 보일 때만 돈다 (delay 루프는 백그라운드에서도 돌기 때문)
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(250)
                pick = coach.update(Signals.active(inputsNow()), sceneNow)
            }
        }
    }

    // 폰을 가로로 들면 사진도 가로로 저장
    LaunchedEffect(hold) {
        val r = when (hold) {
            90 -> Surface.ROTATION_270
            180 -> Surface.ROTATION_180
            270 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
        controller.setTargetRotation(r)
    }

    val good = pick.warning == null && hasStats && cam.bound.ready && cam.trouble == null
    // '맞춤' 진동은 고쳐 볼 것이 있다가 사라질 때만 (카메라를 열자마자 울리지 않게)
    var goodArmed by remember { mutableStateOf(false) }
    LaunchedEffect(pick.warning) { if (pick.warning != null) goodArmed = true }
    LaunchedEffect(good) { if (good && opt.coachOn && goodArmed && !framing.active) { goodArmed = false; shutterFx.good(opt.feedback) } }

    // 화면 읽기를 쓰거나 폰에서 '작업 시간'을 늘려 두었으면 알림을 그만큼 오래 둔다
    val patience = LocalAccessibilityManager.current
    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        val ms = patience?.calculateRecommendedTimeoutMillis(current.ms, containsText = true, containsControls = current.action != null) ?: current.ms
        // 사진을 잃었다는 말은 다른 안내에 가려 있는 동안 시간을 세지 않는다
        if (current.bad) snapshotFlow { cam.trouble == null && !(roll.slowShot && cam.capturing) }.first { it }
        // 개발용 판은 가상 폰이 느려서 알림을 오래 띄운다 (tools/screens.py)
        delay(if (ms >= Long.MAX_VALUE / 8) ms else ms * (if (com.personal.photocoach.BuildConfig.DEBUG) 6 else 1))
        if (notice === current) notice = null
    }
    // 초점을 잡은 동안 위아래로 끌면 밝기. 끄는 동안에는 동그라미를 거두지 않는다
    var lightFrom by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(focusAt, lightFrom != null) {
        if (focusAt != null && lightFrom == null) {
            delay(FOCUS_MS)
            focusAt = null
        }
    }
    // 색감을 고르면 원래 색에서 새 색으로 물든다. 무엇이 달라지는지 보이게. 저장하는 사진은 늘 고른 세기 그대로다
    val began = remember { booleanArrayOf(false) }
    val wash = remember(look?.id) { Animatable(if (began[0]) 0f else 1f) }
    LaunchedEffect(wash) {
        began[0] = true
        wash.animateTo(1f, tween(420, easing = LinearOutSlowInEasing))
    }
    // 전후 비교는 원래 색에서 시작해 가운데까지 한 번 열어 보인다. 손을 대면 바로 멈춘다
    LaunchedEffect(up.comparing) {
        if (up.comparing) animate(1f, 0.5f, animationSpec = tween(560, easing = FastOutSlowInEasing)) { v, _ -> if (up.opening) up.split = v }
        up.opening = false
    }
    // 필름 알갱이가 움직이게
    var seed by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(look?.id, amount, texture) {
        val moving = (look?.grain ?: 0f) > 0f || (look?.scratch ?: 0f) > 0f
        if (moving && amount > 0f && texture > 0f) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(90)
                    seed = (seed + 7.31f) % 997f
                }
            }
        }
    }

    // ---- 바꾸기 ----
    fun setScene(s: Scene) {
        notice = null
        scene = s
        prefs.scene = s
    }

    /** [keep] 이 false 면 이번에만 쓰고, 앱을 껐다 켜면 직접 고른 모드로 돌아간다 */
    fun setMode(next: CaptureMode, keep: Boolean = true) {
        if (mode == CaptureMode.PRO && next != CaptureMode.PRO) controller.resetPro()
        notice = null
        mode = next
        memory.mode = next.id.takeIf { !keep }
        if (keep) prefs.mode = next.id
    }

    AwayWatch(owner, onLeave = {
        memory.setup = controller.setup(pro = mode == CaptureMode.PRO)
        memory.leave()
    }) {
        // 오래 뒤에 다시 열면 처음 켠 것과 같게
        if (memory.backLate()) {
            controller.setZoom(1f)
            controller.setExposureIndex(0)
            if (mission == null && mode.id != prefs.mode) setMode(CaptureMode.of(prefs.mode))
        }
    }

    /** 띠를 누르거나 밀어서 고를 때. 처음 고른 모드면 무엇을 하는지 한 줄로 알려 준다 */
    fun chooseMode(next: CaptureMode) {
        if (next == mode) return
        setMode(next)
        if (next != CaptureMode.PHOTO && prefs.tellMode(next.id)) notifyUser(next.label + ": " + next.desc)
    }

    // 해 보기: 한 장 찍으면 끝난다
    val trying by rememberUpdatedState(mission)
    val tries = remember { HashMap<Uri, Term>() }
    fun tryOut(t: Term) {
        cancelTimer()
        if (framing.active) framing.toggle()
        memory.series = null
        // 해 보는 동안만 바꾸는 것이라 다음에 열 때 쓰는 값(prefs)은 건드리지 않는다
        t.goScene?.let { scene = it }
        t.goMode?.let { CaptureMode.of(it) }?.let {
            if (mode == CaptureMode.PRO) controller.resetPro()
            mode = it
        }
        notice = null
        onMission(t)
    }
    LaunchedEffect(Unit) { mission?.let(::tryOut) }
    // 한 장 찍거나 그만두면 해 보느라 바꾼 장면과 모드를 원래대로. 직접 바꾼 것은 prefs 에 있어 그대로 남는다
    LaunchedEffect(mission) {
        if (mission != null) return@LaunchedEffect
        scene = prefs.scene
        val back = CaptureMode.of(memory.mode ?: prefs.mode)
        if (mode == CaptureMode.PRO && back != CaptureMode.PRO) controller.resetPro()
        // setMode 를 부르면 방금 뜬 '견주어 보기' 알림이 지워진다
        mode = back
    }

    fun setRatio(r: Ratio) {
        ratio = r
        prefs.ratio = r
    }

    fun setTimer(s: Int) {
        timer = s.coerceIn(0, 30)
        prefs.timer = timer
    }

    /** 단계를 바꾸면 단추가 사라지는 기능은 꺼 둔다. 안 보이는 채로 켜져 있으면 왜 그런지 알 수 없어서 */
    fun setLevel(next: UiLevel) {
        uiLevel = next
        prefs.uiLevel = next
        if (next == UiLevel.SIMPLE) {
            if (mode != CaptureMode.PHOTO) setMode(CaptureMode.PHOTO)
            if (timer > 0) setTimer(0)
            if (framing.active) framing.toggle()
        } else if (next == UiLevel.MIDDLE && mode == CaptureMode.PRO) {
            setMode(CaptureMode.PHOTO)
        }
        notifyUser(next.label + " 화면이에요. " + next.desc)
    }

    fun pickLook(l: Look?) {
        look = l
        prefs.lookId = l?.id ?: ""
        // 색감마다 어울리는 세기가 다르다. 그 색감에서 마지막으로 맞춘 세기로 돌아간다
        if (l != null) {
            amount = LookMemory.amountOf(prefs.lookAmounts, l.id)
            prefs.lookAmount = amount
        }
        // 비율은 사용자가 추천 설정을 명시적으로 적용할 때만 바꾼다.
    }

    /** 지금 입힌 색을 담아 두고, 부르면 되살린다. 세기는 색감마다 적어 둔 것으로 돌아온다 */
    fun colorsNow(): () -> Unit {
        val l = look
        val w = warmth
        val g = grade
        return {
            pickLook(l)
            warm(w)
            grade = g
        }
    }

    fun clearColors() {
        pickLook(null)
        warm(0f)
        grade = Grade.NONE
    }
    LaunchedEffect(up.showLooks) { if (!up.showLooks) up.undoReset = null }

    fun setAmount(a: Float) {
        amount = a
        prefs.lookAmount = a
        look?.let { prefs.lookAmounts = LookMemory.remember(prefs.lookAmounts, it.id, a) }
    }

    // ---- 있는 곳과 때에 맞춘 제안: 하루에 장소 한 번, 노을 한 번. 누를 때만 바뀐다 ----
    val quiet by rememberUpdatedState(
        notice == null && memory.series == null && !framing.active && !up.showLooks && !up.clear && up.openTerm == null && up.review == null && up.picked == null && up.spot == null && up.compared == null && up.recolor == null && up.cutting == null && up.made == null &&
            !cam.busy && countdown == 0 && voiceIdle,
    )
    LaunchedEffect(owner, cam.bound.ready) {
        if (!opt.placeOn || !cam.bound.ready) return@LaunchedEffect
        val zone = java.time.ZoneId.systemDefault()
        fun today() = java.time.LocalDate.now(zone).toEpochDay()
        val book = withContext(Dispatchers.Default) { com.personal.photocoach.data.Content.placeBook(context) }
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(2000)
            while (true) {
                val placeDone = prefs.placeNudgeDay == today()
                val goldenDone = prefs.goldenNudgeDay == today()
                if (placeDone && goldenDone) break
                val at = com.personal.photocoach.sensors.Whereabouts.once(context)
                val n = at?.let { withContext(Dispatchers.Default) { book.find(it.latitude, it.longitude) } }?.let {
                    book.nudge(it, System.currentTimeMillis(), zone, placeDone, goldenDone) { id -> content.look(id)?.shortTitle }
                }
                if (n != null) {
                    while (!quiet) delay(1000)
                    if (n.golden) prefs.goldenNudgeDay = today() else prefs.placeNudgeDay = today()
                    val before = look
                    val next = content.look(n.lookId)
                    if (next != null && next.id != before?.id) notice = Notice(n.text, "입혀 보기", ms = 9000L) {
                        pickLook(next)
                        notice = Notice(next.shortTitle + " 색감을 입혔어요", "되돌리기") { pickLook(before) }
                    }
                }
                // 카메라를 켜 둔 채 노을 때가 오면 알리도록 가끔만 다시 본다
                delay(10 * 60_000L)
            }
        }
    }

    fun applySetup(l: Look) {
        l.mode?.let { setMode(CaptureMode.of(it)) }
        l.zoom?.let { controller.setZoom(it) }
        when (l.ratio) {
            "1:1" -> setRatio(Ratio.R1_1)
            "3:4" -> setRatio(Ratio.R3_4)
            "9:16" -> setRatio(Ratio.R9_16)
        }
        notifyUser("추천대로 바꿨어요")
    }

    /** 밝기를 바꾸고 바뀐 값과 되돌리기를 알린다 */
    fun changeEv(range: ExposureRange, after: Int) {
        val before = controller.exposureIndex.value
        controller.setExposureIndex(after)
        notice = Notice("밝기 " + signed(range.evOf(before)) + " → " + signed(range.evOf(after)), "되돌리기") {
            if (controller.exposureIndex.value == after) controller.setExposureIndex(before)
        }
    }

    // 조정 전 값을 기억해서 결과를 비교하고 한 번에 되돌릴 수 있게 한다.
    fun onTipAction(a: TipAction) {
        when (a) {
            is TipAction.Exposure -> {
                val range = controller.exposure.value
                if (range == null || controller.manualOn.value) {
                    notifyUser("지금은 밝기를 자동으로 조절할 수 없어요")
                    return
                }
                changeEv(range, range.indexFor(a.ev))
            }
            is TipAction.Zoom -> {
                val before = controller.zoom.value
                val after = a.ratio.coerceIn(controller.zoomRange.value)
                controller.setZoom(after)
                notice = Notice(zoomLabel(before) + " → " + zoomLabel(after), "되돌리기") {
                    if (kotlin.math.abs(controller.zoom.value - after) < 0.05f) controller.setZoom(before)
                }
            }
            is TipAction.Mode -> {
                val before = mode
                val kept = memory.mode == null
                val next = CaptureMode.of(a.id)
                // 안내를 따라 바꾼 모드는 이번에만 쓴다. 어젯밤 야간 모드가 낮에도 켜져 있지 않게. 사진 모드로 돌아온 것은 기억한다
                setMode(next, keep = next == CaptureMode.PHOTO)
                notice = Notice(next.label + " 모드로 바꿨어요", "되돌리기") { if (mode == next) setMode(before, keep = kept) }
            }
        }
    }

    // 지원하지 않거나 이미 적용한 값은 다시 권하지 않는다.
    fun available(tip: com.personal.photocoach.data.Tip): com.personal.photocoach.data.Tip {
        val action = tip.action
        val enabled = when (action) {
            is TipAction.Exposure -> !cam.manualOn && cam.exposure?.let { it.indexFor(action.ev) != cam.evIndex } == true
            is TipAction.Zoom -> action.ratio >= cam.zoomRange.start - 0.01f && action.ratio <= cam.zoomRange.endInclusive + 0.01f && kotlin.math.abs(cam.zoom - action.ratio) >= 0.05f
            is TipAction.Mode -> action.id != mode.id
            null -> true
        }
        return if (enabled) tip else tip.copy(action = null)
    }

    /** 찍는 중에 화면을 떠나면 카메라가 꺼져 사진이나 색이 빠질 수 있다. 저장이 끝난 뒤에만 옮긴다 (갤러리나 사진 고르기도) */
    fun leave(go: () -> Unit) {
        if (cam.busy) notifyUser("사진을 저장하고 있어요. 잠깐만요.") else go()
    }

    /** 앱 안의 다른 화면으로 간다. 돌아왔을 때 까만 화면 대신 지금 모습이 이어지게 떠 둔다 */
    fun move(go: () -> Unit) {
        // 고친 사진을 저장하는 중에 떠나면 저장했는지, 못 했는지 알릴 곳이 없다
        if (up.fixing) return notifyUser("사진을 저장하고 있어요. 잠깐만요.")
        leave {
            Parting.leave(previewView, params)
            go()
        }
    }

    fun openGallery(uri: Uri) = leave {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { notifyUser("갤러리의 PhotoCoach 폴더에서 확인해 주세요") }
    }

    /** 차례대로 한 장씩 찍는 때(자리 바꿔 찍기, 해 보기)는 저장이 끝나야 다음으로 간다. 그 밖에는 색을 입히는 동안에도 이어 찍는다 */
    fun mayShoot(): Boolean = when {
        // 모드나 비율을 바꾼 뒤 다시 묶기 전에 찍으면, 앞 모드로 찍히거나 묶는 사이에 사진을 잃는다
        boundCfg != BindConfig(mode, ratio, opt.ultraHdr, opt.raw) -> false
        memory.series != null || trying != null -> !controller.busy.value
        else -> controller.ready.value
    }

    val simpleNow by rememberUpdatedState(uiLevel == UiLevel.SIMPLE)

    fun takeNow() {
        if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || !mayShoot()) return
        if (!controller.bound.value.ready) {
            notifyUser("카메라를 준비하고 있어요")
            return
        }
        // 막힌 까닭은 이미 화면에 떠 있다. 알림으로 또 남기면 풀린 뒤에도 막혔다고 나온다
        if (controller.trouble.value != null) return controller.retry()
        // 앞 사진을 잃었다는 말은 이어 찍어도 읽을 만큼 둔다
        if (notice?.bad != true || memory.series != null || trying != null) notice = null
        // 야간은 여러 장을 겹치느라 1~3초 걸린다. 찰칵 하고 끝난 척하지 않고, 다 찍었을 때 칵 하고 닫는다
        val long = mode == CaptureMode.NIGHT || cam.manualOn && (cam.info.exposureNs ?: 0L) >= 250_000_000L
        roll.slowShot = long
        if (long) shutterFx.open(opt.feel) else shutterFx.shot(opt.feel)
        val l = look
        val p = LookParams(l, amount, warmth, texture, grade, keepSkin)
        val guideAtShot = if (framing.active) framing.guide else null
        val missed = pick.warning?.id
        // 찍는 순간의 안내와 빛을 남겨 두었다가 돌아보기 카드에서 하나만 알려 준다
        val lesson = lookBack(pick.warning.takeIf { opt.coachOn }, pick.idle.takeIf { opt.coachOn }, cam.info.iso, cam.info.exposureNs, mode.id)
        val zoomAtShot = controller.zoom.value
        val turnAtShot = Cut.turnFor(tilt.value, fromFlat.value)
        // 세기를 0으로 내린 색감은 입히지 않은 것이다
        val worn = l?.takeIf { amount > 0.001f }
        roll.shots += 1
        val no = roll.shots
        val did = trying.takeIf { memory.series == null }
        val seriesAtShot = memory.series
        val turned = quarter
        val colorAtShot = if (p.isIdentity) "원본" else worn?.title ?: grade.name.ifBlank { if (grade.isIdentity) "색온도 조절" else "내가 만든 색" }
        controller.takePhoto(
            look = p,
            cinema = l?.cinemaRatio?.takeIf { amount > 0f },
            keepOriginal = opt.keepOriginal,
            stamp = prefs.stamp,
            label = l?.id ?: "",
            onSaved = { uri ->
                if (uri == null) roll.news.failed(no)
                val late = !roll.news.saved(no)
                val text = if (worn != null) "\"" + worn.title + "\" 색감으로 저장했어요" else "저장했어요"
                prefs.shots += 1
                if (uri != null && did != null) {
                    if (trying == did) onMission(null)
                    tries[uri] = did
                    prefs.addPracticed(SHOT + did.id)
                }
                if (opt.coachOn) prefs.habits = Habits.add(prefs.habits, missed)
                if (film && uri != null && !late) {
                    roll.print = Print(uri, colorAtShot)
                    if (!controller.capturing.value) shutterFx.wind(opt.feel)
                }
                scope.launch {
                    val image = uri?.let { smallPhoto(context, it) }
                    if (no != roll.shots) {
                        // 뒤에 찍은 것이 실패해 비어 있으면 지금 저장된 것이 마지막 사진이다
                        if (roll.lastShot == null) findLast()
                        return@launch
                    }
                    if (uri != null && image != null) {
                        memory.last = ShotInfo(uri, guideAtShot, zoomAtShot, colorAtShot, lesson, turnAtShot)
                        roll.lastShot = LastShot(no, uri, image, ShotInfo(uri, guideAtShot, zoomAtShot, colorAtShot, lesson, turnAtShot))
                    } else {
                        roll.flying = null
                        roll.lastShot = null
                        findLast()
                    }
                }
                val going = Series.joining(seriesAtShot, memory.series)
                val word = if (late) null else when {
                    going != null && uri != null -> {
                        val all = going + uri
                        if (all.size > Series.steps.size) {
                            memory.series = null
                            up.compared = all
                        } else memory.series = all
                        null
                    }
                    did != null && uri != null -> Notice(content.review.getValue("tried_done"), "견주어 보기") {
                        up.review = ShotInfo(uri, guideAtShot, zoomAtShot, colorAtShot, lesson, turnAtShot)
                    }
                    prefs.shots == 3 && look == null -> Notice("왼쪽 아래 팔레트로 옛날 필름 색을 입힐 수 있어요", "열어 보기") { up.showLooks = true }
                    prefs.shots == 6 -> Notice("마이크를 누르고 \"두 배\"나 \"1970년대\"라고 말해도 돼요")
                    prefs.shots == 10 -> Notice("배율 숫자를 옆으로 끌면 조금씩 바뀌어요")
                    prefs.shots == 20 && !simpleNow -> Notice("화면을 옆으로 밀면 촬영 모드가 바뀌어요")
                    uri == null -> Notice(text)
                    // 고치기는 돌아보기에만 있다. 안내를 꺼도 갈 수 있게 한다
                    else -> Notice(text, "돌아보기") {
                        up.review = ShotInfo(uri, guideAtShot, zoomAtShot, colorAtShot, lesson, turnAtShot)
                    }
                }
                if (!late && notice?.bad != true) notice = word
            },
            onFail = { msg, gone ->
                if (!gone || roll.news.failed(no)) notice = Notice(msg, bad = true)
                // 앞 사진의 색 입히기가 늦게 실패한 것이면, 지금 찍고 있는 사진은 그대로 둔다
                if (no == roll.shots) roll.slowShot = false
                if (gone) scope.launch {
                    if (no != roll.shots) {
                        // 뒤 사진을 잃어 비어 있으면, 색은 못 입혔어도 남아 있는 이 사진이 마지막 사진이다
                        if (roll.lastShot == null) findLast()
                        return@launch
                    }
                    roll.flying = null
                    roll.lastShot = null
                    findLast()
                }
            },
        )
        // 셔터가 늦어지지 않게 찍으라고 한 다음에 화면을 뜬다. 필름 카메라는 인화지가 대신 보여 준다
        val view = previewView
        if (!film && view != null && controller.busy.value) scope.launch {
            val image = shotFrame(view, p, turned) ?: return@launch
            // 막이 다시 열린 다음에 사진이 튀어나온다. 오래 여는 사진은 다 찍은 다음이다
            if (long) controller.capturing.first { !it }
            // 시계로 재면 화면이 밀렸을 때 막보다 사진이 먼저 나온다. 막이 다 열렸다는 말을 기다린다
            withTimeoutOrNull(800) { snapshotFlow { roll.opened }.first { it >= no } }
            // 그 사이에 저장이 끝났거나 찍지 못했으면 날리지 않는다
            if (no == roll.shots && !roll.news.isLost(no) && (long || controller.busy.value)) roll.flying = LastShot(no, null, image)
        }
    }

    /** 세는 사이나 말하는 사이에 모드를 바꿨으면 카메라가 그 모드로 열린 뒤에 찍는다 */
    suspend fun untilReady(): Boolean = withTimeoutOrNull(4_000) { while (!mayShoot()) delay(50) } != null

    /** 기다려도 카메라가 준비되지 않았다. 찍힌 줄 알고 자리를 뜨지 않게 알린다 */
    fun tellNotTaken() {
        notice = Notice("카메라가 아직 준비되지 않아 찍지 못했어요. 다시 눌러 주세요.", bad = true)
    }

    fun shoot() {
        val running = timerJob
        if (running != null && running.isActive) {
            running.cancel()
            countdown = 0
            return
        }
        if (!mayShoot()) {
            // 앞 사진을 받거나 모드를 바꾸는 사이에 누른 것은 버리지 않고, 되는 대로 찍는다
            val soon = controller.capturing.value && !roll.slowShot || !controller.capturing.value && controller.ready.value
            if (soon && memory.series == null && trying == null) roll.again[0] = SystemClock.uptimeMillis()
            return
        }
        if (timer <= 0) {
            takeNow()
            return
        }
        roll.bursting[0] = false
        timerJob = scope.launch {
            for (s in timer downTo 1) {
                countdown = s
                shutterFx.tick(opt.feel)
                delay(1000)
            }
            countdown = 0
            if (!untilReady()) {
                tellNotTaken()
                return@launch
            }
            takeNow()
            // 여럿이 찍을 때 눈 감은 사람이 없는 장을 고르게. 한 장씩 찍는 때와 오래 여는 사진은 뺀다. 셔터를 누르면 그만둔다
            // 오래 여는 사진인지는 누른 바로 뒤에 본다. 일찍 끝나거나 실패하면 표시가 먼저 지워진다
            if (!prefs.timerThree || memory.series != null || trying != null || roll.slowShot) return@launch
            roll.bursting[0] = true
            repeat(2) {
                delay(BURST_MS)
                if (!untilReady()) {
                    tellNotTaken()
                    return@launch
                }
                takeNow()
                if (roll.slowShot) return@launch
            }
        }
    }

    LaunchedEffect(cam.capturing, boundCfg) {
        if (cam.capturing) return@LaunchedEffect
        if (roll.slowShot) {
            roll.slowShot = false
            shutterFx.close(opt.feel)
        }
        // 누른 지 오래됐으면 찍고 싶던 순간이 지난 것이다
        val asked = roll.again[0]
        roll.again[0] = 0L
        if (asked == 0L || SystemClock.uptimeMillis() - asked >= 1_000) return@LaunchedEffect
        shoot()
        // 모드를 바꾸는 중이라 아직이면 누른 때를 그대로 두고 묶인 다음에 다시 본다
        if (roll.again[0] != 0L) roll.again[0] = asked
    }

    // 볼륨 버튼으로 찍기. 시트가 떠 있는 동안은 볼륨 버튼이 본래대로 소리 크기를 바꾼다
    val pressed by rememberUpdatedState { shoot() }
    // 시트를 열면 듣기도, 말로 시킨 촬영도 그만둔다. 시트 뒤에서 말없이 찍히지 않게
    LaunchedEffect(up.covered) {
        if (!up.covered) return@LaunchedEffect
        voiceJob?.cancel()
        voice.cancel()
        // 첫 장을 보려고 시트를 열었으면 남은 장은 그만둔다
        if (roll.bursting[0]) {
            roll.bursting[0] = false
            timerJob?.cancel()
        }
    }
    DisposableEffect(up.covered) {
        if (!up.covered && prefs.volumeKeys) ShutterKeys.onPress = { pressed() }
        onDispose { ShutterKeys.onPress = null }
    }

    fun runVoice(candidates: List<String>) {
        val cmds = candidates.asSequence().map { parser.parse(it) }.firstOrNull { it.isNotEmpty() }
        if (cmds == null) {
            notifyUser("아직 모르는 말이에요: \"" + candidates.first() + "\"")
            return
        }
        // 만든 색까지 지웠으면 되살릴 길을 준다
        var undo: (() -> Unit)? = null
        // ISO 나 셔터를 직접 정해 두었으면 밝기를 바꿔도 사진은 그대로다. 바꿨다고 말하지 않는다
        var fixedLight: String? = null
        for (c in cmds) {
            when (c) {
                is VoiceCmd.SetLook -> pickLook(c.look)
                VoiceCmd.ClearLook -> {
                    if (warmth != 0f || !grade.isIdentity) undo = colorsNow()
                    clearColors()
                }
                is VoiceCmd.Mode -> setMode(c.mode)
                is VoiceCmd.Zoom -> controller.setZoom(c.ratio)
                is VoiceCmd.ZoomBy -> controller.setZoom(controller.zoom.value * c.factor)
                is VoiceCmd.Warm -> warm(warmth + 0.35f * c.dir)
                is VoiceCmd.Bright -> {
                    val range = controller.exposure.value
                    if (controller.manualOn.value) fixedLight = "ISO나 셔터를 직접 정한 동안에는 밝기가 바뀌지 않아요"
                    else if (range == null) fixedLight = "이 카메라에서는 밝기를 바꿀 수 없어요"
                    else controller.setExposureEv(range.evOf(controller.exposureIndex.value) + 0.7f * c.dir)
                }
                is VoiceCmd.Timer -> setTimer(c.seconds)
                is VoiceCmd.SetFlash -> flash = c.flash
                is VoiceCmd.SetRatio -> setRatio(c.ratio)
                is VoiceCmd.SetScene -> setScene(c.scene)
                VoiceCmd.Shoot, VoiceCmd.Keep -> Unit
            }
        }
        val said = listOfNotNull(parser.describe(if (fixedLight == null) cmds else cmds.filter { it !is VoiceCmd.Bright }).ifEmpty { null }, fixedLight).joinToString(". ")
        notice = undo?.let { Notice(said, "되돌리기") { it() } } ?: Notice(said)
        if (cmds.any { it is VoiceCmd.Shoot }) {
            voiceJob?.cancel()
            voiceJob = scope.launch {
                delay(700)
                // "야간 모드로 찍어" 처럼 모드도 바꿨으면 카메라가 그 모드로 열린 뒤에 찍는다
                withTimeoutOrNull(4000) { controller.bound.first { it.failed || it.ready && it.mode == mode } }
                // 세고 있던 타이머가 있으면 곧 찍히니 둔다. 다시 누르면 타이머가 멈춘다
                when {
                    timerJob?.isActive == true -> Unit
                    untilReady() -> shoot()
                    else -> tellNotTaken()
                }
            }
        }
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) voiceAsk += 1 else notice = Notice("음성 명령에는 마이크 권한이 필요해요", "앱 설정") { appSettings(context) }
    }
    LaunchedEffect(voiceAsk) {
        if (voiceAsk > 0) voice.start { runVoice(it) }
    }
    LaunchedEffect(voiceError) {
        if (voiceError != null) {
            delay(patience?.calculateRecommendedTimeoutMillis(2500L, containsText = true) ?: 2500L)
            voice.clearError()
        }
    }

    fun onMic() {
        when {
            // 멈추라고 했는데도 인식기가 답이 없으면, 한 번 더 누를 때 아주 끝낸다
            listening -> if (voice.stopping) voice.cancel() else voice.stop()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                voiceAsk += 1
            else -> askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun openTermById(id: String) {
        content.term(id)?.let { up.openTerm = it }
    }

    // ---- 이 사진처럼 찍기: 고른 사진의 촬영 값을 읽어 배율, 밝기, 모드로 옮긴다 ----
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val meta = withContext(Dispatchers.IO) { PhotoMetaReader.read(context, uri) } ?: PhotoMeta()
            val people = scene == Scene.PEOPLE || scene == Scene.FULLBODY
            // 지금 모드의 범위가 아니라 이 폰의 배율 전체로 옮긴다 (인물 모드는 범위가 좁다)
            val all = S25Ultra.zoomStops
            up.picked = PickedPhoto(uri, meta, recipeOf(meta, all, all.first()..maxOf(all.last(), cam.zoomRange.endInclusive), people, ::zoomLabel))
        }
    }
    fun choosePhoto() {
        voice.cancel()
        cancelTimer()
        up.showLooks = false
        leave { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    // ---- 주인공 살리기: 원본은 두고 새 사진으로 ----
    LaunchedEffect(up.spot, up.recolor, up.cutting) { up.unsaved = null }
    fun notSaved(open: Boolean, why: String) = if (open) up.unsaved = why else notifyUser(why)
    /** 고친 사진을 저장했다. 손끝에 톡, 새 사진이 아래 작은 자리에서 한 번 튄다 */
    fun kept() {
        shutterFx.land(opt.feel)
        scope.launch {
            findLast()
            roll.landed += 1
        }
    }
    val pickSpot = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) { up.backTo = null; up.spot = uri } }
    fun saveSpot(uri: Uri, glow: Glow, power: Float) {
        if (up.spotSaving) return
        up.spotSaving = true
        up.unsaved = null
        val mood = spotMood
        scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { PostProcess.spotlight(context, uri, glow, power, mood) }.getOrNull() }
            up.spotSaving = false
            if (saved == null) {
                notSaved(up.spot == uri, content.spotlight.getValue("failed"))
            } else {
                if (up.spot == uri) up.spot = null
                kept()
                notice = Notice(content.spotlight.getValue("saved"), "사진 보기") { openGallery(saved) }
            }
        }
    }

    // ---- 찍은 사진에 색감 입히기: 고른 사진은 두고 새 사진으로 ----
    val pickRecolor = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) { up.backTo = null; up.recolor = uri } }
    fun chooseRecolor() {
        voice.cancel()
        cancelTimer()
        up.showLooks = false
        leave { pickRecolor.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
    fun saveRecolor(uri: Uri, p: LookParams) {
        if (up.recolorSaving) return
        up.recolorSaving = true
        up.unsaved = null
        scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { PostProcess.recolor(context, uri, p) }.getOrNull() }
            up.recolorSaving = false
            if (saved == null) {
                notSaved(up.recolor == uri, content.recolor.getValue("failed"))
            } else {
                if (up.recolor == uri) up.recolor = null
                kept()
                notice = Notice(content.recolor.getValue("saved"), "사진 보기") { openGallery(saved) }
            }
        }
    }

    // ---- 바로 세우고 자르기: 고른 사진은 두고 새 사진으로 ----
    val pickCut = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) { up.backTo = null; up.cutting = uri to null } }
    fun saveCut(uri: Uri, c: Cut) {
        if (up.cutSaving) return
        up.cutSaving = true
        up.unsaved = null
        scope.launch {
            var small = false
            val saved = withContext(Dispatchers.IO) { runCatching { PostProcess.cut(context, uri, c) { small = true } }.getOrNull() }
            up.cutSaving = false
            if (saved == null) {
                notSaved(up.cutting?.first == uri, content.cut.getValue("failed"))
            } else {
                if (up.cutting?.first == uri) up.cutting = null
                kept()
                notice = Notice(content.cut.getValue(if (small) "saved_small" else "saved"), "사진 보기") { openGallery(saved) }
            }
        }
    }

    // ---- 결과 카드: 사진 아래에 구도와 색감을 적은 새 사진. 보낼지는 사용자가 고른다 ----
    fun share(uri: Uri) = leave {
        runCatching {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/jpeg")
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
        }.onFailure { notifyUser("갤러리의 PhotoCoach 폴더에서 확인해 주세요") }
    }
    val coveredNow by rememberUpdatedState(up.covered)
    fun saveCard(uri: Uri, facts: List<Pair<String, String>>) {
        if (up.cardSaving) return
        up.cardSaving = true
        notice = Notice("결과 카드를 만들고 있어요", ms = 30_000L)
        scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { PostProcess.card(context, uri, facts) }.getOrNull() }
            up.cardSaving = false
            // 만드는 사이에 다른 것을 열었거나 찍고 있으면 그 위로 튀어나오지 않고 알림만 띄운다
            when {
                saved == null -> notice = Notice(content.card.getValue("failed"))
                coveredNow || controller.capturing.value || countdown > 0 -> notice = Notice(content.card.getValue("saved"), "보내기", ms = 9000L) { share(saved) }
                else -> {
                    notice = null
                    up.made = saved
                }
            }
            if (saved != null) findLast()
        }
    }

    fun follow(r: Recipe, exact: Boolean) {
        up.picked = null
        val oldMode = mode
        val oldZoom = controller.zoom.value
        val oldEv = controller.exposureIndex.value
        val oldFlash = flash
        val oldPro = controller.proSettings()
        val next = when {
            exact -> CaptureMode.PRO
            r.mode != null -> CaptureMode.of(r.mode)
            mode == CaptureMode.PRO -> CaptureMode.PHOTO
            else -> mode
        }
        if (next != mode) setMode(next)
        r.zoom?.let { controller.setZoom(it) }
        // 숫자 그대로일 때는 자동 노출이 꺼져서 밝기 보정이 듣지 않는다
        if (exact) controller.setExposureIndex(0) else r.ev?.let { controller.setExposureEv(it) }
        // ISO와 셔터를 직접 정하면 카메라가 플래시를 터뜨리지 않는다
        if (r.flash && !exact) flash = Flash.ON
        scope.launch {
            if (exact && r.exact != null) {
                // 프로 모드로 다시 묶인 뒤에야 ISO, 셔터 범위를 안다
                val ok = withTimeoutOrNull(5000) {
                    controller.bound.first { it.ready && it.mode == CaptureMode.PRO }
                    controller.manual.first { it != null }
                    controller.setManual(r.exact.first, r.exact.second)
                }
                if (ok != true) {
                    notifyUser("이 카메라에서는 ISO와 셔터를 직접 정할 수 없어요")
                    return@launch
                }
            }
            notice = Notice(if (exact && r.flash) "사진과 같은 숫자로 맞췄어요. 이때는 플래시가 터지지 않아요." else if (exact) "사진과 같은 숫자로 맞췄어요" else "사진 느낌에 맞췄어요", "되돌리기") {
                if (mode != oldMode) setMode(oldMode)
                controller.setZoom(oldZoom)
                controller.setExposureIndex(oldEv)
                flash = oldFlash
                // 프로에서 직접 정한 값은 모드를 떠날 때 지워진다. 프로로 다시 묶인 뒤에 넣는다
                if (oldMode == CaptureMode.PRO) scope.launch {
                    withTimeoutOrNull(5000) { controller.bound.first { it.ready && it.mode == CaptureMode.PRO } }
                    if (mode == CaptureMode.PRO) controller.restorePro(oldPro)
                }
            }
        }
    }

    // ---- 화면 조각 ----
    val open = opt.layoutStyle == LayoutStyle.OPEN || bare
    // 흐린 유리는 돌린 화면 안에서 흐림 자리가 어긋난다. 가로로 들면 흐림 없이 진한 반투명 바탕만
    val hz = if (landscape) null else haze
    // 투명한 화면은 스스로 간단하니, 화면 단계의 '간단'은 따르지 않는다. 더 보기를 눌렀는데 나오는 것이 없으면 안 된다
    val simple = uiLevel == UiLevel.SIMPLE && !bare
    val advanced = uiLevel == UiLevel.ADVANCED && !few

    val topIcons: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp)
                .onGloballyPositioned { if (!film) topEdge = it.boundsInRoot().bottom },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconBtn(Ic.Settings, rot, "설정") { move(onOpenSettings) }
            if (!bare) IconBtn(null, rot, "화면 단계 " + uiLevel.label + ". 누르면 " + uiLevel.next().label, text = uiLevel.label) { setLevel(uiLevel.next()) }
            // 투명한 화면에서는 켜 둔 것만 남겨 끌 수 있게 한다
            if (!few || flash != Flash.OFF) IconBtn(
                when (flash) {
                    Flash.OFF -> Ic.FlashOff
                    Flash.AUTO -> Ic.FlashAuto
                    Flash.ON -> Ic.FlashOn
                },
                rot, "플래시 " + flash.label, active = flash != Flash.OFF,
            ) {
                flash = flash.next()
                notifyUser(when {
                    flash == Flash.OFF -> "플래시를 껐어요"
                    cam.manualOn -> "ISO나 셔터를 직접 정한 동안에는 플래시가 터지지 않아요"
                    flash == Flash.AUTO -> "플래시 자동이에요"
                    else -> "플래시를 켰어요"
                })
            }
            // 간단 화면에는 켜져 있는 것만 남겨 끌 수 있게 한다 (말로 켰을 때)
            if (!simple && !few || timer > 0) IconBtn(if (timer == 0) Ic.TimerOff else Ic.Timer, rot, if (timer == 0) "타이머 꺼짐" else "타이머 ${timer}초", active = timer > 0, badge = if (timer > 0) timer.toString() else null) {
                // 간단 화면에서는 한 번에 끈다 (끄라고 남긴 버튼이라서)
                setTimer(if (simple || few) 0 else TimerSteps.firstOrNull { it > timer } ?: 0)
                notifyUser(if (timer == 0) "타이머를 껐어요" else "타이머 " + timer + "초예요")
            }
            // 간단 화면에서도 기본(3:4)이 아니면 보여 되돌릴 수 있게 (말이나 추천대로로 바뀌었을 때)
            if (!simple && !few || ratio != Ratio.R3_4) IconBtn(null, rot, "사진 비율 " + ratio.label, text = ratio.label) {
                setRatio(ratio.next())
                notifyUser("비율 " + ratio.label)
            }
            if (!simple && !few || framing.active) IconBtn(null, rot, if (framing.active) "구도 안내 끄기" else "구도 안내 켜기",
                text = "구도", active = framing.active) {
                notice = null
                framing.toggle()
            }
            if (!simple && !few) IconBtn(Ic.MenuBook, rot, "용어 모음", badge = learned.size.takeIf { it > 0 }?.toString()) { move(onOpenGlossary) }
            if (bare) CompositionLocalProvider(LocalPop provides false) { IconBtn(if (more) Ic.Close else Ic.MoreHoriz, rot, if (more) "버튼 접기" else "버튼 더 보기") { more = !more } }
        }
    }

    val readouts: @Composable () -> Unit = {
        if (advanced) Readouts(
            iso = cam.info.iso,
            exposureNs = cam.info.exposureNs,
            ev = evNow.value,
            lensName = S25Ultra.lensFor(cam.zoom).name,
            onTerm = ::openTermById,
        )
        if (opt.showHistogram && !simple && !few) cam.stats?.let { Histogram(it) { openTermById("histogram") } }
    }
    // 간단과 중간 화면에는 숫자 줄이 없다. 안내나 말로 밝기를 바꾼 채 잊지 않게, 0 이 아닐 때만 보인다.
    // 미리보기를 밀어내지 않게 늘 카메라 화면 위에 띄운다
    val evChip: @Composable () -> Unit = {
        if (!advanced && cam.evIndex != 0 && !cam.manualOn && mode != CaptureMode.PRO) cam.exposure?.let { range ->
            EvChip(evNow.value) { changeEv(range, 0) }
        }
    }

    // 저장은 대개 금방 끝난다. 셔터 고리가 도는 것으로 충분하니 글은 오래 걸릴 때만 보인다
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(cam.busy) {
        slow = false
        if (cam.busy) {
            delay(700)
            slow = true
        }
    }

    // 안내 카드 (세로면 아래, 가로면 사람 눈 기준 아래 = 폰의 옆).
    // 사라지는 카드도 잠깐 보이니, 바뀌는 값은 여기서 잡아 두고 쓴다 (FaceSlot).
    // 내용에 따라 Face 의 키가 달라지는 곳은 같은 값으로 key 를 두른다. 두르지 않으면 Compose 가 그리는 함수를
    // 하나로 돌려써서, 사라지는 카드에도 새 글이 들어가 같은 글이 두 겹으로 보인다
    val tipArea: @Composable (Modifier) -> Unit = { mod ->
        Column(mod) {
            val w = pick.warning
            val message = notice
            val stuck = cam.trouble
            val left = countdown
            val hearing = !voiceIdle
            val taken = memory.series
            val learning = trying
            val still = roll.slowShot && cam.capturing
            val face = when {
                cam.bound.failed -> Face("failed") {
                    StatusBar("카메라를 열지 못했어요", null, "다시 시도") { previewView?.let { controller.bind(owner, it, cfg) } }
                }
                stuck != null -> Face("trouble") { StatusBar(stuck.text, null, "다시 시도") { controller.retry() } }
                still -> Face("still") { StatusBar("찍고 있어요. 폰을 그대로 들고 있어 주세요.", null) }
                // 사진을 잃었다는 말은 다음 사진을 저장하는 중에도 가리지 않는다
                message != null && (message.bad || !cam.busy && left <= 0 && !hearing) -> key(message.text) {
                    Face("notice " + message.text) {
                        StatusBar(message.text, null, message.label) {
                            notice = null
                            message.action?.invoke()
                        }
                    }
                }
                cam.busy -> if (slow) Face("busy") { StatusBar("사진을 저장하고 있어요", null) } else null
                left > 0 -> Face("count") { StatusBar("${left}초 뒤에 찍어요", null, "취소") { cancelTimer() } }
                hearing -> Face("voice") { LiveVoiceCard(voiceRaw) { voice.cancel() } }
                taken != null -> key(taken.size) {
                    Face("series " + taken.size) {
                        StatusBar(Series.say(content.series, taken.size), null, "그만두기") {
                            memory.series = null
                            notifyUser(content.series.getValue("stopped"))
                        }
                    }
                }
                framing.active -> Face("guide") {
                    GuideBar(framing, aim, content.framing, content.reasons, null) { suggested ->
                        framing.applied = true
                        controller.setZoom(suggested)
                    }
                }
                learning != null -> key(learning.id) {
                    Face("try " + learning.id) { MissionCard(learning) { onMission(null) } }
                }
                opt.coachOn && w != null -> key(w.id) {
                    Face("tip " + w.id) {
                        val fix = available(w)
                        if (few) PlainTip(fix.text, fix.action?.let { fix.actionLabel ?: "고치기" }, content.term(w.term), { up.openTerm = it }) { fix.action?.let(::onTipAction) }
                        else TipCard(
                            tip = available(w), term = content.term(w.term),
                            isNewTerm = w.term != null && w.term !in learned, haze = null, compact = landscape,
                            onAction = ::onTipAction, onTerm = { up.openTerm = it }, onSnooze = { coach.snooze(w.id) },
                        )
                    }
                }
                // 투명한 화면에서는 셔터 고리가 굵어지는 것으로 알린다
                opt.coachOn && good && few -> null
                opt.coachOn && good -> {
                    val idle = pick.idle
                    key(idle?.id) {
                        Face("good " + idle?.id) {
                            GoodBadge(idle = idle?.let { available(it) }, haze = null,
                                compact = landscape, onTerm = ::openTermById, onAction = ::onTipAction)
                        }
                    }
                }
                else -> null
            }
            FaceSlot(face)
        }
    }

    val stepTick = { shutterFx.step(opt.feedback) }
    // 사진이 날아가거나 인화지가 떠 있는 동안은 앞 사진을 그대로 두고, 내려앉을 때 바꾼다
    if (roll.flying == null && roll.print == null) roll.heldLast[0] = roll.lastShot
    val shownLast = roll.heldLast[0]
    val zoomBar: @Composable () -> Unit = {
        if (film) ZoomRuler(zoom = cam.zoom, range = cam.zoomRange, stops = stops, rot = rot, onStep = stepTick, onZoom = controller::setZoom)
        else ZoomBar(zoom = cam.zoom, range = cam.zoomRange, stops = stops, rot = rot, onStep = stepTick, onZoom = controller::setZoom)
    }

    val proPanel: @Composable () -> Unit = {
        AnimatedVisibility(visible = mode == CaptureMode.PRO, enter = fadeIn(), exit = fadeOut()) {
            ProPanel(
                c = controller,
                tab = proTab,
                onTab = { proTab = it },
                v = ProValues(cam.info, cam.manual, cam.manualOn, cam.exposure, cam.evIndex, cam.wb, cam.kelvin, cam.focus, cam.pro),
                haze = null,
                modifier = Modifier.padding(horizontal = 12.dp),
                flash = flash != Flash.OFF,
                onTerm = ::openTermById,
            )
        }
    }

    /** 지금 밝기를 바꿀 수 있나. 프로에서 직접 맞췄으면 안 된다 */
    fun canLight(): Boolean = !controller.manualOn.value && controller.exposure.value?.let { it.maxIndex > it.minIndex } == true

    fun dragLight(up: Float?) {
        val range = controller.exposure.value
        if (up == null || range == null) {
            lightFrom = null
            return
        }
        val from = lightFrom ?: controller.exposureIndex.value.also { lightFrom = it }
        val now = controller.exposureIndex.value
        val next = (from + up / LIGHT_STEP / range.step).roundToInt().coerceIn(range.minIndex, range.maxIndex)
        if (next == now) return
        // 0 이나 끝에 닿으면 손끝에 알린다
        if (next == 0 || next == range.minIndex || next == range.maxIndex || (now < 0) != (next < 0) && now != 0) shutterFx.step(opt.feedback)
        controller.setExposureIndex(next)
    }

    val modes = remember(advanced, mode) { CaptureMode.entries.filter { it != CaptureMode.PRO || advanced || mode == CaptureMode.PRO } }
    val lookOrder = remember(favorites, scene) { stripOrder(content.looks, favorites, content.picks[scene.id].orEmpty()) }
    // 밀어서 넘긴 색감의 이름. 눈은 화면에 있는데 이름은 아래 작은 칸에만 있어서 잠깐 크게 띄운다
    var swiped by remember { mutableStateOf<String?>(null) }
    var swipes by remember { mutableIntStateOf(0) }
    LaunchedEffect(swipes) {
        delay(900)
        swiped = null
    }
    // 화면을 옆으로 밀면 아래 띠의 옆 칸으로 간다. 색감 띠가 떠 있으면 색감이 넘어간다. 간단 화면에는 모드 띠가 없으니 밀어도 바뀌지 않는다
    val swipeMode by rememberUpdatedState { dir: Int ->
        val i = modes.indexOf(mode) + dir
        if (up.strip) {
            val next = nextLook(lookOrder, look, dir)
            if (next?.id != look?.id) {
                shutterFx.step(opt.feedback)
                pickLook(next)
                swiped = next?.shortTitle ?: "원래 색"
                swipes += 1
            }
        } else if (!simple && !cam.busy && countdown == 0 && !framing.active && memory.series == null) {
            if (i < 0) move(onOpenVlog)
            else if (i in modes.indices) {
                shutterFx.step(opt.feedback)
                chooseMode(modes[i])
            }
        }
    }

    // 간단 화면은 아래 띠가 장면, 나머지는 촬영 모드. 말로 다른 모드를 켰으면 간단에서도 모드 띠를 보여 되돌리게 한다
    // 필름 카메라를 가로로 들면 바로 선 글자가 아래 띠를 높여 화면이 좁아진다. 그때는 아이콘만
    val bottomLabels = if (film && landscape) LabelStyle.ICON else labelStyle
    val strips: @Composable () -> Unit = {
        // 띠끼리 겹쳐 바뀐다. 자리(높이)는 바로 바꿔서 위의 안내 카드가 여러 번 자리를 옮기지 않게 한다
        AnimatedContent(up.strip, transitionSpec = {
            (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 3 }) togetherWith fadeOut(tween(90)) using SizeTransform(clip = false) { _, _ -> snap() }
        }, label = "strips") { looksOn ->
        if (looksOn) LookStrip(
            order = lookOrder, current = look, amount = amount, quarter = quarter,
            onPick = ::pickLook, onAmount = ::setAmount,
            onAll = { up.showLooks = true }, onClose = { up.strip = false },
        ) else Column {
        if (simple) SceneChips(scene, bottomLabels, quarter = quarter, onScene = ::setScene)
        if (!simple && !few || mode != CaptureMode.PHOTO) {
            ModeBar(modes, mode, bottomLabels, quarter, onVlog = { move(onOpenVlog) }, onMode = ::chooseMode)
        }
        }
        }
    }

    val bottomRow: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                LookButton(look = look, active = !params.isIdentity, labels = if (up.strip) LabelStyle.ICON else bottomLabels, film = film, upright = landscape, plain = bare, modifier = Modifier.rotateLayout(quarter)) { up.showLooks = true }
            }
            ShutterButton(good = if (framing.active) aim?.aligned == true else good && opt.coachOn,
                slow = roll.slowShot && cam.capturing, blocked = if (memory.series != null || trying != null) cam.busy else !cam.ready, saving = cam.busy, countdown = countdown, rot = rot,
                left = (countdown - 1).coerceAtLeast(0) / timer.coerceAtLeast(1).toFloat(), shots = roll.shots,
                onPress = { if (countdown == 0 && mayShoot()) shutterFx.press(opt.feel) }, onClick = ::shoot)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).onGloballyPositioned { roll.lastAt = it.boundsInRoot() }) {
                    shownLast?.let { last ->
                        LastPhoto(last, roll.landed, rot) {
                            val uri = last.uri
                            when {
                                uri == null -> notifyUser("사진을 저장하고 있어요. 잠깐만요.")
                                // 방금 찍은 사진은 돌아보기로, 전에 찍은 사진은 갤러리로 연다
                                last.info != null && !cam.busy && countdown == 0 && memory.series == null -> { notice = null; up.review = last.info }
                                else -> openGallery(uri)
                            }
                        }
                    }
                }
                if (!few || !voiceIdle) HGap(4.dp)
                if (!few || !voiceIdle) IconBtn(Ic.Mic, rot, if (listening) "듣기 종료" else "음성 명령", size = 52.dp, active = listening, onClick = ::onMic)
            }
        }
    }

    LaunchedEffect(up.showLooks, quarter) {
        if (!up.showLooks || !opt.liveThumbs) return@LaunchedEffect
        // 보이는 부분만 작게 뜬다 (전체를 뜨면 메인 스레드에서 10MB 넘게 옮겨 시트가 버벅인다)
        val pv = previewView ?: return@LaunchedEffect
        val frame = runCatching {
            val w = 240
            val h = if (pv.width > 0) (w * pv.height.toFloat() / pv.width).toInt().coerceAtLeast(1) else 320
            pv.smallFrame(w, h) ?: pv.bitmap
        }.getOrNull() ?: return@LaunchedEffect
        // 시트는 가로로 들면 돌려 그리니, 썸네일은 그만큼 거꾸로 돌려 둬야 세상이 바로 보인다
        var src: android.graphics.Bitmap? = null
        try {
            src = withContext(Dispatchers.Default) { squareOf(frame, 160, -quarter * 90f) }
        } finally {
            if (src !== frame) frame.recycle()
        }
        val source = src ?: return@LaunchedEffect
        // 비우지 않고 덮어쓴다 (돌릴 때 색 견본으로 깜박이지 않게)
        val batch = LookShader.Batch()
        for (l in content.looks) {
            val b = withContext(Dispatchers.Default) {
                runCatching { batch.render(source, LookParams(l, 1f, 0f)) }.getOrNull()
            } ?: continue
            thumbs[l.id] = b.asImageBitmap()
        }
    }

    // 미리보기 (색감 셰이더, 누르면 초점, 두 손가락으로 배율)
    val preview: @Composable (Modifier) -> Unit = { mod ->
        Box(
            mod
                .onGloballyPositioned { roll.previewAt = it.boundsInRoot() }
                // 색감 셰이더는 자기 칸을 넘어서도 칠한다. 자르지 않으면 사진 바깥의 검은 바탕까지 물든다
                .clipToBounds()
                .pointerInput(up.comparing) {
                    if (up.comparing) return@pointerInput
                    detectTapGestures { o ->
                        controller.focusAt(o.x, o.y)
                        if (framing.active) framing.select(Spot(o.x / size.width, o.y / size.height))
                        else {
                            focusAt = o
                            if (!prefs.lightTold && canLight()) {
                                prefs.lightTold = true
                                notifyUser("위아래로 끌면 밝기를 바꿀 수 있어요")
                            }
                        }
                    }
                }
                .pointerInput(up.comparing) {
                    if (up.comparing) return@pointerInput
                    detectTransformGestures { _, _, zc, _ ->
                        val now = System.currentTimeMillis()
                        if (now - pinch.at > 300) pinch.target = controller.zoom.value
                        pinch.at = now
                        val r = controller.zoomRange.value
                        pinch.target = (pinch.target * zc).coerceIn(r.start, r.endInclusive)
                        controller.setZoom(pinch.target)
                    }
                }
                .pointerInput(up.comparing, quarter) {
                    if (up.comparing) return@pointerInput
                    previewDrag(quarter, lit = { focusAt != null && canLight() }, onLight = ::dragLight, onMode = { swipeMode(it) })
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
                    .recoil(roll.shots)
                    .graphicsLayer {
                        val worn = if (shownGrade == params.grade) params else params.copy(grade = shownGrade)
                        renderEffect = if (worn.isIdentity) {
                            null
                        } else {
                            val now = if (up.comparing || wash.value >= 1f) worn else worn.copy(amount = worn.amount * wash.value)
                            LookShader.previewEffect(now, size.width, size.height, seed, if (up.comparing) Comparison(quarter, up.split) else null).asComposeRenderEffect()
                        }
                    },
            )
            Veil(veil)
            if (up.comparing) CompareDivider(quarter, up.split, moveSplit)
            else if (framing.active) {
                if (guideVisible && !framing.applied) SceneMarks(framing, content.subjects, Modifier.fillMaxSize().rotateLayout(quarter))
                FrameMarks(framing.guide, aim, Modifier.fillMaxSize().rotateLayout(quarter), review = framing.applied,
                    hasRoad = !framing.applied && framing.road != null)
            } else Guides(
                scene = scene,
                tilt = { tilt.value },
                fromFlat = { fromFlat.value },
                holdDeg = hold,
                good = good && opt.coachOn,
                grid = opt.showGrid || trying?.goGuide == "grid",
                level = opt.showLevel || trying?.goGuide == "level",
                // 해 보는 동안은 색감이 권하는 선보다 해 보기의 선이 먼저다
                lookGuide = when (trying?.goGuide) {
                    null, "level" -> look?.guide?.takeIf { amount > 0f }
                    "grid" -> null
                    else -> trying?.goGuide
                },
                cinema = look?.cinemaRatio?.takeIf { amount > 0f },
                radial = (opt.showGrid || opt.coachOn) && (scene == Scene.LANDSCAPE || scene == Scene.TRAVEL) && lookingUp,
                // 수평을 해 보는 중에는 이어진 선을 봐야 하니 지우지 않는다
                marks = !bare || trying != null,
            )
            if (!up.clear) focusAt?.let { at ->
                val sun = cam.exposure?.takeIf { !cam.manualOn && it.maxIndex > it.minIndex }?.let { cam.evIndex / (if (cam.evIndex >= 0) it.maxIndex else -it.minIndex).coerceAtLeast(1).toFloat() }
                FocusRing(at, sun, lightFrom != null, rot)
            }
            ShutterBlink(roll.shots) { roll.opened = roll.shots }
            NameFlash(swiped, rot, Modifier.align(Alignment.Center))
            // 틀 있는 화면은 안내 카드를 틀 안 아래에 (가로로 들면 아래 가로 칸에서 띄운다)
            if (!up.clear && !landscape && !open) {
                tipArea(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp))
            }
        }
    }

    val ar = if (ratio == Ratio.FULL) null else ratio.w.toFloat() / ratio.h

    // 시트들. 위의 화면과 한 함수에 두지 않고 따로 뗀다(CameraOptions 위의 설명)
    val sheets: @Composable () -> Unit = {
        // 시트 자리: 세로면 아래에서, 가로로 들면 셔터 쪽 옆에서 나온다
        val sheetSide = when {
            !landscape -> 0
            quarter == 1 -> 1
            else -> -1
        }
        val listH = (LocalConfiguration.current.screenWidthDp - 208).coerceAtLeast(160).dp
        CompositionLocalProvider(LocalTap provides stepTick) {
        Box(Modifier.fillMaxSize().then(if (landscape) Modifier.systemBarsPadding().rotateLayout(quarter) else Modifier)) {
            // 색감 시트
            AnimatedVisibility(up.comparing, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
                Box(if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxSize().safeDrawingPadding()) {
                    CompareControls(look?.title ?: "색온도", up.split, moveSplit,
                        back = { up.comparing = false }, done = { up.comparing = false; up.showLooks = false })
                }
            }
            // 닫을 때 한 번에 사라지지 않고 나온 쪽으로 들어간다
            AnimatedVisibility(
                up.labOpen, enter = fadeIn(tween(120)),
                exit = fadeOut(tween(160)) + if (landscape) slideOutHorizontally(tween(200)) { it * sheetSide } else slideOutVertically(tween(200)) { it / 2 },
            ) {
                Box(if (landscape) Modifier.fillMaxSize().padding(8.dp) else Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)) {
                    val sc = LocalConfiguration.current
                    ColorLabPanel(
                        grade = grade,
                        mine = mine,
                        // 카메라 화면이 절반은 보이게
                        maxHeight = if (landscape) (sc.screenWidthDp - 32).dp else (sc.screenHeightDp * 0.42f).dp,
                        modifier = if (landscape) Modifier.align(if (sheetSide > 0) Alignment.CenterEnd else Alignment.CenterStart).fillMaxWidth(0.45f)
                        else Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp),
                        onGrade = { grade = it },
                        onMine = { l ->
                            mine = l
                            prefs.myGrades = Grade.list(l)
                        },
                        onClose = { up.labOpen = false },
                    )
                }
            }
            Sheet(visible = up.showLooks && !up.clear, name = "색감", onDismiss = { up.showLooks = false }, haze = hz, side = sheetSide) {
                LooksContent(
                    looks = content.looks,
                    picks = content.picks[scene.id].orEmpty(),
                    scene = scene.label,
                    current = look,
                    amount = amount,
                    warmth = warmth,
                    onPick = { up.undoReset = null; pickLook(it) },
                    onAmount = ::setAmount,
                    onWarmth = { up.undoReset = null; warm(it) },
                    texture = texture,
                    onTexture = { t ->
                        texture = t
                        prefs.lookTexture = t
                    },
                    keepSkin = keepSkin,
                    onKeepSkin = {
                        keepSkin = it
                        prefs.keepSkin = it
                    },
                    onApplySetup = { applySetup(it); up.showLooks = false },
                    onTerm = ::openTermById,
                    onClose = { up.showLooks = false },
                    onLab = {
                        voice.cancel()
                        cancelTimer()
                        up.showLooks = false
                        up.labOpen = true
                    },
                    onReset = { up.undoReset = colorsNow(); clearColors() },
                    onUndoReset = up.undoReset?.let { back -> { up.undoReset = null; back() } },
                    onPhoto = ::choosePhoto,
                    favorites = favorites,
                    onFavorite = { l ->
                        prefs.favoriteLooks = LookMemory.toggle(prefs.favoriteLooks, l.id)
                        favorites = LookMemory.favorites(prefs.favoriteLooks)
                    },
                    onRecolor = ::chooseRecolor,
                    onStrip = {
                        up.showLooks = false
                        up.strip = true
                    },
                    labOn = !grade.isIdentity,
                    compareLater = canCompare && (countdown > 0 || cam.busy),
                    onCompare = if (!canCompare || countdown > 0 || cam.busy) null else ({
                        voice.cancel()
                        cancelTimer()
                        up.split = 1f
                        up.opening = true
                        up.comparing = true
                    }),
                    thumbs = if (opt.liveThumbs) thumbs else null,
                    cameras = film,
                    maxListHeight = if (landscape) listH else null,
                )
            }

            // 닫힐 때 시트가 빈 채로 내려가지 않게 마지막 내용을 들고 있는다 (상태가 아니라 다시 그리기를 부르지 않는다)
            val shot = up.review
            val keptShot = remember { arrayOfNulls<ShotInfo>(1) }
            if (shot != null) keptShot[0] = shot
            // 밖에서 정해 둬야 사진이 바뀔 때 시트 내용도 바뀐다 (배열만 잡으면 Compose 가 건너뛴다)
            val shownShot = shot ?: keptShot[0]
            Sheet(visible = shot != null, name = "돌아보기", onDismiss = { up.review = null }, haze = hz, side = sheetSide) {
                val shot = shownShot
                if (shot != null) ShotCard(shot, content.framing, content.review, content.term(shot.lesson.term), numbers = uiLevel == UiLevel.ADVANCED,
                    close = { up.review = null },
                    onTerm = { up.termFrom = shot; up.review = null; up.openTerm = it },
                    onZoom = { up.zoomed = shot.uri },
                    onSpotlight = { up.backTo = shot; up.review = null; up.spot = shot.uri },
                    onRecolor = { up.backTo = shot; up.review = null; up.recolor = shot.uri },
                    onCut = { up.backTo = shot; up.review = null; up.cutting = shot.uri to shot.turn },
                    onSeries = { up.review = null; notice = null; memory.series = listOf(shot.uri) },
                    onCard = { up.backTo = shot; up.review = null; saveCard(shot.uri, it) },
                    tried = tries[shot.uri],
                    onAgain = { up.review = null; tryOut(it) },
                    low = landscape,
                ) {
                    up.review = null
                    openGallery(shot.uri)
                }
            }
            val four = up.compared
            val lastFour = remember { arrayOfNulls<List<Uri>>(1) }
            if (four != null) lastFour[0] = four
            val shownFour = four ?: lastFour[0]
            Sheet(visible = four != null, name = content.series.getValue("title"), onDismiss = { up.compared = null }, haze = hz, side = sheetSide) {
                if (shownFour != null) SeriesCard(shownFour, content.series, onGallery = ::openGallery) { up.compared = null }
            }
            val shownSpot = keepLast(up.spot)
            Sheet(visible = up.spot != null, name = "주인공 살리기", onDismiss = { up.spot = null; up.review = up.backTo }, haze = hz, side = sheetSide) {
                val focused = shownSpot
                if (focused != null) SpotlightCard(
                    focused, content.spotlight, content.subjects.keys, up.spotSaving, up.unsaved, spotMood, low = landscape,
                    onMood = { spotMood = it; prefs.spotMood = it },
                    onOther = { leave { pickSpot.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                    onClose = { up.spot = null; up.review = up.backTo },
                    onSave = { g, p -> saveSpot(focused, g, p) },
                )
            }
            val shownMade = keepLast(up.made)
            Sheet(visible = up.made != null, name = "결과 카드", onDismiss = { up.made = null; up.review = up.backTo }, haze = hz, side = sheetSide) {
                val card = shownMade
                if (card != null) CardReveal(card, content.card.getValue("saved"), low = landscape,
                    onOpen = { shutterFx.paper(opt.feel) }, onSend = { share(card) }, onClose = { up.made = null; up.review = up.backTo })
            }
            val shownRecolor = keepLast(up.recolor)
            Sheet(visible = up.recolor != null, name = content.recolor.getValue("title"), onDismiss = { up.recolor = null; up.review = up.backTo }, haze = hz, side = sheetSide) {
                val target = shownRecolor
                if (target != null) RecolorCard(
                    target, content.recolor, content.looks, content.picks[scene.id].orEmpty(), favorites,
                    amountOf = { LookMemory.amountOf(prefs.lookAmounts, it.id) },
                    skinAtStart = keepSkin,
                    saving = up.recolorSaving, unsaved = up.unsaved, low = landscape,
                    onOther = ::chooseRecolor,
                    onClose = { up.recolor = null; up.review = up.backTo },
                    onSave = { saveRecolor(target, it) },
                )
            }
            val shownCut = keepLast(up.cutting)
            Sheet(visible = up.cutting != null, name = content.cut.getValue("title"), onDismiss = { up.cutting = null; up.review = up.backTo }, haze = hz, side = sheetSide) {
                val target = shownCut
                if (target != null) CutCard(
                    target.first, content.cut, known = target.second, saving = up.cutSaving, unsaved = up.unsaved, low = landscape,
                    onOther = { leave { pickCut.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                    onClose = { up.cutting = null; up.review = up.backTo },
                    onSave = { saveCut(target.first, it) },
                )
            }
            val photo = up.picked
            val lastPhoto = remember { arrayOfNulls<PickedPhoto>(1) }
            if (photo != null) lastPhoto[0] = photo
            val shownPhoto = photo ?: lastPhoto[0]
            Sheet(visible = photo != null, name = "이 사진처럼 찍기", onDismiss = { up.picked = null }, haze = hz, side = sheetSide) {
                val photo = shownPhoto
                if (photo != null) RecipeCard(
                    photo, content.recipe, numbers = advanced,
                    onTerm = ::openTermById,
                    onFeel = { follow(photo.recipe, exact = false) },
                    onExact = { follow(photo.recipe, exact = true) },
                    onOther = ::choosePhoto,
                    onClose = { up.picked = null },
                )
            }
            // 용어 카드
            val t = up.openTerm
            val closeTerm = {
                // 프로 모드가 아니면 해 보기로 바꾼 값을 자동으로 돌린다 (색도 같이)
                if (mode != CaptureMode.PRO) {
                    when (t?.tryKind) {
                        TryKind.ISO, TryKind.SHUTTER -> controller.clearManual()
                        TryKind.WB -> {
                            controller.setKelvin(null)
                            controller.setWb(WbPreset.AUTO)
                        }
                        else -> Unit
                    }
                }
                up.openTerm = null
            }
            // 돌아보기에서 열었으면 닫을 때 돌아보기로 간다
            val leaveTerm = {
                closeTerm()
                up.review = up.termFrom
                up.termFrom = null
            }
            val shownTerm = keepLast(t)
            Sheet(visible = t != null, name = shownTerm?.title ?: "용어", onDismiss = leaveTerm, haze = hz, side = sheetSide, page = shownTerm?.id) {
                val t = shownTerm
                if (t != null) {
                    LaunchedEffect(t.id) { onLearn(t.id) }
                    val ex = cam.exposure
                    val mr = cam.manual
                    TermCard(
                        term = t,
                        controls = TryControls(
                            proMode = mode == CaptureMode.PRO,
                            usingExtension = cam.bound.usingExtension,
                            manualOn = cam.manualOn,
                            onPro = {
                                proTab = when (t.tryKind) {
                                    TryKind.SHUTTER -> ProTab.SHUTTER
                                    TryKind.WB -> ProTab.WB
                                    TryKind.EXPOSURE -> ProTab.EV
                                    else -> ProTab.ISO
                                }
                                setMode(CaptureMode.PRO)
                            },
                            evIndex = cam.evIndex,
                            evMin = ex?.minIndex ?: 0,
                            evMax = ex?.maxIndex ?: 0,
                            evStep = ex?.step ?: 0f,
                            onEvIndex = controller::setExposureIndex,
                            isoRange = mr?.let { it.iso.lower..it.iso.upper },
                            iso = cam.info.iso,
                            onIso = controller::setManualIso,
                            shutterRangeNs = mr?.let { it.exposureNs.lower..it.exposureNs.upper },
                            shutterNs = cam.info.exposureNs,
                            onShutter = controller::setManualExposure,
                            wb = cam.wb,
                            onWb = controller::setWb,
                            zoom = cam.zoom,
                            zoomStops = stops,
                            onZoom = controller::setZoom,
                            zoomLabel = ::zoomLabel,
                            kelvinRange = cam.pro.kelvin,
                            kelvin = cam.kelvin,
                            onKelvin = controller::setKelvin,
                        ),
                        beside = content.beside(t),
                        // 해 보기로 바꾼 값은 카드를 닫을 때처럼 돌려놓고 넘어간다
                        onOther = { next -> closeTerm(); up.openTerm = next },
                        onPractice = { prefs.addPracticed(t.id) },
                        onGo = { up.termFrom = null; closeTerm(); tryOut(t) },
                        onClose = leaveTerm,
                    )
                }
            }
        }
        }
    }

    Box(Modifier.fillMaxSize().background(Ink.Stage).onSizeChanged { rootH = it.height.toFloat() }) {
        // 투명한 화면: 사진 바깥의 검은 자리에 장면이 은은하게 비친다. 버튼이 그 위에만 있으면 바탕을 뺀다
        if (bare) Backdrop(previewView, params, on = ar != null && !up.clear)
        val seen = roll.previewAt
        val bareTop = if (bare && ar != null && seen != null && seen.top >= topEdge - 1f) Color.Transparent else null
        val bareBottom = if (bare && ar != null && seen != null && seen.bottom <= bottomEdge + 1f) Color.Transparent else null
        if (open) {
            // ---- 열린 화면 ----
            val pmod = if (ar == null) {
                Modifier.fillMaxSize()
            } else {
                Modifier.statusBarsPadding().padding(top = 56.dp).fillMaxWidth().aspectRatio(ar)
            }
            preview(pmod.align(Alignment.TopCenter))

            // 위
            if (!up.clear) Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                CompositionLocalProvider(LocalOver provides bareTop, LocalPop provides more) { topIcons() }
                if (!landscape) {
                    if (!simple && !few) SceneChips(scene, labelStyle, onScene = ::setScene)
                    readouts()
                    evChip()
                }
            }

            // 아래
            if (!up.clear) Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            ) {
                if (!landscape) tipArea(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp))
                Column(
                    Modifier.fillMaxWidth()
                        .onGloballyPositioned { bottomEdge = it.boundsInRoot().top }
                        .navigationBarsPadding()
                        .padding(top = 4.dp),
                ) {
                    if (!landscape) proPanel()
                    CompositionLocalProvider(LocalOver provides bareBottom) {
                        zoomBar()
                        strips()
                        bottomRow()
                    }
                }
            }
        } else {
            // ---- 틀 있는 화면 ----
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                // 필름 카메라는 단추가 모두 아래에 있어 위에는 가로 화면이 시작할 자리만 잰다
                if (film) Spacer(Modifier.fillMaxWidth().height(8.dp).onGloballyPositioned { topEdge = it.boundsInRoot().bottom })
                else if (!up.clear) topIcons()
                if (!up.clear && !landscape && !film) {
                    if (!simple && !few) SceneChips(scene, labelStyle, onScene = ::setScene)
                    readouts()
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = if (up.clear) Alignment.Center else Alignment.TopCenter) {
                    val shape = remember { SquircleShape(if (film) Radii.Thumb else Radii.Card, Radii.SMOOTHING) }
                    preview(
                        (if (ar == null) Modifier.fillMaxSize() else Modifier.aspectRatio(ar))
                            .clip(shape),
                    )
                    if (!film && !up.clear && !landscape) Box(Modifier.align(Alignment.TopStart).padding(top = 4.dp)) { evChip() }
                    if (film && !up.clear) {
                        if (!landscape) Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 4.dp)) {
                            if (!simple && !few) SceneChips(scene, labelStyle, onScene = ::setScene)
                            readouts()
                            evChip()
                        }
                        roll.print?.let { p ->
                            // 새 사진이면 카드를 새로 만든다 (앞 사진 그림이 비치거나 앞 카드의 시간이 새 카드를 닫지 않게)
                            key(p.uri) {
                                PrintCard(p, quarter, onOpen = { roll.print = null; openGallery(p.uri) }, onClose = {
                                    roll.print = null
                                    // 다 본 인화지는 아래 작은 사진 자리로 들어간다
                                    roll.lastShot?.takeIf { it.uri == p.uri }?.let { roll.flying = LastShot(it.no, it.uri, it.image, it.info) }
                                })
                            }
                        }
                    }
                }
                if (!up.clear && !landscape) proPanel()
                if (!up.clear) Column(Modifier.fillMaxWidth().onGloballyPositioned { bottomEdge = it.boundsInRoot().top }) {
                    Spacer(Modifier.height(4.dp))
                    zoomBar()
                    strips()
                    if (film) topIcons()
                    bottomRow()
                }
            }
        }

        // ---- 가로로 들었을 때: 위 아이콘과 아래 단추 사이 칸을 가로 화면으로 돌려 쓴다 ----
        if (!up.clear && roll.print == null && landscape && bottomEdge > topEdge + 100f) {
            val d = LocalDensity.current
            Box(
                Modifier.fillMaxSize().padding(
                    top = with(d) { topEdge.toDp() },
                    bottom = with(d) { (rootH - bottomEdge).coerceAtLeast(0f).toDp() },
                ),
            ) {
                Box(Modifier.fillMaxSize().rotateLayout(quarter)) {
                    // 사람 눈 기준 위: 장면과 지금 값
                    Column(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
                        if (!simple && !few) SceneChips(scene, labelStyle, onScene = ::setScene)
                        readouts()
                        evChip()
                    }
                    // 사람 눈 기준 아래: 안내 카드와 프로 패널
                    Column(
                        Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tipArea(Modifier.fillMaxWidth())
                        proPanel()
                    }
                }
            }
        }

        roll.flying?.let { f ->
            val from = roll.previewAt
            val to = roll.lastAt
            // 내려앉는 순간 작은 사진이 바뀐다. 그 사이에 저장이 끝났으면 저장된 사진을 그대로 둔다
            val land = {
                if (roll.flying === f) roll.flying = null
                if ((roll.lastShot?.no ?: 0) < f.no) roll.lastShot = f
                roll.landed += 1
                if (!controller.capturing.value || !roll.slowShot) shutterFx.land(opt.feel)
            }
            if (from != null && to != null) PhotoFlight(f.image, from, to, rot, land) else LaunchedEffect(f) { land() }
        }

        sheets()
        PhotoZoom(up.zoomed, quarter, content.review.getValue("zoom")) { up.zoomed = null }
    }
}

/**
 * 왼쪽 아래 색감 단추: 지금 색감의 우표를 보여 준다. 글자는 [labels] 설정대로.
 * 가로로 들면([upright]) 이름을 그림 아래에 둔다. 옆에 두면 이름 길이만큼 아래 줄이 높아져 셔터가 움직인다.
 */
@Composable
private fun LookButton(look: Look?, active: Boolean, labels: LabelStyle, film: Boolean, upright: Boolean, plain: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val now = look?.takeIf { active }
    val name = now?.title?.substringAfter(" ") ?: "색감"
    val showText = labels == LabelStyle.BOTH || labels == LabelStyle.FEW && now != null
    val described = modifier.semantics { contentDescription = if (now != null) "색감 고르기. 지금 " + now.title else if (active) "색감 고르기. 지금 색을 바꿔 두었어요" else "색감 고르기" }.press(onClick)
    if (plain) {
        // 색 있는 우표 대신 아이콘만. 입혀 둔 것이 있으면 아래에 점 하나
        Box(described.size(52.dp).clip(CircleShape).background(over()), contentAlignment = Alignment.Center) {
            Icon(Ic.Palette, tint = Ink.Text, size = 24.dp)
            if (active) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(4.dp).clip(CircleShape).background(Ink.Text))
        }
        return
    }
    val picture: @Composable () -> Unit = {
        if (now != null) {
            Stamp(now, Modifier.size(width = 48.dp, height = 40.dp), scene = !film)
        } else {
            // 색감 없이 색온도나 만든 색만 입혀져 있을 때도 알아보게
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Icon(Ic.Palette, tint = if (active) Ink.Primary else Ink.Text, size = 24.dp) }
        }
    }
    if (upright && showText) {
        // 넓이는 셔터(76dp)를 넘지 않는다
        Column(
            described.widthIn(min = 64.dp, max = 76.dp).clip(SquircleShape(Radii.Item, Radii.SMOOTHING)).background(over()).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            picture()
            Txt(name, Type.Label.copy(fontSize = 12.sp, lineHeight = 16.sp), color = Ink.Text, maxLines = 1)
        }
        return
    }
    Row(
        described.height(52.dp).clip(CircleShape).background(over()).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture()
        if (showText) {
            Spacer(Modifier.width(8.dp))
            Txt(name, Type.Label.copy(fontSize = 14.sp), Modifier.weight(1f, fill = false), color = Ink.Text, maxLines = 1)
            Spacer(Modifier.width(8.dp))
        }
    }
}
