package com.personal.photocoach.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.LookGroup
import com.personal.photocoach.device.zoomLabel
import kotlin.math.roundToInt

/**
 * 색감 고르기 시트 내용. 시대(1550 옵스큐라 ~ 2011), 필름(후지, 라이카), 영화 세 묶음.
 * 줄마다 왼쪽에 그 색감에 어울리는 장면을 새로 그린 우표(assets/scenes). 설정에서 바꾸면 지금 카메라 화면에 색감을 입힌 썸네일([thumbs]).
 * 영화 장면을 옮긴 그림은 저작권이 있어 넣지 않는다.
 * 고른 색감은 펼쳐서 설명, 찍는 요령, 조리개 느낌, 추천 설정, 세기를 보여 준다.
 */
@Composable
fun ColumnScope.LooksContent(
    looks: List<Look>,
    /** 지금 장면에 어울리는 색감 id (tips.json 의 picks) */
    picks: List<String>,
    scene: String,
    current: Look?,
    amount: Float,
    warmth: Float,
    onPick: (Look?) -> Unit,
    onAmount: (Float) -> Unit,
    onWarmth: (Float) -> Unit,
    texture: Float,
    onTexture: (Float) -> Unit,
    /** 피부색은 덜 물들이기 */
    keepSkin: Boolean,
    onKeepSkin: (Boolean) -> Unit,
    onApplySetup: (Look) -> Unit,
    onTerm: (String) -> Unit,
    onClose: () -> Unit,
    onCompare: (() -> Unit)?,
    /** 색감은 골랐는데 저장, 카운트다운 중이라 비교를 잠깐 못 할 때 */
    compareLater: Boolean = false,
    /** 색 만들기 열기. [labOn] 이면 만든 색이 지금 얹혀 있다 */
    onLab: () -> Unit,
    onLabReset: () -> Unit,
    /** 마음에 드는 사진을 골라 그 촬영 값으로 맞추기 */
    onPhoto: () -> Unit,
    labOn: Boolean,
    /** 목록 높이 한도. 비우면 화면 높이의 반 (가로로 들었을 때는 화면이 낮아서 따로 준다) */
    maxListHeight: androidx.compose.ui.unit.Dp? = null,
    /** 즐겨 쓰는 색감 id, 요즘 넣은 것부터 */
    favorites: List<String>,
    onFavorite: (Look) -> Unit,
    /** 이미 찍은 사진을 골라 색감을 입히기 */
    onRecolor: () -> Unit,
    /** 시트를 접고 카메라 화면을 보며 고르는 띠로 */
    onStrip: () -> Unit,
    /** null 이면 우표 그림 */
    thumbs: Map<String, ImageBitmap>? = null,
    /** 목록 대신 카메라 그림을 네 개씩 늘어놓는다 (화면 모양 필름 카메라) */
    cameras: Boolean = false,
) {
    val per = if (cameras) 4 else 1
    // null 은 '추천': 지금 장면에 어울리는 몇 개만
    var fav by remember { mutableStateOf(current != null && current.id !in picks && current.id in favorites) }
    var group by remember { mutableStateOf(current?.takeIf { it.id !in picks }?.group) }
    // 즐겨찾기를 보는 중에 별을 빼도 그 줄이 바로 사라지지 않게, 들어올 때의 목록을 쓴다
    val kept = remember(fav) { favorites }
    val list = remember(group, fav, kept, looks, picks) {
        if (fav) kept.mapNotNull { id -> looks.firstOrNull { it.id == id } }
        else if (group == null) picks.mapNotNull { id -> looks.firstOrNull { it.id == id } }
        else looks.filter { it.group == group }.sortedBy { it.year }
    }
    val listState = androidx.compose.runtime.key(group, fav) { rememberLazyListState() }
    val head = if (group == null && !fav) 1 else 0
    LaunchedEffect(group, fav) {
        val i = list.indexOfFirst { it.id == current?.id }
        if (i >= 0) listState.scrollToItem(i / per + head)
    }
    // 고를 때는 펼친 조절 막대가 아래로 잘릴 때만 움직인다 (손가락 밑 목록이 튀지 않게)
    LaunchedEffect(current?.id) {
        val at = list.indexOfFirst { it.id == current?.id }
        if (at < 0) return@LaunchedEffect
        // 추천 묶음은 맨 위에 "이 사진처럼 찍기" 줄이 하나 있다
        val i = at / per + head
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        val row = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i } ?: return@LaunchedEffect
        if (row.offset < 0 || row.offset + row.size > listState.layoutInfo.viewportEndOffset) listState.animateScrollToItem(i)
    }
    val maxH = maxListHeight ?: (LocalConfiguration.current.screenHeightDp * 0.5f).dp

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.Palette, tint = Ink.Primary)
        Spacer(Modifier.size(8.dp))
        Txt("색감", Type.Display.copy(fontSize = 22.sp), modifier = Modifier.weight(1f))
        if (onCompare != null) LinkButton("전후 비교", color = Ink.Primary, onClick = onCompare)
        LinkButton("닫기", color = Ink.TextSoft, onClick = onClose)
    }
    if (compareLater) Txt("저장이 끝나면 원래 색과 비교할 수 있어요.", Type.Meta)
    // 묶음 고르기와 섞어 두면 시대, 필름, 영화가 화면 밖으로 밀려서 줄을 나눈다. 안쪽 여백만큼 당겨 제목과 줄을 맞춘다
    Row(Modifier.offset(x = (-12).dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        LinkButton("화면 보며 고르기", color = Ink.Primary, onClick = onStrip)
        LinkButton(if (labOn) "만든 색 고치기" else "색 만들기", color = Ink.Primary, onClick = onLab)
        if (current != null || warmth != 0f || labOn) LinkButton("원래대로") {
            onPick(null)
            onWarmth(0f)
            onLabReset()
        }
    }
    Spacer(Modifier.size(4.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip(scene + " 추천", group == null && !fav) { fav = false; group = null }
        if (favorites.isNotEmpty() || fav) Chip("즐겨찾기", fav) { fav = true }
        for (g in LookGroup.entries) Chip(g.label, g == group && !fav, Modifier.keepInView(g == group && !fav)) { fav = false; group = g }
    }
    Spacer(Modifier.size(12.dp))
    // 색감 없이 색온도만 남아 있으면 막대를 따로 보인다 (막대가 고른 색감 안에만 있어서 고칠 곳이 없다).
    // 막대를 0 에 놓는 순간 사라지지 않게 색감이 바뀔 때만 다시 정한다
    val warmOnly = remember(current == null) { current == null && warmth != 0f }
    if (warmOnly) {
        Column(Modifier.padding(horizontal = 12.dp)) { WarmthSlider(warmth, onWarmth) }
        Spacer(Modifier.size(12.dp))
    }

    LazyColumn(Modifier.fillMaxWidth().heightIn(max = maxH), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (group == null && !fav) item(key = "photo") {
            Column {
            Row(Modifier.fillMaxWidth().press(onPhoto).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(SquircleShape(16.dp, Radii.SMOOTHING)).background(Ink.Muted), contentAlignment = Alignment.Center) {
                    Icon(Ic.PhotoLibrary, tint = Ink.Primary)
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt("이 사진처럼 찍기", Type.Label, maxLines = 1)
                    Txt("마음에 드는 사진의 촬영 값으로 맞춰요", Type.Meta, maxLines = 2)
                }
                Icon(Ic.ChevronRight, tint = Ink.TextSoft, size = 20.dp)
            }
            Row(Modifier.fillMaxWidth().press(onRecolor).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(SquircleShape(16.dp, Radii.SMOOTHING)).background(Ink.Muted), contentAlignment = Alignment.Center) {
                    Icon(Ic.Palette, tint = Ink.Primary)
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt("찍은 사진에 입히기", Type.Label, maxLines = 1)
                    Txt("이미 찍은 사진을 골라 색감을 바꿔 봐요", Type.Meta, maxLines = 2)
                }
                Icon(Ic.ChevronRight, tint = Ink.TextSoft, size = 20.dp)
            }
            }
        }
        if (cameras) {
            for (shelf in list.chunked(per)) {
                item(key = shelf.first().id) {
                    Column {
                        Row(Modifier.fillMaxWidth()) {
                            for (l in shelf) CameraCell(l, l.id == current?.id, Modifier.weight(1f)) { onPick(if (l.id == current?.id) null else l) }
                            repeat(per - shelf.size) { Spacer(Modifier.weight(1f)) }
                        }
                        // 고른 카메라가 있는 줄 아래에 설명과 조절 막대를 펼친다
                        shelf.firstOrNull { it.id == current?.id }?.let { l ->
                        LookRow(
                            look = l,
                            thumb = thumbs?.get(l.id), live = thumbs != null,
                            selected = l.id == current?.id,
                            amount = amount,
                            warmth = warmth,
                            onPick = { onPick(if (l.id == current?.id) null else l) },
                            onAmount = onAmount,
                            onWarmth = onWarmth,
                            texture = texture,
                            onTexture = onTexture,
                            keepSkin = keepSkin,
                            onKeepSkin = onKeepSkin,
                            onApplySetup = { onApplySetup(l) },
                            onTerm = onTerm,
                            favorite = l.id in favorites,
                            onFavorite = { onFavorite(l) },
                        )
                        }
                    }
                }
            }
        } else items(list, key = { it.id }) { l ->
            LookRow(
                look = l,
                thumb = thumbs?.get(l.id), live = thumbs != null,
                selected = l.id == current?.id,
                amount = amount,
                warmth = warmth,
                onPick = { onPick(if (l.id == current?.id) null else l) },
                onAmount = onAmount,
                onWarmth = onWarmth,
                texture = texture,
                onTexture = onTexture,
                keepSkin = keepSkin,
                onKeepSkin = onKeepSkin,
                onApplySetup = { onApplySetup(l) },
                onTerm = onTerm,
                favorite = l.id in favorites,
                onFavorite = { onFavorite(l) },
            )
        }
        if (fav && list.isEmpty()) item { Txt("아직 없어요. 색감을 고르고 즐겨찾기에 넣으면 여기에 모여요.", Type.Soft, Modifier.padding(horizontal = 12.dp)) }
        item { Spacer(Modifier.size(8.dp)) }
        item {
            Txt(
                "영화, 필름, 카메라 이름은 어떤 색을 흉내 냈는지 알리려고 적었어요. 그 회사나 영화와는 관계없어요.",
                Type.Meta.copy(color = Ink.TextFaint),
            )
        }
    }
}

