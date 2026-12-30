package com.personal.photocoach.vlog

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.util.LruCache
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraState
import androidx.camera.core.DynamicRange
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.video.AudioStats
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.personal.photocoach.camera.CLOSED_MS
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.camera.ShutterKeys
import com.personal.photocoach.camera.Trouble
import com.personal.photocoach.camera.streaming
import com.personal.photocoach.data.Feel
import com.personal.photocoach.device.S25Ultra
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.ui.BackButton
import com.personal.photocoach.ui.Chip
import com.personal.photocoach.ui.HGap
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.KeepAwake
import com.personal.photocoach.ui.LinkButton
import com.personal.photocoach.ui.Parting
import com.personal.photocoach.ui.PillButton
import com.personal.photocoach.ui.Radii
import com.personal.photocoach.ui.Sheet
import com.personal.photocoach.ui.SheetHead
import com.personal.photocoach.ui.SquircleShape
import com.personal.photocoach.ui.TextBox
import com.personal.photocoach.ui.Tone
import com.personal.photocoach.ui.Txt
import com.personal.photocoach.ui.Type
import com.personal.photocoach.ui.VGap
import com.personal.photocoach.ui.Veil
import com.personal.photocoach.ui.press
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CLIP_MS = 2000L

/** 처음 찍을 때는 준비가 길어질 수 있어 넉넉히 둔다 */
private const val STALL_MS = 8000L

/** 남은 자리가 이보다 적으면 영상을 못 만든 까닭을 저장 공간으로 본다 */
private const val LOW_SPACE = 500L * 1024 * 1024
/** 지운 컷을 되돌릴 수 있는 시간 */
private const val UNDO_MS = 8000L

private typealias ViewController = androidx.camera.view.CameraController

/**
 * 2초 영상: 하루 동안 2초씩 찍어 두었다가 하나로 잇는다. 사진 화면과 카메라를 따로 쓴다.
 * 컷 크기(넓게, 중간, 가깝게)를 차례로 권해서 이어 붙였을 때 밋밋하지 않게 한다.
 */
