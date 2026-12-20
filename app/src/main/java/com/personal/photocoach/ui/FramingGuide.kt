package com.personal.photocoach.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.personal.photocoach.coach.*
import com.personal.photocoach.device.zoomLabel
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class GuideSession {
    var active by mutableStateOf(false)
    var manual by mutableStateOf<LayoutGuide?>(null)
    var suggestion by mutableStateOf<LayoutGuide?>(null)
    var point by mutableStateOf<Spot?>(null)
    var tapped by mutableStateOf<Spot?>(null)
    var applied by mutableStateOf(false)
    var scanning by mutableStateOf(true)
    var revision by mutableIntStateOf(0)
    val guide get() = manual ?: suggestion ?: LayoutGuide.CENTER

    fun select(spot: Spot?) {
        tapped = spot
        point = null
        suggestion = null
        scanning = true
        applied = false
        revision++
    }
    fun toggle() {
        active = !active
        manual = null
        select(null)
    }
}

/** PreviewView의 실제 크롭을 사용한다. 한 번에 한 장만 처리하고 시트와 백그라운드에서는 멈춘다. */
@Composable
fun TrackSubject(session: GuideSession, view: PreviewView, quarter: Int, travel: Boolean, zoom: Float) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(view, quarter, travel, session.revision, zoom, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val tracker = SpotTracker()
            var tap = session.tapped
            session.tapped = null
            session.point = null
            session.scanning = true
            delay(180)
            while (true) {
                val bitmap = runCatching { view.bitmap }.getOrNull()
                val next = if (bitmap == null) null else withContext(Dispatchers.Default) {
                    try {
                        val small = Bitmap.createScaledBitmap(bitmap, SpotTracker.W, SpotTracker.H, true)
                        val data = IntArray(SpotTracker.W * SpotTracker.H)
                        small.getPixels(data, 0, SpotTracker.W, 0, 0, SpotTracker.W, SpotTracker.H)
                        if (small !== bitmap) small.recycle()
                        for (i in data.indices) {
                            val c = data[i]
                            data[i] = ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8
                        }
                        tracker.update(data, tap)?.upright(quarter)
                    } finally { bitmap.recycle() }
                }
                session.scanning = false
                session.point = next
                if (next != null) {
                    tap = null
                    if (session.suggestion == null) session.suggestion = LayoutGuide.suggest(next, travel)
                }
                delay(300)
            }
        }
    }
}

@Composable
fun FrameMarks(guide: LayoutGuide, aim: Aim?, modifier: Modifier = Modifier, review: Boolean = false) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val scale = aim?.scale ?: 1f
        val target = aim?.target ?: guide.target
        val center = Offset(target.x * w, target.y * h)
        val thin = 1.dp.toPx()
        fun line(a: Offset, b: Offset) {
            drawLine(Ink.GuideShadow, a, b, 3f * thin)
            drawLine(Ink.Text.copy(alpha = 0.82f), a, b, thin)
        }
        if (guide == LayoutGuide.STREET) {
            for (x in listOf(0f,w)) for (y in listOf(0f,h)) line(Offset(x,y),center)
        } else {
            line(Offset(center.x,0f),Offset(center.x,h))
            if (guide == LayoutGuide.CENTER) line(Offset(0f,center.y), Offset(w,center.y))
        }
        if (review) return@Canvas
        val tint = if (aim?.aligned == true) Ink.Good else Ink.Text
        val halfW = w / (2 * scale) - 4f * thin
        val halfH = h / (2 * scale) - 4f * thin
        val frameCenter = Offset(w/2 + (aim?.dx ?: 0f)*w, h/2 + (aim?.dy ?: 0f)*h)
        for (sx in listOf(-1f,1f)) for (sy in listOf(-1f,1f)) {
            val corner = frameCenter + Offset(sx*halfW, sy*halfH)
            drawLine(tint, corner, corner - Offset(sx*22*thin,0f), 3*thin)
            drawLine(tint, corner, corner - Offset(0f,sy*22*thin), 3*thin)
        }
        drawCircle(Ink.GuideShadow, 16*thin, center, style = Stroke(5*thin))
        drawCircle(tint, 16*thin, center, style = Stroke(2*thin))
        if (aim != null) {
            val dot = Offset(aim.point.x*w, aim.point.y*h)
            if (!aim.aligned) line(dot, center)
            drawCircle(Ink.Bg, 9*thin, dot)
            drawCircle(Ink.Good, 7*thin, dot)
        }
    }
}

