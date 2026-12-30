package com.personal.photocoach.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.personal.photocoach.camera.SpotShader
import com.personal.photocoach.camera.SubjectModel
import com.personal.photocoach.coach.Glow
import com.personal.photocoach.coach.Spot
import com.personal.photocoach.coach.SpotMood
import com.personal.photocoach.coach.Spotlight
import com.personal.photocoach.coach.Subject
import com.personal.photocoach.coach.SubjectDecoder
import com.personal.photocoach.coach.Upright
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 사진과 거기서 찾은 것들. 사진을 못 열면 [image] 가 null */
private class Studied(val image: ImageBitmap?, val all: List<Subject>)

private fun study(context: Context, uri: Uri, kinds: Set<Int>): Studied {
    val photo = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            // 픽셀을 읽어야 해서 그래픽 메모리에 두지 않는다
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = (1080f / maxOf(info.size.width, info.size.height)).coerceAtMost(1f)
            d.setTargetSize((info.size.width * k).roundToInt().coerceAtLeast(1), (info.size.height * k).roundToInt().coerceAtLeast(1))
        }
    }.getOrNull() ?: return Studied(null, emptyList())
    return Studied(photo.asImageBitmap(), runCatching { subjectsIn(context, photo, kinds) }.getOrDefault(emptyList()))
}

/** 사진 한 장에서 찾은 것들. 아무것도 없으면 아홉 칸으로 나눠 풍경 속의 작은 사람을 한 번 더 찾는다 */
internal fun subjectsIn(context: Context, photo: Bitmap, kinds: Set<Int>): List<Subject> = SubjectModel(context, kinds).use { model ->
    fun look(b: Bitmap): List<Subject> {
        val k = 320f / maxOf(b.width, b.height)
        val w = (b.width * k).roundToInt().coerceIn(1, 320)
        val h = (b.height * k).roundToInt().coerceIn(1, 320)
        val px = IntArray(w * h)
        Bitmap.createScaledBitmap(b, w, h, true).getPixels(px, 0, w, 0, 0, w, h)
        return model.find(Upright(px, w, h))
    }
    look(photo).ifEmpty {
        if (minOf(photo.width, photo.height) < 32) return@ifEmpty emptyList()
        SubjectDecoder.join(SubjectDecoder.parts.map { p ->
            val x = (p.left * photo.width).toInt()
            val y = (p.top * photo.height).toInt()
            val w = (p.width * photo.width).toInt().coerceAtMost(photo.width - x)
            val h = (p.height * photo.height).toInt().coerceAtMost(photo.height - y)
            p to look(Bitmap.createBitmap(photo, x, y, w, h))
        })
    }
}

/** 찍은 뒤 눈길이 주인공에게 가게 밝기와 색을 바꾼다. 원본은 건드리지 않고 새 사진으로 저장한다 */
@Composable
fun ColumnScope.SpotlightCard(
    uri: Uri,
    words: Map<String, String>,
    kinds: Set<Int>,
    saving: Boolean,
    /** 저장하지 못했으면 그 말 */
    unsaved: String?,
    mood: SpotMood,
    /** 가로로 들어 시트가 낮다 */
    low: Boolean,
    onMood: (SpotMood) -> Unit,
    onOther: () -> Unit,
    onClose: () -> Unit,
    onSave: (Glow, Float) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    var glow by remember(uri) { mutableStateOf<Glow?>(null) }
    var power by remember(uri) { mutableFloatStateOf(0.6f) }
    var after by remember(uri) { mutableStateOf(true) }
    var studied by remember(uri) { mutableStateOf<Studied?>(null) }
    LaunchedEffect(uri) {
        val s = withContext(Dispatchers.IO) { study(context, uri, kinds) }
        studied = s
        glow = Spotlight.auto(s.all) ?: Spotlight.at(emptyList(), Spot(0.5f, 0.42f))
    }
    val image = studied?.image
    val all = studied?.all.orEmpty()
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    // 주인공을 찾으면 원본에서 서서히 밝아진다. 원본 보기도 같은 길로 오간다
    val lit = animateFloatAsState(if (after && glow != null) power else 0f, spring(stiffness = 220f), label = "lit")

    SheetHead("주인공 살리기", onClose)
    if (image == null) {
        Box(Modifier.fillMaxWidth().height(if (low) 148.dp else 280.dp).clip(shape).background(Ink.Muted), contentAlignment = Alignment.Center) {
            Txt(words.getValue(if (studied == null) "reading" else "broken"), Type.Soft)
        }
        if (studied != null) {
            VGap(12.dp)
            PillButton("다른 사진 고르기", height = 44.dp, onClick = onOther)
        }
    } else {
        Box(
            Modifier.align(Alignment.CenterHorizontally).heightIn(max = if (low) 148.dp else 320.dp).aspectRatio(image.width.toFloat() / image.height).clip(shape)
                .semantics { contentDescription = "고칠 사진. 누른 곳을 주인공으로 정해요" }
                .pointerInput(image) {
                    detectTapGestures {
                        glow = Spotlight.at(all, Spot(it.x / size.width, it.y / size.height))
                        after = true
                    }
                },
        ) {
            Image(image, null, Modifier.fillMaxSize().graphicsLayer {
                clip = true
                val g = glow
                renderEffect = if (lit.value > 0.002f && g != null && size.width > 0f && size.height > 0f) {
                    SpotShader.effect(g, lit.value, mood, size.width, size.height).asComposeRenderEffect()
                } else null
            })
        }
        VGap(12.dp)
        Txt(words.getValue(if (all.isEmpty()) "none" else "found_" + mood.key), Type.Soft)
        VGap(12.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in SpotMood.entries) Chip(words.getValue(m.key), mood == m) {
                onMood(m)
                after = true
            }
            Spacer(Modifier.weight(1f))
            Chip("원본 보기", !after) { after = !after }
        }
        VGap(12.dp)
        Txt("세기 " + (power * 100).roundToInt() + "%", Type.Label)
        ValueSlider(power, { power = it; after = true }, Modifier.semantics { contentDescription = "주인공 살리기 세기" })
        if (Spotlight.crowd(all)) {
            VGap(4.dp)
            Txt(words.getValue("crowd"), Type.Soft)
        }
        VGap(12.dp)
        Unsaved(unsaved)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.offset(x = (-12).dp)) { LinkButton("다른 사진", onClick = onOther) }
            Spacer(Modifier.weight(1f))
            PillButton(if (saving) "저장하고 있어요" else "새 사진으로 저장", tone = Tone.PRIMARY, height = 44.dp, enabled = glow != null, busy = saving) {
                val g = glow
                if (!saving && g != null) onSave(g, power)
            }
        }
    }
}
