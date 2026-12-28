package com.personal.photocoach

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.personal.photocoach.camera.CameraController
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.ShutterFeedback
import com.personal.photocoach.camera.ShutterKeys
import com.personal.photocoach.coach.Habits
import com.personal.photocoach.color.Grade
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Prefs
import com.personal.photocoach.data.Term
import com.personal.photocoach.ui.Arrive
import com.personal.photocoach.ui.CameraMemory
import com.personal.photocoach.ui.CameraScreen
import com.personal.photocoach.ui.DeviceCheckScreen
import com.personal.photocoach.ui.GlossaryScreen
import com.personal.photocoach.data.LayoutStyle
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.Lively
import com.personal.photocoach.ui.LocalTap
import com.personal.photocoach.ui.OnboardingScreen
import com.personal.photocoach.ui.SettingsScreen
import com.personal.photocoach.vlog.Music
import com.personal.photocoach.vlog.VlogExport
import com.personal.photocoach.vlog.VlogScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** 카메라가 없는 화면에서도 막대와 연습의 톡이 울리게 한다 */
@Composable
private fun Tappable(prefs: Prefs, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val fx = remember { ShutterFeedback(context) }
    DisposableEffect(fx) { onDispose { fx.release() } }
    CompositionLocalProvider(LocalTap provides { fx.step(prefs.feedback) }, content = content)
}

/** 화면: 처음 안내 → 카메라 ⇄ 용어 모음, 2초 영상, 설정 → 기기 점검 */
private enum class Route(val depth: Int) { ONBOARDING(0), CAMERA(1), GLOSSARY(2), SETTINGS(2), DEVICE(3), VLOG(2) }

class MainActivity : ComponentActivity() {
    /** 볼륨 버튼과 리모컨으로 찍기 */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        ShutterKeys.handle(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount) || super.dispatchKeyEvent(event)

    /**
     * 주사율. 손을 대거나 화면이 움직이는 동안에는 폰이 낼 수 있는 가장 높은 값(S25 Ultra 는 120Hz)으로 그리고,
     * 1.2초 조용하면 폰에 맡긴다. 카메라 그림은 1초에 30장이라 가만히 있을 때까지 높이면 열과 배터리만 쓴다.
     * 폰 설정에서 주사율을 낮춰 두었으면 그 설정이 이긴다.
     */
    private val topRate by lazy {
        val now = display?.mode
        display?.supportedModes?.filter { it.physicalWidth == now?.physicalWidth && it.physicalHeight == now.physicalHeight }?.maxOfOrNull { it.refreshRate } ?: 0f
    }
    private val settle = Runnable { rate(0f) }

    private fun rate(hz: Float) {
        val a = window.attributes
        if (a.preferredRefreshRate == hz) return
        a.preferredRefreshRate = hz
        window.attributes = a
    }

    private fun lively() {
        rate(topRate)
        window.decorView.removeCallbacks(settle)
        window.decorView.postDelayed(settle, 1_200)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        lively()
        return super.dispatchTouchEvent(event)
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(settle)
        if (Lively.onAsk == ask) Lively.onAsk = {}
        super.onDestroy()
    }

    private val ask: () -> Unit = { lively() }

