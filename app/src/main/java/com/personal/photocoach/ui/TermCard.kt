package com.personal.photocoach.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.camera.WbPreset
import com.personal.photocoach.coach.Limits
import com.personal.photocoach.data.Term
import com.personal.photocoach.data.TryKind
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** 직접 해 보기에 필요한 지금 값과 바꾸는 함수. 카메라 밖(용어 모음)에서는 null */
class TryControls(
    val proMode: Boolean,
    val usingExtension: Boolean,
    val manualOn: Boolean,
    val onPro: () -> Unit,
    val evIndex: Int,
    val evMin: Int,
    val evMax: Int,
    val evStep: Float,
    val onEvIndex: (Int) -> Unit,
    /** null 이면 이 카메라는 ISO, 셔터를 직접 못 바꾼다 */
    val isoRange: IntRange?,
    val iso: Int?,
    val onIso: (Int) -> Unit,
    val shutterRangeNs: LongRange?,
    val shutterNs: Long?,
    val onShutter: (Long) -> Unit,
    val wb: WbPreset,
    val onWb: (WbPreset) -> Unit,
    val zoom: Float,
    val zoomStops: List<Float>,
    val onZoom: (Float) -> Unit,
    val zoomLabel: (Float) -> String,
    /** 켈빈으로 색온도를 정할 수 있는 범위 (안드로이드 16 CCT). null 이면 프리셋만 */
    val kelvinRange: IntRange? = null,
    val kelvin: Int? = null,
    /** null 을 넘기면 자동으로 */
    val onKelvin: (Int?) -> Unit = {},
)

/** 용어 카드 내용. 시트 안에서 부른다 */
@Composable
fun ColumnScope.TermCard(term: Term, controls: TryControls?, beside: List<Term>, onOther: (Term) -> Unit, onPractice: () -> Unit, onGo: () -> Unit, onClose: () -> Unit) {
    Row {
        CloseButton(onClose)
        HGap(12.dp)
        // 긴 이름이 두 줄이 되어도 닫기 버튼은 첫 줄 옆에 있다
        Column(Modifier.weight(1f).padding(top = 8.dp)) {
            // 영어 이름까지 한 줄에 쓰면 괄호 안에서 줄이 끊긴다
            Txt(term.name, Type.Display.copy(fontSize = 22.sp, lineHeight = 28.sp))
            if (term.en.isNotBlank() && term.en != term.name) Txt(term.en, Type.Meta)
            if (term.plain.isNotBlank()) {
                VGap(2.dp)
                Txt("쉽게 말해 " + term.plain, Type.Soft, color = Ink.Primary)
            }
        }
    }
    VGap(12.dp)
    Txt(term.oneLine, Type.Body)
    // 카드를 연 채로 다른 용어로 넘어가면 고른 답도 새로 시작한다
    key(term.id) {
        when (term.id) {
            "wb" -> WhitePractice(term, onPractice)
            "backlight" -> LightPractice(term, onPractice)
            else -> PairPractice(term, onPractice) // 사진 짝이 없는 용어면 아무것도 그리지 않는다
        }
    }
    val goButton: @Composable () -> Unit = { if (term.go.isNotEmpty()) PillButton("카메라에서 해 보기", onClick = onGo) }
    if (term.id != "horizon" && term.go.isNotEmpty()) {
        VGap(8.dp)
        goButton()
        VGap(8.dp)
    }
    if (term.up.isNotBlank() || term.down.isNotBlank()) {
        VGap(12.dp)
        if (term.up.isNotBlank()) Bullet(term.up)
        if (term.down.isNotBlank()) Bullet(term.down)
    }
    if (term.whenToUse.isNotBlank()) {
        VGap(12.dp)
        Txt("언제 쓰나요", Type.Section)
        VGap(4.dp)
        Txt(term.whenToUse, Type.Soft)
    }

    if (term.id == "horizon") {
        VGap(16.dp)
        Txt("막대를 움직여 수평을 맞춰 보세요.", Type.Label)
        VGap(12.dp)
        HorizonLesson(onPractice)
        VGap(12.dp)
        goButton()
    }
    if (controls != null && term.tryKind != TryKind.NONE) {
        VGap(20.dp)
        Hairline()
        VGap(16.dp)
        Txt("내 카메라에서 조절하기", Type.Section)
        VGap(4.dp)
        val manual = term.tryKind == TryKind.ISO || term.tryKind == TryKind.SHUTTER || term.tryKind == TryKind.WB
        val evBlocked = term.tryKind == TryKind.EXPOSURE && (controls.evStep <= 0f || controls.manualOn)
        if (controls.usingExtension && (manual || evBlocked)) {
            Txt("이 모드에서는 직접 조절하기 어려워요. 프로 모드로 바꾸면 삼성 자동 처리가 꺼져요.", Type.Soft)
            VGap(12.dp)
            PillButton("프로 모드로 바꾸기", onClick = controls.onPro)
        } else if (evBlocked) {
            Txt(if (controls.manualOn) "ISO와 셔터를 자동으로 돌리면 밝기를 조절할 수 있어요."
                else "이 카메라에서는 밝기 보정을 지원하지 않아요.", Type.Soft)
        } else {
            // 직접 바꿀 수 없는 카메라에서는 바꾼 값 이야기를 하지 않는다
            val fixed = term.tryKind == TryKind.ISO && controls.isoRange == null || term.tryKind == TryKind.SHUTTER && controls.shutterRangeNs == null
            if (!fixed) {
                Txt(if (manual && !controls.proMode) "카드를 닫으면 다시 자동으로 돌아가요."
                    else "카드를 닫아도 바꾼 값이 유지돼요.", Type.Meta)
                VGap(12.dp)
            }
            TryArea(term.tryKind, controls)
        }
    }
    if (beside.isNotEmpty()) {
        VGap(20.dp)
        Hairline()
        VGap(16.dp)
        Txt("같이 보면 좋은 용어", Type.Section)
        VGap(4.dp)
        for (t in beside) Row(Modifier.fillMaxWidth().press { onOther(t) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Txt(t.name, Type.Label)
                Txt(t.plain, Type.Meta)
            }
            HGap(8.dp)
            Icon(Ic.ChevronRight, tint = Ink.TextSoft, size = 20.dp)
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(Ink.TextSoft))
        HGap(8.dp)
        Txt(text, Type.Soft, color = Ink.Text)
    }
}

