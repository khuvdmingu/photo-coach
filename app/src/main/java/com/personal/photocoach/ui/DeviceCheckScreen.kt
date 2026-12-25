package com.personal.photocoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.personal.photocoach.camera.DeviceProbe
import com.personal.photocoach.camera.DeviceReport
import com.personal.photocoach.device.zoomLabel
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 기기 점검. 이 폰이 이 앱에 무엇을 주는지 그대로 보여 준다.
 * S25 Ultra 기준으로 만들었지만, 안 되는 것은 기본 처리로 대신 찍는다.
 */
@Composable
fun DeviceCheckScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<DeviceReport?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        DeviceProbe.load(context) { r ->
            report = r
            failed = r == null
        }
    }

    Column(Modifier.fillMaxSize().background(Ink.Bg).safeDrawingPadding()) {
        BackRow("설정으로", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Txt("기기 점검", Type.Display)
            VGap(4.dp)
            Txt("이 폰 카메라에서 이 앱이 쓸 수 있는 기능이에요. 안 되는 것은 기본 처리로 대신 찍어요.", Type.Soft)
            VGap(24.dp)

            val r = report
            when {
                failed -> Txt("카메라 정보를 읽지 못했어요. 카메라 권한을 확인해 주세요.", Type.Body, color = Ink.Warn)
                r == null -> Txt("읽는 중이에요", Type.Soft)
                else -> {
                    Group("이 폰") {
                        Line(null, r.model)
                        Line(null, r.android)
                        if (r.lenses.isNotEmpty()) Line(null, "뒤 렌즈 " + r.lenses.joinToString(", "))
                        r.zoom?.let { Line(null, "배율 " + zoomLabel(it.start) + " ~ " + zoomLabel(it.endInclusive)) }
                        Line(r.flash, "플래시")
                    }
                    Group("삼성 처리 빌려 쓰기 (확장 모드)") {
                        Line(r.extensionsReady, if (r.extensionsReady) "확장 모드를 읽었어요" else "확장 모드를 못 읽었어요")
                        for (row in r.rows) {
                            val tail = when {
                                !row.available -> "안 돼요. 기본 처리로 찍어요"
                                row.analysis -> "돼요"
                                else -> "돼요 (밝기 재기는 미리보기로 대신)"
                            }
                            Line(row.available, row.mode.label + ": " + tail)
                        }
                    }
                    Group("저장") {
                        Line(r.ultraHdr, "Ultra HDR")
                        Line(r.raw, "RAW (DNG)")
                        r.photoMp?.let { Line(null, "사진 크기 최대 " + mpLabel(it)) }
                        val hi = r.photoMaxMp
                        Line(hi != null, if (hi != null) "고해상도 모드 최대 " + mpLabel(hi) else "고해상도 모드")
                    }
                    Group("손떨림과 영상") {
                        Line(r.ois, "광학 손떨림 보정 (OIS)")
                        Line(r.videoStab, "영상 손떨림 보정")
                        Line(r.uhd60, "4K 60프레임 촬영")
                        Line(r.hevcUhd60, "HEVC로 4K 60프레임 저장")
                        Line(r.hdrVideo, "10비트 HDR 영상")
                    }
                    Group("프로 모드") {
                        val mr = r.manual
                        if (mr == null) {
                            Line(false, "ISO, 셔터 직접 정하기")
                        } else {
                            Line(true, "ISO " + mr.iso.lower + " ~ " + mr.iso.upper)
                            Line(true, "셔터 " + shutterLabel(mr.exposureNs.lower) + " ~ " + shutterLabel(mr.exposureNs.upper))
                        }
                        val k = r.kelvin
                        Line(k != null, if (k != null) "켈빈 " + k.first + "K ~ " + k.last + "K" else "켈빈 숫자로 정하기 (전구, 그늘 같은 이름으로 대신)")
                        val f = r.minFocusCm
                        Line(
                            f != null,
                            if (f != null) "직접 초점, 가장 가까이 " + String.format(Locale.US, "%.0f", f.toDouble()) + "cm" else "직접 초점",
                        )
                    }
                }
            }
            VGap(32.dp)
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Txt(title, Type.Section)
    VGap(8.dp)
    content()
    VGap(20.dp)
}

/** ok: true 면 초록 체크, false 면 흐린 엑스, null 이면 표시 없이 글만 */
@Composable
private fun Line(ok: Boolean?, text: String) {
    // 체크와 엑스는 그림이라 화면 읽기에는 말로 알린다
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { if (ok != null) stateDescription = if (ok) "돼요" else "안 돼요" }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (ok) {
            true -> Icon(Ic.Check, tint = Ink.Good, size = 20.dp)
            false -> Icon(Ic.Close, tint = Ink.TextFaint, size = 20.dp)
            null -> Icon(Ic.Info, tint = Ink.TextSoft, size = 20.dp)
        }
        HGap(12.dp)
        Txt(text, Type.Body, color = if (ok == false) Ink.TextSoft else Ink.Text)
    }
}

/** 1200만 화소, 2억 화소 처럼 */
private fun mpLabel(mp: Float): String {
    val man = mp.roundToInt() * 100
    val eok = man / 10_000
    val rest = man % 10_000
    return listOfNotNull(if (eok > 0) "${eok}억" else null, if (rest > 0) "${rest}만" else null).joinToString(" ") + " 화소"
}
