package com.personal.photocoach.ui

import androidx.compose.foundation.ScrollState
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.coach.PlaceBook
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Feedback
import com.personal.photocoach.data.HapticLevel
import com.personal.photocoach.data.LabelStyle
import com.personal.photocoach.data.LayoutStyle
import com.personal.photocoach.data.Prefs
import com.personal.photocoach.data.SoundLevel
import com.personal.photocoach.data.UiLevel
import com.personal.photocoach.sensors.Whereabouts
import com.personal.photocoach.voice.VoiceExamples
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    /** 내려 둔 자리 */
    scroll: ScrollState = rememberScrollState(),
) {
    var uiLevel by remember { mutableStateOf(prefs.uiLevel) }
    var layout by remember { mutableStateOf(prefs.layout) }
    var feedback by remember { mutableStateOf(prefs.feedback) }
    var grid by remember { mutableStateOf(prefs.grid) }
    var level by remember { mutableStateOf(prefs.level) }
    var histogram by remember { mutableStateOf(prefs.histogram) }
    var coach by remember { mutableStateOf(prefs.coach) }
    var placeNudge by remember { mutableStateOf(prefs.placeNudge) }
    var weather by remember { mutableStateOf(prefs.weather) }
    var ultraHdr by remember { mutableStateOf(prefs.ultraHdr) }
    var raw by remember { mutableStateOf(prefs.raw) }
    var keepOriginal by remember { mutableStateOf(prefs.keepOriginal) }
    var liveThumbs by remember { mutableStateOf(prefs.liveThumbs) }
    var stamp by remember { mutableStateOf(prefs.stamp) }
    var volumeKeys by remember { mutableStateOf(prefs.volumeKeys) }
    var timerThree by remember { mutableStateOf(prefs.timerThree) }
    var soundLevel by remember { mutableStateOf(prefs.soundLevel) }
    var hapticLevel by remember { mutableStateOf(prefs.hapticLevel) }
    var labelStyle by remember { mutableStateOf(prefs.labelStyle) }
    // 알림이나 세기를 고르면 그대로 한 번 들려주고 울려 준다
    val context = LocalContext.current
    val sample = remember { ShutterFeedback(context) }
    DisposableEffect(Unit) { onDispose { sample.release() } }

    Column(Modifier.fillMaxSize().background(Ink.Bg).safeDrawingPadding()) {
        BackRow("카메라로", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 24.dp)) {
            Txt("설정", Type.Display)
            VGap(24.dp)

            Section("안내") {
                ToggleRow(Ic.Lightbulb, "코치 안내", "고쳐 볼 것을 카드로 하나씩 알려 줘요. 끄면 카메라만 남아요.", coach) {
                    coach = it
                    prefs.coach = it
                }
                ToggleRow(Ic.GridOn, "격자", "화면을 가로세로 셋으로 나누는 선이에요.", grid) {
                    grid = it
                    prefs.grid = it
                }
                ToggleRow(Ic.Straighten, "수평선", "폰이 기울면 선이 끊어져 보이고, 맞으면 하나로 이어져요.", level) {
                    level = it
                    prefs.level = it
                }
                ToggleRow(Ic.BrightnessMedium, "밝기 그래프", "어두운 곳과 밝은 곳이 얼마나 있는지 그래프로 보여 줘요. 누르면 보는 법이 나와요. 중간과 심화 화면에서만 보여요.", histogram) {
                    histogram = it
                    prefs.histogram = it
                }

                ToggleRow(Ic.Cloud, "하늘과 기압으로 날씨 보기", "화면 위쪽 하늘 색으로 맑음, 흐림, 뿌연 날을 알아보고, 폰의 기압계로 날씨가 나빠지는 흐름을 봐요. 인터넷을 쓰지 않고, 기압 값과 시각만 이 폰에 12시간 남겨요.", weather) {
                    weather = it
                    prefs.weather = it
                }
                PlaceRows(placeNudge) {
                    placeNudge = it
                    prefs.placeNudge = it
                }
            }

            Section("화면") {
                Sub("화면 단계")
                for (s in UiLevel.entries) {
                    val icon = when (s) {
                        UiLevel.SIMPLE -> Ic.Counter1
                        UiLevel.MIDDLE -> Ic.Counter2
                        UiLevel.ADVANCED -> Ic.Counter3
                    }
                    ChoiceRow(icon, s.label, s.desc, s == uiLevel) {
                        uiLevel = s
                        prefs.uiLevel = s
                        // 카메라 화면에서 바꿀 때와 같게, 버튼이 사라지는 기능은 끈다
                        if (s == UiLevel.SIMPLE) prefs.timer = 0
                        if (s == UiLevel.SIMPLE || s == UiLevel.MIDDLE && prefs.mode == CaptureMode.PRO.id) prefs.mode = CaptureMode.PHOTO.id
                    }
                }
                VGap(16.dp)
                Sub("화면 모양")
                for (s in LayoutStyle.entries) {
                    val icon = when (s) {
                        LayoutStyle.OPEN -> Ic.Fullscreen
                        LayoutStyle.FRAMED -> Ic.FitScreen
                        LayoutStyle.CAMERA -> Ic.PhotoCamera
                        LayoutStyle.PLAIN -> Ic.Opacity
                    }
                    ChoiceRow(icon, s.label, s.desc, s == layout) {
                        layout = s
                        prefs.layout = s
                        Ink.plain = s == LayoutStyle.PLAIN
                    }
                }
                VGap(16.dp)
                Sub("버튼 이름 표시")
                for (s in LabelStyle.entries) {
                    val icon = when (s) {
                        LabelStyle.AUTO -> Ic.AutoAwesome
                        LabelStyle.ICON -> Ic.Apps
                        LabelStyle.BOTH -> Ic.Label
                        LabelStyle.FEW -> Ic.ShortText
                    }
                    ChoiceRow(icon, s.label, s.desc, s == labelStyle) {
                        labelStyle = s
                        prefs.labelStyle = s
                    }
                }
                VGap(8.dp)
                ToggleRow(Ic.Palette, "색감 목록을 내 화면으로 보기", "우표 그림 대신 지금 카메라에 보이는 장면에 색감을 입혀 보여 줘요.", liveThumbs) {
                    liveThumbs = it
                    prefs.liveThumbs = it
                }
            }

            Section("찍기와 저장") {
                Sub("찍을 때 알림")
                for (f in Feedback.entries) {
                    val icon = when (f) {
                        Feedback.HAPTIC -> Ic.Vibration
                        Feedback.SOUND, Feedback.BOTH -> Ic.VolumeUp
                        Feedback.NONE -> Ic.VolumeOff
                    }
                    val desc = when (f) {
                        Feedback.HAPTIC -> "누르면 톡, 찍히면 찰칵 하고 두 박자로 울려요. 코치 안내에서 고칠 점이 사라지면 가볍게 한 번 울려요."
                        Feedback.SOUND -> "찰칵 소리를 내요. 크기는 아래에서 골라요. 폰이 무음이나 진동 모드면 안 나요."
                        Feedback.BOTH -> "찰칵 소리와 진동이 같이 나요. 진짜 카메라를 누르는 느낌이에요. 폰이 무음이나 진동 모드면 진동만 나요."
                        Feedback.NONE -> "소리도 진동도 없이 찍어요. 조용한 곳에서 써요."
                    }
                    ChoiceRow(icon, f.label, desc, f == feedback) {
                        feedback = f
                        prefs.feedback = f
                        sample.shot(prefs.feel)
                    }
                }
                if (feedback.haptic) {
                    VGap(4.dp)
                    Row(
                        Modifier.padding(start = 36.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Txt("진동 세기", Type.Meta)
                        HGap(4.dp)
                        for (lv in HapticLevel.entries) {
                            Chip(lv.label, lv == hapticLevel) {
                                hapticLevel = lv
                                prefs.hapticLevel = lv
                                sample.shot(prefs.feel)
                            }
                        }
                    }
                }
                if (feedback.sound) {
                    VGap(4.dp)
                    Row(
                        Modifier.padding(start = 36.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Txt("소리 크기", Type.Meta)
                        HGap(4.dp)
                        for (lv in SoundLevel.entries) {
                            Chip(lv.label, lv == soundLevel) {
                                soundLevel = lv
                                prefs.soundLevel = lv
                                sample.shot(prefs.feel)
                            }
                        }
                    }
                }
                ToggleRow(
                    Ic.PhotoCamera, "볼륨 버튼으로 찍기",
                    "볼륨 버튼이나 블루투스 리모컨을 누르면 찍어요. 폰을 세워 두거나 한 손으로 들 때 편해요. 끄면 볼륨 버튼은 소리 크기를 바꿔요.",
                    volumeKeys,
                ) {
                    volumeKeys = it
                    prefs.volumeKeys = it
                }
                ToggleRow(Ic.Timer, "타이머로 세 장 찍기", "타이머가 끝나면 1초쯤 사이를 두고 세 장을 찍어요. 여럿이 찍을 때 눈 감은 사람이 없는 사진을 고르기 좋아요. 야간처럼 오래 찍는 사진은 한 장만 찍어요.", timerThree) {
                    timerThree = it
                    prefs.timerThree = it
                }
                VGap(16.dp)
                Sub("저장")
                ToggleRow(
                    Ic.HdrOn, "Ultra HDR",
                    "밝은 곳이 더 밝게 빛나는 사진으로 저장해요. 색감을 입혀도 남아요. HDR을 보여 주는 화면에서만 달라 보여요.",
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
                ToggleRow(Ic.Event, "날짜와 시각 넣기", "사진 오른쪽 아래에 찍은 때를 적어요. 글자 없는 사진도 필요하면 아래 원본 저장을 켜 두세요.", stamp) {
                    stamp = it
                    prefs.stamp = it
                }
                ToggleRow(Ic.PhotoLibrary, "고친 사진과 원본을 둘 다 저장", "색감이나 날짜를 넣은 사진과 원래 사진을 같이 남겨요. 꺼도 Ultra HDR 사진에 색감을 입히면 원본이 남아요.", keepOriginal) {
                    keepOriginal = it
                    prefs.keepOriginal = it
                }
            }

            Section("말로 바꾸기") {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Ic.Mic, tint = Ink.Primary, size = 24.dp)
                    HGap(12.dp)
                    Column(Modifier.weight(1f)) {
                        Txt("카메라 오른쪽 아래 마이크를 누르고 말해요.", Type.Body)
                        VGap(8.dp)
                        for (ex in VoiceExamples) {
                            Txt(ex, Type.Soft)
                            VGap(4.dp)
                        }
                        VGap(4.dp)
                        Txt("폰 안에서 먼저 알아들어요. 폰의 기본 음성 인식기를 쓰면 인터넷에 연결될 수 있어요.", Type.Meta)
                    }
                }
            }

            Section("더 보기") {
                LinkRow(Ic.MenuBook, "용어 모음", "사진 용어를 쉽게 풀어 주고, 사진으로 연습도 해 봐요.", onGlossary)
                LinkRow(Ic.FactCheck, "기기 점검", "이 폰에서 야간, 인물, HDR 처리와 RAW, 켈빈을 쓸 수 있는지 봐요.", onDeviceCheck)
                LinkRow(Ic.Replay, "처음 안내 다시 보기", "예시 사진으로 수평을 맞춰 보고 시작 장면을 골라요.", onReplayOnboarding)
            }
            VGap(32.dp)
        }
    }
}

