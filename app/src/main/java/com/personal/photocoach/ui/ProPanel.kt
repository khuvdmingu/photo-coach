package com.personal.photocoach.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.coach.Limits
import com.personal.photocoach.camera.CameraController
import com.personal.photocoach.camera.CaptureInfo
import com.personal.photocoach.camera.ExposureRange
import com.personal.photocoach.camera.ManualRange
import com.personal.photocoach.camera.ProCaps
import com.personal.photocoach.camera.WbPreset
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

enum class ProTab(val label: String, val termId: String) {
    ISO("ISO", "iso"),
    SHUTTER("셔터", "shutter"),
    FOCUS("초점", "focus"),
    WB("색온도", "kelvin"),
    EV("밝기", "exposure"),
}

/** 지금 프로 값들 (화면이 모아서 넘긴다) */
class ProValues(
    val info: CaptureInfo,
    val manual: ManualRange?,
    val manualOn: Boolean,
    val exposure: ExposureRange?,
    val evIndex: Int,
    val wb: WbPreset,
    val kelvin: Int?,
    val focus: Float?,
    val caps: ProCaps,
)

/**
 * 프로 모드 패널. ISO, 셔터, 초점, 색온도, 밝기를 하나씩 골라 막대로 정한다.
 * 기기가 그 값을 안 주면 그렇다고 적는다. 위 이름표 옆 (i)로 용어 카드를 연다.
 * 불투명한 카드 안에 담아 카메라 화면 위에 둔다.
 */
@Composable
fun ProPanel(c: CameraController, v: ProValues, tab: ProTab, onTab: (ProTab) -> Unit, haze: HazeState?, modifier: Modifier = Modifier, flash: Boolean = false, onTerm: (String) -> Unit) {
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    val ft: (TextStyle) -> TextStyle = { it }
    Column(
        modifier.widthIn(max = 480.dp).fillMaxWidth()
            .glass(haze, shape).padding(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (t in ProTab.entries) {
                Chip(t.label + " " + valueOf(t, v), t == tab, Modifier.keepInView(t == tab)) { onTab(t) }
            }
        }
        Spacer(Modifier.size(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(tab.label + " " + valueOf(tab, v), ft(Type.Label), modifier = Modifier.weight(1f))
            InfoDot(tab.termId) { onTerm(tab.termId) }
            Spacer(Modifier.size(4.dp))
            val auto = when (tab) {
                ProTab.ISO, ProTab.SHUTTER -> v.manualOn
                ProTab.FOCUS -> v.focus != null
                ProTab.WB -> v.kelvin != null || v.wb != WbPreset.AUTO
                ProTab.EV -> v.evIndex != 0
            }
            if (auto) {
                LinkButton(if (tab == ProTab.EV) "0으로" else "자동으로") {
                    when (tab) {
                        ProTab.ISO, ProTab.SHUTTER -> c.clearManual()
                        ProTab.FOCUS -> c.setFocus(null)
                        ProTab.WB -> c.setWb(WbPreset.AUTO)
                        ProTab.EV -> c.setExposureIndex(0)
                    }
                }
            }
        }
        if (flash && v.manualOn && (tab == ProTab.ISO || tab == ProTab.SHUTTER)) Txt("직접 정한 동안에는 플래시가 터지지 않아요.", ft(Type.Meta))
        when (tab) {
            ProTab.ISO -> {
                val r = v.manual
                if (r == null) {
                    Txt("이 카메라는 ISO를 직접 바꿀 수 없어요.", ft(Type.Soft))
                } else {
                    val ends = Limits.iso(r.iso.lower..r.iso.upper)
                    val (lo, hi) = ends.lo to ends.hi
                    val cur = ends.fit((v.info.iso ?: 100).toFloat())
                    ValueSlider(logFrac(cur, lo, hi), { f -> c.setManualIso(logValue(f, lo, hi).roundToInt()) }, Modifier.semantics { contentDescription = "ISO" })
                    Ends("깨끗하게", "밝게, 자글자글", ft)
                }
            }
            ProTab.SHUTTER -> {
                val r = v.manual
                if (r == null) {
                    Txt("이 카메라는 셔터를 직접 바꿀 수 없어요.", ft(Type.Soft))
                } else {
                    val ends = Limits.shutter(r.exposureNs.lower..r.exposureNs.upper)
                    val (lo, hi) = ends.lo to ends.hi
                    val cur = ends.fit((v.info.exposureNs ?: 10_000_000L).toFloat())
                    ValueSlider(logFrac(cur, lo, hi), { f -> c.setManualExposure(logValue(f, lo, hi).toLong()) }, Modifier.semantics { contentDescription = "셔터 시간" })
                    Ends("빠르게 (멈춘 듯)", "느리게 (흐르듯)", ft)
                }
            }
            ProTab.FOCUS -> {
                val minF = v.caps.minFocusDiopters
                if (minF <= 0f) {
                    Txt("이 카메라는 초점을 직접 맞출 수 없어요.", ft(Type.Soft))
                } else {
                    val cur = v.focus ?: v.info.focusDiopters ?: 0f
                    // 왼쪽 가까이, 오른쪽 멀리
                    ValueSlider(1f - (cur / minF).coerceIn(0f, 1f), { f -> c.setFocus((1f - f) * minF) }, Modifier.semantics { contentDescription = "초점 거리" })
                    Ends("가까이", "멀리", ft)
                }
            }
            ProTab.WB -> {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (p in WbPreset.entries) {
                        val on = v.kelvin == null && p == v.wb
                        Chip(p.label, on) { c.setWb(p) }
                    }
                }
                val kr = v.caps.kelvin
                if (kr != null) {
                    Spacer(Modifier.size(8.dp))
                    val ends = Limits.kelvin(kr)
                    val (lo, hi) = ends.lo to ends.hi
                    val cur = ends.fit((v.kelvin ?: 5500).toFloat())
                    ValueSlider(((cur - lo) / (hi - lo).coerceAtLeast(1f)).coerceIn(0f, 1f), { f -> c.setKelvin(((lo + f * (hi - lo)) / 50f).roundToInt() * 50) }, Modifier.semantics { contentDescription = "색온도" })
                    Ends("푸르게 (낮은 K)", "노랗게 (높은 K)", ft)
                } else {
                    Spacer(Modifier.size(4.dp))
                    Txt("이 폰은 켈빈 숫자로 정할 수 없어요. 위에서 비슷한 빛을 골라요.", ft(Type.Meta))
                }
            }
            ProTab.EV -> {
                val ex = v.exposure
                if (ex == null) {
                    Txt("이 카메라는 밝기를 바꿀 수 없어요.", ft(Type.Soft))
                } else {
                    val span = (ex.maxIndex - ex.minIndex).coerceAtLeast(1)
                    ValueSlider(
                        (v.evIndex - ex.minIndex).toFloat() / span,
                        { f -> c.setExposureIndex((ex.minIndex + f * span).roundToInt()) },
                        Modifier.semantics { contentDescription = "밝기" },
                    )
                    Ends("어둡게", "밝게", ft)
                    if (v.manualOn) Txt("ISO나 셔터를 직접 정하면 밝기 막대는 바뀌지 않아요.", ft(Type.Meta))
                }
            }
        }
    }
}

