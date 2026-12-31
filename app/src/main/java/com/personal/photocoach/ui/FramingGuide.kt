package com.personal.photocoach.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.view.TextureView
import androidx.activity.compose.LocalActivity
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.personal.photocoach.camera.SubjectModel
import com.personal.photocoach.coach.*
import com.personal.photocoach.data.Term
import com.personal.photocoach.device.phoneName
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

    /** 찍거나 시트를 여닫아도 고른 주인공을 잊지 않게 화면 밖에 둔다 */
    var tracker = SpotTracker()
        private set
    private var trackedZoom = 0f

    /** 배율이 바뀌면 주인공이 옮겨 갔을 자리에서 다시 찾는다 */
    fun follow(zoom: Float) {
        val old = trackedZoom
        if (old > 0f && kotlin.math.abs(zoom / old - 1f) < 0.01f) return
        trackedZoom = zoom
        if (old <= 0f) return
        val at = tapped ?: tracker.spot ?: return
        tapped = at.zoomed(zoom / old)
        if (tapped == null) tracker = SpotTracker()
    }

    /** AI 가 찾은 주인공과 길. 사람이 보는 방향 좌표 */
    var subject by mutableStateOf<Subject?>(null)
        private set
    var road by mutableStateOf<Road?>(null)
        private set
    /** 추천한 까닭 (tips.json 의 reasons) */
    var reason by mutableStateOf<String?>(null)
        private set
    /** 사용자가 눌러서 고른 주인공이면 AI 가 바꾸지 않는다 */
    var byHand = false
        private set
    private val roads = RoadMemory()
    private val horizons = HorizonMemory()
    private var horizon by mutableStateOf<Float?>(null)
    private var horizonDrift: Spot? = null
    private var misses = 0
    private var drift: Spot? = null
    private var nextAdvice: Advice? = null

    /** 추적기가 본 자리. AI 는 1초에 한 번이라 그 사이 움직임을 여기서 이어 붙인다 */
    var seen: Spot? = null
        private set

    /** 지금 보여 줄 주인공 네모 (추적한 만큼 옮긴 것) */
    val box: Area?
        get() {
            val s = subject ?: return null
            val p = point ?: return null
            if (byHand) return s.box.takeIf { it.has(p, 0.03f) }
            return s.box.moved(p.x - s.spot.x, p.y - s.spot.y)
        }

    /** 원에 맞출 자리. 소실점 구도에서 길을 찾았으면 길이 모이는 점 */
    val target: Spot?
        get() {
            val at = if (guide == LayoutGuide.STREET && road != null) road?.point else point
            if (!guide.flat) return at
            // 하늘과 땅 구도는 높이만 본다. 지평선을 못 찾았으면 누른 자리의 높이로
            return (if (byHand) at?.y else horizon ?: at?.y)?.let { Spot(0.5f, it) }
        }

    /** 추적 결과를 반영한다. 추적을 놓쳐도 AI 가 찾은 자리가 있으면 그것을 쓴다 */
    fun place(at: Spot?, travel: Boolean) {
        seen = at
        val line = horizons.y
        val base = horizonDrift
        horizon = if (line != null && at != null && base != null) line + at.y - base.y else line
        val s = subject
        point = if (byHand || s == null) {
            at
        } else {
            val from = drift
            if (at != null && from != null) Spot(s.spot.x + at.x - from.x, s.spot.y + at.y - from.y) else s.spot
        }
        if (at != null && s == null && road == null && horizon == null && suggestion == null) suggestion = LayoutGuide.suggest(at, travel)
    }

    /** AI 결과를 반영한다. [at] 은 그 장면을 뜬 순간 추적기가 보던 자리 */
    fun read(all: List<Subject>, found: Road?, at: Spot?, quarter: Int, line: Float? = null) {
        horizons.add(line)
        horizon = horizons.y
        horizonDrift = at
        roads.add(found)
        road = roads.road
        val hand = point
        val pick = if (byHand) all.filter { hand != null && it.box.has(hand, 0.03f) }.minByOrNull { it.box.area }
        else SubjectDecoder.pick(all, subject)
        if (pick != null) {
            misses = 0
            subject = pick
            drift = at
            // 추적기가 다른 것을 보고 있으면 AI 가 찾은 자리로 옮긴다
            if (!byHand && (at == null || !pick.box.has(at))) {
                drift = null
                horizonDrift = null
                tapped = pick.spot.upright((4 - quarter) % 4)
            }
        } else if (++misses >= 3) {
            subject = null
            drift = null
        }
        if (subject != null || road != null || horizon != null) scanning = false
        // 추천이 한 장마다 바뀌면 따라가기 힘들다. 두 번 잇따라 같을 때만 바꾼다
        val advice = Advice.of(subject, road, horizon.takeIf { !byHand })
        if (advice == null) reason = null
        else if (advice == nextAdvice || reason == null) {
            suggestion = advice.guide
            reason = advice.reason
        }
        nextAdvice = advice
    }

    /** 폰을 돌리면 좌표가 달라지므로 다시 읽는다 */
    fun forgetScene() {
        subject = null
        drift = null
        seen = null
        reason = null
        nextAdvice = null
        misses = 0
        horizons.clear()
        horizon = null
        horizonDrift = null
        repeat(2) { roads.add(null) }
        road = null
    }

    fun select(spot: Spot?) {
        forgetScene()
        byHand = spot != null
        tracker = SpotTracker()
        trackedZoom = 0f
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

/**
 * 화면에 보이는 부분만 작게 바로 뜬다 (전체 크기를 떠서 줄이면 메인 스레드에서 11MB 를 옮긴다).
 * TextureView 는 PreviewView 보다 크게 놓이고 넘친 곳이 잘리므로, 그만큼 크게 떠서 같은 자리를 자른다.
 */
internal fun PreviewView.smallFrame(w: Int, h: Int): Bitmap? {
    val tv = getChildAt(0) as? TextureView ?: return null
    if (width <= 0 || height <= 0 || tv.scaleX <= 0f || tv.scaleY <= 0f || tv.pivotX != 0f || tv.pivotY != 0f) return null
    val fullW = (w * tv.width * tv.scaleX / width).roundToInt()
    val fullH = (h * tv.height * tv.scaleY / height).roundToInt()
    // 화면보다 작게 놓였거나 터무니없이 크면 원래 방식으로
    if (fullW !in w..w * 4 || fullH !in h..h * 4) return null
    val x = (-tv.x / width * w).roundToInt().coerceIn(0, fullW - w)
    val y = (-tv.y / height * h).roundToInt().coerceIn(0, fullH - h)
    val full = tv.getBitmap(fullW, fullH) ?: return null
    val cut = Bitmap.createBitmap(full, x, y, w, h)
    if (cut !== full) full.recycle()
    return cut
}

/**
 * PreviewView의 실제 크롭을 사용한다. 한 번에 한 장만 처리하고 시트와 백그라운드에서는 멈춘다.
 * 저장하는 동안(paused)은 쉬기만 하고, 배율이나 방향이 바뀌어도 고른 주인공을 이어 간다.
 */
@Composable
fun TrackSubject(session: GuideSession, view: PreviewView, quarter: Int, travel: Boolean, zoom: Float, paused: Boolean) {
    val owner = LocalLifecycleOwner.current
    val quarterNow by rememberUpdatedState(quarter)
    val travelNow by rememberUpdatedState(travel)
    val zoomNow by rememberUpdatedState(zoom)
    val pausedNow by rememberUpdatedState(paused)
    LaunchedEffect(view, session.revision, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            delay(180)
            while (true) {
                if (pausedNow) {
                    delay(200)
                    continue
                }
                session.follow(zoomNow)
                val tracker = session.tracker
                val tap = session.tapped
                val bitmap = runCatching { view.smallFrame(SpotTracker.W, SpotTracker.H) ?: view.bitmap }.getOrNull()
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
                        tracker.update(data, tap)
                    } finally { bitmap.recycle() }
                }
                if (session.tracker !== tracker) continue
                val seen = next?.upright(quarterNow)
                session.scanning = false
                session.place(seen, travelNow)
                if (seen != null && session.tapped === tap) session.tapped = null
                delay(300)
            }
        }
    }
}

