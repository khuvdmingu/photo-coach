package com.personal.photocoach.ui

import android.content.ContentUris
import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.camera.streaming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 카메라 화면의 움직임 (12-27). 무엇이 일어났는지 알리는 움직임만 둔다.
 * 폰 설정에서 애니메이션을 끄면 Compose 가 모두 바로 끝낸다.
 */

/** 막이 다 닫힐 때까지, 그리고 다시 다 열릴 때까지 (ms). 다 닫히는 때가 소리와 진동의 둘째 박자다 */
private const val CLOSED_MS = ShutterFeedback.CLOSE_MS
private const val OPENED_MS = 115

/**
 * 찍는 순간 셔터막이 위에서 내려와 화면을 덮고, 이어서 아래로 빠지며 다시 열린다.
 * 무음이나 피드백 없음이어도 찍힌 것을 알 수 있다. [shots] 가 늘 때마다 한 번. 다 열리면 [onOpen]
 */
@Composable
fun ShutterBlink(shots: Int, onOpen: () -> Unit) {
    val first = remember { shots }
    val open by rememberUpdatedState(onOpen)
    // 0 열림, 1 다 덮음, 2 다시 열림
    val at = remember { Animatable(2f) }
    LaunchedEffect(shots) {
        if (shots == first) return@LaunchedEffect
        Lively.ask()
        at.snapTo(0f)
        at.animateTo(1f, tween(CLOSED_MS, easing = LinearEasing))
        at.animateTo(2f, tween(OPENED_MS, easing = FastOutSlowInEasing))
        open()
    }
    Canvas(Modifier.fillMaxSize()) {
        val v = at.value
        if (v <= 0f || v >= 2f) return@Canvas
        val top = size.height * (v - 1f).coerceAtLeast(0f)
        val bottom = size.height * v.coerceAtMost(1f)
        drawRect(Ink.Bg, Offset(0f, top), Size(size.width, bottom - top))
    }
}

/** 셔터를 누르면 미리보기가 살짝 움츠렸다 튕겨 돌아온다. 손에 온 진동이 화면에서도 보인다 */
@Composable
fun Modifier.recoil(shots: Int): Modifier {
    val first = remember { shots }
    val kick = remember { Animatable(1f) }
    LaunchedEffect(shots) {
        if (shots == first) return@LaunchedEffect
        kick.animateTo(0.97f, tween(CLOSED_MS))
        kick.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f))
    }
    return graphicsLayer {
        scaleX = kick.value
        scaleY = kick.value
    }
}

