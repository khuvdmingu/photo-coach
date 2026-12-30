package com.personal.photocoach.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.personal.photocoach.camera.InkLine
import com.personal.photocoach.camera.LinePainter
import com.personal.photocoach.camera.Nib
import com.personal.photocoach.camera.Pen
import com.personal.photocoach.camera.Sketch
import com.personal.photocoach.coach.LineArt
import com.personal.photocoach.coach.Spotlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 사진 한 장의 그림판. 시트 밖에서 들고 있어, 잘못 닫아도 같은 사진을 다시 열면 그리던 것이 남아 있다.
 * 무거운 사진 그림은 시트가 닫히면 놓아준다
 */
class Board {
    var image by mutableStateOf<ImageBitmap?>(null)
    /** 사진을 열 수 없다 */
    var lost by mutableStateOf(false)
    /** 저절로 찾은 선의 수. 아직 찾는 중이면 null */
    var found by mutableStateOf<Int?>(null)
    var lines by mutableStateOf<List<InkLine>>(emptyList())
        private set
    /** 되돌릴 앞 모습들 */
    var past by mutableStateOf<List<List<InkLine>>>(emptyList())
        private set
    /** 지금 긋고 있는 선 */
    var live by mutableStateOf<InkLine?>(null)
    var paper by mutableStateOf(false)
    var erasing by mutableStateOf(false)
    var pen by mutableStateOf(Pen.ORANGE)
        private set
    var thick by mutableFloatStateOf(0.45f)
        private set
    /** 저절로 찾은 선의 펜. 손으로 그리기 전까지는 고른 펜을 따라간다 */
    var outline by mutableStateOf(Nib(Pen.ORANGE, widthOf(0.45f)))
        private set
    /** 찾은 선을 어디까지 그려 보였나 */
    val shown = Animatable(0f)
    val nib get() = Nib(pen, widthOf(thick))

    fun change(next: List<InkLine>) {
        keep(lines)
        lines = next
    }

    /** 문지르는 동안에는 되돌릴 것을 쌓지 않는다. 손을 떼면 [keep] 으로 한 번에 */
    fun rub(x: Float, y: Float, reach: Float, tall: Float) {
        val rest = lines.filterNot { LineArt.touches(it.points, x, y, reach, tall) }
        if (rest.size < lines.size) lines = rest
    }

    fun keep(before: List<InkLine>) {
        past = (past + listOf(before)).takeLast(60)
    }

    fun undo() {
        lines = past.lastOrNull() ?: return
        past = past.dropLast(1)
    }

    fun choose(p: Pen, at: Float) {
        pen = p
        thick = at
        erasing = false
        if (lines.none { it.nib != null }) outline = nib
    }

    /** 찾은 선을 깐다. 기다리는 동안 손으로 그린 것이 있으면 그 밑에 */
    fun lay(all: List<FloatArray>) {
        val under = all.map { InkLine(it, null) }
        lines = under + lines
        past = past.map { under + it }
        found = all.size
    }
}

private fun openToDraw(context: Context, uri: Uri): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        // 픽셀을 읽어야 해서 그래픽 메모리에 두지 않는다
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val k = (1440f / maxOf(info.size.width, info.size.height)).coerceAtMost(1f)
        d.setTargetSize((info.size.width * k).roundToInt().coerceAtLeast(1), (info.size.height * k).roundToInt().coerceAtLeast(1))
    }
}.getOrNull()

/** 사진에서 선을 찾는다. 주인공을 찾지 못하면 사진 전체에서 긴 선만 */
internal fun linesIn(context: Context, photo: Bitmap, kinds: Set<Int>): List<FloatArray> {
    val who = Spotlight.who(runCatching { subjectsIn(context, photo, kinds) }.getOrDefault(emptyList()))
    // 한 번에 많이 줄이면 결이 거칠어져 헛선이 는다. 반씩 줄인다
    var small = photo
    while (maxOf(small.width, small.height) > LineArt.SIDE) {
        val k = maxOf(0.5f, LineArt.SIDE.toFloat() / maxOf(small.width, small.height))
        small = Bitmap.createScaledBitmap(small, (small.width * k).roundToInt().coerceAtLeast(1), (small.height * k).roundToInt().coerceAtLeast(1), true)
    }
    val px = IntArray(small.width * small.height)
    small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
    return LineArt.find(px, small.width, small.height, who)
}

/** 막대 자리(0..1)를 굵기로. 가는 쪽을 더 잘게 고른다 */
private fun widthOf(at: Float) = 0.003f + 0.02f * at * at

/**
 * 사진의 윤곽을 선으로 그려 주고, 그 위에 손가락으로 더 그리거나 지운다. 사진 위에 남길 수도, 종이에 선만 남길 수도 있다.
 * 고른 사진은 건드리지 않고 새 사진으로 저장한다. 문장은 tips.json 의 lines, 선 찾기는 [LineArt]
 */
