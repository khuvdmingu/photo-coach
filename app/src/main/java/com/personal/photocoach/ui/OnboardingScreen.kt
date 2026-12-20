package com.personal.photocoach.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.personal.photocoach.data.Scene

/**
 * 처음 안내 세 화면. 모두 건너뛸 수 있다.
 * 1. 이 앱이 하는 일 + 카메라 권한
 * 2. 주로 뭘 찍어요? (카메라를 열 때 처음 장면)
 * 3. 첫 한 장 따라 찍기 (카메라 화면에서 말풍선 안내가 이어진다)
 */
@Composable
fun OnboardingScreen(initialScene: Scene, onDone: (Scene) -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    var scene by remember { mutableStateOf(initialScene) }
    var denied by remember { mutableStateOf(false) }

    val hasCamera = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            denied = false
            page = 1
        } else {
            denied = true
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        // 위: 쪽 점 + 건너뛰기
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Dots(page)
            Spacer(Modifier.weight(1f))
            LinkButton("건너뛰기", color = Ink.TextSoft) {
                if (hasCamera()) onDone(scene) else ask.launch(Manifest.permission.CAMERA)
            }
        }
        VGap(32.dp)

        // 2, 3쪽에서 뒤로 가면 앞쪽으로 (앱이 닫히지 않게)
        BackHandler(enabled = page > 0) { page -= 1 }

        AnimatedContent(targetState = page, modifier = Modifier.weight(1f), label = "onboarding") { p ->
            // 글자를 키우거나 화면이 낮으면 넘친다 (장면 여섯 개): 쪽마다 스크롤
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                when (p) {
                    0 -> {
                        Txt("사진 용어를 몰라도 괜찮아요", Type.Display)
                        VGap(16.dp)
                        Txt(
                            "카메라를 대면 지금 고쳐 볼 것을 하나씩 알려 줘요. 밝기, 수평, 배율처럼 단추 하나로 바로 고칠 수 있어요.",
                            Type.Body, color = Ink.TextSoft,
                        )
                        VGap(24.dp)
                        Feature("하나씩", "한 번에 하나만 알려 줘요. 다 맞으면 초록으로 바뀌어요.")
                        Feature("눌러서 고치기", "안내 옆 단추를 누르면 설정이 바로 바뀌어요.")
                        Feature("(i)", "모르는 용어는 (i)를 누르면 쉬운 말로 풀어 줘요.")
                        if (denied) {
                            VGap(16.dp)
                            Txt("카메라를 허용해야 쓸 수 있어요. 설정 앱에서도 켤 수 있어요.", Type.Soft, color = Ink.Warn)
                        }
                    }
                    1 -> {
                        Txt("주로 뭘 찍어요?", Type.Display)
                        VGap(8.dp)
                        Txt("고른 장면의 안내부터 보여 줘요. 카메라 위쪽에서 언제든 바꿀 수 있어요.", Type.Body, color = Ink.TextSoft)
                        VGap(24.dp)
                        for (s in Scene.entries) {
                            SceneOption(s, s == scene) { scene = s }
                            VGap(12.dp)
                        }
                    }
                    else -> {
                        Txt("첫 한 장 따라 찍기", Type.Display)
                        VGap(16.dp)
                        Txt(
                            "카메라가 열리면 아래쪽에 안내가 하나 떠요. 그대로 따라 해 보세요. 맞추면 모서리가 초록으로 바뀌어요. 그때 찍으면 돼요.",
                            Type.Body, color = Ink.TextSoft,
                        )
                        VGap(24.dp)
                        Feature("위쪽 칩", "장면을 바꿔요: 풍경, 인물, 전신, 음식, 여행, 오브제")
                        Feature("ISO, 셔터 숫자", "카메라가 지금 쓰는 값이에요. 눌러 보면 뜻이 나와요.")
                        Feature("용어 모음", "본 용어는 모아 둬요. 오른쪽 위 책 단추예요.")
                    }
                }
            }
        }

        // 아래: 큰 단추 하나 (오른손 엄지 자리)
        val label = when (page) {
            0 -> "카메라 허용하기"
            1 -> "다음"
            else -> "카메라 열기"
        }
        PillButton(label, Modifier.fillMaxWidth(), tone = Tone.PRIMARY) {
            when (page) {
                0 -> if (hasCamera()) page = 1 else ask.launch(Manifest.permission.CAMERA)
                1 -> page = 2
                else -> onDone(scene)
            }
        }
    }
}

@Composable
private fun Dots(page: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0..2) {
            Box(
                Modifier
                    .height(8.dp)
                    .width(if (i == page) 24.dp else 8.dp)
                    .clip(CircleShape)
                    .background(if (i == page) Ink.Primary else Ink.Muted),
            )
        }
    }
}

@Composable
private fun Feature(title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Box(Modifier.padding(top = 8.dp).size(8.dp).clip(CircleShape).background(Ink.Good))
        HGap(12.dp)
        Column {
            Txt(title, Type.Label)
            VGap(4.dp)
            Txt(body, Type.Soft)
        }
    }
}

@Composable
private fun SceneOption(scene: Scene, selected: Boolean, onClick: () -> Unit) {
    val desc = when (scene) {
        Scene.LANDSCAPE -> "수평, 하늘 밝기, 1/3 구도"
        Scene.PEOPLE -> "얼굴 밝기, 배율, 배경 흐림"
        Scene.FULLBODY -> "다리 길어 보이는 각도, 발끝, 자르는 자리"
        Scene.FOOD -> "바로 위 각도, 그림자, 빛"
        Scene.TRAVEL -> "사람과 장소를 같이 담기"
        Scene.OBJECT -> "배경 정리, 옆에서 드는 빛, 2배로 모양 그대로"
    }
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    Row(
        Modifier
            .fillMaxWidth()
            .press(onClick)
            .clip(shape)
            .background(if (selected) Ink.Secondary else Ink.Card)
            .border(1.5.dp, if (selected) Ink.Primary else Color.Transparent, shape)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(scene.label, Type.Title)
            VGap(4.dp)
            Txt(desc, Type.Soft)
        }
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) Ink.Primary else Ink.Line, CircleShape)
                .padding(4.dp)
                .clip(CircleShape)
                .background(if (selected) Ink.Primary else Color.Transparent),
        )
    }
}