/** 지금 화면을 사람이 보는 방향으로 바로 세운 작은 그림. 메인 스레드에서 부른다 */
private suspend fun PreviewView.scene(quarter: Int): Upright? {
    if (width <= 0 || height <= 0) return null
    val k = 320f / maxOf(width, height)
    val w = (width * k).roundToInt().coerceIn(1, 320)
    val h = (height * k).roundToInt().coerceIn(1, 320)
    val frame = runCatching { smallFrame(w, h) ?: bitmap }.getOrNull() ?: return null
    return withContext(Dispatchers.Default) {
        try {
            val small = Bitmap.createScaledBitmap(frame, w, h, true)
            val px = IntArray(w * h)
            small.getPixels(px, 0, w, 0, 0, w, h)
            if (small !== frame) small.recycle()
            Upright.of(px, w, h, quarter)
        } finally { frame.recycle() }
    }
}

/**
 * 구도 안내를 켜지 않았을 때, 사람을 찍는 장면에서만 3초에 한 번 뒤에 다른 사람이 있는지 본다.
 * 지나가는 사람마다 말하지 않게 두 번 잇따라 보일 때만 켠다.
 */
@Composable
fun WatchCrowd(view: PreviewView, quarter: Int, paused: Boolean, kinds: Set<Int>, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val quarterNow by rememberUpdatedState(quarter)
    val pausedNow by rememberUpdatedState(paused)
    val tell by rememberUpdatedState(onChange)
    DisposableEffect(Unit) { onDispose { tell(false) } }
    LaunchedEffect(view, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var model: SubjectModel? = null
            var last = false
            try {
                withContext(Dispatchers.Default) { model = runCatching { SubjectModel(context, kinds) }.getOrNull() }
                while (model != null) {
                    delay(3000)
                    if (pausedNow) continue
                    val img = view.scene(quarterNow) ?: continue
                    val now = withContext(Dispatchers.Default) {
                        runCatching { model?.find(img)?.let(Spotlight::crowd) }.getOrNull() == true
                    }
                    tell(now && last)
                    last = now
                }
            } finally {
                model?.close()
            }
        }
    }
}