/** 장소 제안 켜기, 지금 어디로 보이는지 확인하기 */
@Composable
private fun PlaceRows(on: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var denied by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<String?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        denied = !it
        onChange(it)
    }
    // 앱 설정에서 권한을 거둔 뒤에는 켜진 것처럼 보이지 않게 한다
    val live = on && Whereabouts.allowed(context)
    ToggleRow(
        Ic.Luggage, "여행지 색감과 노을 알림",
        "한국과 일본에서 그곳에 어울리는 색감을 하루 한 번, 해 지기 전에 한 번 권해요. 대략적인 위치만 쓰고 이 앱은 저장하거나 보내지 않아요.",
        live,
    ) {
        when {
            !it -> onChange(false)
            Whereabouts.allowed(context) -> onChange(true)
            else -> ask.launch(Whereabouts.PERMISSION)
        }
    }
    if (denied && !live) LinkRow(Ic.LocationOff, "위치를 허용해 주세요", "앱 설정의 권한에서 위치를 켜면 쓸 수 있어요.") {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    if (live) {
        LinkRow(Ic.LocationOn, "지금 어디로 보이는지 확인", found ?: "누르면 지금 도시와 해 지는 시각을 보여 줘요.") {
            found = "찾고 있어요"
            scope.launch {
                val at = Whereabouts.once(context)
                found = when {
                    at == null && !Whereabouts.enabled(context) -> "폰의 위치 기능이 꺼져 있어요."
                    at == null -> "위치를 받지 못했어요. 잠시 뒤 다시 눌러 주세요."
                    else -> withContext(Dispatchers.Default) {
                        val p = Content.placeBook(context).find(at.latitude, at.longitude)
                        val set = PlaceBook.sunTimes(at.latitude, at.longitude, System.currentTimeMillis())?.set
                        if (p == null) "한국과 일본 밖이라 제안하지 않아요."
                        else p.label + (if (p.city.isBlank()) "" else ", " + p.country) + (set?.let { s ->
                            java.time.Instant.ofEpochMilli(s).atZone(java.time.ZoneId.systemDefault()).let { " / 해 지는 때 %d:%02d".format(it.hour, it.minute) }
                        } ?: "")
                    }
                }
            }
        }
        Txt("도시 자료: GeoNames(geonames.org), CC BY 4.0. 한국과 일본만 골라 줄였어요.", Type.Meta)
    }
}

