package com.personal.photocoach.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.personal.photocoach.R
import com.personal.photocoach.coach.Signals
import com.personal.photocoach.data.Scene
import kotlin.math.abs
import kotlin.math.roundToInt

/** 권한 없이 예시를 먼저 만져 보고 실제로 카메라를 열 때만 허용을 요청한다. */
@Composable
fun OnboardingScreen(initialScene: Scene, onDone: (Scene) -> Unit) {
    val context = LocalContext.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var scene by rememberSaveable { mutableStateOf(initialScene) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // 거절하면 카메라 화면에서 다시 요청하거나 앱 설정을 열 수 있다.
        onDone(scene)
    }
    val openCamera = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            onDone(scene)
        } else ask.launch(Manifest.permission.CAMERA)
    }
    BackHandler(page > 0) { page-- }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (page == 0) {
                Icon(Ic.PhotoCamera, tint = Ink.Primary)
                HGap(8.dp)
                Txt("사진 코치", Type.Label)
            } else LinkButton("이전") { page-- }
            Spacer(Modifier.weight(1f))
            if (page == 0) LinkButton("건너뛰기", color = Ink.TextSoft, onClick = openCamera)
            else Txt("2 / 2", Type.Label, color = Ink.TextSoft)
        }
        VGap(16.dp)
        AnimatedContent(
            targetState = page, modifier = Modifier.weight(1f), label = "onboarding",
            transitionSpec = {
                // 다음은 오른쪽에서, 이전은 왼쪽에서
                val way = if (targetState > initialState) 1 else -1
                (fadeIn(tween(220, delayMillis = 60)) + slideInHorizontally(tween(300, easing = LinearOutSlowInEasing)) { way * it / 5 })
                    .togetherWith(fadeOut(tween(120)) + slideOutHorizontally(tween(200)) { -way * it / 8 })
            },
        ) { p ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (p == 0) {
                    Txt("수평부터 맞춰 볼까요?", Type.Display)
                    VGap(8.dp)
                    Txt("아래 막대를 움직여서 기울어진 바다를 똑바로 맞춰 보세요.", Type.Body, color = Ink.TextSoft)
                    VGap(24.dp)
                    HorizonLesson()
                    VGap(24.dp)
                    Txt("실제로 찍을 때는 폰을 살짝 돌려요. 밝기나 배율은 안내에 있는 버튼으로 바꿀 수 있어요.", Type.Soft)
                } else {
                    Txt("무엇을 자주 찍으세요?", Type.Display)
                    VGap(8.dp)
                    Txt("선택한 장면에 맞춰 한 번에 하나씩 알려 드려요. 카메라 화면에서 언제든 바꿀 수 있어요.", Type.Soft)
                    VGap(20.dp)
                    for (s in Scene.entries) {
                        SceneOption(s, s == scene) { scene = s }
                        VGap(8.dp)
                    }
                }
                VGap(12.dp)
            }
        }
        VGap(12.dp)
        PillButton(if (page == 0) "다음" else "카메라 열기", Modifier.fillMaxWidth(), tone = Tone.PRIMARY) {
            if (page == 0) page++ else openCamera()
        }
    }
}

/** 실제 촬영 화면과 같은 선과 같은 1도 기준을 쓴다. 연습은 기기 설정에 영향을 주지 않는다. */
@Composable
fun HorizonLesson(onDone: () -> Unit = {}) {
    var angle by rememberSaveable { mutableFloatStateOf(6f) }
    val ok = abs(angle) < Signals.LEVEL_OK_DEG
    LaunchedEffect(ok) { if (ok) onDone() }
    // 막대는 바로 따라오고, 버튼으로 맞추면 바다가 돌아가는 것이 보인다
    val shown by animateFloatAsState(angle, spring(dampingRatio = 0.9f, stiffness = 260f), label = "horizon")
    val shape = remember { SquircleShape(Radii.Card, Radii.SMOOTHING) }
    Box(Modifier.fillMaxWidth().aspectRatio(1.78f).clip(shape)) {
        Image(
            painterResource(R.drawable.horizon_lesson), contentDescription = "바다 위의 주황색 돛단배",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                rotationZ = shown
                scaleX = 1.26f
                scaleY = 1.26f
                translationY = -size.height * 0.045f
            },
        )
        Guides(Scene.LANDSCAPE, { shown }, { 90f }, 0, ok, true, true, null, null)
    }
    VGap(12.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        val tint = if (ok) Ink.Good else Ink.Warn
        Icon(if (ok) Ic.Check else Ic.Straighten, tint = tint)
        HGap(8.dp)
        Txt(if (ok) "수평이 맞았어요" else "기울기 " + abs(angle).roundToInt() + "°",
            Type.Label, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, color = tint)
        LinkButton(if (ok) "다시 연습" else "맞춘 모습 보기") { angle = if (ok) 6f else 0f }
    }
    ValueSlider((angle + 8f) / 16f, { angle = (it * 16f - 8f).roundToInt().toFloat() },
        Modifier.semantics { contentDescription = "사진 기울기" })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Txt("왼쪽", Type.Meta)
        Txt("수평", Type.Label, color = if (ok) Ink.Good else Ink.TextSoft)
        Txt("오른쪽", Type.Meta)
    }
}

@Composable
private fun SceneOption(scene: Scene, chosen: Boolean, onClick: () -> Unit) {
    val desc = when (scene) {
        Scene.LANDSCAPE -> "수평과 하늘 밝기"
        Scene.PEOPLE -> "얼굴 밝기와 배경 흐림"
        Scene.FULLBODY -> "카메라 높이와 발끝 위치"
        Scene.FOOD -> "그릇 위에서 찍는 각도"
        Scene.TRAVEL -> "사람과 풍경을 함께 담는 구도"
        Scene.OBJECT -> "소품의 모양과 빛 반사"
    }
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    Row(
        Modifier.fillMaxWidth().semantics { selected = chosen }.press(onClick).clip(shape)
            .background(if (chosen) Ink.Secondary else Ink.Card)
            .then(if (chosen) Modifier.border(1.dp, Ink.Primary, shape) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(sceneIcon(scene), tint = if (chosen) Ink.Primary else Ink.TextSoft)
        HGap(16.dp)
        Column(Modifier.weight(1f)) {
            Txt(scene.label, Type.Label)
            VGap(4.dp)
            Txt(desc, Type.Meta)
        }
        if (chosen) Icon(Ic.Check, tint = Ink.Primary)
    }
}