/**
 * 1초에 한 번 장면을 읽는다: 무엇이 있는지(AI), 길이 어디로 모이는지(선 찾기).
 * 폰 안에서만 처리하고, 구도 안내가 켜져 있고 앱이 앞에 있을 때만 돈다. 모델을 못 열면 예전처럼 추적만 한다.
 */
@Composable
fun ReadScene(session: GuideSession, view: PreviewView, quarter: Int, paused: Boolean, kinds: Set<Int>, wide: Boolean) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val quarterNow by rememberUpdatedState(quarter)
    val pausedNow by rememberUpdatedState(paused)
    val wideNow by rememberUpdatedState(wide)
    LaunchedEffect(session, quarter) { session.forgetScene() }
    LaunchedEffect(session, view, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var model: SubjectModel? = null
            try {
                withContext(Dispatchers.Default) {
                    model = runCatching { SubjectModel(context, kinds) }.getOrNull()
                }
                while (true) {
                    delay(if (pausedNow) 300 else 700)
                    if (pausedNow) continue
                    val q = quarterNow
                    val at = session.seen
                    val round = session.revision
                    val img = view.scene(q) ?: continue
                    val result = withContext(Dispatchers.Default) {
                        val (gray, gw, gh) = img.gray(128)
                        Triple(runCatching { model?.find(img) }.getOrNull().orEmpty(), RoadFinder.find(gray, gw, gh), HorizonFinder.find(gray, gw, gh))
                    }
                    // 그 사이 돌리거나 다시 골랐으면 버린다
                    if (q == quarterNow && round == session.revision && !pausedNow) session.read(result.first, result.second, at, q, result.third.takeIf { wideNow })
                }
            } finally {
                model?.close()
            }
        }
    }
}