@Composable
private fun TryArea(kind: TryKind, c: TryControls) {
    when (kind) {
        TryKind.EXPOSURE -> {
            val ev = c.evIndex * c.evStep
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt("밝기 " + signed(ev), Type.Label, Modifier.weight(1f))
                // 막대로 꼭 0 에 맞추기 어렵다
                if (c.evIndex != 0) LinkButton("0으로") { c.onEvIndex(0) }
            }
            ValueSlider(
                fraction = frac(c.evIndex.toFloat(), c.evMin.toFloat(), c.evMax.toFloat()),
                onFraction = { f -> c.onEvIndex((c.evMin + f * (c.evMax - c.evMin)).roundToInt()) },
                modifier = Modifier.semantics { contentDescription = "밝기" },
            )
            Ends("어둡게", "밝게")
        }
        TryKind.ISO -> {
            val r = c.isoRange
            if (r == null) {
                Txt("이 카메라는 ISO를 직접 바꿀 수 없어요. 숫자는 위쪽에서 지켜볼 수 있어요.", Type.Soft)
            } else {
                val ends = Limits.iso(r)
                val (lo, hi) = ends.lo to ends.hi
                val cur = ends.fit((c.iso ?: 100).toFloat())
                Txt("ISO " + cur.roundToInt(), Type.Label)
                VGap(8.dp)
                ValueSlider(
                    fraction = logFrac(cur, lo, hi),
                    onFraction = { f -> c.onIso(logValue(f, lo, hi).roundToInt()) },
                    modifier = Modifier.semantics { contentDescription = "ISO" },
                )
                Ends("깨끗하게", "밝게, 자글자글")
                VGap(8.dp)
                Txt("셔터는 지금 값으로 고정해요.", Type.Meta)
            }
        }
        TryKind.SHUTTER -> {
            val r = c.shutterRangeNs
            if (r == null) {
                Txt("이 카메라는 셔터를 직접 바꿀 수 없어요.", Type.Soft)
            } else {
                val ends = Limits.shutter(r)
                val (lo, hi) = ends.lo to ends.hi
                val cur = ends.fit((c.shutterNs ?: 10_000_000L).toFloat())
                Txt("셔터 " + shutterLabel(cur.toLong()), Type.Label)
                VGap(8.dp)
                ValueSlider(
                    fraction = logFrac(cur, lo, hi),
                    onFraction = { f -> c.onShutter(logValue(f, lo, hi).toLong()) },
                    modifier = Modifier.semantics { contentDescription = "셔터 시간" },
                )
                Ends("빠르게, 어둡게", "느리게, 밝게")
                VGap(8.dp)
                Txt("ISO는 지금 값으로 고정해요.", Type.Meta)
            }
        }
        TryKind.WB -> {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in WbPreset.entries) Chip(p.label, c.kelvin == null && p == c.wb) { c.onWb(p) }
            }
            val kr = c.kelvinRange
            if (kr != null) {
                VGap(16.dp)
                val ends = Limits.kelvin(kr)
                val (lo, hi) = ends.lo to ends.hi
                val cur = ends.fit((c.kelvin ?: 5500).toFloat())
                Txt(if (c.kelvin == null) "색온도 자동" else "색온도 " + cur.roundToInt() + "K", Type.Label)
                VGap(8.dp)
                ValueSlider(
                    fraction = frac(cur, lo, hi),
                    onFraction = { f -> c.onKelvin(((lo + f * (hi - lo)) / 50f).roundToInt() * 50) },
                    modifier = Modifier.semantics { contentDescription = "색온도" },
                )
                Ends("푸르게 (낮은 K)", "노랗게 (높은 K)")
            }
        }
        TryKind.ZOOM -> {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (z in c.zoomStops) Chip(c.zoomLabel(z), kotlin.math.abs(z - c.zoom) < 0.05f) { c.onZoom(z) }
            }
        }
        TryKind.NONE -> Unit
    }
}