@Composable
fun BackRow(label: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { BackButton(label, onBack) }
}

/** 묶음 안의 작은 제목 */
@Composable
private fun Sub(title: String) {
    Txt(title, Type.Section)
    VGap(4.dp)
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Txt(title, Type.Display.copy(fontSize = 20.sp, lineHeight = 28.sp))
    VGap(8.dp)
    // 켜면 딸린 줄이 펼쳐진다. 아래 줄이 툭 밀리지 않게
    Column(Modifier.animateContentSize(spring(stiffness = 700f)), content = content)
    VGap(32.dp)
}

@Composable
private fun ChoiceRow(icon: ImageVector, label: String, desc: String, selected: Boolean, onClick: () -> Unit) {
    val dot by animateColorAsState(if (selected) Ink.Primary else Color.Transparent, tween(140), label = "dot")
    // 화면 읽기에 무엇을 골랐는지 알린다
    Row(Modifier.fillMaxWidth().semantics { this.selected = selected }.press(onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, tint = if (selected) Ink.Primary else Ink.TextSoft, size = 24.dp)
        HGap(12.dp)
        Column(Modifier.weight(1f)) {
            Txt(label, Type.Title, color = if (selected) Ink.Text else Ink.TextSoft)
            Txt(desc, Type.Meta)
        }
        HGap(12.dp)
        Box(
            Modifier.size(24.dp).clip(CircleShape)
                .background(dot)
                .border(2.dp, if (selected) Ink.Primary else Ink.Line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Tick(selected, Ink.OnPrimary, 16.dp)
        }
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, label: String, desc: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val tap = LocalTap.current
    val touch = remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    Row(Modifier.fillMaxWidth().toggleable(
        value = on, role = Role.Switch, indication = null,
        interactionSource = touch, onValueChange = { tap(); onChange(it) },
    ).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, tint = if (on) Ink.Primary else Ink.TextSoft, size = 24.dp)
        HGap(12.dp)
        Column(Modifier.weight(1f)) {
            Txt(label, Type.Title)
            Txt(desc, Type.Meta)
        }
        HGap(12.dp)
        Switch(on, held)
    }
}

/** 켜고 끄는 스위치. 누르고 있으면 손잡이가 갈 쪽으로 늘어난다. 색만이 아니라 손잡이의 자리로도 켜졌는지 알 수 있고, 미끄러지며 바뀐다 */
@Composable
private fun Switch(on: Boolean, held: Boolean) {
    val wide by animateDpAsState(if (held) 32.dp else 28.dp, spring(dampingRatio = 0.8f, stiffness = 900f), label = "switch hold")
    val at by animateDpAsState(if (!on) 0.dp else if (held) 16.dp else 20.dp, spring(dampingRatio = 0.75f, stiffness = 700f), label = "switch")
    val track by animateColorAsState(if (on) Ink.Primary else Ink.Line, label = "switch track")
    val knob by animateColorAsState(if (on) Ink.OnPrimary else Ink.Text, label = "switch knob")
    Box(
        Modifier.size(width = 52.dp, height = 32.dp).clip(CircleShape).background(track).padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset { IntOffset(at.roundToPx(), 0) }.size(wide, 28.dp).clip(CircleShape).background(knob))
    }
}

@Composable
private fun LinkRow(icon: ImageVector, label: String, desc: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().press(onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, tint = Ink.TextSoft, size = 24.dp)
        HGap(12.dp)
        Column(Modifier.weight(1f)) {
            Txt(label, Type.Title)
            Txt(desc, Type.Meta)
        }
        Icon(Ic.ChevronRight, tint = Ink.TextFaint, size = 20.dp)
    }
}