@SuppressLint("MissingPermission")
@Composable
fun VlogScreen(words: Map<String, String>, feel: Feel, volumeKeys: Boolean, look: LookParams, sharpAtFirst: Boolean, onSharp: (Boolean) -> Unit, musicAtFirst: Music, onMusic: (Music) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val store = remember { VlogStore(File(context.filesDir, "vlog")) }
    val fx = remember { ShutterFeedback(context) }

    var day by remember { mutableStateOf(LocalDate.now()) }
    var version by remember { mutableIntStateOf(0) }
    val clips = remember(day, version) { store.clips(day) }
    val days = remember(version) { (store.days() + LocalDate.now()).distinct().sortedDescending() }
    var chosen by remember { mutableStateOf<Clip?>(null) }
    // 방금 지운 컷. 잠깐 동안 되돌릴 수 있다
    var erased by remember { mutableStateOf<Clip?>(null) }
    val patience = LocalAccessibilityManager.current
    LaunchedEffect(erased) {
        if (erased != null) {
            delay(patience?.calculateRecommendedTimeoutMillis(UNDO_MS, containsText = true, containsControls = true) ?: UNDO_MS)
            erased = null
            store.sweep()
        }
    }

    var recording by remember { mutableStateOf<Recording?>(null) }
    var filled by remember { mutableFloatStateOf(0f) }
    var message by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    var stamp by remember { mutableStateOf(true) }
    // 사진 화면에서 고른 색감. 컷은 원래 색으로 두고 이어 붙일 때 입혀서, 나중에 다른 색으로도 만들 수 있다
    val color = remember(look) { LookCube.colorOnly(look) }
    var tinted by remember { mutableStateOf(!color.isIdentity) }
    var title by rememberSaveable { mutableStateOf("") }
    var sharp by remember { mutableStateOf(sharpAtFirst) }
    var music by remember { mutableStateOf(musicAtFirst) }
    // 4K 로 못 찍는 카메라에서는 화질을 고르게 하지 않는다
    var canSharp by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableIntStateOf(0) }

    // 다시 켤 때는 통째로 새로 만든다. 막혔던 것을 다시 묶으면 화면은 나와도 녹화에는 그림이 들어오지 않는다
    var round by remember { mutableIntStateOf(0) }
    val camera = remember(round) {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(ViewController.VIDEO_CAPTURE)
            // 미리보기도 영상과 같은 16:9 로 받아야 보이는 만큼 찍힌다
            previewResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY).build()
            videoCaptureQualitySelector = qualityOf(sharp)
        }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var zooms by remember { mutableStateOf(1f..1f) }
    // 카메라를 못 쓰는 까닭과, 지금 열려 있는지 (아직 모르면 null)
    // 카메라가 아무 말 없이 닫힌 채로 있을 때도 있다. 그때도 까닭을 알리고 다시 켤 수 있게 한다
    var trouble by remember { mutableStateOf<Trouble?>(null) }
    var live by remember { mutableStateOf<Boolean?>(null) }
    var view by remember { mutableStateOf<PreviewView?>(null) }
    DisposableEffect(Unit) { onDispose { fx.release() } }
    DisposableEffect(owner, camera) {
        val zoomBefore = zoom
        var states: LiveData<CameraState>? = null
        val state = Observer<CameraState> { s ->
            live = s.type == CameraState.Type.OPEN
            val error = s.error
            if (error != null) Trouble.of(error.code)?.let { trouble = it }
            else if (live == true) {
                trouble = null
                if (message == words["not_ready"]) message = null
            }
        }
        val watch = Observer<androidx.camera.core.ZoomState?> { z ->
            if (z != null) {
                zoom = z.zoomRatio
                zooms = z.minZoomRatio..z.maxZoomRatio
                // 배율을 알려 줄 때면 카메라가 묶인 뒤라 상태도 볼 수 있다
                camera.cameraInfo?.cameraState?.let {
                    if (it !== states) {
                        states?.removeObserver(state)
                        states = it
                        it.observe(owner, state)
                    }
                }
                // 배율을 바꿀 때마다 불리므로 한 번 알아냈으면 다시 묻지 않는다
                if (!canSharp) canSharp = camera.cameraInfo?.let { Recorder.getVideoCapabilities(it).isQualitySupported(Quality.UHD, DynamicRange.SDR) } == true
            }
        }
        camera.zoomState.observe(owner, watch)
        camera.bindToLifecycle(owner)
        if (zoomBefore != 1f) camera.setZoomRatio(zoomBefore)
        onDispose {
            recording?.stop()
            camera.zoomState.removeObserver(watch)
            states?.removeObserver(state)
            camera.unbind()
        }
    }

    // 사진 화면에서 넘어올 때 까만 화면 대신 앞 화면을 흐리게 이어 보인다. 못 열면 까닭이 보이게 4초 뒤에는 걷는다
    var veil by remember { mutableStateOf(Parting.take()) }
    LaunchedEffect(Unit) {
        delay(4_000)
        veil = null
    }

    // '열림' 알림이 빠질 때가 있어 그림이 들어오는지도 본다 (PreviewView.streaming)
    DisposableEffect(owner, view) {
        val stream = view?.previewStreamState
        val seen = Observer<PreviewView.StreamState> {
            if (it == PreviewView.StreamState.STREAMING) {
                veil = null
                live = true
                trouble = null
                if (message == words["not_ready"]) message = null
            }
        }
        stream?.observe(owner, seen)
        onDispose { stream?.removeObserver(seen) }
    }

    LaunchedEffect(live, trouble) {
        if (live != false || trouble != null) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(CLOSED_MS)
            if (view?.streaming() == true) live = true else trouble = Trouble.BROKEN
        }
    }

    fun retry() {
        trouble = null
        live = null
        round++
    }

    fun start() {
        if (recording != null || exporting != null) return
        // 닫힌 카메라로 찍기 시작하면 다시 열리는 순간 끊겨서 컷을 잃는다
        if (trouble != null) return retry()
        if (live == false && view?.streaming() != true) {
            message = words["not_ready"]
            return
        }
        val now = LocalTime.now()
        val today = LocalDate.now()
        val file = store.newFile(today, now)
        val part = store.partOf(file)
        val mic = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        message = null
        saved = null
        chosen = null
        // 지난 날 영상에 쓴 제목이 오늘 영상에 들어가지 않게
        if (day != today) title = ""
        day = today
        filled = 0f
        var mine: Recording? = null
        // 통화 중이거나 폰에서 마이크를 막아 두면 소리 없이 찍힌다. 그 순간의 소리는 나중에 되살릴 수 없으니 바로 알린다
        var heard = !mic
        try {
            mine = camera.startRecording(
                FileOutputOptions.Builder(part).setDurationLimitMillis(CLIP_MS).build(),
                if (mic) AudioConfig.create(true) else AudioConfig.AUDIO_DISABLED,
                context.mainExecutor,
            ) { e ->
                when (e) {
                    is VideoRecordEvent.Status -> {
                        if (e.recordingStats.audioStats.audioState == AudioStats.AUDIO_STATE_ACTIVE) heard = true
                        if (recording === mine) filled = (e.recordingStats.recordedDurationNanos / 1e6f / CLIP_MS).coerceIn(0f, 1f)
                    }
                    is VideoRecordEvent.Finalize -> {
                        // 놓아준 컷이 늦게 끝나면서 그사이 새로 찍기 시작한 컷을 건드리지 않게
                        val gaveUp = recording !== mine
                        if (!gaveUp) {
                            recording = null
                            filled = 0f
                        }
                        // 2초가 차서 멈춘 것은 잘 찍힌 것이다. 그 밖에 중간에 끊긴 컷은 남기지 않는다
                        if (e.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED && part.renameTo(file)) {
                            store.shot(file)
                            fx.good(feel.pref)
                            if (!heard && !gaveUp) message = words["no_sound"]
                        } else {
                            part.delete()
                            // 놓아준 컷은 까닭을 이미 알렸다
                            if (!gaveUp) message = words[if (e.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE) "full" else "cut"]
                        }
                        version++
                    }
                    else -> Unit
                }
            }
            recording = mine
        } catch (_: RuntimeException) {
            part.delete()
            message = words["not_ready"]
        }
    }

    // 다른 앱이 카메라를 가져가면 2초가 끝내 차지 않아 버튼과 뒤로 가기가 막힌다. 한참 동안 조금도 차지 않으면 놓아준다
    LaunchedEffect(recording, trouble) {
        val r = recording ?: return@LaunchedEffect
        val known = trouble != null
        var seen = -1f
        while (!known && filled > seen) {
            seen = filled
            delay(STALL_MS)
        }
        recording = null
        filled = 0f
        r.stop()
        // 까닭을 알면 그 글이 떠 있다가, 풀린 뒤에 다시 찍으라는 말이 나온다
        message = words[if (known) "cut" else "stuck"]
        if (!known) retry()
    }

    var micAsked by remember { mutableStateOf(false) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }
    fun onShutter() {
        val mic = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!mic && !micAsked) {
            // 처음 한 번만 묻고, 싫다고 하면 소리 없이 찍는다
            micAsked = true
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            start()
        }
    }

    // 볼륨 버튼과 리모컨으로도 찍는다
    val pressed by rememberUpdatedState { onShutter() }
    val covered = options || exporting != null
    DisposableEffect(covered) {
        if (!covered && volumeKeys) ShutterKeys.onPress = { pressed() }
        onDispose { ShutterKeys.onPress = null }
    }

    fun export() {
        if (exporting != null || recording != null || clips.isEmpty()) return
        message = null
        saved = null
        chosen = null
        progress = 0
        exporting = scope.launch {
            try {
                VlogExport.run(context, clips, stamp, color.takeIf { tinted }, title.trim(), sharp, music, onProgress = { progress = it }) { uri, word ->
                    saved = uri
                    message = words[word]
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 만든 영상과 갤러리로 옮길 자리가 둘 다 있어야 한다
                message = words[if (context.cacheDir.usableSpace < LOW_SPACE) "full" else "failed"]
            } finally {
                exporting = null
            }
        }
    }

    fun leave() {
        when {
            exporting != null -> message = words["busy"]
            recording != null -> Unit
            else -> {
                Parting.leave(view, if (tinted) color else LookParams(null, 0f, 0f))
                onBack()
            }
        }
    }
    BackHandler { leave() }
    val goBack by rememberUpdatedState { leave() }
    // 4K 는 만드는 데 오래 걸린다. 화면이 꺼지면 앱이 멈춰서 영상이 끊긴다
    KeepAwake(exporting != null)

    Box(Modifier.fillMaxSize().background(Ink.Bg)) {
    // 제목을 쓸 때 자판이 올라와도 카메라 화면이 줄지 않게 자판 자리는 빼고 비운다
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton("사진으로") { leave() }
            HGap(8.dp)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in days) Chip(dayName(d), d == day) {
                    if (exporting == null && recording == null) {
                        if (day != d) title = ""
                        day = d
                        chosen = null
                        saved = null
                        message = null
                    }
                }
            }
        }
        VGap(8.dp)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(9f / 16f, matchHeightConstraintsFirst = true).clip(SquircleShape(Radii.Card, Radii.SMOOTHING)).background(Ink.Stage)
                // 왼쪽으로 밀면 사진으로. 카메라 화면이 손가락을 먼저 받으니 지나가는 길에 보기만 한다
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var gone = Offset.Zero
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            if (e.changes.count { it.pressed } > 1) return@awaitEachGesture
                            gone += e.changes[0].positionChangeIgnoreConsumed()
                            if (e.changes.none { it.pressed }) break
                        }
                        if (gone.x < -64.dp.toPx() && -gone.x > abs(gone.y) * 1.5f) goBack()
                    }
                }) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            // 둥근 모서리로 자르려면 TextureView 방식이어야 한다
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            controller = camera
                            view = this
                        }
                    },
                    update = { if (it.controller !== camera) it.controller = camera },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        renderEffect = if (!tinted || color.isIdentity || size.width < 1f) null
                        else LookShader.previewEffect(color, size.width, size.height, 0f).asComposeRenderEffect()
                    },
                )
                Veil(veil)
                // 고른 컷은 카메라 자리에서 틀어 본다. 누르면 카메라로 돌아간다
                val watching = chosen?.takeIf { recording == null && exporting == null }
                if (watching != null) ClipPlayer(watching.file) { chosen = null }
            }
        }
        VGap(8.dp)
        Column(Modifier.padding(horizontal = 20.dp)) {
            // 말이 한 줄에서 두 줄로 바뀔 때마다 카메라 그림이 커졌다 작아지지 않게 두 줄 자리를 잡아 둔다
            Box(Modifier.fillMaxWidth().heightIn(min = with(LocalDensity.current) { (Type.Label.lineHeight * 2).toDp() }), contentAlignment = Alignment.BottomStart) {
                Txt(
                    trouble?.text ?: message ?: words[if (day == LocalDate.now()) VlogStore.nextShot(clips.size) else "past"].orEmpty(),
                    Type.Label,
                )
            }
            VGap(4.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val sel = chosen
                val done = saved
                val gone = erased
                when {
                    exporting != null -> {
                        Column(Modifier.weight(1f)) {
                            Txt("만드는 중 $progress%", Type.Meta)
                            VGap(8.dp)
                            val part by animateFloatAsState(progress / 100f, label = "export")
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ink.Muted)
                                .drawBehind { drawRect(Ink.Primary, size = Size(size.width * part.coerceIn(0f, 1f), size.height)) })
                        }
                        LinkButton("그만두기") { exporting?.cancel() }
                    }
                    done != null -> {
                        // 제목이나 색을 바꿔 바로 다시 만들 수 있게. 왼쪽 글자 줄에 맞춰 버튼 안쪽 여백만큼 당긴다
                        Box(Modifier.weight(1f).offset(x = (-12).dp)) { LinkButton("영상 설정") { options = true } }
                        LinkButton("영상 보기", color = Ink.Primary) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW).setDataAndType(done, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                )
                            }.onFailure { message = words["open_failed"] }
                        }
                    }
                    sel != null -> {
                        val at = clips.indexOf(sel)
                        Txt((at + 1).toString() + "번째, " + sel.label, Type.Meta, Modifier.weight(1f))
                        // 끝에 있는 컷은 갈 수 있는 쪽만 보인다
                        if (at > 0) LinkButton("앞으로", color = Ink.Primary) { if (store.move(sel, -1)) version++ }
                        if (at in 0 until clips.lastIndex) LinkButton("뒤로", color = Ink.Primary) { if (store.move(sel, 1)) version++ }
                        LinkButton("지우기", color = Ink.Danger) {
                            store.delete(sel)
                            chosen = null
                            erased = sel
                            version++
                            // 지난 날의 컷을 다 지우면 그 날짜도 목록에서 사라지므로 오늘로 돌아간다
                            if (clips.size == 1 && day != LocalDate.now()) {
                                day = LocalDate.now()
                                title = ""
                            }
                        }
                    }
                    // 지운 컷은 곧 정말 지워지니, 카메라가 막혀 있어도 되돌리기가 먼저다
                    gone != null && recording == null -> {
                        Txt(gone.label + "에 찍은 컷을 지웠어요", Type.Meta, Modifier.weight(1f))
                        LinkButton("되돌리기", color = Ink.Primary) {
                            if (store.restore(gone)) {
                                if (day != gone.day) title = ""
                                day = gone.day
                                version++
                            }
                            erased = null
                        }
                    }
                    else -> {
                        Txt(if (clips.isEmpty()) words["empty"].orEmpty() else clips.size.toString() + "컷, 이어 붙이면 " + clips.size * 2 + "초", Type.Meta, Modifier.weight(1f))
                        if (trouble != null) LinkButton("다시 시도", color = Ink.Primary) { retry() }
                        else LinkButton("영상 설정", color = Ink.Primary) { if (recording == null) options = true }
                    }
                }
            }
        }
        val list = rememberLazyListState()
        val had = remember { arrayOfNulls<Pair<LocalDate, List<Clip>>>(1) }
        LaunchedEffect(clips) {
            val old = had[0]
            had[0] = day to clips
            if (clips.isEmpty()) return@LaunchedEffect
            // 처음 열거나 날짜를 바꾸거나 새로 찍으면 맨 끝으로. 지웠을 때는 보던 자리에 그대로 둔다
            val came = if (old == null || old.first != day) clips.takeLast(1) else clips.filter { it !in old.second }
            if (clips.last() in came) {
                list.animateScrollToItem(clips.size - 1)
                return@LaunchedEffect
            }
            // 되돌린 컷이나 옮긴 컷이 화면 밖이면 따라간다
            val at = clips.indexOf(came.firstOrNull() ?: chosen)
            val seen = list.layoutInfo.visibleItemsInfo
            if (at >= 0 && seen.isNotEmpty() && (at <= seen.first().index || at >= seen.last().index)) list.animateScrollToItem((at - 1).coerceAtLeast(0))
        }
        LazyRow(
            Modifier.fillMaxWidth().height(80.dp),
            state = list,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(clips, key = { it.file.path }) { c ->
                // 찍는 중에는 컷을 고르거나 지우지 않는다
                ClipCell(c, clips.indexOf(c) + 1, c == chosen, Modifier.animateItem()) { if (exporting == null && recording == null) { chosen = if (chosen == c) null else c; saved = null; message = null } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val stops = S25Ultra.zoomStops.filter { it in listOf(0.6f, 1f, 3f) && it >= zooms.start - 0.01f && it <= zooms.endInclusive + 0.01f }
                val near = stops.lastOrNull { zoom + 0.05f >= it }
                for (z in stops) ZoomDot(z, z == near) { camera.setZoomRatio(z) }
            }
            RecordButton(recording != null, filled, enabled = exporting == null, onPress = { fx.press(feel) }) { onShutter() }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                androidx.compose.animation.AnimatedVisibility(clips.isNotEmpty() && exporting == null && recording == null, enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut()) {
                    PillButton("잇기", tone = Tone.PRIMARY, height = 48.dp) { export() }
                }
            }
        }
    }
    Sheet(visible = options, name = "영상 설정", onDismiss = { options = false }) {
        Options(
            words, title, { title = it }, stamp, { stamp = it },
            tinted = tinted.takeIf { !color.isIdentity }, onTinted = { tinted = it },
            sharp = sharp.takeIf { canSharp },
            onSharp = {
                if (sharp != it && recording == null) {
                    sharp = it
                    onSharp(it)
                    camera.videoCaptureQualitySelector = qualityOf(it)
                }
            },
            music = music, onMusic = { music = it; onMusic(it) },
            onClose = { options = false },
        )
    }
    }
}

