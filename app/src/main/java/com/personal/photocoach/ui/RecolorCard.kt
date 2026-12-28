package com.personal.photocoach.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.PostProcess
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.LookGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private class Opened(val image: ImageBitmap?)

/** 이미 찍은 사진에 색감을 입혀 보고 새 사진으로 저장한다. 문장은 tips.json 의 recolor. 고른 사진은 건드리지 않는다 */
@Composable
fun ColumnScope.RecolorCard(
    uri: Uri,
    words: Map<String, String>,
    looks: List<Look>,
    /** 지금 장면에 어울리는 것 */
    picks: List<String>,
    favorites: List<String>,
    /** 색감마다 기억해 둔 세기 */
    amountOf: (Look) -> Float,
    /** 카메라에서 피부색 지키기를 켜 두었으면 여기서도 켠 채로 연다 */
    skinAtStart: Boolean,
    saving: Boolean,
    /** 저장하지 못했으면 그 말 */
    unsaved: String?,
    /** 가로로 들어 시트가 낮다. 사진을 줄여 색감 칸이 같이 보이게 한다 */
    low: Boolean,
    onOther: () -> Unit,
    onClose: () -> Unit,
    onSave: (LookParams) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    // null 은 아직 여는 중, 안이 비었으면 열지 못한 것이다
    val opened by key(uri) { produceState<Opened?>(null, uri) { value = Opened(openPhoto(context, uri, 1080)) } }
    val image = opened?.image
    val edited by produceState(false, uri) { value = withContext(Dispatchers.IO) { PostProcess.edited(context, uri) } }
    // 즐겨찾기가 있으면 거기서 시작한다. 묶음 이름은 "pick", "fav", 나머지는 LookGroup 의 id
    var shelf by remember { mutableStateOf(if (favorites.isNotEmpty()) "fav" else "pick") }
    var look by remember(uri) { mutableStateOf<Look?>(null) }
    var amount by remember(uri) { mutableFloatStateOf(1f) }
    var warmth by remember(uri) { mutableFloatStateOf(0f) }
    var skin by remember(uri) { mutableStateOf(skinAtStart) }
    var before by remember(uri) { mutableStateOf(false) }
    val params = LookParams(look, amount, warmth, skin = skin)
    // 카메라에서 색감을 고를 때처럼 원래 색에서 물든다. 저장하는 값은 늘 고른 그대로다
    val wash = remember(look?.id) { Animatable(0f) }
    LaunchedEffect(wash) { wash.animateTo(1f, tween(420, easing = LinearOutSlowInEasing)) }
    val list = remember(shelf, looks, picks, favorites) {
        when (shelf) {
            "pick" -> picks.mapNotNull { id -> looks.firstOrNull { it.id == id } }
            "fav" -> favorites.mapNotNull { id -> looks.firstOrNull { it.id == id } }
            else -> looks.filter { it.group.id == shelf }.sortedBy { it.year }
        }
    }
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    // 색감마다 이 사진에 입힌 작은 모습. 보고 있는 묶음부터 하나씩 만들고, 만들기 전에는 우표가 보인다
    val thumbs = remember(uri) { mutableStateMapOf<String, ImageBitmap>() }
    // 피부색 지키기를 바꾸면 다시 만들되, 우표로 돌아가 깜박이지 않게 덮어쓴다
    val made = remember(uri, skin) { mutableSetOf<String>() }
    LaunchedEffect(image, list, made) {
        val full = image?.asAndroidBitmap() ?: return@LaunchedEffect
        val small = withContext(Dispatchers.Default) {
            runCatching {
                val soft = full.copy(Bitmap.Config.ARGB_8888, false)
                squareOf(soft, 160, 0f).also { if (it !== soft) soft.recycle() }
            }.getOrNull()
        } ?: return@LaunchedEffect
        val batch = LookShader.Batch()
        for (l in list) if (l.id !in made) {
            val b = withContext(Dispatchers.Default) { runCatching { batch.render(small, LookParams(l, 1f, 0f, skin = skin)) }.getOrNull() } ?: continue
            thumbs[l.id] = b.asImageBitmap()
            made += l.id
        }
    }

    SheetHead(words.getValue("title"), onClose) { LinkButton("다른 사진", onClick = onOther) }
    val photo = image
    if (photo == null) Box(Modifier.fillMaxWidth().height(if (low) 132.dp else 252.dp).clip(shape).background(Ink.Muted), contentAlignment = Alignment.Center) {
        Txt(words.getValue(if (opened == null) "reading" else "broken"), Type.Soft)
    } else Box(Modifier.align(Alignment.CenterHorizontally).heightIn(max = if (low) 132.dp else 252.dp).aspectRatio(photo.width.toFloat() / photo.height).clip(shape)) {
        Image(photo, if (look == null) "고른 사진" else "고른 사진에 " + look?.title + " 색감을 입힌 모습", Modifier.fillMaxSize().graphicsLayer {
            clip = true
            renderEffect = if (before || params.isIdentity || size.width < 1f || size.height < 1f) null
            else LookShader.photoEffect(if (wash.value >= 1f || look == null) params else params.copy(amount = amount * wash.value), size.width, size.height).asComposeRenderEffect()
        })
    }
    VGap(12.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Txt(words.getValue(if (edited) "edited" else if (look == null) "ask" else "keep"), Type.Soft, Modifier.weight(1f))
        if (!params.isIdentity) Chip("원본 보기", before) { before = !before }
    }
    VGap(12.dp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (favorites.isNotEmpty()) Chip("즐겨찾기", shelf == "fav") { shelf = "fav" }
        Chip("추천", shelf == "pick") { shelf = "pick" }
        for (g in LookGroup.entries) Chip(g.label, shelf == g.id) { shelf = g.id }
    }
    VGap(8.dp)
    LazyRow(Modifier.fillMaxWidth(), state = key(shelf) { rememberLazyListState() }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(list, key = { it.id }) { l ->
            LookCell(l, l.id == look?.id, lines = 1, thumb = thumbs[l.id]) {
                if (l.id == look?.id) look = null
                else {
                    look = l
                    amount = amountOf(l)
                }
                before = false
            }
        }
    }
    VGap(12.dp)
    if (look != null) {
        // 저장 버튼이 밀려나지 않게 스위치 줄 대신 한 줄에 같이 둔다
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("세기 " + (amount * 100).roundToInt() + "%", Type.Label, Modifier.weight(1f))
            if (look?.colorful == true) Chip("피부색 지키기", skin) { skin = !skin; before = false }
        }
        ValueSlider(amount, { amount = it; before = false }, Modifier.semantics { contentDescription = "색감 세기" })
    }
    WarmthSlider(warmth) { warmth = it; before = false }
    VGap(12.dp)
    Unsaved(unsaved)
    val ready = photo != null && !saving && !params.isIdentity
    PillButton(
        if (saving) "저장하고 있어요" else "새 사진으로 저장", Modifier.fillMaxWidth(), tone = Tone.PRIMARY, height = 48.dp,
        enabled = ready, busy = saving,
    ) { onSave(params) }
}