/** 찾은 주인공의 옅은 네모와 이름, 길의 양쪽 선. 손가락 입력은 막지 않는다 */
@Composable
fun SceneMarks(session: GuideSession, names: Map<Int, String>, modifier: Modifier = Modifier) {
    val box = session.box
    val road = session.road.takeIf { session.guide == LayoutGuide.STREET }
    val name = session.subject?.let { names[it.kind] }
    BoxWithConstraints(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val thin = 1.dp.toPx()
            if (road != null) {
                val from = Offset(road.point.x * size.width, road.point.y * size.height)
                for (end in listOf(road.left, road.right)) {
                    val to = Offset(end.x * size.width, end.y * size.height)
                    drawLine(Ink.GuideShadow, from, to, 4 * thin)
                    drawLine(Ink.Good, from, to, 2 * thin)
                }
            }
            if (box != null) {
                drawRoundRect(
                    Ink.Text.copy(alpha = 0.7f), Offset(box.left * size.width, box.top * size.height),
                    androidx.compose.ui.geometry.Size(box.width * size.width, box.height * size.height),
                    androidx.compose.ui.geometry.CornerRadius(12 * thin), Stroke(1.5f * thin),
                )
            }
        }
        if (box != null && name != null) {
            Txt(name, Type.Label, Modifier.offset(
                x = maxWidth * box.left.coerceIn(0f, 0.8f) + 8.dp, y = maxHeight * box.top.coerceIn(0f, 0.9f) + 4.dp,
            ).background(Ink.Muted, androidx.compose.foundation.shape.CircleShape).padding(horizontal = 12.dp, vertical = 4.dp), color = Ink.Text, maxLines = 1)
        }
    }
}

@Composable
fun FrameMarks(guide: LayoutGuide, aim: Aim?, modifier: Modifier = Modifier, review: Boolean = false, hasRoad: Boolean = false) {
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
        if (guide == LayoutGuide.STREET && !hasRoad) {
            for (x in listOf(0f,w)) for (y in listOf(0f,h)) line(Offset(x,y),center)
        } else {
            if (!guide.flat) line(Offset(center.x,0f),Offset(center.x,h))
            if (guide.flat || guide == LayoutGuide.CENTER || guide == LayoutGuide.STREET) line(Offset(0f,center.y), Offset(w,center.y))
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
            if (guide.flat) drawLine(Ink.Good, Offset(0f, dot.y), Offset(w, dot.y), 2*thin)
            if (!aim.aligned) line(dot, center)
            drawCircle(Ink.Bg, 9*thin, dot)
            drawCircle(Ink.Good, 7*thin, dot)
        }
    }
}

@Composable
fun GuideBar(session: GuideSession, aim: Aim?, copy: Map<String, List<String>>, reasons: Map<String, String>, haze: HazeState?, apply: (Float) -> Unit) {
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
                PillButton(zoomLabel(aim.proposed) + " 적용", tone = Tone.PRIMARY, height = 44.dp) { apply(aim.proposed) }
            } else LinkButton("다시 찾기") { session.manual = null; session.select(null) }
            Box(Modifier.semantics { contentDescription = "구도 안내 끄기" }.press { session.toggle() }.size(44.dp),
                contentAlignment = Alignment.Center) { Icon(Ic.Close, size = 20.dp) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (g in LayoutGuide.entries) {
                Chip(copy.getValue(g.name)[0], guide == g, Modifier.keepInView(guide == g)) {
                    if (session.applied) session.select(null)
                    session.manual = g
                }
            }
        }
        VGap(8.dp)
        // 사용자가 구도를 직접 골랐으면 그 구도의 설명을, 추천이면 까닭을 보여 준다
        val why = session.reason?.takeIf { session.manual == null }?.let { reasons[it] }
        Txt(why ?: if (!session.applied && aim != null && !aim.aligned) "점을 원에 맞춰요. 다른 곳을 눌러 바꿀 수 있어요." else note[1],
            Type.Meta, color = Ink.Text)
    }
}

/** 사진을 긴 변 [side] 픽셀로 줄여서 연다. 못 열면 null */
suspend fun openPhoto(context: Context, uri: Uri, side: Int): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val size = info.size
            val scale = (side.toFloat() / maxOf(size.width, size.height)).coerceAtMost(1f)
            decoder.setTargetSize((scale * size.width).roundToInt().coerceAtLeast(1), (scale * size.height).roundToInt().coerceAtLeast(1))
        }.asImageBitmap()
    }.getOrNull()
}

/** [openPhoto] 로 연 사진. produceState 는 열쇠가 바뀌어도 앞 값을 들고 있어, 사진을 바꾸면 앞 사진이 남지 않게 key 로 새로 만든다 */
@Composable
fun rememberPhoto(uri: Uri, side: Int): State<ImageBitmap?> {
    val context = LocalContext.current
    return key(uri) { produceState<ImageBitmap?>(null, uri) { value = openPhoto(context, uri, side) } }
}

