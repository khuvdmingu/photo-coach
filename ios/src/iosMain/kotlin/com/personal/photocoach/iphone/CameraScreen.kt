package com.personal.photocoach.iphone

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.camera.Comparison
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.WbPreset
import com.personal.photocoach.coach.Coach
import com.personal.photocoach.coach.Habits
import com.personal.photocoach.coach.Inputs
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.coach.lookBack
import com.personal.photocoach.color.ColorLabPanel
import com.personal.photocoach.color.Grade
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
import com.personal.photocoach.data.Tip
import com.personal.photocoach.data.TipAction
import com.personal.photocoach.data.TryKind
import com.personal.photocoach.data.UiLevel
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.ios.System
import com.personal.photocoach.ui.CompareControls
import com.personal.photocoach.ui.CompareDivider
import com.personal.photocoach.ui.FOCUS_MS
import com.personal.photocoach.ui.FocusRing
import com.personal.photocoach.ui.EvChip
import com.personal.photocoach.ui.GoodBadge
import com.personal.photocoach.ui.Guides
import com.personal.photocoach.ui.HGap
import com.personal.photocoach.ui.Histogram
import com.personal.photocoach.ui.Ic
import com.personal.photocoach.ui.Icon
import com.personal.photocoach.ui.IconBtn
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.LinkButton
import com.personal.photocoach.ui.LookStrip
import com.personal.photocoach.ui.LooksContent
import com.personal.photocoach.ui.nextLook
import com.personal.photocoach.ui.stripOrder
import com.personal.photocoach.ui.MissionCard
import com.personal.photocoach.ui.PillButton
import com.personal.photocoach.ui.Radii
import com.personal.photocoach.ui.Readouts
import com.personal.photocoach.ui.SHOT
import com.personal.photocoach.ui.SceneChips
import com.personal.photocoach.ui.Sheet
import com.personal.photocoach.ui.ShutterButton
import com.personal.photocoach.ui.SquircleShape
import com.personal.photocoach.ui.StatusBar
import com.personal.photocoach.ui.TermCard
import com.personal.photocoach.ui.PlainTip
import com.personal.photocoach.ui.TipCard
import com.personal.photocoach.ui.Tone
import com.personal.photocoach.ui.TryControls
import com.personal.photocoach.ui.Txt
import com.personal.photocoach.ui.Type
import com.personal.photocoach.ui.VGap
import com.personal.photocoach.ui.ZoomBar
import com.personal.photocoach.ui.signed
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [ms] 를 비우면 버튼이 있는 알림은 5.5초, 글만 있으면 읽을 만큼 띄운다. [bad] 는 사진을 잃을 뻔한 말이라 오래 두고, 다른 알림이 덮지 않는다 */
private class Notice(val text: String, val label: String? = null, ms: Long? = null, val bad: Boolean = false, val action: (() -> Unit)? = null) {
    val ms: Long = ms ?: if (bad) 9000L else if (action != null) 5500L else maxOf(2400L, text.length * 120L)
}

/** 핀치 배율: 손가락을 떼고 잠깐 지나면 지금 배율에서 다시 시작 */
private class Pinch {
    var target = 1f
    var at = 0L
}

/**
 * 아이폰 듀오는 시각, 배터리, 카메라 구멍이 화면 옆 세로 띠에 있다 (안전 영역 84). Apple 지침대로 버튼을 그 띠의 남는 자리에 세로로 놓는다.
 * 바형 아이폰을 눕혔을 때 생기는 옆 여백(62 이하)과는 크기로 가른다.
 */
private val STRIP = 72.dp
/** 띠 안의 것들은 화면 끝에서 48 떨어진 줄에 가운데를 맞춘다 (시각과 같은 줄) */
private val STRIP_EXTRA = 12.dp
/** 띠에서 카메라 구멍과 시각, 배터리가 끝나는 자리. 시각이 숨으면 카메라만 피한다 */
private val STRIP_TOP = 164.dp
private val STRIP_TOP_BARE = 88.dp

/** 카메라 화면을 어떻게 나눌지. 기준은 아이폰 듀오: 두 화면 다 정사각형에 가까워 위아래로 쌓으면 미리보기가 작아진다 */
private enum class Shape {
    /** 바형 아이폰 세로(17 등): 위 아이콘, 미리보기, 아래 버튼 */
    TALL,
    /** 아이폰 듀오 세로(바깥, 안쪽): 버튼을 오른쪽 세로 줄로 */
    SQUARE,
    /** 가로로 눕힘: 왼쪽 아이콘, 오른쪽 셔터 */
    WIDE,
}

/**
 * 아이폰판 카메라 화면. 안내, 색감, 용어 카드의 동작은 안드로이드판 ui/CameraScreen.kt 를 따르고 배치만 다시 했다.
 * 첫 판에 없는 것: 촬영 모드, 프로 패널, 구도 안내, 음성, 2초 영상, 장소 제안, 이 사진처럼 찍기, 주인공 살리기.
 */
