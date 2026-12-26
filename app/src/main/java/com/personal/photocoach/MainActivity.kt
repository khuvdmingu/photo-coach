package com.personal.photocoach

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.ShutterKeys
import com.personal.photocoach.coach.Habits
import com.personal.photocoach.color.Grade
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Prefs
import com.personal.photocoach.ui.Arrive
import com.personal.photocoach.ui.CameraScreen
import com.personal.photocoach.ui.DeviceCheckScreen
import com.personal.photocoach.ui.GlossaryScreen
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.OnboardingScreen
import com.personal.photocoach.ui.SettingsScreen
import com.personal.photocoach.vlog.VlogScreen

/** 화면: 처음 안내 → 카메라 ⇄ 용어 모음, 2초 영상, 설정 → 기기 점검 */
private enum class Route { ONBOARDING, CAMERA, GLOSSARY, SETTINGS, DEVICE, VLOG }

class MainActivity : ComponentActivity() {
    /** 볼륨 버튼과 리모컨으로 찍기 */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        ShutterKeys.handle(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount) || super.dispatchKeyEvent(event)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Ink.Bg.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Ink.Bg.toArgb()),
        )
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val content = Content.load(this)

        setContent {
            var route by remember { mutableStateOf(if (prefs.onboarded) Route.CAMERA else Route.ONBOARDING) }
            var glossaryFromSettings by remember { mutableStateOf(false) }
            // 설정에서 '처음 안내 다시 보기' 로 왔으면 뒤로가기로 설정에 돌아간다 (앱이 뒤로 가지 않게)
            var replaying by remember { mutableStateOf(false) }
            // 배운 용어가 바뀌면 모음 화면이 다시 그려지게 상태로 들고 있는다
            var learned by remember { mutableStateOf(prefs.learned) }
            var practiced by remember(route) { mutableStateOf(prefs.practiced) }
            val learn: (String) -> Unit = { id ->
                prefs.learn(id)
                learned = prefs.learned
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
                        onOpenGlossary = { glossaryFromSettings = false; route = Route.GLOSSARY },
                        onOpenSettings = { route = Route.SETTINGS },
                        onOpenVlog = { route = Route.VLOG },
                    )
                    Route.VLOG -> {
                        val color = remember { LookParams(content.look(prefs.lookId), prefs.lookAmount, prefs.lookWarmth, grade = Grade.parse(prefs.grade)) }
                        VlogScreen(content.vlog, prefs.feedback, prefs.volumeKeys, color, prefs.vlogSharp, { prefs.vlogSharp = it }) { route = Route.CAMERA }
                    }
                    Route.GLOSSARY -> {
                        val back = { route = if (glossaryFromSettings) Route.SETTINGS else Route.CAMERA }
                        BackHandler(onBack = back)
                        var habitLog by remember { mutableStateOf(prefs.habits) }
                        Arrive {
                            GlossaryScreen(
                                content = content,
                                learned = learned,
                                practiced = practiced,
                                onPractice = { prefs.addPracticed(it); practiced = prefs.practiced },
                                habit = remember(habitLog) { Habits.top(habitLog, content.tips) },
                                onForget = { prefs.habits = ""; habitLog = "" },
                                onLearn = learn,
                                onBack = back,
                            )
                        }
                    }
                    Route.SETTINGS -> {
                        BackHandler { route = Route.CAMERA }
                        Arrive {
                            SettingsScreen(
                                prefs = prefs,
                                onBack = { route = Route.CAMERA },
                                onDeviceCheck = { route = Route.DEVICE },
                                onGlossary = { glossaryFromSettings = true; route = Route.GLOSSARY },
                                onReplayOnboarding = {
                                    prefs.onboarded = false
                                    replaying = true
                                    route = Route.ONBOARDING
                                },
                            )
                        }
                    }
                    Route.DEVICE -> {
                        BackHandler { route = Route.SETTINGS }
                        Arrive { DeviceCheckScreen(onBack = { route = Route.SETTINGS }) }
                    }
                }
            }
        }
    }
}
