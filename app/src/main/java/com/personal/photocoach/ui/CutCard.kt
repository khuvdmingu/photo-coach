package com.personal.photocoach.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.personal.photocoach.coach.Cut
import com.personal.photocoach.coach.LevelFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** 고칠 사진. [lost] 면 열 수 없다 */
private class ToCut(val image: ImageBitmap?, val light: FloatArray, val w: Int, val h: Int, val lost: Boolean)

private fun openToCut(context: Context, uri: Uri): ToCut = runCatching {
    val photo = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        // 밝기를 읽어야 해서 그래픽 메모리에 두지 않는다
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val k = (1440f / maxOf(info.size.width, info.size.height)).coerceAtMost(1f)
        d.setTargetSize((info.size.width * k).roundToInt().coerceAtLeast(1), (info.size.height * k).roundToInt().coerceAtLeast(1))
    }
    val k = LevelFinder.SIDE.toFloat() / maxOf(photo.width, photo.height)
    val w = (photo.width * k).roundToInt().coerceAtLeast(1)
    val h = (photo.height * k).roundToInt().coerceAtLeast(1)
    val px = IntArray(w * h)
    Bitmap.createScaledBitmap(photo, w, h, true).getPixels(px, 0, w, 0, 0, w, h)
    val light = FloatArray(px.size) { 0.299f * (px[it] shr 16 and 255) + 0.587f * (px[it] shr 8 and 255) + 0.114f * (px[it] and 255) }
    ToCut(photo.asImageBitmap(), light, w, h, false)
}.getOrElse { ToCut(null, FloatArray(0), 0, 0, true) }

/** 자를 비율. 세로 사진에는 세로로 긴 것, 가로 사진에는 가로로 긴 것만 보인다 */
private fun ratios(wide: Boolean): List<Pair<String, Float?>> = listOf(
    "원래 비율" to null, "1:1" to 1f, "4:5" to 0.8f, if (wide) "16:9" to 16f / 9 else "9:16" to 9f / 16,
)

