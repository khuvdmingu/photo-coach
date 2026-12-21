package com.personal.photocoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.data.Feedback
import com.personal.photocoach.data.LabelStyle
import com.personal.photocoach.data.LayoutStyle
import com.personal.photocoach.data.Prefs
import com.personal.photocoach.data.SoundLevel

/**
 * 설정. 화면 모양, 찍을 때 알림, 안내선, 저장 형식, 음성 명령 도움말, 기기 점검.
 * 바꾼 값은 카메라로 돌아가면 바로 쓴다.
 */
@Composable
fun SettingsScreen(
    prefs: Prefs,
    onBack: () -> Unit,
    onDeviceCheck: () -> Unit,
    onGlossary: () -> Unit,
    onReplayOnboarding: () -> Unit,
) {
    var layout by remember { mutableStateOf(prefs.layout) }
    var feedback by remember { mutableStateOf(prefs.feedback) }
    var grid by remember { mutableStateOf(prefs.grid) }
    var level by remember { mutableStateOf(prefs.level) }
    var histogram by remember { mutableStateOf(prefs.histogram) }
    var coach by remember { mutableStateOf(prefs.coach) }
    var ultraHdr by remember { mutableStateOf(prefs.ultraHdr) }
    var raw by remember { mutableStateOf(prefs.raw) }
    var keepOriginal by remember { mutableStateOf(prefs.keepOriginal) }
    var stamp by remember { mutableStateOf(prefs.stamp) }
    var soundLevel by remember { mutableStateOf(prefs.soundLevel) }
    var labelStyle by remember { mutableStateOf(prefs.labelStyle) }
    // 소리 크기를 고르면 그 크기로 한 번 들려준다
    val context = LocalContext.current
    val sample = remember { ShutterFeedback(context) }
    DisposableEffect(Unit) { onDispose { sample.release() } }

    Column(Modifier.fillMaxSize().background(Ink.Bg).safeDrawingPadding()) {
        BackRow("카메라로", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Txt("설정", Type.Display)
            VGap(24.dp)

            Section("화면 모양") {
                for (s in LayoutStyle.entries) {
                    val icon = when (s) {
                        LayoutStyle.OPEN -> Ic.Fullscreen
                        LayoutStyle.MIXED -> Ic.Layers
                        LayoutStyle.FRAMED -> Ic.FitScreen
                    }
                    ChoiceRow(icon, s.label, s.desc, s == layout) {
                        layout = s
                        prefs.layout = s
                    }
                }
            }

            Section("단추 글자") {
                for (s in LabelStyle.entries) {
                    val icon = when (s) {
                        LabelStyle.ICON -> Ic.Apps
                        LabelStyle.BOTH -> Ic.Label
                        LabelStyle.FEW -> Ic.ShortText
                    }
                    ChoiceRow(icon, s.label, s.desc, s == labelStyle) {
                        labelStyle = s
                        prefs.labelStyle = s
                    }
                }
            }

            Section("찍을 때 알림") {
                for (f in Feedback.entries) {
                    val icon = when (f) {
                        Feedback.HAPTIC -> Ic.Vibration
                        Feedback.SOUND -> Ic.VolumeUp
                        Feedback.NONE -> Ic.VolumeOff
                    }
                    val desc = when (f) {
                        Feedback.HAPTIC -> "찍을 때 손에 톡 하고 울려요. 구도가 맞았을 때도 가볍게 한 번 울려요."
                        Feedback.SOUND -> "찰칵 소리를 내요. 크기는 아래에서 골라요. 폰이 무음이나 진동 모드면 안 나요."
                        Feedback.NONE -> "소리도 진동도 없이 찍어요. 조용한 곳에서 써요."
                    }
                    ChoiceRow(icon, f.label, desc, f == feedback) {
                        feedback = f
                        prefs.feedback = f
                    }
                }
                if (feedback == Feedback.SOUND) {
                    VGap(4.dp)
                    Row(
                        Modifier.padding(start = 34.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Txt("소리 크기", Type.Meta)
                        HGap(4.dp)
                        for (lv in SoundLevel.entries) {
                            Chip(lv.label, lv == soundLevel) {
                                soundLevel = lv
                                prefs.soundLevel = lv
                                sample.shot(Feedback.SOUND, lv)
                            }
                        }
                    }
                }
            }

            Section("안내선과 안내") {
                ToggleRow(Ic.GridOn, "격자", "화면을 가로세로 셋으로 나누는 선이에요.", grid) {
                    grid = it
                    prefs.grid = it
                }
                ToggleRow(Ic.Straighten, "수평선", "폰이 기울면 선이 노랗게, 맞으면 초록이 돼요.", level) {
                    level = it
                    prefs.level = it
                }
                ToggleRow(Ic.BrightnessMedium, "밝기 그래프", "어두운 곳과 밝은 곳이 얼마나 있는지 그래프로 보여 줘요. 누르면 보는 법이 나와요.", histogram) {
                    histogram = it
                    prefs.histogram = it
                }
                ToggleRow(Ic.Lightbulb, "코치 안내", "고쳐 볼 것을 카드로 하나씩 알려 줘요. 끄면 카메라만 남아요.", coach) {
                    coach = it
                    prefs.coach = it
                }
            }

            Section("저장") {
                ToggleRow(
                    Ic.HdrOn, "Ultra HDR",
                    "밝은 곳이 더 밝게 빛나는 사진으로 저장해요. 색감을 입힌 사진은 이 정보가 빠져요.",
                    ultraHdr,
                ) {
                    ultraHdr = it
                    prefs.ultraHdr = it
                }
                ToggleRow(
                    Ic.RawOn, "RAW도 저장",
                    "편집 앱에서 고칠 수 있는 DNG 파일도 같이 남겨요. 삼성 처리 모드에서는 안 될 수 있어요. 색감은 입히지 않아요.",
                    raw,
                ) {
                    raw = it
                    prefs.raw = it
                }
                ToggleRow(Ic.Timer, "날짜와 시각 넣기", "사진 오른쪽 아래에 찍은 때를 적어요. Ultra HDR 정보는 빠져요. 글자 없는 사진도 필요하면 아래 원본 저장을 켜 두세요.", stamp) {
                    stamp = it
                    prefs.stamp = it
                }
                ToggleRow(Ic.PhotoLibrary, "고친 사진과 원본을 둘 다 저장", "색감이나 날짜를 넣은 사진과 원래 사진을 같이 남겨요.", keepOriginal) {
                    keepOriginal = it
                    prefs.keepOriginal = it
                }
            }

            Section("말로 바꾸기") {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Ic.Mic, tint = Ink.Primary, size = 22.dp)
                    HGap(12.dp)
                    Column(Modifier.weight(1f)) {
                        Txt("카메라 오른쪽 아래 마이크를 누르고 말해요.", Type.Body)
                        VGap(8.dp)
                        for (ex in VoiceExamples) {
                            Txt(ex, Type.Soft)
                            VGap(4.dp)
                        }
                        VGap(4.dp)
                        Txt("기기에서 먼저 인식해요. 폰의 기본 음성 인식기를 쓰면 인터넷에 연결될 수 있어요.", Type.Meta)
                    }
                }
            }

            Section("더 보기") {
                LinkRow(Ic.FactCheck, "기기 점검", "이 폰에서 야간, 인물, HDR 처리와 RAW, 켈빈을 쓸 수 있는지 봐요.", onDeviceCheck)
                LinkRow(Ic.MenuBook, "용어 모음", "지금까지 본 용어를 모아 봐요.", onGlossary)
                LinkRow(Ic.Replay, "처음 안내 다시 보기", "예시 사진으로 수평을 맞춰 보고 시작 장면을 골라요.", onReplayOnboarding)
            }
            VGap(32.dp)
        }
    }
}

