package com.personal.photocoach.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.data.Look
import kotlin.math.roundToInt

/** 띠에 놓는 차례: 원래 색(null), 즐겨찾기, 지금 장면에 어울리는 것, 나머지는 묶음과 해 순서 */
fun stripOrder(looks: List<Look>, favorites: List<String>, picks: List<String>): List<Look?> {
    val byId = looks.associateBy { it.id }
    val rest = looks.sortedWith(compareBy({ it.group }, { it.year }))
    return listOf<Look?>(null) + ((favorites + picks).mapNotNull { byId[it] } + rest).distinctBy { it.id }
}

/** 화면을 옆으로 밀었을 때의 다음 색감. 끝에서는 그대로 있는다 */
fun nextLook(order: List<Look?>, now: Look?, step: Int): Look? {
    val at = order.indexOfFirst { it?.id == now?.id }.coerceAtLeast(0)
    return order[(at + step).coerceIn(order.indices)]
}

/** 카메라 화면을 가리지 않고 색감을 고르는 띠. 떠 있는 동안에도 찍을 수 있다. 폰을 가로로 들면([quarter]) 칸을 바로 세운다 */
@Composable
fun LookStrip(
    order: List<Look?>, current: Look?, amount: Float, quarter: Int,
    onPick: (Look?) -> Unit, onAmount: (Float) -> Unit, onAll: () -> Unit, onClose: () -> Unit,
) {
    val state = rememberLazyListState()
    LaunchedEffect(current?.id) {
        val at = order.indexOfFirst { it?.id == current?.id }
        // 고른 칸의 앞 칸도 조금 보이게
        if (at >= 0) state.animateScrollToItem((at - 1).coerceAtLeast(0))
    }
    Column(Modifier.fillMaxWidth().background(if (Ink.plain) Ink.GlassSolid else Ink.Bg)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (current != null) {
                Txt("세기 " + (amount * 100).roundToInt() + "%", Type.Meta, Modifier.width(72.dp), maxLines = 1)
                Box(Modifier.weight(1f)) { ValueSlider(amount, onAmount, Modifier.semantics { contentDescription = "색감 세기" }) }
            } else Txt("화면을 옆으로 밀어도 넘어가요", Type.Meta, Modifier.weight(1f), maxLines = 1)
            LinkButton("전체 목록", onClick = onAll)
            LinkButton("닫기", color = Ink.TextSoft, onClick = onClose)
        }
        LazyRow(Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(order, key = { _, l -> l?.id ?: "none" }) { _, l ->
                LookCell(l, l?.id == current?.id, Modifier.rotateLayout(quarter), lines = 1) { onPick(l) }
            }
        }
    }
}

/** 옆으로 미는 줄의 한 칸: 장면 우표와 이름. [look] 이 null 이면 원래 색. [thumb] 가 있으면 우표 대신 그것 */
@Composable
internal fun LookCell(look: Look?, on: Boolean, modifier: Modifier = Modifier, lines: Int = 2, thumb: ImageBitmap? = null, onPick: () -> Unit) {
    val shape = remember { SquircleShape(Radii.Item, Radii.SMOOTHING) }
    Column(
        modifier.semantics {
            selected = on
            contentDescription = look?.title ?: "원래 색"
        }.press(onPick).width(88.dp).clip(shape)
            .background(if (on) Ink.Secondary else Color.Transparent)
            .then(if (on) Modifier.border(1.dp, Ink.Primary, shape) else Modifier)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val size = Modifier.size(width = 68.dp, height = 52.dp)
        if (thumb != null) Image(thumb, null, size.clip(shape), contentScale = ContentScale.Crop)
        else if (look != null) Stamp(look, size, scene = true)
        else Box(size.clip(shape).background(Ink.Muted), contentAlignment = Alignment.Center) { Icon(Ic.PhotoCamera, tint = Ink.TextSoft) }
        VGap(4.dp)
        Txt(look?.shortTitle ?: "원래 색", Type.Meta.copy(fontSize = 12.sp, lineHeight = 16.sp), Modifier.heightIn(min = (16 * lines).dp),
            color = if (on) Ink.Primary else Ink.Text, maxLines = lines)
    }
}
