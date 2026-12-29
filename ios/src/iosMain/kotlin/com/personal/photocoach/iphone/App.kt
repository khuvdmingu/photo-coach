package com.personal.photocoach.iphone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.window.ComposeUIViewController
import com.personal.photocoach.coach.Habits
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Prefs
import com.personal.photocoach.data.Term
import com.personal.photocoach.ios.Store
import com.personal.photocoach.ui.Arrive
import com.personal.photocoach.ui.GlossaryScreen
import com.personal.photocoach.data.LayoutStyle
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.LocalTermName
import com.personal.photocoach.ui.OnboardingScreen
import com.personal.photocoach.ui.SettingsScreen
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIViewController

/** Swift 가 부르는 입구 (ios/App/Root.swift) */
fun mainViewController(hub: Hub): UIViewController = ComposeUIViewController { App(hub) }

private enum class Route { ONBOARDING, CAMERA, GLOSSARY, SETTINGS }

/** 안드로이드판 MainActivity 와 같은 흐름. 2초 영상과 기기 점검은 첫 판에 없다 */
@Composable
private fun App(hub: Hub) {
    val prefs = remember { Prefs(Store()).also { Ink.plain = it.layout == LayoutStyle.PLAIN } }
    val content = remember { Content.load() }
    // 화면 찍기에서 바로 열 화면 (-screen looks). 평소에는 없다
    val start = remember { NSUserDefaults.standardUserDefaults.stringForKey("screen") }
    var route by remember {
        mutableStateOf(when {
            start == "onboarding" -> Route.ONBOARDING
            start == "glossary" -> Route.GLOSSARY
            start == "settings" -> Route.SETTINGS
            prefs.onboarded -> Route.CAMERA
            else -> Route.ONBOARDING
        })
    }
    var glossaryFromSettings by remember { mutableStateOf(false) }
    var replaying by remember { mutableStateOf(false) }
    var learned by remember { mutableStateOf(prefs.learned) }
    // 용어 카드에서 "카메라에서 해 보기"를 누른 용어. 한 장 찍거나 그만두면 비운다
    var mission by remember { mutableStateOf<Term?>(null) }
    var practiced by remember(route) { mutableStateOf(prefs.practiced) }
    val learn: (String) -> Unit = { id ->
        prefs.learn(id)
        learned = prefs.learned
    }

    // 더 깊이 들어가면 오른쪽에서, 돌아오면 왼쪽에서 온다
    val before = remember { intArrayOf(0) }
    val back = remember(route) {
        val deep = when (route) {
            Route.ONBOARDING -> 0
            Route.CAMERA -> 1
            Route.SETTINGS -> 2
            Route.GLOSSARY -> if (glossaryFromSettings) 3 else 2
        }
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
                OnboardingScreen(initialScene = prefs.scene, about = content.scenes, onDone = { scene ->
                    prefs.scene = scene
                    prefs.onboarded = true
                    replaying = false
                    route = Route.CAMERA
                })
            }
            Route.CAMERA -> CompositionLocalProvider(LocalTermName provides { id -> content.term(id)?.name }) { CameraScreen(
                hub = hub, content = content, prefs = prefs, learned = learned, start = start, onLearn = learn,
                mission = mission, onMission = { mission = it },
                onOpenGlossary = { glossaryFromSettings = false; route = Route.GLOSSARY },
                onOpenSettings = { route = Route.SETTINGS },
            ) }
            Route.GLOSSARY -> {
                val leave = { route = if (glossaryFromSettings) Route.SETTINGS else Route.CAMERA }
                BackHandler(onBack = leave)
                var habitLog by remember { mutableStateOf(prefs.habits) }
                Arrive(back) { GlossaryScreen(
                    content = content,
                    learned = learned,
                    practiced = practiced,
                    onPractice = { prefs.addPracticed(it); practiced = prefs.practiced },
                    habit = remember(habitLog) { Habits.top(habitLog, content.tips) },
                    onForget = { prefs.habits = ""; habitLog = "" },
                    onLearn = learn,
                    onGo = { mission = it; route = Route.CAMERA },
                    onBack = leave,
                ) }
            }
            Route.SETTINGS -> {
                BackHandler { route = Route.CAMERA }
                Arrive(back) { SettingsScreen(
                    prefs = prefs,
                    onBack = { route = Route.CAMERA },
                    onDeviceCheck = {},
                    onGlossary = { glossaryFromSettings = true; route = Route.GLOSSARY },
                    onReplayOnboarding = {
                        replaying = true
                        route = Route.ONBOARDING
                    },
                ) }
            }
        }
    }
}