val VoiceExamples = listOf(
    "\"1970년대\", \"1880년 세피아\", \"옛날 일회용 카메라\"",
    "\"웨스 앤더슨\", \"왕가위 색감\", \"기생충\"",
    "\"따뜻하게\", \"더 밝게\", \"원래대로\"",
    "\"야간 모드\", \"인물 모드\", \"두 배\", \"광각\"",
    "\"정사각형\", \"3초 뒤 찍어\", \"플래시 켜\"",
)

@Composable
fun BackRow(label: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.press(onBack).clip(CircleShape).padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.ArrowBack, tint = Ink.OnSecondary, size = 20.dp)
            HGap(4.dp)
            Txt(label, Type.Label, color = Ink.OnSecondary)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Txt(title, Type.Section)
    VGap(8.dp)
    Column(content = content)
    VGap(24.dp)
}

@Composable
private fun ChoiceRow(icon: ImageVector, label: String, desc: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().press(onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, tint = if (selected) Ink.Primary else Ink.TextSoft, size = 22.dp)
        HGap(12.dp)
        Column(Modifier.weight(1f)) {
            Txt(label, Type.Title, color = if (selected) Ink.Text else Ink.TextSoft)
            Txt(desc, Type.Meta)
        }
        HGap(12.dp)
        Box(
            Modifier.size(24.dp).clip(CircleShape)
                .background(if (selected) Ink.Primary else Color.Transparent)
                .border(2.dp, if (selected) Ink.Primary else Ink.Line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Ic.Check, tint = Ink.OnPrimary, size = 16.dp)
        }
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, label: String, desc: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(
        value = on, role = Role.Switch, indication = null,
        interactionSource = remember { MutableInteractionSource() }, onValueChange = onChange,
    ).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, tint = if (on) Ink.Primary else Ink.TextSoft, size = 22.dp)
        HGap(12.dp)
        Column(Modifier.weight(1f)) {
            Txt(label, Type.Title)
            Txt(desc, Type.Meta)
        }
        HGap(12.dp)
        Switch(on)
    }
}

@Composable
private fun Switch(on: Boolean) {
    Box(
        Modifier.size(width = 44.dp, height = 26.dp).clip(CircleShape).background(if (on) Ink.Primary else Ink.Muted).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(if (on) Ink.OnPrimary else Ink.TextSoft))
    }
}

@Composable
private fun LinkRow(icon: ImageVector, label: String, desc: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().press(onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, tint = Ink.TextSoft, size = 22.dp)
        HGap(12.dp)
        Column(Modifier.weight(1f)) {
            Txt(label, Type.Title)
            Txt(desc, Type.Meta)
        }
        Icon(Ic.ChevronRight, tint = Ink.TextFaint, size = 20.dp)
    }
}