/** 화면 가운데에 잠깐 떴다 사라지는 이름. 폰을 든 방향([rot])으로 바로 세운다 */
@Composable
fun NameFlash(name: String?, rot: Float, modifier: Modifier = Modifier) {
    val shown = keepLast(name)
    AnimatedVisibility(name != null, modifier, enter = fadeIn(tween(90)) + scaleIn(tween(140), initialScale = 0.92f), exit = fadeOut(tween(260))) {
        if (shown != null) Txt(
            shown, Type.Title,
            Modifier.upright(rot).clip(CircleShape).background(Ink.GlassSolid).padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

/** 마지막에 찍은 사진. [uri] 가 없으면 아직 저장하는 중이다. [no] 는 몇 번째로 찍은 것인지 */
class LastShot(val no: Int, val uri: Uri?, val image: ImageBitmap, val info: ShotInfo? = null)

/** 아래 줄의 작은 사진. 새 사진이 들어오면([bump]) 한 번 튄다 */
@Composable
fun LastPhoto(shot: LastShot, bump: Int, rot: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val first = remember { bump }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(bump) {
        if (bump == first) return@LaunchedEffect
        Lively.ask()
        pop.snapTo(1.16f)
        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
    }
    val shape = remember { SquircleShape(Radii.Thumb, Radii.SMOOTHING) }
    Box(
        modifier.semantics { contentDescription = if (shot.uri == null) "찍은 사진을 저장하고 있어요" else "마지막에 찍은 사진 열기" }
            .press(onClick).size(48.dp).padding(2.dp)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            .upright(rot)
            .clip(shape).border(1.5.dp, Ink.Text, shape),
    ) { Image(shot.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

/**
 * 찍은 사진이 흰 테두리를 두른 한 장으로 잠깐 멈췄다가, 미리보기([from])에서 아래 작은 사진([to])으로 날아간다.
 * 그림은 정사각형이고, 폰을 든 방향([rot])으로 바로 세운다
 */
@Composable
fun PhotoFlight(image: ImageBitmap, from: Rect, to: Rect, rot: Float, onLand: () -> Unit) {
    val land by rememberUpdatedState(onLand)
    val go = remember(image) { Animatable(0f) }
    LaunchedEffect(image) {
        Lively.ask()
        go.animateTo(1f, tween(400, delayMillis = 90, easing = FastOutSlowInEasing))
        land()
    }
    val hole = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        val t = go.value
        val side = lerp(min(from.width, from.height), to.width - 4.dp.toPx(), t)
        // 옆으로는 조금 늦게 움직여서 곧은 줄이 아니라 살짝 휘어 내려간다
        val c = Offset(lerp(from.center.x, to.center.x, t * t), lerp(from.center.y, to.center.y, t))
        val at = Rect(c.x - side / 2f, c.y - side / 2f, c.x + side / 2f, c.y + side / 2f)
        hole.reset()
        hole.addRoundRect(RoundRect(at, CornerRadius(lerp(Radii.Card.toPx(), 12.dp.toPx(), t))))
        rotate(rot, c) {
            clipPath(hole) {
                val cut = min(image.width, image.height)
                drawImage(
                    image,
                    srcOffset = IntOffset((image.width - cut) / 2, (image.height - cut) / 2),
                    srcSize = IntSize(cut, cut),
                    dstOffset = IntOffset(at.left.roundToInt(), at.top.roundToInt()),
                    dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                )
            }
            // 내려앉는 작은 사진의 테두리와 이어진다
            drawPath(hole, Ink.Text, style = Stroke(lerp(4.dp.toPx(), 1.5.dp.toPx(), t)))
        }
    }
}

/**
 * 모드나 비율을 바꿔 카메라를 다시 묶는 동안 까만 화면 대신 보일 앞 화면. 아주 작게 떠서 늘리면 저절로 흐려진다.
 * 새 그림이 들어오면 null 로 바꿔 걷는다.
 */
@Composable
fun Veil(image: ImageBitmap?) {
    val shown = keepLast(image)
    AnimatedVisibility(image != null, Modifier.fillMaxSize(), enter = EnterTransition.None, exit = fadeOut(tween(280))) {
        if (shown != null) Image(shown, null, Modifier.fillMaxSize().blur(16.dp, BlurredEdgeTreatment.Rectangle), contentScale = ContentScale.Crop)
    }
}

/** 카메라 화면을 떠날 때 마지막 모습. 다음 카메라 화면(사진, 2초 영상)이 그림이 들어올 때까지 [Veil] 로 깔아 둔다 */
object Parting {
    /** 메인에서만 쓴다 */
    private val batch by lazy { LookShader.Batch() }
    private var frame: ImageBitmap? = null

    fun leave(view: PreviewView?, params: LookParams) {
        frame = view?.let { v -> veilShot(v)?.let { f -> runCatching { (if (params.isIdentity) f else batch.render(f, params)).asImageBitmap() }.getOrNull() } }
    }

    fun take(): ImageBitmap? = frame.also { frame = null }
}

/** 카메라 그림이 들어오고 있을 때만 작게 뜬다 */
private fun veilShot(view: PreviewView): android.graphics.Bitmap? {
    if (!view.streaming() || view.width <= 0) return null
    val w = 96
    return runCatching { view.smallFrame(w, (w * view.height.toFloat() / view.width).toInt().coerceAtLeast(1)) }.getOrNull()
}

/** [Veil] 에 쓸 지금 화면. 색은 다른 스레드에서 입혀 모드가 바뀌는 움직임을 붙잡지 않는다 */
internal suspend fun veilFrame(view: PreviewView, params: LookParams): ImageBitmap? {
    val frame = veilShot(view) ?: return null
    if (params.isIdentity) return frame.asImageBitmap()
    return withContext(Dispatchers.Default) { runCatching { LookShader.render(frame, params).asImageBitmap() }.getOrNull() }
}

/** 방금 찍은 화면을 작은 정사각형으로 뜬다. 색감도 같이 입힌다. [quarter] 만큼 거꾸로 돌려 바로 세워 둔다 */
internal suspend fun shotFrame(view: PreviewView, params: LookParams, quarter: Int): ImageBitmap? {
    if (view.width <= 0 || view.height <= 0) return null
    val w = 320
    val frame = runCatching { view.smallFrame(w, (w * view.height.toFloat() / view.width).toInt().coerceAtLeast(1)) ?: view.bitmap }.getOrNull() ?: return null
    return withContext(Dispatchers.Default) {
        runCatching {
            val square = squareOf(frame, 320, -quarter * 90f)
            (if (params.isIdentity) square else LookShader.render(square, params)).asImageBitmap()
        }.getOrNull()
    }
}

/** 가운데를 정사각형으로 잘라 한 변 [px] 로 줄이고 [deg] 만큼 돌린다 */
internal fun squareOf(src: android.graphics.Bitmap, px: Int, deg: Float): android.graphics.Bitmap {
    val side = minOf(src.width, src.height)
    val m = android.graphics.Matrix()
    m.postScale(px.toFloat() / side, px.toFloat() / side)
    if (deg != 0f) m.postRotate(deg)
    return android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side, m, true)
}

/**
 * 사진 한 장을 작게 연다. 지웠거나 못 열면 null.
 * 저장 공간이 하나도 없으면 안드로이드가 작은 사진 파일을 만들지 못한다. 그때는 원본을 바로 줄여서 연다.
 */
suspend fun smallPhoto(context: Context, uri: Uri): ImageBitmap? = withContext(Dispatchers.IO) {
    val cr = context.contentResolver
    runCatching { cr.loadThumbnail(uri, android.util.Size(240, 240), null) }.recoverCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { d, info, _ ->
            d.setTargetSampleSize((minOf(info.size.width, info.size.height) / 240).coerceAtLeast(1))
        }
    }.getOrNull()?.asImageBitmap()
}

/** 이 앱이 마지막으로 저장한 사진. 앱이 만든 사진은 권한 없이 볼 수 있다. 색을 입힌 사진은 원본보다 나중에 저장된다 */
suspend fun newestPhoto(context: Context): Uri? = withContext(Dispatchers.IO) {
    runCatching {
        val all = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        context.contentResolver.query(
            all, arrayOf(MediaStore.MediaColumns._ID),
            MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND " + MediaStore.MediaColumns.MIME_TYPE + " = ?",
            arrayOf(Environment.DIRECTORY_PICTURES + "/PhotoCoach%", "image/jpeg"),
            MediaStore.MediaColumns._ID + " DESC",
        )?.use { if (it.moveToFirst()) ContentUris.withAppendedId(all, it.getLong(0)) else null }
    }.getOrNull()
}

/** 한 자리에 번갈아 나오는 카드 하나. [key] 가 같으면 같은 카드로 보고 내용만 바꾼다 */
class Face(val key: String, val content: @Composable () -> Unit)

/**
 * 안내 카드 자리. 카드가 바뀌면 앞 카드는 옅어지고 새 카드가 아래에서 살짝 올라온다.
 * 사라지는 카드가 새 내용으로 바뀌어 보이지 않게 마지막 모습을 들고 있는다.
 */
@Composable
fun FaceSlot(face: Face?, modifier: Modifier = Modifier) {
    val now by rememberUpdatedState(face)
    val old = remember { HashMap<String, Face>() }
    // 안내는 손을 대지 않아도 바뀐다
    LaunchedEffect(face?.key) { Lively.ask() }
    SideEffect {
        if (old.size > 8) old.clear()
        if (face != null) old[face.key] = face
    }
    AnimatedContent(
        targetState = face?.key.orEmpty(),
        modifier = modifier,
        transitionSpec = {
            // 새 카드가 앞 카드를 덮은 다음에 앞 카드를 치운다. 사이에 빈틈이 보이지 않는다. 카드가 없어질 때는 바로 옅어진다
            val gone = if (targetState.isEmpty()) fadeOut(tween(120)) else fadeOut(tween(60, delayMillis = 90))
            // 두 글이 겹쳐 보이는 동안은 읽히지 않으니 빨리 덮는다
            (fadeIn(tween(100)) + slideInVertically(tween(260, easing = LinearOutSlowInEasing)) { it / 6 })
                .togetherWith(gone)
                .using(SizeTransform(clip = false) { _, _ -> snap() })
        },
        contentAlignment = Alignment.BottomCenter,
        label = "face",
    ) { key ->
        // 카드가 없을 때도 넓이는 차지한다. 그래야 다음 카드가 옆에서 밀려 들어오지 않는다
        if (key.isEmpty()) Spacer(Modifier.fillMaxWidth())
        val f = now
        (if (f != null && f.key == key) f else old[key])?.content?.invoke()
    }
}

/** 배율이 [from] 에서 [to] 로 가며 칩 배율(1배, 2배 …)을 지나거나 닿았나. 끌 때 손끝에 톡 알리려고 */
fun crossedStop(from: Float, to: Float, stops: List<Float>): Boolean = stops.any { (from < it) != (to < it) }
