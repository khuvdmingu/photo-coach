package com.personal.photocoach.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import android.content.res.Resources
import android.graphics.ImageDecoder
import android.util.LruCache
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.personal.photocoach.R
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Term
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val tile = SquircleShape(16.dp, Radii.SMOOTHING)

/** 사진 둘을 이어 붙인 한 장. 왼쪽이 아쉬운 쪽, 오른쪽이 권하는 쪽이고 [flip] 이면 자리를 바꿔 보여 준다 */
private class PhotoPair(val image: Int, val ratio: Float = 1f, val flip: Boolean = false, val marks: List<Mark> = emptyList())

/** 사진 위에 그리는 표시 하나. 자리는 사진의 가로세로를 1 로 본 값이고, [box] 면 두 점이 마주 보는 모서리다 */
private class Mark(val box: Boolean, vararg val at: Float)

private val pairs = mapOf(
    "distortion" to PhotoPair(R.drawable.portrait_pair, 0.8f),
    "low_angle" to PhotoPair(R.drawable.pair_low_angle, 0.8f, flip = true),
    "joints" to PhotoPair(R.drawable.pair_joints, 0.8f),
    "clean_bg" to PhotoPair(R.drawable.pair_clean_bg, 1f),
    "side_light" to PhotoPair(R.drawable.pair_side_light, 1f, flip = true),
    "motion_blur" to PhotoPair(R.drawable.pair_motion_blur, 1f),
    // 같은 곳에서 선 자리만 다른 사진 다섯
    "thirds" to PhotoPair(R.drawable.pair_thirds, 1f, marks = listOf(Mark(false, 0.333f, 0f, 0.333f, 1f))),
    "leading_lines" to PhotoPair(R.drawable.pair_leading_lines, 1f, flip = true,
        marks = listOf(Mark(false, 0.205f, 1f, 0.485f, 0.5f), Mark(false, 0.81f, 1f, 0.522f, 0.5f))),
    "natural_frame" to PhotoPair(R.drawable.pair_natural_frame, 1f, marks = listOf(Mark(true, 0.195f, 0.25f, 0.78f, 0.87f))),
    "foreground" to PhotoPair(R.drawable.pair_foreground, 1f, flip = true, marks = listOf(Mark(true, 0.02f, 0.53f, 0.98f, 0.98f))),
    "negative_space" to PhotoPair(R.drawable.pair_negative_space, 1f, marks = listOf(Mark(true, 0.17f, 0.24f, 0.9f, 0.66f))),
    "symmetry" to PhotoPair(R.drawable.pair_symmetry, marks = listOf(Mark(false, 0.5f, 0f, 0.5f, 1f))),
    "scale" to PhotoPair(R.drawable.pair_scale, marks = listOf(Mark(true, 0.82f, 0.79f, 0.92f, 0.92f))),
    // 폰을 든 높이와 각도, 배율
    "headroom" to PhotoPair(R.drawable.pair_headroom, 0.8f),
    "angle" to PhotoPair(R.drawable.pair_angle, flip = true),
    "keystone" to PhotoPair(R.drawable.pair_keystone, 0.8f, flip = true,
        marks = listOf(Mark(false, 0.175f, 0.02f, 0.175f, 0.86f), Mark(false, 0.835f, 0.02f, 0.835f, 0.86f))),
    "flat_lay" to PhotoPair(R.drawable.pair_flat_lay),
    "lens" to PhotoPair(R.drawable.pair_lens, flip = true),
    // 빛
    "golden_hour" to PhotoPair(R.drawable.pair_golden_hour),
    "flash" to PhotoPair(R.drawable.pair_flash, flip = true),
    "night" to PhotoPair(R.drawable.pair_night),
    "dof" to PhotoPair(R.drawable.pair_dof, flip = true),
    "exposure" to PhotoPair(R.drawable.pair_exposure, flip = true),
    "hdr" to PhotoPair(R.drawable.pair_hdr),
    "iso" to PhotoPair(R.drawable.pair_iso, flip = true),
    // 무엇을 담을까
    "focus" to PhotoPair(R.drawable.pair_focus),
    "pattern" to PhotoPair(R.drawable.pair_pattern, flip = true, marks = listOf(Mark(true, 0.54f, 0.44f, 0.66f, 0.6f))),
    "layers" to PhotoPair(R.drawable.pair_layers),
    "s_curve" to PhotoPair(R.drawable.pair_s_curve, flip = true, marks = listOf(
        Mark(false, 0.51f, 0.96f, 0.6f, 0.85f, 0.65f, 0.75f, 0.63f, 0.67f, 0.55f, 0.6f, 0.43f, 0.55f, 0.36f, 0.5f, 0.38f, 0.46f, 0.47f, 0.43f, 0.58f, 0.41f, 0.61f, 0.385f, 0.55f, 0.36f, 0.49f, 0.335f))),
    "radial" to PhotoPair(R.drawable.pair_radial, marks = listOf(
        Mark(false, 0.02f, 0.06f, 0.42f, 0.42f), Mark(false, 0.98f, 0.17f, 0.61f, 0.42f), Mark(false, 0.12f, 0.98f, 0.43f, 0.58f), Mark(false, 0.98f, 0.79f, 0.61f, 0.555f))),
    "dutch_angle" to PhotoPair(R.drawable.pair_dutch_angle, flip = true),
    "triangle" to PhotoPair(R.drawable.pair_triangle, marks = listOf(Mark(false, 0.31f, 0.66f, 0.67f, 0.66f, 0.48f, 0.84f, 0.31f, 0.66f))),
)