@Composable
private fun LookRow(
    look: Look,
    thumb: ImageBitmap?,
    live: Boolean,
    selected: Boolean,
    amount: Float,
    warmth: Float,
    onPick: () -> Unit,
    onAmount: (Float) -> Unit,
    onWarmth: (Float) -> Unit,
    texture: Float,
    onTexture: (Float) -> Unit,
    keepSkin: Boolean,
    onKeepSkin: (Boolean) -> Unit,
    onApplySetup: () -> Unit,
    onTerm: (String) -> Unit,
    favorite: Boolean,
    onFavorite: () -> Unit,
) {
    val shape = remember { SquircleShape(Radii.Field, Radii.SMOOTHING) }
    // 미니멀: 고르지 않은 줄은 상자 없이, 고른 줄만 옅은 바탕
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) Ink.Mark.copy(alpha = 0.07f) else Color.Transparent),
    ) {
        // 화면 읽기에 고른 색감을 알린다
        Row(Modifier.fillMaxWidth().semantics { this.selected = selected }.press(onPick).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val tshape = remember { SquircleShape(16.dp, Radii.SMOOTHING) }
            if (!live) Stamp(look, Modifier.size(width = 76.dp, height = 60.dp), scene = true)
            else Box(
                Modifier.size(56.dp).clip(tshape).background(Ink.Muted)
                    .then(if (selected) Modifier.border(2.dp, Ink.Primary, tshape) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    Image(thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp))
                } else {
                    Swatch(look.swatch)
                }
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(look.title, Type.Label, maxLines = 1)
                Txt(look.sub, Type.Meta, maxLines = 2)
            }
            if (selected) Icon(Ic.Check, tint = Ink.Primary, size = 20.dp)
        }
        if (selected) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
                Txt(look.desc, Type.Soft, color = Ink.Text)
                Spacer(Modifier.size(12.dp))
                Txt("세기 " + (amount * 100).roundToInt() + "%", Type.Label)
                ValueSlider(fraction = amount, onFraction = onAmount, modifier = Modifier.semantics { contentDescription = "색감 세기" })
                Spacer(Modifier.size(4.dp))
                if (hasTexture(look)) {
                    Txt("질감 " + (texture * 100).roundToInt() + "%", Type.Label)
                    ValueSlider(fraction = texture, onFraction = onTexture, modifier = Modifier.semantics { contentDescription = "질감 세기" })
                    Spacer(Modifier.size(4.dp))
                }
                WarmthSlider(warmth, onWarmth)
                if (look.colorful) SkinRow(keepSkin, onKeepSkin)
                val setup = setupLabel(look)
                if (setup != null) {
                    Spacer(Modifier.size(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt(setup, Type.Meta, modifier = Modifier.weight(1f))
                        Spacer(Modifier.size(8.dp))
                        PillButton("추천대로", tone = Tone.PRIMARY, height = 36.dp, onClick = onApplySetup)
                    }
                }
                if (look.cinemaRatio != null) {
                    Spacer(Modifier.size(6.dp))
                    Txt("폰을 가로로 들고 찍으면 " + look.ratio + " 영화 비율로 잘라 저장해요.", Type.Meta)
                }

                var expanded by remember(look.id) { mutableStateOf(false) }
                // 위 글자 줄에 맞게 버튼 안쪽 여백만큼 당긴다
                Row(Modifier.offset(x = (-12).dp)) {
                    LinkButton(if (favorite) "즐겨찾기에서 빼기" else "즐겨찾기에 넣기", color = Ink.Primary, onClick = onFavorite)
                    LinkButton(if (expanded) "설명 접기" else "촬영 요령 보기") { expanded = !expanded }
                }
                if (expanded) {
                    if (look.tips.isNotEmpty()) {
                        Spacer(Modifier.size(8.dp))
                        for (t in look.tips) {
                            Row(Modifier.padding(vertical = 2.dp)) {
                                Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(Ink.TextSoft))
                                Spacer(Modifier.size(8.dp))
                                Txt(t, Type.Soft)
                            }
                        }
                    }
                    if (look.texNote.isNotBlank()) {
                        Spacer(Modifier.size(8.dp))
                        Txt("질감", Type.Section)
                        Spacer(Modifier.size(2.dp))
                        Txt(look.texNote, Type.Soft)
                    }
                    if (look.aperture.isNotBlank()) {
                        Spacer(Modifier.size(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt("조리개 느낌", Type.Section)
                            Spacer(Modifier.size(4.dp))
                            InfoDot { onTerm("aperture") }
                        }
                        Spacer(Modifier.size(2.dp))
                        Txt(look.aperture, Type.Soft)
                    }
                }
            }
        }
    }
}

