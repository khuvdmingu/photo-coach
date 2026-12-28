package com.personal.photocoach.ui

import android.graphics.Bitmap
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.streaming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 뒤에 까는 그림의 셈. 안드로이드 없이 시험할 수 있게 따로 둔다 */
internal object BackdropMath {
    const val W = 24
    const val H = 48

    /** 이웃과 섞어 뭉갠다. 가장자리는 끝 칸을 이어 쓴다. [px] 는 W x H 의 ARGB */
    fun soften(px: IntArray, w: Int = W, h: Int = H, reach: Int = 2): IntArray {
        fun pass(src: IntArray, dx: Int, dy: Int) = IntArray(src.size) { i ->
            val x = i % w
            val y = i / w
            var r = 0
            var g = 0
            var b = 0
            for (k in -reach..reach) {
                val p = src[(y + dy * k).coerceIn(0, h - 1) * w + (x + dx * k).coerceIn(0, w - 1)]
                r += p shr 16 and 255
                g += p shr 8 and 255
                b += p and 255
            }
            val n = reach * 2 + 1
            0xFF shl 24 or (r / n shl 16) or (g / n shl 8) or (b / n)
        }
        return pass(pass(px, 1, 0), 0, 1)
    }

    /** 앞 그림에서 새 그림 쪽으로 [k] 만큼만 옮긴다. 폰을 획 돌려도 뒤가 번쩍이지 않는다 */
    fun follow(old: IntArray?, new: IntArray, k: Float): IntArray {
        if (old == null || old.size != new.size) return new
        return IntArray(new.size) { i ->
            fun part(shift: Int): Int {
                val a = old[i] shr shift and 255
                val b = new[i] shr shift and 255
                val step = ((b - a) * k).roundToInt()
                // 차이가 작으면 반올림에 걸려 멈춘다. 끝까지 따라가게 한 칸은 옮긴다
                return a + if (step == 0) (b - a).coerceIn(-1, 1) else step
            }
            0xFF shl 24 or (part(16) shl 16) or (part(8) shl 8) or part(0)
        }
    }
}

/**
 * 투명한 화면에서 사진 바깥의 검은 자리에 비치는 장면. 찍히는 범위로 보이지 않게 몹시 흐리고 어둡다.
 * 흐림 효과를 매 프레임 돌리면 배터리를 쓰므로, 아주 작은 그림을 1초에 네 번 뭉개어 늘려 그린다.
 */
@Composable
fun Backdrop(view: PreviewView?, params: LookParams, on: Boolean, modifier: Modifier = Modifier) {
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    val look by rememberUpdatedState(params)
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(view, on, owner) {
        if (view == null || !on) {
            // 다시 켤 때 예전 장면이 잠깐 비치지 않게 비운다
            image = null
            return@LaunchedEffect
        }
        var last: IntArray? = null
        // 색을 입히는 셰이더는 한 번만 만든다. 1초에 네 번 새로 만들면 폰이 데워진다
        val batch = LookShader.Batch()
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val w = BackdropMath.W
                val h = BackdropMath.H
                val frame = if (view.streaming()) runCatching { view.smallFrame(w, h) }.getOrNull() else null
                if (frame != null) {
                    val p = look
                    withContext(Dispatchers.Default) {
                        runCatching {
                            val seen = if (p.isIdentity) frame else batch.render(frame, p)
                            val px = IntArray(w * h)
                            seen.getPixels(px, 0, w, 0, 0, w, h)
                            BackdropMath.follow(last, BackdropMath.soften(px), 0.35f)
                        }.getOrNull()
                    }?.let {
                        last = it
                        image = Bitmap.createBitmap(it, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
                    }
                }
                delay(250)
            }
        }
    }
    val shown = image ?: return
    if (on) Canvas(modifier.fillMaxSize()) {
        drawImage(shown, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        drawRect(Ink.Stage, alpha = DIM)
    }
}

/** 하얀 장면이 비쳐도 그 위의 흰 글이 4.5:1 을 넘게 읽히는 어둡기 */
internal const val DIM = 0.6f
