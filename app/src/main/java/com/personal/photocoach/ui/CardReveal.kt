package com.personal.photocoach.ui

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt

/** 봉투가 열리고 카드가 다 나오기까지 (ms) */
private const val OPEN_MS = 1150

/** 여는 순서에서 [from]~[to] 사이가 얼마나 되었나 0..1 */
private fun part(t: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(((t - from) / (to - from)).coerceIn(0f, 1f))

/**
 * 만든 결과 카드를 보여 준다. 봉투 뚜껑이 열리고 카드가 올라온 뒤 봉투는 아래로 빠진다.
 * 카드는 이미 갤러리에 저장되어 있다. 보내기 전에 어떻게 나왔는지 보게 하려는 것이라, 다 나오면 카드만 남는다.
 */
@Composable
fun ColumnScope.CardReveal(uri: Uri, saved: String, low: Boolean, onOpen: () -> Unit, onSend: () -> Unit, onClose: () -> Unit) {
    val image by rememberPhoto(uri, 1080)
    val go = remember(uri) { Animatable(0f) }
    val start by rememberUpdatedState(onOpen)
    LaunchedEffect(image) {
        if (image == null) return@LaunchedEffect
        start()
        go.animateTo(1f, tween(OPEN_MS, delayMillis = 160, easing = LinearEasing))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt("결과 카드", Type.Title, Modifier.weight(1f))
        LinkButton("닫기", color = Ink.TextSoft, onClick = onClose)
    }
    val card = image
    val flap = remember { Path() }
    val pocket = remember { Path() }
    Canvas(Modifier.fillMaxWidth().height(if (low) 176.dp else 400.dp).semantics { contentDescription = "만든 결과 카드" }) {
        card ?: return@Canvas
        val t = go.value
        val open = part(t, 0f, 0.3f)
        val rise = part(t, 0.26f, 0.8f)
        val gone = part(t, 0.72f, 1f)
        val ew = minOf(size.width * 0.74f, size.height * 0.9f)
        val eh = ew * 0.62f
        val left = (size.width - ew) / 2
        val top = (size.height - eh) * 0.62f + size.height * 0.75f * gone
        val shown = 1f - gone

        // 봉투 안쪽과 뚜껑. 뚜껑은 접힌 선을 두고 위로 넘어간다
        if (shown > 0f) {
            drawRect(Ink.Secondary, Offset(left, top), Size(ew, eh), alpha = shown)
            if (open >= 0.5f) flapAt(flap, left, top, ew, eh, open, shown)
        }
        // 카드: 봉투보다 작은 채로 들어 있다가 올라오면서 커진다. 아직 안에 있는 부분은 봉투 아래로 삐져나오지 않게 자른다
        val inside = minOf(ew * 0.88f / card.width, eh * 0.86f / card.height)
        val full = minOf(size.width / card.width, size.height / card.height)
        val k = lerp(inside, full, rise * rise)
        val w = card.width * k
        val h = card.height * k
        val cy = lerp(top + eh * 0.52f, size.height / 2, rise)
        fun paint() = drawImage(
            card, dstOffset = IntOffset(((size.width - w) / 2).roundToInt(), (cy - h / 2).roundToInt()),
            dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        )
        if (rise < 1f) clipRect(bottom = if (rise < 0.5f) top + eh else size.height) { paint() } else paint()
        // 봉투 앞면: 가운데가 V 로 파여 카드가 나오는 것이 보인다
        if (shown > 0f) {
            pocket.reset()
            pocket.moveTo(left, top)
            pocket.lineTo(left + ew / 2, top + eh * 0.52f)
            pocket.lineTo(left + ew, top)
            pocket.lineTo(left + ew, top + eh)
            pocket.lineTo(left, top + eh)
            pocket.close()
            drawPath(pocket, Ink.OnSecondary, alpha = shown)
            if (open < 0.5f) flapAt(flap, left, top, ew, eh, open, shown)
        }
    }
    VGap(12.dp)
    Txt(saved, Type.Soft)
    VGap(12.dp)
    PillButton("보내기", Modifier.fillMaxWidth(), tone = Tone.PRIMARY, height = 48.dp, onClick = onSend)
}

/** 봉투 뚜껑. [open] 0 이면 앞을 덮고 1 이면 위로 다 젖혀진다 */
private fun DrawScope.flapAt(path: Path, left: Float, top: Float, w: Float, h: Float, open: Float, alpha: Float) {
    path.reset()
    path.moveTo(left, top)
    path.lineTo(left + w / 2, top + h * lerp(0.58f, -0.5f, open))
    path.lineTo(left + w, top)
    path.close()
    // 닫혀 있을 때는 봉투 앞면과 구별되게 조금 진하고, 젖혀지면 안쪽 색이 보인다
    drawPath(path, if (open < 0.5f) Ink.Primary else Ink.Secondary, alpha = alpha)
}