@Composable
internal fun CameraScreen(
    hub: Hub,
    content: Content,
    prefs: Prefs,
    learned: Set<String>,
    /** 화면 찍기에서 열 것. 평소에는 null */
    start: String?,
    onLearn: (String) -> Unit,
    /** 카메라에서 해 보는 중인 용어 */
    mission: Term?,
    onMission: (Term?) -> Unit,
    onOpenGlossary: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    DisposableEffect(Unit) {
        hub.device.start()
        onDispose { hub.leave() }
    }
    val granted by hub.granted
    if (granted == false) {
        NoCamera { hub.device.openSettings() }
        return
    }

    val scope = rememberCoroutineScope()
    val coach = remember { Coach(content.tips) }
    val haze = rememberHazeState()

    // 설정 화면에서 바꾸는 것 (이 화면에 들어올 때 한 번 읽는다)
    var uiLevel by remember { mutableStateOf(prefs.uiLevel) }
    val labelPref = remember { prefs.labelStyle }
    val labels = labelPref.at(uiLevel)
    val feedback = remember { prefs.feedback }
    val showGrid = remember { prefs.grid }
    val showLevel = remember { prefs.level }
    val showHistogram = remember { prefs.histogram }
    val coachOn = remember { prefs.coach }
    val weatherOn = remember { prefs.weather }
    val keepOriginal = remember { prefs.keepOriginal }
    val liveThumbs = remember { prefs.liveThumbs }

    // 밝기 값과 자세는 자주 바뀐다. 화면 전체는 필요한 것만 본다
    val hasStats by remember { derivedStateOf { hub.stats.value != null } }
    val hold by remember { derivedStateOf { hub.motion.value.holdDeg } }
    val zoom by hub.zoom
    val zoomRange by hub.zoomRange
    val stops by hub.stops
    val evIndex by hub.exposureIndex
    val manualOn by hub.manualOn
    val ready by hub.ready
    val failed by hub.failed
    val trouble by hub.trouble
    val busy by hub.busy
    val ev = hub.exposure.evOf(evIndex)

    var scene by remember { mutableStateOf(mission?.goScene ?: prefs.scene) }
    var ratio by remember { mutableStateOf(prefs.ratio) }
    var flash by remember { mutableStateOf(prefs.flash) }
    var timer by remember { mutableIntStateOf(prefs.timer) }
    var look by remember { mutableStateOf(content.look(prefs.lookId)) }
    var amount by remember { mutableFloatStateOf(prefs.lookAmount) }
    var texture by remember { mutableFloatStateOf(prefs.lookTexture) }
    var warmth by remember { mutableFloatStateOf(prefs.lookWarmth) }
    var keepSkin by remember { mutableStateOf(prefs.keepSkin) }
    var favorites by remember { mutableStateOf(LookMemory.favorites(prefs.favoriteLooks)) }
    var grade by remember { mutableStateOf(Grade.parse(prefs.grade)) }
    var mine by remember { mutableStateOf(Grade.list(prefs.myGrades)) }

    var pick by remember { mutableStateOf(Coach.Pick(null, null)) }
    var notice by remember { mutableStateOf<Notice?>(null) }
    var openTerm by remember { mutableStateOf<Term?>(null) }
    var showLooks by remember { mutableStateOf(false) }
    /** 색감 시트에서 '원래대로'를 누른 다음 되살릴 것. 다른 것을 고르거나 시트를 닫으면 비운다 */
    var undoReset by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(showLooks) { if (!showLooks) undoReset = null }
    /** 색감 띠: 화면을 가리지 않고 옆으로 넘기며 고른다. 화면이 낮은 눕힌 모양에서는 내놓지 않는다 */
    var strip by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<Taken?>(null) }
    var comparing by remember { mutableStateOf(false) }
    var labOpen by remember { mutableStateOf(false) }
    var split by remember { mutableFloatStateOf(0.5f) }
    var focusAt by remember { mutableStateOf<Offset?>(null) }
    var countdown by remember { mutableIntStateOf(0) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    val thumbs = remember { mutableStateMapOf<String, ImageBitmap>() }
    val pinch = remember { Pinch() }

    val params = LookParams(look, amount, warmth, texture, grade, keepSkin)
    val canCompare = !params.isIdentity && (look == null || amount > 0.001f || !grade.isIdentity)
    val clear = comparing || labOpen
    // 투명한 화면 (안드로이드판 IA 16절): '더 보기'([more])를 누르기 전에는 꼭 쓰는 것만([few])
    val bare = remember { prefs.layout == LayoutStyle.PLAIN }
    var more by remember { mutableStateOf(false) }
    val few = bare && !more
    val simple = uiLevel == UiLevel.SIMPLE && !bare
    val advanced = uiLevel == UiLevel.ADVANCED && !few
    val good = pick.warning == null && hasStats && ready

    fun notifyUser(text: String) { if (notice?.bad != true) notice = Notice(text) }
    fun cancelTimer() {
        timerJob?.cancel()
        countdown = 0
    }
    fun openTermById(id: String) { content.term(id)?.let { openTerm = it } }

    BackHandler(bare && more) { more = false }
    BackHandler(countdown > 0) { cancelTimer() }
    BackHandler(labOpen) { labOpen = false }
    BackHandler(strip) { strip = false }
    BackHandler(comparing) { comparing = false }

    DisposableEffect(Unit) {
        hub.onHide = { cancelTimer() }
        onDispose {
            hub.onHide = {}
            prefs.grade = if (grade.isIdentity) "" else grade.json().toString()
        }
    }
    LaunchedEffect(grade) {
        delay(400)
        prefs.grade = if (grade.isIdentity) "" else grade.json().toString()
    }
    LaunchedEffect(canCompare) { if (!canCompare) comparing = false }

    // ---- 안내 고르기: 1초에 4번 ----
    val inputsNow by rememberUpdatedState({
        Inputs(hub.stats.value, hub.info.value, hub.motion.value, scene, zoom, ev, CaptureMode.PHOTO.id, weather = weatherOn)
    })
    val sceneNow by rememberUpdatedState(scene)
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            pick = coach.update(Signals.active(inputsNow()), sceneNow)
        }
    }
    // '맞춤' 진동은 고쳐 볼 것이 있다가 사라질 때만
    var goodArmed by remember { mutableStateOf(false) }
    LaunchedEffect(pick.warning) { if (pick.warning != null) goodArmed = true }
    LaunchedEffect(good) {
        if (good && coachOn && goodArmed) {
            goodArmed = false
            if (feedback.haptic) hub.device.vibrate(2)
        }
    }

    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        delay(current.ms)
        if (notice === current) notice = null
    }
    val saved by hub.rescued
    LaunchedEffect(saved) {
        if (saved <= 0) return@LaunchedEffect
        notice = Notice("지난번에 저장하지 못한 사진 ${saved}장을 저장했어요", "사진 보기") { hub.device.openPhotos() }
        hub.rescued.intValue = 0
    }
    LaunchedEffect(focusAt) {
        if (focusAt != null) {
            delay(FOCUS_MS)
            focusAt = null
        }
    }
    // 필름 알갱이가 움직이게. 그리는 쪽에서만 읽어 화면 전체를 다시 짜지 않는다
    val seed = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(look?.id, amount, texture) {
        val moving = (look?.grain ?: 0f) > 0f || (look?.scratch ?: 0f) > 0f
        if (moving && amount > 0f && texture > 0f) while (true) {
            delay(90)
            seed.floatValue = (seed.floatValue + 7.31f) % 997f
        }
    }

    // 화면은 폰을 따라 돈다. 회전을 잠가 두고 눕혔을 때만 아이콘을 세운다 (화면이 도는 동안 헛돌지 않게 잠깐 기다린다)
    var rotTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(hold) {
        delay(700)
        rotTarget = when (hold) {
            90 -> -90f
            270 -> 90f
            else -> 0f
        }
    }
    // 도는 움직임은 버튼마다 그릴 때만 한다(upright)
    val rot = rotTarget

    // ---- 바꾸기 ----
    fun setScene(s: Scene) {
        notice = null
        scene = s
        prefs.scene = s
    }
    fun setRatio(r: Ratio) {
        ratio = r
        prefs.ratio = r
    }
    fun setTimer(s: Int) {
        timer = s
        prefs.timer = s
    }
    fun setLevel(next: UiLevel) {
        uiLevel = next
        prefs.uiLevel = next
        if (next == UiLevel.SIMPLE && timer > 0) setTimer(0)
        notifyUser(next.label + " 화면이에요. " + next.desc)
    }
    fun pickLook(l: Look?) {
        look = l
        prefs.lookId = l?.id ?: ""
        if (l != null) {
            amount = LookMemory.amountOf(prefs.lookAmounts, l.id)
            prefs.lookAmount = amount
        }
    }
    fun setAmount(a: Float) {
        amount = a
        prefs.lookAmount = a
        look?.let { prefs.lookAmounts = LookMemory.remember(prefs.lookAmounts, it.id, a) }
    }
    val lookOrder = remember(favorites, scene) { stripOrder(content.looks, favorites, content.picks[scene.id].orEmpty()) }
    val swipeLook by rememberUpdatedState { step: Int -> pickLook(nextLook(lookOrder, look, step)) }
    val looksStrip: @Composable () -> Unit = {
        LookStrip(lookOrder, look, amount, 0, onPick = ::pickLook, onAmount = ::setAmount, onAll = { showLooks = true }, onClose = { strip = false })
    }
    fun applySetup(l: Look) {
        l.zoom?.let { hub.setZoom(it, smooth = true) }
        when (l.ratio) {
            "1:1" -> setRatio(Ratio.R1_1)
            "3:4" -> setRatio(Ratio.R3_4)
            "9:16" -> setRatio(Ratio.R9_16)
        }
        notifyUser("추천대로 바꿨어요")
    }

    // 조정 전 값을 기억해서 한 번에 되돌릴 수 있게 한다
    fun onTipAction(a: TipAction) {
        when (a) {
            is TipAction.Exposure -> {
                if (hub.manualOn.value) {
                    notifyUser("지금은 밝기를 자동으로 조절할 수 없어요")
                    return
                }
                val range = hub.exposure
                val before = hub.exposureIndex.intValue
                val after = range.indexFor(a.ev)
                hub.setExposureIndex(after)
                notice = Notice("밝기 " + signed(range.evOf(before)) + " → " + signed(range.evOf(after)), "되돌리기") {
                    if (hub.exposureIndex.intValue == after) hub.setExposureIndex(before)
                }
            }
            is TipAction.Zoom -> {
                val before = hub.zoom.floatValue
                val after = a.ratio.coerceIn(hub.zoomRange.value)
                hub.setZoom(after, smooth = true)
                notice = Notice(zoomLabel(before) + " → " + zoomLabel(after), "되돌리기") {
                    if (abs(hub.zoom.floatValue - after) < 0.05f) hub.setZoom(before, smooth = true)
                }
            }
            is TipAction.Mode -> Unit
        }
    }

    // 지원하지 않거나 이미 적용한 값은 다시 권하지 않는다
    fun available(tip: Tip): Tip {
        val action = tip.action
        val enabled = when (action) {
            is TipAction.Exposure -> !manualOn && hub.exposure.indexFor(action.ev) != evIndex
            is TipAction.Zoom -> action.ratio >= zoomRange.start - 0.01f && action.ratio <= zoomRange.endInclusive + 0.01f && abs(zoom - action.ratio) >= 0.05f
            is TipAction.Mode -> false
            null -> true
        }
        return if (enabled) tip else tip.copy(action = null)
    }

    val missionNow by rememberUpdatedState(mission)
    /** 해 보기: 한 장 찍으면 끝난다. 장면은 그동안만 바꾸고 적어 두지 않는다 */
    fun tryOut(t: Term) {
        cancelTimer()
        t.goScene?.let { scene = it }
        notice = null
        onMission(t)
    }

    fun takeNow(after: ((Taken) -> Unit)? = null) {
        if (hub.busy.value) return
        if (!hub.ready.value) {
            notifyUser("카메라를 준비하고 있어요")
            return
        }
        notice = null
        if (feedback.haptic) hub.device.vibrate(0)
        val did = mission
        val l = look
        val p = LookParams(l, amount, warmth, texture, grade, keepSkin)
        val missed = pick.warning?.id
        val info = hub.info.value
        val lesson = lookBack(pick.warning.takeIf { coachOn }, pick.idle.takeIf { coachOn }, info.iso, info.exposureNs, CaptureMode.PHOTO.id)
        val zoomAtShot = hub.zoom.floatValue
        val colorAtShot = if (p.isIdentity) "원본" else l?.title ?: grade.name.ifBlank { if (grade.isIdentity) "색온도 조절" else "내가 만든 색" }
        // 회전을 잠그고 눕혀 찍으면 사진은 눕힌 대로 저장되니 비율도 뒤집는다
        val seen = hub.seenAspect
        val aspect = if (hold == 90 || hold == 270) 1f / seen else seen
        hub.take(
            hub.shotOf(aspect, l?.cinemaRatio?.takeIf { amount > 0f }, keepOriginal, prefs.stamp, !feedback.sound, flash, p),
            onSaved = { image ->
                val taken = Taken(image, zoomAtShot, colorAtShot, lesson)
                val text = if (l != null && !p.isIdentity) l.title + " 색으로 저장했어요" else "저장했어요"
                prefs.shots += 1
                if (coachOn) prefs.habits = Habits.add(prefs.habits, missed)
                if (did != null) {
                    if (missionNow == did) onMission(null)
                    prefs.addPracticed(SHOT + did.id)
                }
                notice = when {
                    did != null -> Notice(content.review.getValue("tried_done"), "돌아보기") { review = taken }
                    prefs.shots == 3 && look == null -> Notice("팔레트 버튼으로 옛날 필름 색을 입힐 수 있어요", "열어 보기") { showLooks = true }
                    coachOn -> Notice(text, "돌아보기") { review = taken }
                    else -> Notice(text, "사진 보기") { hub.device.openPhotos() }
                }
                after?.invoke(taken)
            },
            onFail = { message, settings ->
                notice = if (settings) Notice(message, "앱 설정", bad = true) { hub.device.openSettings() } else Notice(message, bad = true)
            },
        )
    }

    fun shoot() {
        if (hub.busy.value) return
        if (timerJob?.isActive == true) {
            cancelTimer()
            return
        }
        if (timer <= 0) {
            takeNow()
            return
        }
        timerJob = scope.launch {
            for (s in timer downTo 1) {
                countdown = s
                if (feedback.haptic) hub.device.vibrate(1)
                if (feedback.sound) hub.device.tick()
                delay(1000)
            }
            countdown = 0
            takeNow()
        }
    }

    /** 저장하는 동안 화면을 떠나면 카메라가 꺼져 사진이 빠질 수 있다 */
    fun leave(go: () -> Unit) {
        if (busy) notifyUser("사진을 저장하고 있어요. 잠깐만요") else go()
    }

    // 화면 찍기: 정한 화면을 열어 둔다
    LaunchedEffect(Unit) {
        when (start) {
            "looks" -> showLooks = true
            "lab" -> labOpen = true
            "term" -> openTermById("backlight")
            "compare" -> { delay(1500); comparing = true }
            "review" -> { delay(2500); takeNow { review = it } }
        }
    }

    // 색감 목록을 내 화면으로 보기: 시트를 열 때 지금 화면 한 장을 작게 떠서 색감마다 입혀 본다
    LaunchedEffect(showLooks) {
        if (!showLooks || !liveThumbs) return@LaunchedEffect
        val source = hub.frame.value?.let { runCatching { thumbSource(it) }.getOrNull() } ?: return@LaunchedEffect
        for (l in content.looks) {
            thumbs[l.id] = withContext(Dispatchers.Default) { runCatching { thumb(source, LookParams(l, 1f, 0f)) }.getOrNull() } ?: continue
        }
    }

    // ---- 화면 조각 ----
    val icons: @Composable () -> Unit = {
        IconBtn(Ic.Settings, rot, "설정") { leave(onOpenSettings) }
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
            prefs.flash = flash
            notifyUser(when (flash) {
                Flash.OFF -> "플래시를 껐어요"
                Flash.AUTO -> "플래시 자동이에요"
                Flash.ON -> "플래시를 켰어요"
            })
        }
        if (!simple && !few || timer > 0) IconBtn(
            if (timer == 0) Ic.TimerOff else Ic.Timer, rot, if (timer == 0) "타이머 꺼짐" else "타이머 ${timer}초",
            active = timer > 0, badge = if (timer > 0) timer.toString() else null,
        ) {
            setTimer(if (simple || few) 0 else TimerSteps.firstOrNull { it > timer } ?: 0)
            notifyUser(if (timer == 0) "타이머를 껐어요" else "타이머 " + timer + "초예요")
        }
        if (!simple && !few || ratio != Ratio.R3_4) IconBtn(null, rot, "사진 비율 " + ratio.label, text = ratio.label) {
            setRatio(ratio.next())
            notifyUser("비율 " + ratio.label)
        }
        if (!simple && !few) IconBtn(Ic.MenuBook, rot, "용어 모음", badge = learned.size.takeIf { it > 0 }?.toString()) { leave(onOpenGlossary) }
        if (bare) IconBtn(if (more) Ic.Close else Ic.MoreHoriz, rot, if (more) "버튼 접기" else "버튼 더 보기") { more = !more }
    }

    val lookButton: @Composable (LabelStyle) -> Unit = { style ->
        LookButton(look = look, active = !params.isIdentity, labels = if (few) LabelStyle.ICON else style, plain = bare) { showLooks = true }
    }
    val shutter: @Composable () -> Unit = {
        ShutterButton(
            good = good && coachOn, slow = false, blocked = busy, saving = busy, countdown = countdown, rot = rot,
            left = (countdown - 1).coerceAtLeast(0) / timer.coerceAtLeast(1).toFloat(), onClick = ::shoot,
        )
    }
    val zoomBar: @Composable (Modifier) -> Unit = { mod ->
        ZoomBar(zoom = zoom, range = zoomRange, stops = stops, rot = rot, modifier = mod, onZoom = { hub.setZoom(it, smooth = stops.any { s -> abs(s - it) < 0.001f }) })
    }

    // 미리보기 (색감 셰이더, 누르면 초점, 두 손가락으로 배율). 안내 카드는 그 안 아래쪽
    val preview: @Composable (Modifier, Boolean) -> Unit = { mod, wide ->
        // 밖이 남으면 사진 비율대로, 전체면 남은 자리를 다 쓴다
        val ar = if (ratio == Ratio.FULL) null else if (wide) ratio.h.toFloat() / ratio.w else ratio.w.toFloat() / ratio.h
        val shape = remember { SquircleShape(Radii.Card, Radii.SMOOTHING) }
        Box(
            mod.then(if (ar == null) Modifier.fillMaxSize() else Modifier.aspectRatio(ar))
                .onSizeChanged { if (it.width > 0 && it.height > 0) hub.seenAspect = it.width.toFloat() / it.height }
                .clip(shape).background(Ink.Card)
                .pointerInput(comparing) {
                    if (comparing) return@pointerInput
                    detectTapGestures { o ->
                        val f = hub.frame.value ?: return@detectTapGestures
                        val (x, y) = spotInFrame(o.x, o.y, size.width.toFloat(), size.height.toFloat(), f.width, f.height)
                        hub.device.focusAt(x, y)
                        focusAt = o
                    }
                }
                // 색감 띠가 떠 있으면 옆으로 민 만큼이 아니라 민 쪽으로 한 칸 넘긴다
                .pointerInput(strip, comparing) {
                    if (!strip || comparing) return@pointerInput
                    var gone = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { gone = 0f },
                        onDragEnd = { if (abs(gone) > 48.dp.toPx()) swipeLook(if (gone < 0) 1 else -1) },
                    ) { change, by ->
                        gone += by
                        change.consume()
                    }
                }
                .pointerInput(comparing) {
                    if (comparing) return@pointerInput
                    detectTransformGestures { _, _, change, _ ->
                        val now = System.currentTimeMillis()
                        if (now - pinch.at > 300) pinch.target = hub.zoom.floatValue
                        pinch.at = now
                        val r = hub.zoomRange.value
                        pinch.target = (pinch.target * change).coerceIn(r.start, r.endInclusive)
                        hub.setZoom(pinch.target)
                    }
                },
        ) {
            Preview(hub, params, { seed.floatValue }, if (comparing) Comparison(0, split) else null, Modifier.fillMaxSize().hazeSource(haze))
            if (comparing) CompareDivider(0, split) { split = it }
            else LiveGuides(
                hub, scene, good && coachOn, showGrid || mission?.goGuide == "grid", showLevel || mission?.goGuide == "level", showGrid || coachOn,
                look?.takeIf { amount > 0f }, mission?.goGuide, marks = !bare || mission != null,
            )
            if (!clear) focusAt?.let { FocusRing(it, null, false, rot) }
            if (!clear) Column(Modifier.align(Alignment.TopStart).padding(top = 8.dp)) {
                if (advanced) {
                    val info by hub.info
                    Readouts(iso = info.iso, exposureNs = info.exposureNs, ev = ev, lensName = hub.lensName(zoom), onTerm = ::openTermById)
                }
                if (showHistogram && !simple && !few) hub.stats.value?.let { Histogram(it) { openTermById("histogram") } }
                // 숫자 줄이 없을 때는 밝기를 바꾼 채 잊지 않게 알린다. 누르면 0
                if (!advanced && evIndex != 0 && !manualOn) EvChip(ev) { hub.setExposureIndex(0) }
            }
            if (!clear) Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                val w = pick.warning
                val message = notice
                when {
                    failed -> StatusBar("카메라를 열지 못했어요", null, "다시 시도") { hub.device.start() }
                    trouble != null -> StatusBar(trouble.orEmpty(), null, "다시 시도") { hub.device.start() }
                    busy -> StatusBar("사진을 저장하고 있어요", null)
                    countdown > 0 -> StatusBar("${countdown}초 후 촬영", null, "취소") { cancelTimer() }
                    message != null -> StatusBar(message.text, null, message.label) {
                        notice = null
                        message.action?.invoke()
                    }
                    mission != null -> MissionCard(mission) { onMission(null) }
                    coachOn && w != null && few -> {
                        val fix = available(w)
                        PlainTip(fix.text, fix.action?.let { fix.actionLabel ?: "고치기" }, content.term(w.term)?.let { t -> { openTerm = t } }) { fix.action?.let(::onTipAction) }
                    }
                    coachOn && w != null -> TipCard(
                        tip = available(w), term = content.term(w.term),
                        isNewTerm = w.term != null && w.term !in learned, haze = null, compact = wide,
                        onAction = ::onTipAction, onTerm = { openTerm = it }, onSnooze = { coach.snooze(w.id) },
                    )
                    // 투명한 화면에서는 셔터 고리가 굵어지는 것으로 알린다
                    coachOn && good && !few -> GoodBadge(idle = pick.idle?.let { available(it) }, haze = null, compact = wide, onTerm = ::openTermById, onAction = ::onTipAction)
                }
            }
        }
    }

    /** 오른쪽 세로 줄: 위에 아이콘, 아래에 색감과 셔터 */
    val rail: @Composable (Modifier) -> Unit = { mod ->
        Column(mod.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) { icons() }
            VGap(8.dp)
            lookButton(LabelStyle.ICON)
            VGap(16.dp)
            shutter()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val all = maxHeight
        val shape = when {
            maxWidth > maxHeight -> Shape.WIDE
            maxHeight > maxWidth * 1.7f -> Shape.TALL
            else -> Shape.SQUARE
        }
        val wide = shape == Shape.WIDE
        // 눕히면 띠를 놓을 자리가 없다. 안 보이는 채로 옆으로 밀 때 색감이 바뀌지 않게 닫는다
        LaunchedEffect(wide) { if (wide) strip = false }
        val edge = WindowInsets.safeDrawing.asPaddingValues()
        val left = edge.calculateLeftPadding(LayoutDirection.Ltr)
        val right = edge.calculateRightPadding(LayoutDirection.Ltr)
        val stripLeft = left >= STRIP
        val stripRight = right >= STRIP
        // 띠에 버튼을 놓을 때 위에서 비울 만큼 (아래 바깥 상자가 이미 띄운 것은 뺀다)
        val stripTop = ((if (hub.statusHidden.value) STRIP_TOP_BARE else STRIP_TOP) - edge.calculateTopPadding() - 8.dp).coerceAtLeast(0.dp)
        // 색 만들기와 전후 비교는 띠를 비워 둔다
        val full = labOpen || comparing
        val lab: @Composable (Modifier) -> Unit = { mod ->
            ColorLabPanel(
                grade = grade, mine = mine, maxHeight = if (wide) all else all * 0.46f, modifier = mod,
                onGrade = { grade = it },
                onMine = { l ->
                    mine = l
                    prefs.myGrades = Grade.list(l)
                },
                onClose = { labOpen = false },
            )
        }
        Box(
            Modifier.fillMaxSize().padding(
                start = if (stripLeft && !full) 0.dp else left + 8.dp,
                end = if (stripRight && !full) 0.dp else right + 8.dp,
                top = edge.calculateTopPadding() + 8.dp,
                bottom = edge.calculateBottomPadding() + 8.dp,
            ),
        ) {
            when {
                // 색 만들기: 화면을 보며 만지도록 다른 버튼을 치우고 옆이나 아래에 판을 둔다
                labOpen && wide -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { preview(Modifier, true) }
                    Box(Modifier.weight(0.8f).fillMaxHeight(), contentAlignment = Alignment.Center) { lab(Modifier.widthIn(max = 520.dp)) }
                }
                labOpen -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { preview(Modifier, false) }
                    VGap(8.dp)
                    lab(Modifier.widthIn(max = 560.dp))
                }
                comparing -> {
                    // 세로로 넉넉하면 위아래 버튼 줄이 사진을 덮지 않게 비운다. 접은 채 눕힌 화면만 낮아서 겹쳐 둔다
                    val roomy = all >= 560.dp
                    Box(Modifier.fillMaxSize().padding(top = if (roomy) 76.dp else 0.dp, bottom = if (roomy) 60.dp else 0.dp), contentAlignment = Alignment.Center) { preview(Modifier, wide) }
                    CompareControls(look?.title ?: "색온도", split, { split = it },
                        back = { comparing = false; showLooks = true }, done = { comparing = false; showLooks = false })
                }
                shape == Shape.TALL -> Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { icons() }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { preview(Modifier, false) }
                    VGap(4.dp)
                    zoomBar(Modifier)
                    if (strip) looksStrip() else if (!few) SceneChips(scene, labels, onScene = ::setScene)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { lookButton(labels) }
                        shutter()
                        Spacer(Modifier.weight(1f))
                    }
                }
                shape == Shape.SQUARE -> Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { preview(Modifier, false) }
                        VGap(8.dp)
                        zoomBar(Modifier)
                        if (strip) looksStrip() else if (!few) SceneChips(scene, labels, onScene = ::setScene)
                    }
                    HGap(8.dp)
                    rail(Modifier.width(if (stripRight) right + STRIP_EXTRA else 80.dp).padding(top = if (stripRight) stripTop else 0.dp))
                }
                else -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    // 펼친 듀오를 눕히면 띠가 길어 버튼이 다 들어간다. 접은 채 눕히면 짧아서 아이콘과 셔터를 양쪽에 나눈다
                    val all1 = stripRight && all >= 560.dp
                    if (!all1) {
                        Column(
                            Modifier.width(if (stripLeft) left + STRIP_EXTRA else 56.dp).fillMaxHeight().padding(top = if (stripLeft) stripTop else 0.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) { icons() }
                        HGap(8.dp)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { preview(Modifier, true) }
                        VGap(4.dp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            zoomBar(Modifier.weight(1f))
                            if (!few) SceneChips(scene, LabelStyle.FEW, Modifier.weight(1.4f), onScene = ::setScene)
                        }
                    }
                    HGap(8.dp)
                    if (all1) rail(Modifier.width(right + STRIP_EXTRA).padding(top = stripTop))
                    else Column(Modifier.width(if (stripRight) right + STRIP_EXTRA else 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        lookButton(LabelStyle.ICON)
                        VGap(24.dp)
                        shutter()
                    }
                }
            }
        }

        // ---- 시트: 세로면 아래에서, 가로면 셔터 쪽 옆에서 ----
        val side = if (wide) 1 else 0
        Box(Modifier.fillMaxSize()) {
            Sheet(visible = showLooks && !clear, name = "색감", onDismiss = { showLooks = false }, haze = haze, side = side) {
                LooksContent(
                    looks = content.looks,
                    picks = content.picks[scene.id].orEmpty(),
                    scene = scene.label,
                    current = look, amount = amount, warmth = warmth,
                    onPick = { undoReset = null; pickLook(it) },
                    onAmount = ::setAmount,
                    onWarmth = { undoReset = null; warmth = it; prefs.lookWarmth = it },
                    texture = texture,
                    onTexture = { texture = it; prefs.lookTexture = it },
                    keepSkin = keepSkin,
                    onKeepSkin = { keepSkin = it; prefs.keepSkin = it },
                    favorites = favorites,
                    onFavorite = { l ->
                        prefs.favoriteLooks = LookMemory.toggle(prefs.favoriteLooks, l.id)
                        favorites = LookMemory.favorites(prefs.favoriteLooks)
                    },
                    onApplySetup = { applySetup(it); showLooks = false },
                    onTerm = ::openTermById,
                    onClose = { showLooks = false },
                    onLab = {
                        cancelTimer()
                        showLooks = false
                        labOpen = true
                    },
                    onStrip = if (wide) null else ({
                        showLooks = false
                        strip = true
                    }),
                    onReset = {
                        val l = look
                        val w = warmth
                        val g = grade
                        undoReset = {
                            pickLook(l)
                            warmth = w
                            prefs.lookWarmth = w
                            grade = g
                        }
                        pickLook(null)
                        warmth = 0f
                        prefs.lookWarmth = 0f
                        grade = Grade.NONE
                    },
                    onUndoReset = undoReset?.let { back -> { undoReset = null; back() } },
                    onPhoto = {},
                    labOn = !grade.isIdentity,
                    compareLater = canCompare && (countdown > 0 || busy),
                    onCompare = if (!canCompare || countdown > 0 || busy) null else ({
                        cancelTimer()
                        split = 0.5f
                        comparing = true
                    }),
                    thumbs = if (liveThumbs) thumbs else null,
                    maxListHeight = if (wide) (all - 208.dp).coerceAtLeast(160.dp) else null,
                )
            }

            // 닫힐 때 시트가 빈 채로 내려가지 않게 마지막 내용을 들고 있는다
            val lastShot = remember { arrayOfNulls<Taken>(1) }
            review?.let { lastShot[0] = it }
            val shown = review ?: lastShot[0]
            Sheet(visible = review != null, name = "돌아보기", onDismiss = { review = null }, haze = haze, side = side) {
                if (shown != null) TakenCard(
                    shown, content.review, content.term(shown.lesson.term), numbers = advanced,
                    close = { review = null },
                    onTerm = { review = null; openTerm = it },
                    photos = { review = null; hub.device.openPhotos() },
                )
            }

            val t = openTerm
            val closeTerm = {
                // 해 보기로 바꾼 값은 자동으로 돌린다
                when (t?.tryKind) {
                    TryKind.ISO, TryKind.SHUTTER -> hub.clearManual()
                    TryKind.WB -> hub.setWb(WbPreset.AUTO)
                    else -> Unit
                }
                openTerm = null
            }
            Sheet(visible = t != null, name = t?.title ?: "용어", onDismiss = closeTerm, haze = haze, side = side, page = t?.id) {
                if (t != null) {
                    LaunchedEffect(t.id) { onLearn(t.id) }
                    val info by hub.info
                    TermCard(
                        term = t,
                        controls = TryControls(
                            proMode = false, usingExtension = false, manualOn = manualOn, onPro = {},
                            evIndex = evIndex, evMin = hub.exposure.minIndex, evMax = hub.exposure.maxIndex, evStep = hub.exposure.step,
                            onEvIndex = hub::setExposureIndex,
                            isoRange = hub.isoRange.value, iso = info.iso, onIso = { hub.setManual(iso = it) },
                            shutterRangeNs = hub.shutterRange.value, shutterNs = info.exposureNs, onShutter = { hub.setManual(exposureNs = it) },
                            wb = hub.wb.value, onWb = hub::setWb,
                            zoom = zoom, zoomStops = stops, onZoom = { hub.setZoom(it, smooth = true) }, zoomLabel = ::zoomLabel,
                            kelvinRange = 2500..8000, kelvin = hub.kelvin.value, onKelvin = hub::setKelvin,
                        ),
                        beside = content.beside(t),
                        onOther = { next -> closeTerm(); openTerm = next },
                        onPractice = { prefs.addPracticed(t.id) },
                        onGo = { closeTerm(); tryOut(t) },
                        onClose = closeTerm,
                    )
                }
            }
        }
    }
}