@Composable
fun ColumnScope.LineArtCard(
    uri: Uri,
    board: Board,
    words: Map<String, String>,
    kinds: Set<Int>,
    saving: Boolean,
    /** 저장하지 못했으면 그 말 */
    unsaved: String?,
    /** 가로로 들어 시트가 낮다 */
    low: Boolean,
    onOther: () -> Unit,
    onClose: () -> Unit,
    onSave: (Sketch) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    // 사진을 먼저 보이고 선은 찾는 대로 그린다
    LaunchedEffect(board) {
        val photo = withContext(Dispatchers.IO) { openToDraw(context, uri) }
        board.lost = photo == null
        if (photo == null) return@LaunchedEffect
        board.image = photo.asImageBitmap()
        if (board.found == null) board.lay(withContext(Dispatchers.Default) { runCatching { linesIn(context, photo, kinds) }.getOrDefault(emptyList()) })
        Lively.ask()
        board.shown.animateTo(1f, tween(1800, easing = LinearEasing))
    }
    DisposableEffect(board) { onDispose { board.image = null } }
    val painter = remember(board) { LinePainter() }
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    val tall = if (low) 148.dp else 300.dp

    SheetHead(words.getValue("title"), onClose) { LinkButton("다른 사진", onClick = onOther) }
    val photo = board.image
    if (photo == null) {
        Box(Modifier.fillMaxWidth().height(tall).clip(shape).background(Ink.Muted), contentAlignment = Alignment.Center) {
            Txt(words.getValue(if (board.lost) "broken" else "opening"), Type.Soft)
        }
        return
    }
    val ratio = photo.width.toFloat() / photo.height
    Box(Modifier.fillMaxWidth().height(tall), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1.1f).clip(shape)
                .semantics { contentDescription = "그릴 사진. 손가락으로 그으면 선이 그려져요" }
                .pointerInput(board) {
                    // 손가락 폭의 반쯤
                    fun rub(x: Float, y: Float) = board.rub(x, y, 14.dp.toPx() / size.width, size.height.toFloat() / size.width)
                    fun at(p: Offset) = floatArrayOf((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        if (board.found != null && board.shown.value < 1f) scope.launch { board.shown.snapTo(1f) }
                        val rubbing = board.erasing
                        val before = board.lines
                        val nib = board.nib
                        var p = at(down.position)
                        if (rubbing) rub(p[0], p[1]) else board.live = InkLine(p, nib)
                        try {
                            while (true) {
                                val moved = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                moved.consume()
                                val now = at(moved.position)
                                val x = p[p.size - 2]
                                val y = p[p.size - 1]
                                // 떨리는 손끝을 다 적으면 선이 지저분하다. 2dp 는 움직여야 새 점이다
                                if (hypot((now[0] - x) * size.width, (now[1] - y) * size.height) >= 2.dp.toPx()) {
                                    if (rubbing) {
                                        // 빨리 그으면 점 사이가 멀다. 사이도 문지른다
                                        for (k in 1..4) rub(x + (now[0] - x) * k / 4, y + (now[1] - y) * k / 4)
                                        p = now
                                    } else {
                                        p += now
                                        board.live = InkLine(p, nib)
                                    }
                                }
                                if (!moved.pressed) break
                            }
                        } finally {
                            // 긋는 중에 폰을 눕혀 화면이 바뀌어도 그은 데까지는 남긴다
                            if (!rubbing) board.change(board.lines + InkLine(p, nib)) else if (board.lines !== before) board.keep(before)
                            board.live = null
                        }
                    }
                },
        ) {
            if (board.paper) drawRect(Photo.Paper) else drawImage(photo, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
            drawIntoCanvas {
                painter.draw(it.nativeCanvas, Sketch(board.lines, board.outline, board.paper), size.width.roundToInt(), size.height.roundToInt(), board.shown.value, board.live)
            }
        }
    }
    val found = board.found
    VGap(12.dp)
    val say = when {
        found == null -> "reading"
        board.erasing -> "erase"
        found < LineArt.FEW -> "few"
        else -> "ask"
    }
    // 말의 줄 수가 달라져도 긋고 있는 사진이 위아래로 움직이지 않게, 가장 긴 말의 자리를 늘 비워 둔다
    Box {
        for (k in listOf("reading", "erase", "few", "ask")) Txt(words.getValue(k), Type.Soft, if (k == say) Modifier else Modifier.alpha(0f).clearAndSetSemantics {})
    }
    VGap(12.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("사진 위에", !board.paper) { board.paper = false }
        Chip("종이에", board.paper) { board.paper = true }
        Spacer(Modifier.weight(1f))
        Chip("지우개", board.erasing) { board.erasing = !board.erasing }
    }
    VGap(4.dp)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // 종이 위에서 흰 펜은 보이지 않아 검은 펜으로 그려지므로 고르는 자리에서도 뺀다
        val chosen = if (board.paper && board.pen == Pen.CREAM) Pen.INK else board.pen
        for (p in Pen.entries) if (!board.paper || p != Pen.CREAM) PenDot(p, !board.erasing && p == chosen) { board.choose(p, board.thick) }
        Spacer(Modifier.weight(1f))
        Box(Modifier.dim(board.past.isEmpty())) { LinkButton("되돌리기", onClick = board::undo) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt("굵기", Type.Label, Modifier.weight(1f))
        Box(Modifier.dim(board.lines.isEmpty())) { LinkButton("모두 지우기", color = Ink.TextSoft) { if (board.lines.isNotEmpty()) board.change(emptyList()) } }
    }
    ValueSlider(board.thick, { board.choose(board.pen, it) }, Modifier.semantics { contentDescription = "선 굵기" })
    VGap(12.dp)
    Unsaved(unsaved)
    PillButton(
        if (saving) "저장하고 있어요" else "새 사진으로 저장", Modifier.fillMaxWidth(), tone = Tone.PRIMARY, height = 48.dp,
        enabled = !saving && board.lines.isNotEmpty() && found != null, busy = saving,
    ) { onSave(Sketch(board.lines, board.outline, board.paper)) }
}

/** 펜 색을 고르는 동그라미. 고르면 테두리가 생긴다 */
@Composable
private fun PenDot(pen: Pen, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.semantics { contentDescription = pen.label; selected = on }.press(onClick).size(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(32.dp).border(2.dp, if (on) Ink.Text else Color.Transparent, CircleShape).padding(4.dp)
                .clip(CircleShape).background(Photo.pen(pen, paper = false)).border(1.dp, Ink.GlassLine, CircleShape),
        )
    }
}