/** 찍은 사진을 바로 세우고 자른다. 고른 사진은 건드리지 않고 새 사진으로 저장한다. 문장은 tips.json 의 cut */
@Composable
fun ColumnScope.CutCard(
    uri: Uri,
    words: Map<String, String>,
    /** 이 앱으로 방금 찍은 사진이면 셔터를 누를 때의 센서 값으로 아는 각도 ([Cut.turnFor]) */
    known: Float?,
    saving: Boolean,
    /** 저장하지 못했으면 그 말 */
    unsaved: String?,
    /** 가로로 들어 시트가 낮다 */
    low: Boolean,
    onOther: () -> Unit,
    onClose: () -> Unit,
    onSave: (Cut) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    // 다른 사진을 고르면 앞 사진이 남지 않게 새로 만든다
    val opened by key(uri) { produceState<ToCut?>(null, uri) { value = withContext(Dispatchers.IO) { openToCut(context, uri) } } }
    var cut by remember(uri) { mutableStateOf(Cut(turn = known ?: 0f)) }
    var before by remember(uri) { mutableStateOf(false) }
    /** 저절로 맞추기의 결과: 아직이면 null, 찾았으면 true */
    var found by remember(uri) { mutableStateOf<Boolean?>(null) }
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    val tall = if (low) 148.dp else 300.dp

    SheetHead(words.getValue("title"), onClose) { LinkButton("다른 사진", onClick = onOther) }
    val photo = opened?.image
    if (photo == null) {
        Box(Modifier.fillMaxWidth().height(tall).clip(shape).background(Ink.Muted), contentAlignment = Alignment.Center) {
            Txt(words.getValue(if (opened == null) "reading" else "broken"), Type.Soft)
        }
        return
    }
    val w = photo.width.toFloat()
    val h = photo.height.toFloat()
    // 열면 찍힌 그대로 보였다가 바로 선다. 무엇을 고쳤는지 보이게. 손으로 끄는 동안에는 바로 따라온다
    var arrived by remember(uri) { mutableStateOf(false) }
    var held by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(uri) {
        delay(350)
        arrived = true
    }
    val goal = if (before || !arrived) Cut() else cut
    val spec: AnimationSpec<Float> = if (held) snap() else spring(dampingRatio = 0.82f, stiffness = 170f)
    val turn by animateFloatAsState(goal.turn, spec, label = "turn")
    val ratio by animateFloatAsState(goal.ratio ?: (w / h), spec, label = "ratio")
    val near by animateFloatAsState(goal.zoom, spec, label = "near")
    val atX by animateFloatAsState(goal.cx, spec, label = "x")
    val atY by animateFloatAsState(goal.cy, spec, label = "y")
    // 튕기며 넘어가는 동안에도 빈 귀퉁이가 보이지 않는 것은 frame 이 맡는다
    val shown = Cut(turn, ratio, near, atX, atY)
    Box(
        // 자를 비율을 바꿔도 아래 버튼이 오르내리지 않게 사진 자리의 높이는 그대로 둔다
        Modifier.fillMaxWidth().height(tall), contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1.1f).clip(shape).clipToBounds()
                .semantics { contentDescription = "자를 사진. 끌어서 자리를 옮기고 두 손가락으로 벌려 키워요" }
                .pointerInput(photo) {
                    detectTransformGestures { _, pan, scale, _ ->
                        before = false
                        held = true
                        cut = cut.moved(pan.x / size.width, pan.y / size.height, scale, w, h)
                    }
                },
        ) {
            val f = shown.frame(w, h)
            val k = size.width / (2 * f.halfW)
            withTransform({
                translate(size.width / 2, size.height / 2)
                rotate(shown.turn, Offset.Zero)
                scale(k, k, Offset.Zero)
                translate(-f.cx, -f.cy)
            }) { drawImage(photo) }
            // 3분할 선: 수평을 견주고 주인공을 선에 맞추게
            for (i in 1..2) {
                val x = size.width * i / 3
                val y = size.height * i / 3
                drawLine(Ink.Mark.copy(alpha = 0.55f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                drawLine(Ink.Mark.copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
        }
    }
    VGap(12.dp)
    Txt(
        words.getValue(when {
            found == true -> "found"
            found == false -> "none"
            known != null && cut.turn == known -> "sensor"
            else -> "ask"
        }),
        Type.Soft,
    )
    VGap(12.dp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((name, r) in ratios(w > h)) Chip(name, cut.ratio == r) {
            held = false
            cut = cut.copy(ratio = r)
            before = false
        }
        // 두 손가락으로 벌리기 어려울 때
        Chip("2배", cut.zoom > 1.05f) {
            held = false
            before = false
            cut = cut.copy(zoom = if (cut.zoom > 1.05f) 1f else 2f)
        }
    }
    VGap(12.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt(turnText(cut.turn), Type.Label, Modifier.weight(1f))
        // 고르는 칩이 아니라 한 번 하는 일이라 글자 버튼이다
        LinkButton("저절로 맞추기", color = Ink.Primary) {
            before = false
            held = false
            scope.launch {
                val o = opened ?: return@launch
                val turn = withContext(Dispatchers.Default) { LevelFinder.find(o.light, o.w, o.h) }
                found = turn != null
                if (turn != null) cut = cut.copy(turn = turn)
            }
        }
        Chip("원본 보기", before) {
            held = false
            before = !before
        }
    }
    ValueSlider((cut.turn + Cut.MAX_TURN) / (2 * Cut.MAX_TURN), {
        val t = ((it * 2 - 1) * Cut.MAX_TURN * 10).roundToInt() / 10f
        held = true
        // 0 근처에서는 0 에 붙는다
        cut = cut.copy(turn = if (abs(t) < 0.35f) 0f else t)
        before = false
        found = null
    }, Modifier.semantics { contentDescription = "사진 기울기" }, notch = 0.5f)
    VGap(12.dp)
    Unsaved(unsaved)
    val ready = !saving && !cut.isIdentity
    PillButton(
        if (saving) "저장하고 있어요" else "새 사진으로 저장", Modifier.fillMaxWidth(), tone = Tone.PRIMARY, height = 48.dp,
        enabled = ready, busy = saving,
    ) { onSave(cut) }
}

/** 오른쪽으로 3.2도 */
internal fun turnText(turn: Float): String =
    if (abs(turn) < 0.05f) "기울기 그대로" else (if (turn > 0) "오른쪽으로 " else "왼쪽으로 ") + "%.1f도".format(Locale.US, abs(turn))
