package com.personal.photocoach.vlog

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.data.Feedback
import com.personal.photocoach.device.S25Ultra
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.ui.Chip
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.LinkButton
import com.personal.photocoach.ui.PillButton
import com.personal.photocoach.ui.Radii
import com.personal.photocoach.ui.SquircleShape
import com.personal.photocoach.ui.Tone
import com.personal.photocoach.ui.Txt
import com.personal.photocoach.ui.Type
import com.personal.photocoach.ui.VGap
import com.personal.photocoach.ui.press
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

private const val CLIP_MS = 2000L

private typealias ViewController = androidx.camera.view.CameraController

/**
 * 2초 영상: 하루 동안 2초씩 찍어 두었다가 하나로 잇는다. 사진 화면과 카메라를 따로 쓴다.
 * 컷 크기(넓게, 중간, 가깝게)를 차례로 권해서 이어 붙였을 때 밋밋하지 않게 한다.
 */
@SuppressLint("MissingPermission")
@Composable
fun VlogScreen(words: Map<String, String>, feedback: Feedback, look: LookParams, onBack: () -> Unit) {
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

    var recording by remember { mutableStateOf<Recording?>(null) }
    var filled by remember { mutableFloatStateOf(0f) }
    var message by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    var stamp by remember { mutableStateOf(true) }
    // 사진 화면에서 고른 색감. 컷은 원래 색으로 두고 이어 붙일 때 입혀서, 나중에 다른 색으로도 만들 수 있다
    val color = remember(look) { LookCube.colorOnly(look) }
    var tinted by remember { mutableStateOf(!color.isIdentity) }
    var exporting by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableIntStateOf(0) }

    val camera = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(ViewController.VIDEO_CAPTURE)
            // 미리보기도 영상과 같은 16:9 로 받아야 보이는 만큼 찍힌다
            previewResolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY).build()
            // 컷마다 화질이 다르면 이어 붙이기 어렵다. FHD 로 고정하고 없을 때만 가까운 것으로
            videoCaptureQualitySelector = QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD))
        }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var zooms by remember { mutableStateOf(1f..1f) }
    DisposableEffect(owner) {
        val watch = Observer<androidx.camera.core.ZoomState?> { z ->
            if (z != null) {
                zoom = z.zoomRatio
                zooms = z.minZoomRatio..z.maxZoomRatio
            }
        }
        camera.zoomState.observe(owner, watch)
        camera.bindToLifecycle(owner)
        onDispose {
            recording?.stop()
            camera.zoomState.removeObserver(watch)
            camera.unbind()
            fx.release()
        }
    }

    fun start() {
        if (recording != null || exporting != null) return
        val now = LocalTime.now()
        val today = LocalDate.now()
        val file = store.newFile(today, now)
        val part = store.partOf(file)
        val mic = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        message = null
        saved = null
        chosen = null
        day = today
        filled = 0f
        try {
            recording = camera.startRecording(
                FileOutputOptions.Builder(part).setDurationLimitMillis(CLIP_MS).build(),
                if (mic) AudioConfig.create(true) else AudioConfig.AUDIO_DISABLED,
                context.mainExecutor,
            ) { e ->
                when (e) {
                    is VideoRecordEvent.Status -> filled = (e.recordingStats.recordedDurationNanos / 1e6f / CLIP_MS).coerceIn(0f, 1f)
                    is VideoRecordEvent.Finalize -> {
                        recording = null
                        filled = 0f
                        // 2초가 차서 멈춘 것은 잘 찍힌 것이다. 그 밖에 중간에 끊긴 컷은 남기지 않는다
                        if (e.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED && part.renameTo(file)) {
                            fx.good(feedback)
                        } else {
                            part.delete()
                            message = words["cut"]
                        }
                        version++
                    }
                    else -> Unit
                }
            }
        } catch (_: RuntimeException) {
            part.delete()
            message = words["not_ready"]
        }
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

    fun export() {
        if (exporting != null || recording != null || clips.isEmpty()) return
        message = null
        saved = null
        chosen = null
        progress = 0
        exporting = scope.launch {
            try {
                VlogExport.run(context, clips, stamp, color.takeIf { tinted }, onProgress = { progress = it }) {
                    saved = it
                    message = words["done"]
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                message = words["failed"]
            } finally {
                exporting = null
            }
        }
    }

    fun leave() {
        when {
            exporting != null -> message = words["busy"]
            recording != null -> Unit
            else -> onBack()
        }
    }
    BackHandler { leave() }

    Column(Modifier.fillMaxSize().background(Ink.Bg).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            LinkButton("사진으로") { leave() }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in days) Chip(dayName(d), d == day) {
                    if (exporting == null && recording == null) {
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
            Box(Modifier.aspectRatio(9f / 16f, matchHeightConstraintsFirst = true).clip(SquircleShape(Radii.Card, Radii.SMOOTHING)).background(Color.Black)) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            // 둥근 모서리로 자르려면 TextureView 방식이어야 한다
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            controller = camera
                        }
                    },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        renderEffect = if (!tinted || color.isIdentity || size.width < 1f) null
                        else LookShader.previewEffect(color, size.width, size.height, 0f).asComposeRenderEffect()
                    },
                )
            }
        }
        VGap(8.dp)
        Column(Modifier.padding(horizontal = 20.dp)) {
            Txt(
                message ?: words[if (day == LocalDate.now()) VlogStore.nextShot(clips.size) else "past"].orEmpty(),
                Type.Label,
            )
            VGap(4.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val sel = chosen
                val done = saved
                when {
                    exporting != null -> {
                        Txt("만드는 중 $progress%", Type.Meta, Modifier.weight(1f))
                        LinkButton("그만두기") { exporting?.cancel() }
                    }
                    done != null -> {
                        Txt("갤러리의 PhotoCoach 폴더에 저장했어요.", Type.Meta, Modifier.weight(1f))
                        LinkButton("영상 보기", color = Ink.Primary) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW).setDataAndType(done, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                )
                            }.onFailure { message = words["open_failed"] }
                        }
                    }
                    sel != null -> {
                        Txt(sel.label + "에 찍은 컷", Type.Meta, Modifier.weight(1f))
                        LinkButton("이 컷 지우기", color = Ink.Danger) {
                            store.delete(sel)
                            chosen = null
                            version++
                        }
                    }
                    else -> {
                        Txt(if (clips.isEmpty()) words["empty"].orEmpty() else clips.size.toString() + "컷, 이어 붙이면 " + clips.size * 2 + "초", Type.Meta, Modifier.weight(1f))
                        if (!color.isIdentity) LinkButton(if (tinted) "색감 켬" else "색감 끔", color = if (tinted) Ink.Primary else Ink.TextSoft) { tinted = !tinted }
                        LinkButton(if (stamp) "시각 켬" else "시각 끔", color = if (stamp) Ink.Primary else Ink.TextSoft) { stamp = !stamp }
                    }
                }
            }
        }
        val list = rememberLazyListState()
        LaunchedEffect(clips.size) { if (clips.isNotEmpty()) list.animateScrollToItem(clips.size - 1) }
        LazyRow(
            Modifier.fillMaxWidth().height(80.dp),
            state = list,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(clips, key = { it.file.path }) { c ->
                // 찍는 중에는 컷을 고르거나 지우지 않는다
                ClipCell(c, c == chosen) { if (exporting == null && recording == null) { chosen = if (chosen == c) null else c; saved = null; message = null } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val stops = S25Ultra.zoomStops.filter { it in listOf(0.6f, 1f, 3f) && it >= zooms.start - 0.01f && it <= zooms.endInclusive + 0.01f }
                val near = stops.lastOrNull { zoom + 0.05f >= it }
                for (z in stops) ZoomDot(z, z == near) { camera.setZoomRatio(z) }
            }
            RecordButton(recording != null, filled, enabled = exporting == null) { onShutter() }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (clips.isNotEmpty() && exporting == null && recording == null) PillButton("잇기", tone = Tone.PRIMARY, height = 48.dp) { export() }
            }
        }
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
        Modifier.semantics { contentDescription = zoomLabel(z); selected = on }.press(onClick).size(40.dp, 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Txt(zoomLabel(z).removeSuffix("배"), Type.Label, color = if (on) Ink.Primary else Ink.TextSoft, maxLines = 1)
    }
}

