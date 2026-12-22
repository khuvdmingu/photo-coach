package com.personal.photocoach.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.personal.photocoach.R
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Term
import kotlin.math.roundToInt

private val tile = SquircleShape(16.dp, Radii.SMOOTHING)

/** 사진 둘을 이어 붙인 한 장. 왼쪽이 아쉬운 쪽, 오른쪽이 권하는 쪽이고 [flip] 이면 자리를 바꿔 보여 준다 */
private class PhotoPair(val image: Int, val ratio: Float, val flip: Boolean = false)

private val pairs = mapOf(
    "distortion" to PhotoPair(R.drawable.portrait_pair, 0.8f),
    "low_angle" to PhotoPair(R.drawable.pair_low_angle, 0.8f, flip = true),
    "joints" to PhotoPair(R.drawable.pair_joints, 0.8f),
    "clean_bg" to PhotoPair(R.drawable.pair_clean_bg, 1f),
    "side_light" to PhotoPair(R.drawable.pair_side_light, 1f, flip = true),
    "motion_blur" to PhotoPair(R.drawable.pair_motion_blur, 1f),
)

private val shelf = listOf("distortion", "backlight", "horizon", "low_angle", "joints", "clean_bg", "side_light", "motion_blur", "wb")

@Composable
private fun half(id: String, right: Boolean): BitmapPainter {
    val pair = ImageBitmap.imageResource(pairs.getValue(id).image)
    val half = pair.width / 2
    return remember(pair, right) {
        BitmapPainter(pair, IntOffset(if (right) half else 0, 0), IntSize(half, pair.height))
    }
}

@Composable
fun PracticeShelf(content: Content, open: (Term) -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        Txt("사진으로 연습하기", Type.Label)
        VGap(12.dp)
        for ((row, ids) in shelf.chunked(3).withIndex()) {
            if (row > 0) VGap(16.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (id in ids) PracticeTile(id, content.term(id) ?: continue, open)
            }
        }
    }
}

@Composable
private fun RowScope.PracticeTile(id: String, term: Term, open: (Term) -> Unit) {
    Column(Modifier.weight(1f).press { open(term) }) {
        val painter = when (id) {
            "backlight" -> painterResource(R.drawable.window_light)
            "horizon" -> painterResource(R.drawable.horizon_lesson)
            "wb" -> painterResource(R.drawable.wb_cake)
            else -> half(id, true)
        }
        Image(painter, null, Modifier.fillMaxWidth().aspectRatio(1.24f).clip(tile),
            contentScale = ContentScale.Crop,
            alignment = when (id) {
                "horizon" -> Alignment.CenterEnd
                "low_angle", "joints" -> Alignment.TopCenter
                else -> Alignment.Center
            })
        VGap(8.dp)
        Txt(term.name, Type.Label)
    }
}

@Composable
fun PairPractice(term: Term) {
    val pair = pairs[term.id] ?: return
    var answer by rememberSaveable { mutableIntStateOf(-1) }
    if (term.ask.isNotBlank()) {
        VGap(16.dp)
        Txt(term.ask, Type.Label)
    }
    VGap(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((at, i) in (if (pair.flip) listOf(1, 0) else listOf(0, 1)).withIndex()) {
            val chosen = answer == i
            val accent = if (i == 1) Ink.Good else Ink.Warn
            Column(Modifier.weight(1f).semantics { selected = chosen }.press { answer = i }) {
                Image(half(term.id, i == 1), null, Modifier.fillMaxWidth().aspectRatio(pair.ratio).clip(tile)
                    .then(if (chosen) Modifier.border(3.dp, accent, tile) else Modifier),
                    contentScale = ContentScale.Crop)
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
        LinkButton("다시 비교하기") { answer = -1 }
    } else Txt("사진을 눌러 확인해 보세요.", Type.Meta)
}

/** 한 장을 밝게 만들어 얼굴과 창밖 사이의 차이를 보여 주는 예시. 기기 EV와 독립적이다. */
@Composable
fun LightPractice(term: Term) {
    var amount by rememberSaveable { mutableFloatStateOf(0f) }
    val stage = (amount * 2).roundToInt()
    val gain = 1f + 0.72f * amount
    VGap(12.dp)
    Image(painterResource(R.drawable.window_light), "창가에 앉은 사람과 밝은 하늘",
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(tile),
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(gain, gain, gain, 1f) }))
    ValueSlider(amount, { amount = it }, Modifier.semantics { contentDescription = "예시 사진 밝기" })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("창밖", "중간", "얼굴").forEachIndexed { i, label ->
            LinkButton(label, color = if (stage == i) Ink.Primary else Ink.TextSoft) { amount = i / 2f }
        }
    }
    Txt(term.lesson[stage], Type.Soft, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Text)
}

/** 하얀 접시로 보는 빛의 색. 가운데가 맞는 색이고 양 끝은 카메라가 빛의 색을 잘못 읽은 모습 */
@Composable
fun WhitePractice(term: Term) {
    var amount by rememberSaveable { mutableFloatStateOf(0.08f) }
    val w = amount * 2f - 1f
    val stage = if (w < -0.25f) 0 else if (w > 0.25f) 2 else 1
    VGap(16.dp)
    Txt(term.ask, Type.Label)
    VGap(12.dp)
    Image(painterResource(R.drawable.wb_cake), "흰 접시에 놓인 딸기 케이크와 흰 컵",
        Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(tile), contentScale = ContentScale.Crop,
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(1f + 0.14f * w, 1f, 1f - 0.34f * w, 1f) }))
    ValueSlider(amount, { amount = it }, Modifier.semantics { contentDescription = "예시 사진 빛의 색" })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        term.choices.forEachIndexed { i, label ->
            LinkButton(label, color = if (stage == i) Ink.Primary else Ink.TextSoft) { amount = i / 2f }
        }
    }
    Txt(term.lesson[stage], Type.Soft, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.Text)
}
