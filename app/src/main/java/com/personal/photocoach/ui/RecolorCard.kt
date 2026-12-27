package com.personal.photocoach.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.PostProcess
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.LookGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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
    saving: Boolean,
    onOther: () -> Unit,
    onClose: () -> Unit,
    onSave: (LookParams) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val image by rememberPhoto(uri, 1080)
    val edited by produceState(false, uri) { value = withContext(Dispatchers.IO) { PostProcess.edited(context, uri) } }
    // 즐겨찾기가 있으면 거기서 시작한다. 묶음 이름은 "pick", "fav", 나머지는 LookGroup 의 id
    var shelf by remember { mutableStateOf(if (favorites.isNotEmpty()) "fav" else "pick") }
    var look by remember(uri) { mutableStateOf<Look?>(null) }
    var amount by remember(uri) { mutableFloatStateOf(1f) }
    var warmth by remember(uri) { mutableFloatStateOf(0f) }
    var before by remember(uri) { mutableStateOf(false) }
    val params = LookParams(look, amount, warmth)
    val list = remember(shelf, looks, picks, favorites) {
        when (shelf) {
            "pick" -> picks.mapNotNull { id -> looks.firstOrNull { it.id == id } }
            "fav" -> favorites.mapNotNull { id -> looks.firstOrNull { it.id == id } }
            else -> looks.filter { it.group.id == shelf }.sortedBy { it.year }
        }
    }
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(words.getValue("title"), Type.Title, Modifier.weight(1f))
        LinkButton("닫기", color = Ink.TextSoft, onClick = onClose)
    }
    val photo = image
    if (photo == null) Box(Modifier.fillMaxWidth().height(280.dp).clip(shape).background(Ink.Muted), contentAlignment = Alignment.Center) {
        Txt(words.getValue("reading"), Type.Soft)
    } else Box(Modifier.align(Alignment.CenterHorizontally).heightIn(max = 320.dp).aspectRatio(photo.width.toFloat() / photo.height).clip(shape)) {
        Image(photo, if (look == null) "고른 사진" else "고른 사진에 " + look?.title + " 색감을 입힌 모습", Modifier.fillMaxSize().graphicsLayer {
            clip = true
            renderEffect = if (before || params.isIdentity || size.width < 1f || size.height < 1f) null
            else LookShader.photoEffect(params, size.width, size.height).asComposeRenderEffect()
        })
    }
    VGap(12.dp)
    Txt(words.getValue(if (edited) "edited" else if (look == null) "ask" else "keep"), Type.Soft)
    VGap(12.dp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (favorites.isNotEmpty()) Chip("즐겨찾기", shelf == "fav") { shelf = "fav" }
        Chip("추천", shelf == "pick") { shelf = "pick" }
        for (g in LookGroup.entries) Chip(g.label, shelf == g.id) { shelf = g.id }
    }
    VGap(8.dp)
    LazyRow(Modifier.fillMaxWidth(), state = key(shelf) { rememberLazyListState() }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(list, key = { it.id }) { l ->
            LookCell(l, l.id == look?.id) {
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
        Txt("세기 " + (amount * 100).roundToInt() + "%", Type.Label)
        ValueSlider(amount, { amount = it; before = false }, Modifier.semantics { contentDescription = "색감 세기" })
    }
    WarmthSlider(warmth) { warmth = it; before = false }
    VGap(12.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("원본 보기", before) { before = !before }
        LinkButton("다른 사진", onClick = onOther)
    }
    VGap(8.dp)
    val ready = photo != null && !saving && !params.isIdentity
    PillButton(
        if (saving) "저장하고 있어요" else "새 사진으로 저장", Modifier.fillMaxWidth().dim(!ready), tone = Tone.PRIMARY, height = 48.dp,
    ) { if (ready) onSave(params) }
}

/** 옆으로 미는 줄의 한 칸: 장면 우표와 이름 */
@Composable
private fun LookCell(look: Look, on: Boolean, onPick: () -> Unit) {
    val shape = remember { SquircleShape(16.dp, Radii.SMOOTHING) }
    Column(
        Modifier.semantics { selected = on }.press(onPick).width(92.dp).clip(shape)
            .background(if (on) Ink.Secondary else Color.Transparent)
            .then(if (on) Modifier.border(1.dp, Ink.Primary, shape) else Modifier)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Stamp(look, Modifier.size(width = 76.dp, height = 60.dp), scene = true)
        VGap(4.dp)
        Txt(look.shortTitle, Type.Meta.copy(fontSize = 12.sp, lineHeight = 16.sp), Modifier.fillMaxWidth().heightIn(min = 32.dp),
            color = if (on) Ink.Primary else Ink.Text, maxLines = 2)
    }
}