/** 컷마다 화질이 다르면 이어 붙이기 어렵다. 한 가지로 정해 두고 없을 때만 가까운 것으로 */
private fun qualityOf(sharp: Boolean): QualitySelector {
    val q = if (sharp) Quality.UHD else Quality.FHD
    return QualitySelector.from(q, FallbackStrategy.lowerQualityOrHigherThan(q))
}

/** 영상 설정. [tinted] 나 [sharp] 가 null 이면 고를 것이 없어서 보이지 않는다 */
@Composable
private fun Options(
    words: Map<String, String>,
    title: String,
    onTitle: (String) -> Unit,
    stamp: Boolean,
    onStamp: (Boolean) -> Unit,
    tinted: Boolean?,
    onTinted: (Boolean) -> Unit,
    sharp: Boolean?,
    onSharp: (Boolean) -> Unit,
    music: Music,
    onMusic: (Music) -> Unit,
    onClose: () -> Unit,
) {
    @Composable
    fun Pick(name: String, on: Boolean, yes: String, no: String, set: (Boolean) -> Unit) {
        VGap(16.dp)
        Txt(name, Type.Label)
        VGap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(no, !on) { set(false) }
            Chip(yes, on) { set(true) }
        }
    }
    SheetHead("영상 설정", onClose)
    VGap(8.dp)
    Txt("제목", Type.Label)
    VGap(8.dp)
    TextBox(title, { onTitle(VlogStore.titleOf(it, VlogExport.TITLE_MAX)) }, "영상 제목", words["title_hint"].orEmpty())
    VGap(8.dp)
    Txt(words["title_note"].orEmpty(), Type.Meta)
    Pick("찍은 시각", stamp, "넣기", "빼기", onStamp)
    if (tinted != null) Pick("색감", tinted, "입히기", "원래 색", onTinted)
    VGap(16.dp)
    Txt("배경음악", Type.Label)
    VGap(8.dp)
    // 고르면 바로 조금 들려준다. 설정을 닫으면 멎는다
    var hear by remember { mutableStateOf(Music.NONE) }
    var heard by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in Music.entries) Chip(m.label, m == music) {
            onMusic(m)
            hear = m
            // 다 들은 뒤 같은 것을 다시 눌러도 처음부터 들려준다
            heard += 1
        }
    }
    VGap(8.dp)
    Txt(words["music_note"].orEmpty(), Type.Meta)
    LaunchedEffect(hear, heard) { if (hear != Music.NONE) listen(context, hear) }
    // 듣다가 앱을 나가면 같이 멎는다
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) hear = Music.NONE }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch) }
    }
    if (sharp != null) {
        Pick("화질", sharp, "선명하게", "보통", onSharp)
        if (sharp) {
            VGap(8.dp)
            Txt(words["sharp_note"].orEmpty(), Type.Meta)
        }
    }
    VGap(8.dp)
}