/** 「한 장에서 구도 찾기」 사진. [marks] 는 들어 있는 구도와 그 자리이고, 여기 없는 구도는 사진에도 없다. 글은 tips.json 의 quiz 에 [key] 를 앞에 붙인 이름 */
private class Quiz(val key: String, val image: Int, val ratio: Float, val marks: Map<String, List<Mark>>)

private val quizzes = listOf(
    Quiz("sea", R.drawable.quiz_seaside, 1080f / 974f, mapOf(
        "thirds" to listOf(Mark(false, 0.667f, 0f, 0.667f, 1f)),
        "leading_lines" to listOf(Mark(false, 0f, 0.925f, 0.33f, 0.8f, 0.64f, 0.68f), Mark(false, 0.24f, 1f, 0.5f, 0.83f, 0.715f, 0.69f)),
        "foreground" to listOf(Mark(true, 0.58f, 0.63f, 0.98f, 0.98f)),
        "negative_space" to listOf(Mark(true, 0.02f, 0.02f, 0.98f, 0.5f)),
    )),
    Quiz("gate", R.drawable.quiz_gate, 4f / 3f, mapOf(
        "leading_lines" to listOf(Mark(false, 0.175f, 1f, 0.43f, 0.65f), Mark(false, 0.8f, 1f, 0.605f, 0.7f)),
        "natural_frame" to listOf(Mark(false, 0.135f, 1f, 0.12f, 0.42f, 0.17f, 0.25f, 0.29f, 0.1f, 0.5f, 0.03f, 0.71f, 0.1f, 0.82f, 0.25f, 0.865f, 0.42f, 0.865f, 1f)),
    )),
    Quiz("snow", R.drawable.quiz_snow, 1080f / 974f, mapOf(
        "thirds" to listOf(Mark(false, 0.333f, 0f, 0.333f, 1f), Mark(false, 0f, 0.667f, 1f, 0.667f)),
        "negative_space" to listOf(Mark(true, 0.02f, 0.02f, 0.98f, 0.52f)),
    )),
)
internal const val QUIZ = "quiz"

