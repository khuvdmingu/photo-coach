package com.personal.photocoach.color

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.personal.photocoach.ui.Chip
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.LinkButton
import com.personal.photocoach.ui.Radii
import com.personal.photocoach.ui.SquircleShape
import com.personal.photocoach.ui.Txt
import com.personal.photocoach.ui.Type
import com.personal.photocoach.ui.ValueSlider
import com.personal.photocoach.ui.press
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class Tab(val label: String) { LIGHT("빛"), COLOR("색"), BANDS("색깔별"), MINE("내 필터") }

private val LightKnobs = listOf(Knob.EXPOSURE, Knob.CONTRAST, Knob.HIGHLIGHTS, Knob.SHADOWS, Knob.WHITES, Knob.BLACKS)
private val ColorKnobs = listOf(Knob.TEMP, Knob.TINT, Knob.VIBRANCE, Knob.SATURATION)

/**
 * 색 만들기 패널. 카메라 화면을 보면서 라이트룸처럼 색을 만지고, 내 필터로 남긴다.
 * 화면은 값만 돌려준다. 저장은 부르는 쪽([onGrade], [onMine])이 한다.
 */
@Composable
fun ColorLabPanel(
    grade: Grade,
    mine: List<Grade>,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    onGrade: (Grade) -> Unit,
    onMine: (List<Grade>) -> Unit,
    onClose: () -> Unit,
) {
    var tab by remember { mutableStateOf(if (mine.isNotEmpty() && grade.isIdentity) Tab.MINE else Tab.LIGHT) }
    var band by remember { mutableStateOf(Band.ORANGE) }
    var message by remember { mutableStateOf<String?>(null) }
    /** 방금 지운 필터와 있던 자리. 다른 알림이 뜨거나 칸을 옮기면 비운다 */
    var removed by remember { mutableStateOf<Pair<Int, Grade>?>(null) }
    fun say(text: String?) {
        message = text
        removed = null
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 파일을 읽는 사이에 지우거나 저장한 것까지 든 목록
    val list by rememberUpdatedState(mine)
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            say("파일을 읽고 있어요")
            val got = withContext(Dispatchers.IO) {
                runCatching {
                    val cr = context.contentResolver
                    // 색 표인지는 앞부분만 봐도 알아서 먼저 본다
                    cr.openInputStream(uri)?.use { CubeFile.read(it) }?.let { Grade(fileName(context, uri) ?: "가져온 색 표", cube = it) }
                        ?: cr.openInputStream(uri)?.use { XmpPreset.find(it) }?.let { XmpPreset.parse(it, "가져온 필터") }
                }.getOrNull()
            }
            if (got == null) {
                say("이 파일에서 색 값을 찾지 못했어요. 라이트룸 프리셋(DNG, XMP)이나 색 표(CUBE)인지 확인해 주세요.")
            } else {
                val named = got.named(freeName(got.name, list))
                onMine(list + named)
                onGrade(named)
                say(named.name + (if (named.cube != null) " 색 표를 가져왔어요. 로그 영상용 색 표는 사진에서 너무 진하게 보일 수 있어요."
                    else " 필터를 가져왔어요. 라이트룸과 조금 다르게 보일 수 있어요."))
            }
        }
    }

    Column(
        modifier.fillMaxWidth().heightIn(max = maxHeight).clip(SquircleShape(Radii.Card, Radii.SMOOTHING))
            .background(Ink.Card).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("색 만들기", Type.Label, Modifier.weight(1f), maxLines = 1)
            if (!grade.isIdentity) {
                LinkButton("원래대로") { onGrade(Grade.NONE) }
                LinkButton("저장") {
                    val named = grade.named(freeName("내 필터", mine))
                    onMine(mine + named)
                    onGrade(named)
                    say("\"" + named.name + "\" 필터로 저장했어요")
                    tab = Tab.MINE
                }
            }
            LinkButton("완료", onClick = onClose)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in Tab.entries) Chip(t.label, t == tab) { tab = t; say(null) }
        }
        message?.let { text ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(text, Type.Meta, Modifier.weight(1f))
                removed?.let { (at, g) ->
                    LinkButton("되돌리기") {
                        onMine(mine.putBack(at, g))
                        say("\"" + g.name + "\" 필터를 되돌렸어요")
                    }
                }
            }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
            when (tab) {
                Tab.LIGHT -> for (k in LightKnobs) KnobRow(k.label, k.low, k.high, grade[k]) { onGrade(grade.with(k, it)) }
                Tab.COLOR -> for (k in ColorKnobs) KnobRow(k.label, k.low, k.high, grade[k]) { onGrade(grade.with(k, it)) }
                Tab.BANDS -> {
                    Txt("바꿀 색깔을 고르면 그 색만 따로 바뀌어요. 하늘은 파랑, 나뭇잎은 초록과 노랑, 피부는 주황이에요.", Type.Meta)
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        for (b in Band.entries) BandDot(b, b == band) { band = b }
                    }
                    KnobRow(Part.HUE.label, neighbor(band, -1), neighbor(band, 1), grade[band, Part.HUE]) { onGrade(grade.with(band, Part.HUE, it)) }
                    KnobRow(Part.SAT.label, "회색으로", "진하게", grade[band, Part.SAT]) { onGrade(grade.with(band, Part.SAT, it)) }
                    KnobRow(Part.LUM.label, "어둡게", "밝게", grade[band, Part.LUM]) { onGrade(grade.with(band, Part.LUM, it)) }
                }
                Tab.MINE -> {
                    if (mine.isEmpty()) Txt("아직 없어요. 색을 만지고 저장하거나, 가지고 있는 라이트룸 프리셋(DNG, XMP)이나 색 표(CUBE) 파일을 가져오세요.", Type.Soft)
                    for (g in mine) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { Chip(g.name, g == grade) { onGrade(if (g == grade) Grade.NONE else g) } }
                            LinkButton("지우기", color = Ink.TextSoft) {
                                val at = mine.indexOf(g)
                                onMine(mine - g)
                                say("\"" + g.name + "\" 필터를 지웠어요")
                                removed = at to g
                            }
                        }
                    }
                    // 위 글자 줄에 맞게 버튼 안쪽 여백만큼 당긴다
                    Row(Modifier.offset(x = (-12).dp)) { LinkButton("필터 파일 가져오기") { open.launch(arrayOf("*/*")) } }
                }
            }
        }
    }
}

