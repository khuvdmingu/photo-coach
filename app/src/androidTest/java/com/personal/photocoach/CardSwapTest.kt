package com.personal.photocoach

import android.Manifest
import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.personal.photocoach.ui.Face
import com.personal.photocoach.ui.FaceSlot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 안내 카드가 바뀌는 동안 사라지는 카드가 앞 글을 그대로 들고 있는지 본다 (CameraScreen 의 안내 자리와 같은 짜임).
 * key 를 두르지 않으면 사라지는 카드에도 새 글이 들어가 같은 글이 두 겹으로 보인다.
 */
@RunWith(AndroidJUnit4::class)
class CardSwapTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = inst.targetContext
    private val live = ArrayList<String>()
    private val seen = ArrayList<List<String>>()

    @Composable
    private fun Card(text: String) {
        BasicText(text)
        DisposableEffect(text) {
            live += text
            seen += live.toList()
            onDispose { live -= text }
        }
    }

    @Composable
    private fun Slot(now: String, keyed: Boolean) {
        val face = when {
            now.isEmpty() -> null
            keyed -> key(now) { Face("good $now") { Card(now) } }
            else -> Face("good $now") { Card(now) }
        }
        FaceSlot(face)
    }

    private fun swap(keyed: Boolean): List<List<String>> {
        live.clear()
        seen.clear()
        var now by mutableStateOf("앞 안내")
        val act = inst.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        inst.runOnMainSync { act.setContent { Slot(now, keyed) } }
        Thread.sleep(3000)
        inst.runOnMainSync { now = "새 안내" }
        Thread.sleep(3000)
        inst.runOnMainSync { act.finish() }
        Thread.sleep(500)
        val out = File(app.getExternalFilesDir(null), "qc").apply { mkdirs() }
        File(out, "qc.txt").appendText("안내 카드 바꾸기 (key ${if (keyed) "두름" else "안 두름"}): $seen\n")
        return seen.toList()
    }

    @Test fun leavingCardKeepsItsWords() {
        inst.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.CAMERA)
        swap(keyed = false) // 견주려고 기록만 남긴다
        val got = swap(keyed = true)
        assertTrue("두 카드가 함께 보인 때가 없음: $got", got.any { "앞 안내" in it && "새 안내" in it })
        assertFalse("같은 글이 두 겹: $got", got.any { list -> list.count { it == "새 안내" } > 1 })
    }
}