/** 구도 찾기에서 고르는 이름 다섯 */
private val stand = listOf("thirds", "leading_lines", "natural_frame", "foreground", "negative_space")
private val shelf = listOf(
    "어디에 설까요?" to listOf(QUIZ) + stand + listOf("symmetry", "scale", "s_curve", "layers", "pattern"),
    "폰을 어떻게 들까요?" to listOf("low_angle", "angle", "headroom", "horizon", "keystone", "flat_lay", "lens", "radial", "dutch_angle"),
    "빛은 어디서 오나요?" to listOf("backlight", "side_light", "golden_hour", "flash", "night", "wb", "exposure", "hdr", "iso"),
    "무엇이 달라 보이나요?" to listOf("dof", "focus", "distortion", "clean_bg", "joints", "motion_blur", "triangle"),
)

/** 권하는 쪽 사진에 어디를 보면 되는지 그린다. 밝은 곳에서도 보이게 어두운 테두리를 깐다 */
@Composable
private fun Marks(marks: List<Mark>, modifier: Modifier) {
    // 손으로 긋듯 처음부터 끝까지 그려 나간다
    val draw = remember(marks) { Animatable(0f) }
    LaunchedEffect(marks) { draw.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    val measure = remember { PathMeasure() }
    Canvas(modifier) {
        val thin = 1.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(8 * thin, 6 * thin))
        for (m in marks) {
            fun p(i: Int) = Offset(m.at[i] * size.width, m.at[i + 1] * size.height)
            val path = Path()
            if (m.box) path.addRoundRect(RoundRect(Rect(p(0), p(2)), CornerRadius(8 * thin)))
            else {
                path.moveTo(p(0).x, p(0).y)
                for (i in 2 until m.at.size step 2) path.lineTo(p(i).x, p(i).y)
            }
            val part = if (draw.value >= 1f) path else Path().also {
                measure.setPath(path, false)
                measure.getSegment(0f, measure.length * draw.value, it, true)
            }
            drawPath(part, Ink.GuideShadow, style = Stroke(5 * thin, cap = StrokeCap.Round))
            drawPath(part, Ink.Good, style = Stroke(2.5f * thin, cap = StrokeCap.Round, pathEffect = dash))
        }
    }
}

@Composable
private fun half(id: String, right: Boolean): BitmapPainter {
    val pair = ImageBitmap.imageResource(pairs.getValue(id).image)
    val half = pair.width / 2
    return remember(pair, right) {
        BitmapPainter(pair, IntOffset(if (right) half else 0, 0), IntSize(half, pair.height))
    }
}

/** [practiceShelf] 가 차지하는 칸 수 */
val PRACTICE_ROWS = 1 + shelf.size

/** 묶음마다 옆으로 미는 한 줄. 사진은 보이는 것만 연다 */
fun LazyListScope.practiceShelf(content: Content, done: Set<String>, openQuiz: () -> Unit, open: (Term) -> Unit) {
    item { Txt("사진으로 연습하기", Type.Section, Modifier.padding(horizontal = 24.dp)) }
    items(shelf, key = { it.first }) { (title, ids) ->
        VGap(16.dp)
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt(title, Type.Label, Modifier.weight(1f))
            val tried = ids.count { it in done || SHOT + it in done }
            Txt(when (tried) {
                0 -> ids.size.toString() + "가지"
                ids.size -> "모두 해 봤어요"
                else -> ids.size.toString() + "가지 가운데 " + tried + "가지 해 봤어요"
            }, Type.Meta, color = if (tried == ids.size) Ink.Good else Ink.TextSoft)
        }
        VGap(12.dp)
        LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ids, key = { it }) { id ->
                if (id == QUIZ) PracticeTile(id, content.quiz.getValue("tile"), id in done, false, openQuiz)
                else content.term(id)?.let { t -> PracticeTile(id, t.name, id in done, SHOT + id in done) { open(t) } }
            }
        }
    }
}

/** [com.personal.photocoach.data.Prefs.practiced] 에서 카메라로 찍어 본 연습 앞에 붙는 말 */
const val SHOT = "shot:"