/** 누르면 2초 찍는다. 찍는 동안 둘레가 차오른다 */
@Composable
private fun RecordButton(on: Boolean, filled: Float, enabled: Boolean, onClick: () -> Unit) {
    val f by animateFloatAsState(filled, label = "record")
    Box(
        Modifier.semantics { contentDescription = if (on) "찍는 중" else "2초 찍기" }
            .press { if (enabled && !on) onClick() }.size(76.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val w = 4.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            val at = Offset(w / 2f, w / 2f)
            drawArc(if (enabled) Ink.Text else Ink.Line, 0f, 360f, false, at, box, style = Stroke(w))
            if (on) drawArc(Ink.Danger, -90f, 360f * f, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Box(
            Modifier.size(if (on) 28.dp else 56.dp).clip(if (on) SquircleShape(8.dp, Radii.SMOOTHING) else CircleShape)
                .background(if (enabled) Ink.Danger else Ink.Muted),
        )
    }
}

@Composable
private fun ClipCell(c: Clip, on: Boolean, onClick: () -> Unit) {
    val shape = remember { SquircleShape(12.dp, Radii.SMOOTHING) }
    val image by produceState<ImageBitmap?>(null, c.file.path) {
        value = withContext(Dispatchers.IO) { frameOf(c.file)?.asImageBitmap() }
    }
    Box(
        Modifier.semantics { contentDescription = c.label + "에 찍은 컷"; selected = on }.press(onClick)
            .width(48.dp).height(72.dp).clip(shape).background(Ink.Muted)
            .then(if (on) Modifier.border(2.dp, Ink.Primary, shape) else Modifier),
        contentAlignment = Alignment.BottomCenter,
    ) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxWidth().background(Ink.Bg).padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
            Txt(c.label, Type.Meta, color = Ink.Text, maxLines = 1)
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