/** 배경음악을 9초 들려준다. 그 전에 그만두면 바로 멎는다 */
private suspend fun listen(context: Context, music: Music) {
    val pcm = withContext(Dispatchers.Default) { Band.play(music, 9.0) }
    val kind = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    val track = runCatching {
        AudioTrack.Builder()
            .setAudioAttributes(kind)
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Band.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
    }.getOrNull() ?: return
    // 듣던 음악은 잠깐 멈추고 들려준다. 전화가 오면 이쪽이 멎는다
    val sound = context.getSystemService(AudioManager::class.java)
    val turn = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(kind)
        .setOnAudioFocusChangeListener { if (it < 0) runCatching { track.pause() } }.build()
    try {
        if (sound.requestAudioFocus(turn) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        track.write(pcm, 0, pcm.size)
        track.play()
        delay(9_000)
    } catch (_: IllegalStateException) {
    } finally {
        sound.abandonAudioFocusRequest(turn)
        track.release()
    }
}

private fun dayName(d: LocalDate): String {
    val today = LocalDate.now()
    return when (d) {
        today -> "오늘"
        today.minusDays(1) -> "어제"
        else -> d.monthValue.toString() + "월 " + d.dayOfMonth + "일"
    }
}

@Composable
private fun ZoomDot(z: Float, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.semantics { contentDescription = zoomLabel(z); selected = on }.press(onClick).size(44.dp, 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(zoomLabel(z).removeSuffix("배"), Type.Label, color = if (on) Ink.Primary else Ink.TextSoft, maxLines = 1)
    }
}

/** 누르면 2초 찍는다. 찍는 동안 둘레가 차오른다 */
@Composable
private fun RecordButton(on: Boolean, filled: Float, enabled: Boolean, onPress: () -> Unit, onClick: () -> Unit) {
    val f by animateFloatAsState(filled, label = "record")
    Box(
        Modifier.semantics { contentDescription = if (on) "찍는 중" else "2초 찍기" }
            .press({ if (enabled && !on) onClick() }) { if (it && enabled && !on) onPress() }.size(76.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val w = 4.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            val at = Offset(w / 2f, w / 2f)
            drawArc(if (enabled) Ink.Text else Ink.Line, 0f, 360f, false, at, box, style = Stroke(w))
            if (on) drawArc(Ink.Danger, -90f, 360f * f, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        }
        // 동그라미가 네모로 오므라든다
        val side by animateDpAsState(if (on) 28.dp else 56.dp, spring(dampingRatio = 0.7f, stiffness = 420f), label = "record side")
        val corner by animateDpAsState(if (on) 8.dp else 28.dp, label = "record corner")
        Box(
            Modifier.size(side).clip(RoundedCornerShape(corner))
                .background(if (enabled) Ink.Danger else Ink.Muted),
        )
    }
}

/** 컷의 첫 장면. 줄을 밀 때마다 영상을 다시 풀지 않게 들고 있고, 한꺼번에 둘까지만 풀어 카메라와 다투지 않는다 */
private val frames = LruCache<String, ImageBitmap>(64)
@OptIn(ExperimentalCoroutinesApi::class)
private val framing = Dispatchers.IO.limitedParallelism(2)

@Composable
private fun ClipCell(c: Clip, no: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = remember { SquircleShape(Radii.Thumb, Radii.SMOOTHING) }
    val image by produceState(frames[c.file.path], c.file.path) {
        if (value == null) value = withContext(framing) { frameOf(c.file)?.asImageBitmap()?.also { frames.put(c.file.path, it) } }
    }
    // 글자를 크게 쓰면 찍은 시각이 잘리지 않게 칸도 넓힌다
    val wide = 48.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Box(
        modifier.semantics { contentDescription = c.label + "에 찍은 컷, ${no}번째"; selected = on }.press(onClick)
            .width(wide).height(72.dp).clip(shape).background(Ink.Muted)
            .then(if (on) Modifier.border(2.dp, Ink.Primary, shape) else Modifier),
        contentAlignment = Alignment.BottomCenter,
    ) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxWidth().background(Ink.Bg).padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
            Txt(c.label, Type.Meta, color = Ink.Text, maxLines = 1)
        }
    }
}