/** 자세는 1초에 50번 바뀐다. 값이 아니라 읽는 법을 넘겨 선만 다시 그린다 */
@Composable
private fun LiveGuides(hub: Hub, scene: Scene, good: Boolean, grid: Boolean, level: Boolean, lines: Boolean, look: Look?, go: String?, marks: Boolean) {
    val hold by remember { derivedStateOf { hub.motion.value.holdDeg } }
    val up by remember { derivedStateOf { hub.motion.value.elevDeg > Signals.RADIAL_DEG } }
    Guides(
        scene = scene, tilt = { hub.motion.value.tiltDeg }, fromFlat = { hub.motion.value.fromFlatDeg }, holdDeg = hold,
        good = good, grid = grid, level = level,
        // 해 보는 동안은 색감이 권하는 선보다 해 보기의 선이 먼저다
        lookGuide = when (go) {
            null, "level" -> look?.guide
            "grid" -> null
            else -> go
        },
        cinema = look?.cinemaRatio,
        radial = lines && (scene == Scene.LANDSCAPE || scene == Scene.TRAVEL) && up,
        marks = marks,
    )
}

@Composable
private fun NoCamera(openSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Icon(Ic.PhotoCamera, tint = Ink.Primary, size = 40.dp)
        VGap(16.dp)
        Txt("카메라를 허용해 주세요", Type.Display)
        VGap(12.dp)
        Txt("촬영하려면 카메라 권한이 필요해요. 앱 설정에서 카메라를 켠 뒤 돌아와 주세요.", Type.Body, color = Ink.TextSoft)
        VGap(24.dp)
        PillButton("앱 설정 열기", Modifier.fillMaxWidth(), tone = Tone.PRIMARY, onClick = openSettings)
    }
}
