package com.personal.photocoach.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.personal.photocoach.data.Look
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** 한 번 읽은 우표. 44장을 다 들고 있어도 10MB 남짓이다. 못 읽은 것은 null 로 적어 다시 읽지 않는다 */
private class Loaded(val image: ImageBitmap?)

private val stamps = ConcurrentHashMap<String, Loaded>()

/**
 * 색감 하나를 카메라가 그려진 우표 한 장으로 보여 준다. 그림은 assets/stamps/(색감 id).webp
 * (자르는 스크립트 tools/cut_stamps.py). 아직 그림이 없는 색감은 코드 그림([CameraGlyph])으로 대신한다.
 */
@Composable
fun Stamp(look: Look, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.applicationContext.assets
    // 색감이 바뀌면 상태를 새로 만든다 (produceState 는 키가 바뀌어도 앞 그림을 들고 있어 잠깐 앞 우표가 보인다)
    val loaded = key(look.id) { produceState(stamps[look.id], look.id) {
        value = stamps[look.id] ?: withContext(Dispatchers.IO) {
            Loaded(
                runCatching {
                    assets.open("stamps/" + look.id + ".webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
                }.getOrNull(),
            ).also { stamps[look.id] = it }
        }
    }.value }
    Box(modifier, contentAlignment = Alignment.Center) {
        val image = loaded?.image
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Fit, filterQuality = FilterQuality.Medium, modifier = Modifier.fillMaxSize())
        } else if (loaded != null) {
            CameraGlyph(look, Modifier.fillMaxSize())
        }
    }
}