/** 색 셋 */
@Composable
private fun Swatch(colors: List<Long>) {
    Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
        for (c in colors.take(3)) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Color(c)).border(1.dp, Ink.Bg, CircleShape))
        }
    }
}

/** 알갱이나 먼지처럼 질감 세기로 줄일 것이 있나 */
private fun hasTexture(l: Look): Boolean =
    l.grain + l.dust + l.scratch + l.paper + l.leak + l.chroma + l.sharp + l.plate > 0f

/** 색감을 입혀도 얼굴과 손은 원래 색에 가깝게 둘지 */
@Composable
internal fun SkinRow(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(
            value = on, role = Role.Switch, indication = null,
            interactionSource = remember { MutableInteractionSource() }, onValueChange = onChange,
        ).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt("피부색 지키기", Type.Label)
            Txt("얼굴과 손은 원래 색에 가깝게 남겨요", Type.Meta)
        }
        Spacer(Modifier.size(12.dp))
        Switch(on)
    }
}

@Composable
internal fun WarmthSlider(warmth: Float, onWarmth: (Float) -> Unit) {
    Txt("색온도 느낌 " + warmthLabel(warmth), Type.Label)
    ValueSlider(fraction = (warmth + 1f) / 2f, onFraction = { f -> onWarmth(((f * 2f - 1f) * 20f).roundToInt() / 20f) }, modifier = Modifier.semantics { contentDescription = "색온도 느낌" })
    Row(Modifier.fillMaxWidth()) {
        Txt("차갑게", Type.Meta, modifier = Modifier.weight(1f))
        Txt("따뜻하게", Type.Meta)
    }
}

private fun warmthLabel(w: Float): String = when {
    w > 0.02f -> "따뜻하게 " + (w * 100).roundToInt() + "%"
    w < -0.02f -> "차갑게 " + (-w * 100).roundToInt() + "%"
    else -> "그대로"
}

/** 추천 설정 한 줄. 없으면 null */
private fun setupLabel(l: Look): String? {
    val parts = mutableListOf<String>()
    l.mode?.let { parts += CaptureMode.of(it).label + " 모드" }
    l.zoom?.let { parts += zoomLabel(it) }
    l.ratio?.takeIf { l.cinemaRatio == null }?.let { parts += "비율 $it" }
    return if (parts.isEmpty()) null else "추천: " + parts.joinToString(", ")
}