@Composable
private fun Ends(left: String, right: String, ft: (TextStyle) -> TextStyle) {
    Row(Modifier.fillMaxWidth()) {
        Txt(left, ft(Type.Meta), modifier = Modifier.weight(1f))
        Txt(right, ft(Type.Meta))
    }
}

private fun valueOf(t: ProTab, v: ProValues): String = when (t) {
    ProTab.ISO -> if (!v.manualOn) "자동" else v.info.iso?.toString() ?: "-"
    ProTab.SHUTTER -> if (!v.manualOn) "자동" else v.info.exposureNs?.let { shutterLabel(it) } ?: "-"
    ProTab.FOCUS -> v.focus?.let { focusLabel(it) } ?: "자동"
    ProTab.WB -> v.kelvin?.let { "${it}K" } ?: v.wb.label
    ProTab.EV -> signed((v.exposure?.step ?: 0f) * v.evIndex)
}

/** 디옵터를 거리 글자로: 0 이면 멀리 */
fun focusLabel(diopters: Float): String {
    if (diopters < 0.05f) return "멀리"
    val m = 1f / diopters
    return if (m < 1f) "${(m * 100).roundToInt()}cm" else String.format(Locale.US, "%.1fm", m)
}

private fun frac(v: Float, lo: Float, hi: Float) = if (hi <= lo) 0f else ((v - lo) / (hi - lo)).coerceIn(0f, 1f)
private fun logFrac(v: Float, lo: Float, hi: Float) = frac(ln(v), ln(lo), ln(hi))
private fun logValue(f: Float, lo: Float, hi: Float) = exp(ln(lo) + f * (ln(hi) - ln(lo)))
