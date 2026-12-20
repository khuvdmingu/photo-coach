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

@Composable
private fun portrait(far: Boolean): BitmapPainter {
    val pair = ImageBitmap.imageResource(R.drawable.portrait_pair)
    val half = pair.width / 2
    return remember(pair, far) {
        BitmapPainter(pair, IntOffset(if (far) half else 0, 0), IntSize(half, pair.height))
    }
}

@Composable
fun PracticeShelf(content: Content, open: (Term) -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp)) {
        Txt("사진으로 연습하기", Type.Label)
        VGap(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (id in listOf("distortion", "backlight", "horizon")) {
                val term = content.term(id) ?: continue
                Column(Modifier.weight(1f).press { open(term) }) {
                    val painter = when (id) {
                        "distortion" -> portrait(true)
                        "backlight" -> painterResource(R.drawable.window_light)
                        else -> painterResource(R.drawable.horizon_lesson)
                    }
                    Image(painter, null, Modifier.fillMaxWidth().aspectRatio(1.24f).clip(tile),
                        contentScale = ContentScale.Crop,
                        alignment = if (id == "horizon") Alignment.CenterEnd else Alignment.Center)
                    VGap(8.dp)
                    Txt(term.name, Type.Label)
                }
            }
        }
    }
}

@Composable
fun PortraitPractice(term: Term) {
    var answer by rememberSaveable { mutableIntStateOf(-1) }
    VGap(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0..1) {
            val chosen = answer == i
            val accent = if (i == 1) Ink.Good else Ink.Warn
            Column(Modifier.weight(1f).semantics { selected = chosen }.press { answer = i }) {
                Image(portrait(i == 1), null, Modifier.fillMaxWidth().aspectRatio(0.8f).clip(tile)
                    .then(if (chosen) Modifier.border(3.dp, accent, tile) else Modifier),
                    contentScale = ContentScale.Crop)
                VGap(8.dp)
                Txt(if (answer < 0) (if (i == 0) "사진 A" else "사진 B")
                    else if (i == 0) "가까이에서" else "물러나서",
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