/** 한 번 연 작은 사진. 목록을 오갈 때 다시 열지 않는다 */
private val samples = LruCache<String, ImageBitmap>(24)

/**
 * 연습에서 권하는 쪽 사진 한 장을 작게.
 * 원래 크기로 열면 한 장에 3MB 라 목록을 밀 때 버벅인다. 쓸 만큼만 줄여서 뒤에서 연다.
 */
@Composable
fun PracticeSample(id: String, modifier: Modifier) {
    val res = LocalContext.current.resources
    val side = with(LocalDensity.current) { 116.dp.roundToPx() }
    var image by remember(id) { mutableStateOf(samples.get(id)) }
    LaunchedEffect(id, side) {
        if (image == null) image = withContext(Dispatchers.IO) { runCatching { sampleOf(res, id, side) }.getOrNull() }?.also { samples.put(id, it) }
    }
    val shown by animateFloatAsState(if (image != null) 1f else 0f, tween(160), label = "sample")
    Box(modifier.clip(tile).background(Ink.Secondary)) {
        image?.let {
            Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = shown,
                alignment = when (id) {
                    "horizon" -> Alignment.CenterEnd
                    "low_angle", "joints", "headroom" -> Alignment.TopCenter
                    // 사람이 아래쪽에 있는 사진
                    "thirds", "negative_space", "scale", "triangle", QUIZ -> Alignment.BottomCenter
                    else -> Alignment.Center
                })
        }
    }
}

/** 짧은 변이 [side] 만큼 되게 줄인 사진. 두 장이 붙은 것은 권하는 오른쪽만 */
private fun sampleOf(res: Resources, id: String, side: Int): ImageBitmap {
    val alone = when (id) {
        QUIZ -> R.drawable.quiz_seaside
        "backlight" -> R.drawable.window_light
        "horizon" -> R.drawable.horizon_lesson
        "wb" -> R.drawable.wb_cake
        else -> null
    }
    val source = ImageDecoder.createSource(res, alone ?: pairs.getValue(id).image)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val part = if (alone == null) info.size.width / 2 else info.size.width
        val scale = (side.toFloat() / minOf(part, info.size.height)).coerceAtMost(1f)
        val w = (info.size.width * scale).roundToInt()
        val h = (info.size.height * scale).roundToInt()
        decoder.setTargetSize(w, h)
        if (alone == null) decoder.crop = android.graphics.Rect(w / 2, 0, w, h)
    }.asImageBitmap()
}

/** 카메라에 떠 있는 해 보기 카드. 권하는 사진과 몸을 어떻게 움직일지 한 줄 */
@Composable
fun MissionCard(term: Term, onStop: () -> Unit) {
    val shape = remember { SquircleShape(Radii.Card, Radii.SMOOTHING) }
    Row(Modifier.widthIn(max = 440.dp).fillMaxWidth().glass(null, shape).padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        PracticeSample(term.id, Modifier.size(64.dp))
        HGap(12.dp)
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Txt(term.name + " 해 보기", Type.Meta, color = Ink.Primary)
            VGap(4.dp)
            Txt(term.go, Type.Label)
        }
        Box(Modifier.semantics { contentDescription = "해 보기 그만두기" }.press(onStop).size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Ic.Close, tint = Ink.TextSoft, size = 20.dp)
        }
    }
}

@Composable
private fun PracticeTile(id: String, name: String, done: Boolean, shot: Boolean, open: () -> Unit) {
    Column(Modifier.width(112.dp).semantics { if (shot) stateDescription = "찍어 봤어요" else if (done) stateDescription = "해 봤어요" }.press(open)) {
        Box {
            PracticeSample(id, Modifier.fillMaxWidth().aspectRatio(1.24f))
            if (done || shot) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(24.dp).background(Ink.Good, CircleShape), contentAlignment = Alignment.Center) {
                Icon(if (shot) Ic.PhotoCamera else Ic.Check, tint = Ink.Bg, size = 16.dp)
            }
        }
        VGap(8.dp)
        Txt(name, Type.Label)
    }
}