/** Ultra HDR 사진을 보여 주는 동안만 창을 HDR 로 바꾼다. 카메라 화면까지 밝아지지 않게 나가면 되돌린다 */
@Composable
fun HdrWindow(photo: ImageBitmap?) {
    val window = LocalActivity.current?.window ?: return
    val on = Build.VERSION.SDK_INT >= 34 && photo?.asAndroidBitmap()?.hasGainmap() == true
    DisposableEffect(window, on) {
        val before = window.colorMode
        if (on) window.colorMode = ActivityInfo.COLOR_MODE_HDR
        onDispose { if (on) window.colorMode = before }
    }
}

data class ShotInfo(val uri: Uri, val guide: LayoutGuide?, val zoom: Float, val look: String, val lesson: Lesson,
    /** 찍을 때 폰이 기울어 있었으면 바로 세울 각도 ([Cut.turnFor]) */
    val turn: Float? = null)

@Composable
fun ColumnScope.ShotCard(
    shot: ShotInfo,
    copy: Map<String, List<String>>,
    words: Map<String, String>,
    term: Term?,
    numbers: Boolean,
    close: () -> Unit,
    onTerm: (Term) -> Unit,
    onZoom: () -> Unit,
    onSpotlight: () -> Unit,
    onSeries: () -> Unit,
    /** 다른 색감을 입혀 보기 */
    onRecolor: () -> Unit,
    /** 바로 세우고 자르기 */
    onCut: () -> Unit,
    onLines: () -> Unit,
    onCard: (List<Pair<String, String>>) -> Unit,
    /** 해 보기로 찍은 사진이면 그 용어 */
    tried: Term? = null,
    onAgain: (Term) -> Unit,
    /** 가로로 들면 시트가 낮아서 사진을 줄여야 글과 버튼이 보인다 */
    low: Boolean = false,
    gallery: () -> Unit,
) {
    var lines by remember { mutableStateOf(true) }
    val image by rememberPhoto(shot.uri, 1080)
    HdrWindow(image)
    val tall = if (low) 144.dp else 208.dp
    SheetHead("돌아보기", close)
    // 사진이 열리기 전에도 자리를 잡아 두어 아래 글이 밀리지 않게 한다
    if (image == null) Box(Modifier.fillMaxWidth().height(tall).clip(SquircleShape(Radii.Field, Radii.SMOOTHING)).background(Ink.Muted))
    image?.let { bitmap ->
        Box(Modifier.align(Alignment.CenterHorizontally).heightIn(max = tall).aspectRatio(bitmap.width.toFloat() / bitmap.height)
            .press(onZoom).clip(SquircleShape(Radii.Field, Radii.SMOOTHING))) {
            Image(bitmap, "방금 찍은 사진", Modifier.fillMaxSize())
            if (lines && shot.guide != null) FrameMarks(shot.guide, null, Modifier.fillMaxSize(), review = true)
        }
    }
    // 사진에 그린 선이라 사진 바로 밑에 둔다
    Row(Modifier.offset(x = (-12).dp)) {
        LinkButton("크게 보기", onClick = onZoom)
        if (shot.guide != null) LinkButton(if (lines) "구도선 끄기" else "구도선 켜기") { lines = !lines }
    }
    tried?.let { t ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            PracticeSample(t.id, Modifier.size(96.dp))
            HGap(16.dp)
            Column(Modifier.weight(1f)) {
                Txt(words.getValue("tried"), Type.Label)
                VGap(4.dp)
                Txt(t.go, Type.Soft)
            }
        }
        Row(Modifier.offset(x = (-12).dp)) { LinkButton("한 번 더 해 보기", color = Ink.Primary) { onAgain(t) } }
        VGap(8.dp)
    }
    // 이미 찍은 사진도 고칠 수 있으니 다음에 해 볼 것보다 먼저 보인다
    if (shot.turn != null) Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(words.getValue("leaning"), Type.Body, Modifier.weight(1f))
        HGap(8.dp)
        PillButton("바로 세우기", height = 44.dp, onClick = onCut)
    }
    if (shot.turn != null) VGap(12.dp)
    val l = shot.lesson
    if (l.good) {
        Txt(words.getValue("good"), Type.Body)
        VGap(12.dp)
    }
    if (l.head != null && l.tip != null) {
        Txt(words.getValue(l.head), Type.Label, color = Ink.TextSoft)
        VGap(4.dp)
        Txt(l.tip, Type.Body)
        if (l.why.isNotBlank()) {
            VGap(4.dp)
            Txt(l.why, Type.Soft)
        }
        if (term != null) Row(Modifier.offset(x = (-12).dp)) { LinkButton(term.name + " 알아보기", color = Ink.Primary) { onTerm(term) } }
        VGap(8.dp)
    }
    val light = listOfNotNull(l.light, "slow".takeIf { l.slow }).joinToString(" ") { words.getValue(it) }
    if (light.isNotBlank()) {
        Txt("찍을 때의 빛", Type.Label, color = Ink.TextSoft)
        VGap(4.dp)
        Txt(light, Type.Soft)
        VGap(12.dp)
    }
    val guideNote = shot.guide?.let { copy.getValue(it.name) }
    if (guideNote != null) {
        Txt("구도: " + guideNote[0], Type.Label, color = Ink.TextSoft)
        VGap(4.dp)
        Txt(guideNote[1], Type.Soft)
        VGap(12.dp)
    }
    // 숫자는 심화 단계에서만
    val facts = listOfNotNull(
        zoomLabel(shot.zoom), shot.look,
        l.iso?.takeIf { numbers }?.let { "ISO $it" },
        l.exposureNs?.takeIf { numbers }?.let { shutterText(it) },
    )
    Txt(facts.joinToString(", "), Type.Meta)
    VGap(8.dp)
    // 이 사진으로 할 수 있는 일은 한 줄에 모은다. 모두 새 사진으로 저장하고, 닫으면 여기로 돌아온다
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ToolTile(Ic.CenterFocusStrong, "주인공 살리기", Modifier.weight(1f), onSpotlight)
        ToolTile(Ic.Palette, "색감 바꾸기", Modifier.weight(1f), onRecolor)
        ToolTile(Ic.Crop, "자르기", Modifier.weight(1f), onCut)
        ToolTile(Ic.Draw, "선 그림", Modifier.weight(1f), onLines)
        ToolTile(Ic.ArtTrack, "결과 카드", Modifier.weight(1f)) { onCard(cardFacts(shot, guideNote?.get(0), numbers)) }
    }
    VGap(8.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        PillButton("자리 바꿔 찍기", Modifier.weight(1f), height = 44.dp, onClick = onSeries)
        HGap(4.dp)
        LinkButton("갤러리에서 보기", onClick = gallery)
    }
}