@Composable
private fun Ends(left: String, right: String) {
    Row(Modifier.fillMaxWidth()) {
        Txt(left, Type.Meta, modifier = Modifier.weight(1f))
        Txt(right, Type.Meta)
    }
}

/** 손가락으로 끌어 값을 고르는 막대. 0..1. 양 끝과 [notch](가운데처럼 '그대로'인 자리)를 지날 때 손끝에 톡 온다 */
@Composable
fun ValueSlider(fraction: Float, onFraction: (Float) -> Unit, modifier: Modifier = Modifier, notch: Float? = null) {
    val report by rememberUpdatedState(onFraction)
    val tap by rememberUpdatedState(LocalTap.current)
    val last = remember { floatArrayOf(fraction) }
    // 막대가 아닌 곳(즐겨찾기, 저절로 맞추기)에서 바뀐 값도 이어서 센다.
    // 끄는 동안에는 손가락 자리로 센다. 가운데에 붙인 값으로 세면 천천히 끌 때 지나간 줄 모른다
    val pulling = remember { booleanArrayOf(false) }
    var held by remember { mutableStateOf(false) }
    // 잡으면 손잡이가 커져 손가락 옆으로도 보인다
    val grip = animateFloatAsState(if (held) 1.15f else 1f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "grip")
    if (!pulling[0]) last[0] = fraction
    val set = { v: Float ->
        val from = last[0]
        if (v != from && (v <= 0f || v >= 1f || notch != null && from != notch && (from - notch) * (v - notch) <= 0f)) tap()
        last[0] = v
        report(v)
    }
    val density = LocalDensity.current
    val knob = 28.dp
    // 손잡이의 가운데가 손가락 밑에 오게 센다. 손잡이는 막대 끝에서 반지름만큼 안쪽까지만 간다
    fun place(x: Float, width: Int): Float {
        val r = with(density) { knob.toPx() } / 2
        return ((x - r) / (width - 2 * r).coerceAtLeast(1f)).coerceIn(0f, 1f)
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
                setProgress { set(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { o -> set(place(o.x, size.width)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { pulling[0] = true; held = true },
                    onDragEnd = { pulling[0] = false; held = false },
                    onDragCancel = { pulling[0] = false; held = false },
                ) { change, _ -> set(place(change.position.x, size.width)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val w = maxWidth
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Ink.Muted))
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(Ink.Primary))
        val x = with(density) { ((w - knob) * fraction.coerceIn(0f, 1f)).toPx().roundToInt() }
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(x, 0) }
                .size(knob)
                .graphicsLayer {
                    scaleX = grip.value
                    scaleY = grip.value
                }
                .clip(CircleShape)
                .background(Ink.Text),
        )
    }
}

private fun frac(v: Float, lo: Float, hi: Float) = if (hi <= lo) 0f else ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
private fun logFrac(v: Float, lo: Float, hi: Float) = frac(ln(v), ln(lo), ln(hi))
private fun logValue(f: Float, lo: Float, hi: Float) = exp(ln(lo) + f * (ln(hi) - ln(lo)))

fun signed(v: Float): String {
    val r = (v * 10).roundToInt() / 10f
    return when {
        r > 0f -> "+$r"
        r < 0f -> "$r"
        else -> "0"
    }
}

/** 셔터 시간 글자: 1/120초, 0.5초 */
fun shutterLabel(ns: Long): String =
    if (ns >= 400_000_000L) String.format(java.util.Locale.US, "%.1f초", ns / 1e9)
    else "1/" + (1e9 / ns).roundToInt() + "초"