/** 고른 파일의 이름 (확장자 없이) */
private fun fileName(context: Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?.substringBeforeLast('.')?.trim()?.take(24)?.takeIf { it.isNotEmpty() }

private fun freeName(base: String, mine: List<Grade>): String {
    val names = mine.map { it.name }.toSet()
    if (base != "내 필터" && base !in names) return base
    var n = 1
    while ("$base $n" in names) n++
    return "$base $n"
}

private fun neighbor(b: Band, d: Int): String =
    Band.entries[(b.ordinal + d + Band.entries.size) % Band.entries.size].label + " 쪽"

@Composable
private fun KnobRow(label: String, low: String, high: String, value: Float, onValue: (Float) -> Unit) {
    // 막대 끝의 말이 다음 막대가 아니라 제 막대에 붙어 보이게 위를 더 띄운다
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        val n = (value * 100).roundToInt()
        Txt(label + " " + (if (n > 0) "+$n" else n.toString()), Type.Label)
        // 가운데(0) 근처에서는 0 에 붙게 해서 되돌리기 쉽게
        ValueSlider((value + 1f) / 2f, { f -> onValue((((f * 2f - 1f) * 50f).roundToInt() / 50f).let { if (it in -0.03f..0.03f) 0f else it }) },
            Modifier.semantics { contentDescription = label }, notch = 0.5f)
        Row(Modifier.fillMaxWidth()) {
            Txt(low, Type.Meta, Modifier.weight(1f))
            Txt(high, Type.Meta)
        }
    }
}

@Composable
private fun BandDot(b: Band, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.semantics { contentDescription = b.label; selected = on }.press(onClick).size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).border(2.dp, if (on) Ink.Text else Color.Transparent, CircleShape).padding(4.dp)
                .clip(CircleShape).background(Color.hsl(b.hue, 0.65f, 0.55f)),
        )
    }
}