    /** 앱 아이콘을 길게 눌러 고른 화면 (res/xml/shortcuts.xml). 열고 나면 비운다 */
    private var asked by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        asked = intent.getStringExtra("open")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Ink.Bg.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Ink.Bg.toArgb()),
        )
        super.onCreate(savedInstanceState)
        Lively.onAsk = ask
        if (savedInstanceState == null) asked = intent.getStringExtra("open")
        val prefs = Prefs(this)
        Ink.plain = prefs.layout == LayoutStyle.PLAIN
        val content = Content.load(this)
        CameraController.catchUp(this, content::look)

        setContent {
            // 앞 화면의 깊이. 더 깊이 들어가면 오른쪽에서, 돌아오면 왼쪽에서 온다
            val before = remember { intArrayOf(0) }
            var route by remember { mutableStateOf(if (prefs.onboarded) Route.CAMERA else Route.ONBOARDING) }
            // 용어 카드에서 "카메라에서 해 보기"를 누른 용어. 한 장 찍거나 그만두면 비운다
            var mission by remember { mutableStateOf<Term?>(null) }
            val memory = remember { CameraMemory() }
            var glossaryFromSettings by remember { mutableStateOf(false) }
            // 설정에서 더 들어갔다 돌아오면 보던 자리에. 카메라에서 새로 열면 맨 위부터
            var settingsScroll by remember { mutableStateOf(ScrollState(0)) }
            // 설정에서 '처음 안내 다시 보기' 로 왔으면 뒤로가기로 설정에 돌아간다 (앱이 뒤로 가지 않게)
            var replaying by remember { mutableStateOf(false) }
            // 배운 용어가 바뀌면 모음 화면이 다시 그려지게 상태로 들고 있는다
            var learned by remember { mutableStateOf(prefs.learned) }
            var practiced by remember(route) { mutableStateOf(prefs.practiced) }
            val learn: (String) -> Unit = { id ->
                prefs.learn(id)
                learned = prefs.learned
            }

            LaunchedEffect(asked) {
                val to = asked ?: return@LaunchedEffect
                // 영상을 만드는 중에 화면을 옮기면 만들던 것이 취소된다. 보던 화면에 두면 진행과 '그만두기' 가 그대로 보인다
                if (VlogExport.making.value) {
                    asked = null
                    return@LaunchedEffect
                }
                // 찍자마자 나갔다가 바로 가기로 들어오면, 사진을 다 받은 뒤에 옮긴다. 먼저 옮기면 카메라가 꺼져 사진을 잃는다
                withTimeoutOrNull(10_000) { CameraController.receiving.first { !it } }
                asked = null
                // 처음 안내를 마치지 않았거나 카메라를 허락하지 않았으면 하던 대로 연다
                if (!prefs.onboarded) return@LaunchedEffect
                if (to == "practice") {
                    glossaryFromSettings = false
                    route = Route.GLOSSARY
                } else if (to == "vlog" && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) route = Route.VLOG
            }

            val back = remember(route) {
                val deep = if (route == Route.GLOSSARY && glossaryFromSettings) Route.DEVICE.depth else route.depth
                (deep < before[0]).also { before[0] = deep }
            }

            Box(Modifier.fillMaxSize().background(Ink.Bg)) {
                when (route) {
                    Route.ONBOARDING -> {
                        BackHandler(enabled = replaying) {
                            prefs.onboarded = true
                            replaying = false
                            route = Route.SETTINGS
                        }
                        OnboardingScreen(
                            initialScene = prefs.scene,
                            about = content.scenes,
                            onDone = { scene ->
                                prefs.scene = scene
                                prefs.onboarded = true
                                replaying = false
                                route = Route.CAMERA
                            },
                        )
                    }
                    Route.CAMERA -> CameraScreen(
                        content = content,
                        prefs = prefs,
                        learned = learned,
                        onLearn = learn,
                        mission = mission,
                        onMission = { mission = it },
                        memory = memory,
                        onOpenGlossary = { glossaryFromSettings = false; route = Route.GLOSSARY },
                        onOpenSettings = { settingsScroll = ScrollState(0); route = Route.SETTINGS },
                        onOpenVlog = { route = Route.VLOG },
                    )
                    Route.VLOG -> {
                        val color = remember { LookParams(content.look(prefs.lookId), prefs.lookAmount, prefs.lookWarmth, grade = Grade.parse(prefs.grade), skin = prefs.keepSkin) }
                        VlogScreen(content.vlog, prefs.feel, prefs.volumeKeys, color, prefs.vlogSharp, { prefs.vlogSharp = it }, Music.of(prefs.vlogMusic), { prefs.vlogMusic = it.id }) { route = Route.CAMERA }
                    }
                    Route.GLOSSARY -> {
                        val leave = { route = if (glossaryFromSettings) Route.SETTINGS else Route.CAMERA }
                        BackHandler(onBack = leave)
                        var habitLog by remember { mutableStateOf(prefs.habits) }
                        Tappable(prefs) { Arrive(back) {
                            GlossaryScreen(
                                content = content,
                                learned = learned,
                                practiced = practiced,
                                onPractice = { prefs.addPracticed(it); practiced = prefs.practiced },
                                habit = remember(habitLog) { Habits.top(habitLog, content.tips) },
                                onForget = { prefs.habits = ""; habitLog = "" },
                                onLearn = learn,
                                onGo = { mission = it; route = Route.CAMERA },
                                onBack = leave,
                            )
                        } }
                    }
                    Route.SETTINGS -> {
                        BackHandler { route = Route.CAMERA }
                        Tappable(prefs) { Arrive(back) {
                            SettingsScreen(
                                prefs = prefs,
                                scroll = settingsScroll,
                                onBack = { route = Route.CAMERA },
                                onDeviceCheck = { route = Route.DEVICE },
                                onGlossary = { glossaryFromSettings = true; route = Route.GLOSSARY },
                                onReplayOnboarding = {
                                    replaying = true
                                    route = Route.ONBOARDING
                                },
                            )
                        } }
                    }
                    Route.DEVICE -> {
                        BackHandler { route = Route.SETTINGS }
                        Arrive(back) { DeviceCheckScreen(onBack = { route = Route.SETTINGS }) }
                    }
                }
            }
        }
    }
}
