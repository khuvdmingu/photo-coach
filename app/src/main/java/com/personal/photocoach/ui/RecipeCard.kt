package com.personal.photocoach.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.personal.photocoach.coach.PhotoMeta
import com.personal.photocoach.coach.Recipe
import com.personal.photocoach.coach.RecipeStep
import com.personal.photocoach.coach.metaLine

class PickedPhoto(val uri: Uri, val meta: PhotoMeta, val recipe: Recipe)

/** 고른 사진의 촬영 값을 풀어 주고, 카메라를 그 느낌에 맞춘다 */
@Composable
fun ColumnScope.RecipeCard(
    photo: PickedPhoto,
    words: Map<String, String>,
    /** 심화 단계에서만 숫자 그대로 넣기를 보여 준다 */
    numbers: Boolean,
    onTerm: (String) -> Unit,
    onFeel: () -> Unit,
    onExact: () -> Unit,
    onOther: () -> Unit,
    onClose: () -> Unit,
) {
    val r = photo.recipe
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt("이 사진처럼 찍기", Type.Title, Modifier.weight(1f))
        LinkButton("닫기", color = Ink.TextSoft, onClick = onClose)
    }
    VGap(8.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        val image by rememberPhoto(photo.uri, 360)
        image?.let {
            Image(it, "고른 사진", Modifier.size(72.dp).clip(SquircleShape(16.dp, Radii.SMOOTHING)), contentScale = ContentScale.Crop)
            HGap(12.dp)
        }
        Column(Modifier.weight(1f)) {
            if (photo.meta.camera.isNotBlank()) Txt(photo.meta.camera, Type.Label, maxLines = 1)
            Txt(if (photo.meta.isEmpty) words.getValue("empty") else metaLine(photo.meta), Type.Soft)
        }
    }
    VGap(16.dp)
    if (!photo.meta.isEmpty) {
        if (r.changes.isNotEmpty()) {
            Txt(words.getValue("changes"), Type.Label, color = Ink.TextSoft)
            for (s in r.changes) StepRow(s, words, onTerm)
            VGap(8.dp)
        } else {
            Txt(words.getValue("nothing"), Type.Body)
            VGap(12.dp)
        }
        if (r.notes.isNotEmpty()) {
            Txt(words.getValue("notes"), Type.Label, color = Ink.TextSoft)
            for (s in r.notes) StepRow(s, words, onTerm)
            VGap(8.dp)
        }
        Txt(words.getValue("color"), Type.Meta)
        VGap(12.dp)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        // '값이 없어요' 라고 한 사진(밝기 보정, 플래시만 남은 것)에서 몰래 바꾸지 않게 바꿀 목록을 보인 때만
        val canFeel = !photo.meta.isEmpty && r.changes.isNotEmpty()
        if (canFeel) PillButton("느낌 맞추기", tone = Tone.PRIMARY, height = 48.dp, onClick = onFeel)
        // 버튼 하나만 있을 때는 글자가 왼쪽 줄에 맞게 안쪽 여백만큼 당긴다
        Row(if (!canFeel) Modifier.offset(x = (-12).dp) else Modifier) { LinkButton("다른 사진 고르기", onClick = onOther) }
    }
    if (numbers && r.exact != null) {
        VGap(12.dp)
        Hairline()
        VGap(12.dp)
        Txt(words.getValue("exact"), Type.Soft)
        VGap(8.dp)
        PillButton("ISO와 셔터를 숫자 그대로", height = 48.dp, onClick = onExact)
    }
}

@Composable
private fun StepRow(s: RecipeStep, words: Map<String, String>, onTerm: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(words.getValue(s.key).replace("{v}", s.value), Type.Body, Modifier.weight(1f))
        s.term?.let { id -> InfoDot { onTerm(id) } }
    }
}