/** 컷 하나를 소리 없이 되풀이해 튼다. 첫 장면이 나오기 전에는 뒤의 카메라가 비쳐 까만 틈이 없다 */
@Composable
private fun ClipPlayer(file: File, onClose: () -> Unit) {
    androidx.compose.runtime.key(file.path) {
        val player = remember { MediaPlayer() }
        var ratio by remember { mutableFloatStateOf(9f / 16f) }
        var ready by remember { mutableStateOf(false) }
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            // 앱을 내려 두면 멈추고, 돌아오면 이어서 튼다. 아직 준비되지 않았으면 거절하니 그대로 둔다
            val watch = LifecycleEventObserver { _, e ->
                if (e == Lifecycle.Event.ON_STOP) runCatching { if (player.isPlaying) player.pause() }
                if (e == Lifecycle.Event.ON_START && ready) runCatching { player.start() }
            }
            owner.lifecycle.addObserver(watch)
            onDispose {
                owner.lifecycle.removeObserver(watch)
                player.release()
            }
        }
        BackHandler { onClose() }
        Box(
            Modifier.fillMaxSize().semantics {
                contentDescription = "고른 컷. 누르면 카메라로 돌아가요"
                onClick { onClose(); true }
            }
                .pointerInput(Unit) { detectTapGestures { onClose() } },
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = false
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            var out: Surface? = null
                            override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) {
                                // 이미 틀고 있으면 새 자리만 알려 주고 나머지는 그대로 둔다 (setDataSource 가 거절한다)
                                val s = Surface(t)
                                out = s
                                runCatching {
                                    player.setSurface(s)
                                    player.setDataSource(file.path)
                                    player.isLooping = true
                                    player.setVolume(0f, 0f)
                                    player.setOnVideoSizeChangedListener { _, vw, vh -> if (vw > 0 && vh > 0) ratio = vw.toFloat() / vh }
                                    player.setOnPreparedListener {
                                        ready = true
                                        // 준비하는 사이에 앱을 내렸으면 돌아올 때(ON_START) 튼다
                                        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) it.start()
                                    }
                                    player.prepareAsync()
                                }
                            }

                            override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = Unit
                            override fun onSurfaceTextureUpdated(t: SurfaceTexture) = Unit
                            override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean {
                                runCatching { player.setSurface(null) }
                                out?.release()
                                return true
                            }
                        }
                    }
                },
                modifier = Modifier.aspectRatio(ratio),
            )
            Txt("찍은 컷", Type.Label, Modifier.align(Alignment.TopStart).padding(12.dp).background(Ink.GlassSolid, SquircleShape(Radii.Item, Radii.SMOOTHING)).padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

private fun frameOf(f: File): Bitmap? {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(f.path)
        r.getScaledFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 240, 240)
    } catch (_: RuntimeException) {
        null
    } finally {
        r.release()
    }
}