/** 그림과 이름이 있는 네모 버튼. 다섯 개를 나란히 둔다. 글자를 크게 쓰는 폰에서도 두 줄에 들어가게 이름은 두 낱말까지 */
@Composable
private fun ToolTile(icon: ImageVector, name: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = remember { SquircleShape(Radii.Item, Radii.SMOOTHING) }
    Column(modifier.press(onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(52.dp).clip(shape).background(Ink.Secondary), contentAlignment = Alignment.Center) {
            Icon(icon, tint = Ink.Primary, size = 24.dp)
        }
        VGap(4.dp)
        // 두 줄짜리 이름이 섞여도 줄이 어긋나지 않게 위에 맞춘다
        Txt(name, Type.Meta.copy(color = Ink.Text, textAlign = TextAlign.Center), Modifier.fillMaxWidth(), maxLines = 2)
    }
}

/** 결과 카드에 적을 것: (이름, 값). 장소는 적지 않는다 */
private fun cardFacts(shot: ShotInfo, guide: String?, numbers: Boolean): List<Pair<String, String>> = buildList {
    add("카메라" to phoneName(android.os.Build.MANUFACTURER, android.os.Build.MODEL))
    if (guide != null) add("구도" to guide)
    add("색감" to shot.look)
    add("배율" to zoomLabel(shot.zoom))
    val light = listOfNotNull(shot.lesson.iso?.let { "ISO $it" }, shot.lesson.exposureNs?.let { shutterText(it) })
    if (numbers && light.isNotEmpty()) add("빛" to light.joinToString(", "))
}
