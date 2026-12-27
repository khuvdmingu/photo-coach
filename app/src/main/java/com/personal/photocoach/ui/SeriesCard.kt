package com.personal.photocoach.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

/** 자리를 바꿔 더 찍기: 같은 주인공을 거리, 방향, 높이만 바꿔 세 장 더 찍는다. 문장은 tips.json 의 series */
object Series {
    val steps = listOf("near", "side", "height")
    val all = listOf("first") + steps

    /**
     * 저장이 끝난 사진을 넣을 묶음. [atShot] 은 셔터를 누를 때의 묶음, [now] 는 지금 묶음.
     * 묶음을 시작하기 전에 찍은 사진이나 그만둔 뒤에 끝난 사진은 넣지 않는다 (null)
     */
    fun <T> joining(atShot: List<T>?, now: List<T>?): List<T>? = now?.takeIf { it === atShot }

    /** [taken] 은 지금까지 모은 장수. 첫 장은 돌아보던 사진이라 1 부터 센다 */
    fun say(words: Map<String, String>, taken: Int): String {
        val at = (taken - 1).coerceIn(steps.indices)
        return "${steps.size}장 가운데 ${at + 1}번째. " + words.getValue(steps[at])
    }
}

/** 처음 사진과 자리를 바꿔 찍은 셋을 나란히 본다. 마음에 드는 것을 누르면 자리가 바꾼 것을 말해 준다 */
@Composable
fun ColumnScope.SeriesCard(shots: List<Uri>, words: Map<String, String>, onGallery: (Uri) -> Unit, onClose: () -> Unit) {
    val shape = remember { SquircleShape(16.dp, Radii.SMOOTHING) }
    var liked by remember(shots) { mutableIntStateOf(-1) }
    val images = shots.map { rememberPhoto(it, 720).value }
    // 네 장을 같은 크기로 놓아야 비교가 된다. 처음 사진의 모양을 따른다
    val ratio = images.firstOrNull()?.let { it.width.toFloat() / it.height } ?: 0.75f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(words.getValue("title"), Type.Title, Modifier.weight(1f))
        LinkButton("닫기", color = Ink.TextSoft, onClick = onClose)
    }
    VGap(4.dp)
    Txt(words.getValue("ask"), Type.Soft)
    for (row in shots.indices.chunked(2)) {
        VGap(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in row) {
                val on = liked == i
                val name = words.getValue(Series.all[i] + "_name")
                Column(Modifier.weight(1f).semantics { selected = on }.press { liked = i }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(shape).background(Ink.Muted)
                        .then(if (on) Modifier.border(3.dp, Ink.Good, shape) else Modifier)) {
                        images[i]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    }
                    VGap(4.dp)
                    Txt(name, Type.Label, color = if (on) Ink.Good else Ink.Text)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    if (liked >= 0) {
        VGap(12.dp)
        Txt(words.getValue(Series.all[liked] + "_why"), Type.Body, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Row(Modifier.offset(x = (-12).dp)) { LinkButton("갤러리에서 보기") { onGallery(shots[liked]) } }
    }
}