/** 한 장에서 구도 찾기. 이름을 누르면 사진에 자리를 그려 주거나, 없으면 없다고 알려 준다 */
@Composable
fun ColumnScope.CompositionQuiz(content: Content, onDone: () -> Unit, onClose: () -> Unit) {
    val words = content.quiz
    val tap = LocalTap.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val quiz = quizzes[page]
    var picked by rememberSaveable(page) { mutableStateOf("") }
    // 찾은 것은 쉼표로 이어 적는다 (화면을 돌려도 남게)
    var found by rememberSaveable(page) { mutableStateOf("") }
    val got = found.split(',').filter { it.isNotEmpty() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(words.getValue("title"), Type.Title, Modifier.weight(1f))
        LinkButton("닫기", color = Ink.TextSoft, onClick = onClose)
    }
    VGap(8.dp)
    Txt(words.getValue("ask"), Type.Body)
    VGap(12.dp)
    Box(Modifier.fillMaxWidth().aspectRatio(quiz.ratio).clip(tile)) {
        Image(painterResource(quiz.image), words.getValue(quiz.key + "_photo"), Modifier.fillMaxSize())
        quiz.marks[picked]?.let { Marks(it, Modifier.fillMaxSize()) }
    }
    VGap(12.dp)
    for (row in stand.chunked(3)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (id in row) {
                val term = content.term(id) ?: continue
                Box(Modifier.semantics { stateDescription = if (id in got) "찾음" else "" }) {
                    Chip(term.name, picked == id) {
                        picked = id
                        if (id in quiz.marks && id !in got) {
                            tap()
                            found = (got + id).joinToString(",")
                            if (got.size + 1 == quiz.marks.size) onDone()
                        }
                    }
                }
            }
        }
        VGap(8.dp)
    }
    // 글이 바뀔 때마다 시트 높이가 달라져 사진이 위아래로 움직이지 않게 자리를 미리 잡아 둔다
    Column(Modifier.fillMaxWidth().heightIn(min = 152.dp)) {
        if (picked.isNotEmpty()) {
            VGap(4.dp)
            Txt(words.getValue(quiz.key + "_" + picked), Type.Soft, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = if (picked in quiz.marks) Ink.Good else Ink.Warn)
        }
        VGap(8.dp)
        if (got.size == quiz.marks.size) Txt(words.getValue(quiz.key + "_done"), Type.Soft, color = Ink.Text)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("사진 " + (page + 1) + "/" + quizzes.size + ", 찾은 구도 " + got.size + "가지", Type.Meta, Modifier.weight(1f))
            if (got.isNotEmpty()) LinkButton("다시 찾기", color = Ink.TextSoft) { picked = ""; found = "" }
            LinkButton("다음 사진") { page = (page + 1) % quizzes.size }
        }
    }
}