@Composable
fun GuideBar(session: GuideSession, aim: Aim?, copy: Map<String, List<String>>, haze: HazeState?, apply: (Float) -> Unit) {
    val guide = session.guide
    val note = copy.getValue(guide.name)
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    Column(Modifier.fillMaxWidth().glass(haze,shape).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val label = when {
                session.applied -> "배율을 적용했어요"
                session.scanning -> "주인공을 찾고 있어요"
                aim == null -> "주인공을 다시 눌러 주세요"
                else -> aim.direction
            }
            Txt(label, Type.Label, Modifier.weight(1f), color = if (aim?.aligned == true) Ink.Good else Ink.Text)
            if (session.applied) LinkButton("다시 맞추기") { session.select(null) }
            else if (aim != null && aim.aligned && aim.scale > 1.01f) {
                PillButton(zoomLabel(aim.proposed) + " 적용", tone = Tone.PRIMARY, height = 40.dp) { apply(aim.proposed) }
            } else LinkButton("다시 찾기") { session.manual = null; session.select(null) }
            Box(Modifier.semantics { contentDescription = "구도 안내 끄기" }.press { session.toggle() }.size(40.dp),
                contentAlignment = Alignment.Center) { Icon(Ic.Close, size = 20.dp) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (g in LayoutGuide.entries) {
                Chip(copy.getValue(g.name)[0], guide == g) {
                    if (session.applied) session.select(null)
                    session.manual = g
                }
            }
        }
        VGap(8.dp)
        Txt(if (!session.applied && aim != null && !aim.aligned) "초록 점을 원에 맞춰요. 다른 곳을 눌러 바꿀 수 있어요." else note[1],
            Type.Meta, color = Ink.Text)
    }
}

data class ShotInfo(val uri: Uri, val guide: LayoutGuide, val zoom: Float, val look: String)

@Composable
fun ColumnScope.ShotCard(shot: ShotInfo, copy: Map<String, List<String>>, close: () -> Unit, gallery: () -> Unit) {
    val context = LocalContext.current
    var lines by remember { mutableStateOf(true) }
    val image by produceState<ImageBitmap?>(null, shot.uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, shot.uri)) { decoder, info, _ ->
                    val size = info.size
                    val scale = (1080f / maxOf(size.width, size.height)).coerceAtMost(1f)
                    decoder.setTargetSize((scale * size.width).roundToInt(), (scale * size.height).roundToInt())
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt("촬영 기록", Type.Title, Modifier.weight(1f))
        LinkButton("닫기", onClick = close)
    }
    image?.let { bitmap ->
        Box(Modifier.align(Alignment.CenterHorizontally).heightIn(max = 360.dp).aspectRatio(bitmap.width.toFloat() / bitmap.height)
            .clip(SquircleShape(Radii.Field, Radii.SMOOTHING))) {
            Image(bitmap, "방금 찍은 사진", Modifier.fillMaxSize())
            if (lines) FrameMarks(shot.guide, null, Modifier.fillMaxSize(), review = true)
        }
    }
    VGap(12.dp)
    Txt(copy.getValue(shot.guide.name)[0] + "   /   " + zoomLabel(shot.zoom) + "   /   " + shot.look, Type.Label)
    Txt(Build.MODEL + "   /   " + copy.getValue(shot.guide.name)[1], Type.Soft)
    VGap(8.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        LinkButton(if (lines) "구도선 끄기" else "구도선 켜기") { lines = !lines }
        Spacer(Modifier.weight(1f))
        PillButton("갤러리에서 보기", height = 44.dp, onClick = gallery)
    }
}