@Composable
fun PairPractice(term: Term, onDone: () -> Unit) {
    val pair = pairs[term.id] ?: return
    var answer by rememberSaveable { mutableIntStateOf(-1) }
    // 고른 사진이 맞으면 한 번 튀고, 아니면 좌우로 짧게 흔들린다. 누른 횟수로 세서 시트를 다시 열 때는 움직이지 않는다
    var picks by remember { mutableIntStateOf(0) }
    val nudge = remember { Animatable(0f) }
    LaunchedEffect(picks) {
        if (picks == 0) return@LaunchedEffect
        nudge.snapTo(1f)
        nudge.animateTo(0f, spring(dampingRatio = 0.32f, stiffness = 420f))
    }
    val tap = LocalTap.current
    if (term.ask.isNotBlank()) {
        VGap(16.dp)
        Txt(term.ask, Type.Label)
    }
    VGap(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((at, i) in (if (pair.flip) listOf(1, 0) else listOf(0, 1)).withIndex()) {
            val chosen = answer == i
            val accent = if (i == 1) Ink.Good else Ink.Warn
            Column(Modifier.weight(1f).semantics { selected = chosen }.press { answer = i; picks++; tap(); onDone() }) {
                Box(Modifier
                    .graphicsLayer {
                        if (answer != i) return@graphicsLayer
                        if (i == 1) {
                            scaleX = 1f + 0.05f * nudge.value
                            scaleY = scaleX
                        } else translationX = 8.dp.toPx() * nudge.value
                    }.fillMaxWidth().aspectRatio(pair.ratio).clip(tile)
                    .then(if (chosen) Modifier.border(3.dp, accent, tile) else Modifier)) {
                    Image(half(term.id, i == 1), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    // 답을 고른 뒤에만 권하는 쪽에 자리를 그린다
                    if (answer >= 0 && i == 1) Marks(pair.marks, Modifier.fillMaxSize())
                }
                VGap(8.dp)
                Txt(if (answer < 0) (if (at == 0) "사진 A" else "사진 B")
                    else term.choices[i],
                    Type.Label, color = if (chosen) accent else Ink.Text)
            }
        }
    }
    VGap(8.dp)
    if (answer >= 0) {
        Txt(term.lesson[answer], Type.Soft, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Text)
        Row(Modifier.offset(x = (-12).dp)) { LinkButton("다시 비교하기") { answer = -1 } }
    } else Txt("사진을 눌러 확인해 보세요.", Type.Meta)
}

/** 한 장을 밝게 만들어 얼굴과 창밖 사이의 차이를 보여 주는 예시. 기기 EV와 독립적이다. */
@Composable
fun LightPractice(term: Term, onDone: () -> Unit) {
    var amount by rememberSaveable { mutableFloatStateOf(0f) }
    val stage = (amount * 2).roundToInt()
    // 이름을 눌러 옮길 때도 빛이 변하는 것이 보이게
    val shown by animateFloatAsState(amount, spring(dampingRatio = 1f, stiffness = 260f), label = "light")
    val gain = 1f + 0.72f * shown
    VGap(12.dp)
    Image(painterResource(R.drawable.window_light), "창가에 앉은 사람과 밝은 하늘",
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(tile),
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(gain, gain, gain, 1f) }))
    ValueSlider(amount, { amount = it; onDone() }, Modifier.semantics { contentDescription = "예시 사진 밝기" })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("창밖", "중간", "얼굴").forEachIndexed { i, label ->
            LinkButton(label, color = if (stage == i) Ink.Primary else Ink.TextSoft) { amount = i / 2f; onDone() }
        }
    }
    Txt(term.lesson[stage], Type.Soft, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Text)
}

/** 하얀 접시로 보는 빛의 색. 가운데가 맞는 색이고 양 끝은 카메라가 빛의 색을 잘못 읽은 모습 */
@Composable
fun WhitePractice(term: Term, onDone: () -> Unit) {
    var amount by rememberSaveable { mutableFloatStateOf(0.08f) }
    val w = amount * 2f - 1f
    val stage = if (w < -0.25f) 0 else if (w > 0.25f) 2 else 1
    val shown by animateFloatAsState(w, spring(dampingRatio = 1f, stiffness = 260f), label = "white")
    VGap(16.dp)
    Txt(term.ask, Type.Label)
    VGap(12.dp)
    Image(painterResource(R.drawable.wb_cake), "흰 접시에 놓인 딸기 케이크와 흰 컵",
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(tile), contentScale = ContentScale.Crop,
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(1f + 0.14f * shown, 1f, 1f - 0.34f * shown, 1f) }))
    ValueSlider(amount, { amount = it; onDone() }, Modifier.semantics { contentDescription = "예시 사진 빛의 색" })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        term.choices.forEachIndexed { i, label ->
            LinkButton(label, color = if (stage == i) Ink.Primary else Ink.TextSoft) { amount = i / 2f; onDone() }
        }
    }
    Txt(term.lesson[stage], Type.Soft, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Text)
}
