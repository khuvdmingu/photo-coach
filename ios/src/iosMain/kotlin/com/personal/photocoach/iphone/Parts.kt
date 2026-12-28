package com.personal.photocoach.iphone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.personal.photocoach.camera.Comparison
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.coach.Lesson
import com.personal.photocoach.coach.shutterText
import com.personal.photocoach.data.LabelStyle
import com.personal.photocoach.data.Look
import com.personal.photocoach.data.Term
import com.personal.photocoach.device.zoomLabel
import com.personal.photocoach.ui.Ic
import com.personal.photocoach.ui.Icon
import com.personal.photocoach.ui.Ink
import com.personal.photocoach.ui.LinkButton
import com.personal.photocoach.ui.Radii
import com.personal.photocoach.ui.SheetHead
import com.personal.photocoach.ui.SquircleShape
import com.personal.photocoach.ui.Stamp
import com.personal.photocoach.ui.Txt
import com.personal.photocoach.ui.Type
import com.personal.photocoach.ui.VGap
import com.personal.photocoach.ui.press
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect

/** 카메라 프레임에 색감 셰이더를 입혀 그린다. 새 프레임이 오면 그리기만 다시 한다 */
@Composable
internal fun Preview(hub: Hub, params: LookParams, seed: () -> Float, comparison: Comparison?, modifier: Modifier) {
    Canvas(modifier) {
        val image = hub.frame.value ?: return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val content = cover(image, w, h)
        val shader = if (params.isIdentity) content else LookShader.forPreview(params, w, h, seed(), comparison).over(content)
        val paint = Paint()
        paint.shader = shader
        drawIntoCanvas { it.skiaCanvas.drawRect(Rect.makeWH(w, h), paint) }
        paint.close()
        if (shader !== content) shader.close()
        content.close()
    }
}

/** 색감 버튼: 지금 색감의 우표를 보여 준다. 글자는 [labels] 설정대로 */
@Composable
internal fun LookButton(look: Look?, active: Boolean, labels: LabelStyle, plain: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val now = look?.takeIf { active }
    if (plain) {
        // 투명한 화면: 색 있는 우표 대신 아이콘만. 입혀 둔 것이 있으면 아래에 점 하나
        Box(
            modifier.semantics { contentDescription = if (now != null) "색감 고르기. 지금 " + now.title else "색감 고르기" }
                .press(onClick).size(52.dp).clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Ic.Palette, tint = Ink.Text, size = 24.dp)
            if (active) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(4.dp).clip(CircleShape).background(Ink.Text))
        }
        return
    }
    val showText = labels == LabelStyle.BOTH || labels == LabelStyle.FEW && now != null
    Row(
        modifier.semantics { contentDescription = if (now != null) "색감 고르기. 지금 " + now.title else "색감 고르기" }
            .press(onClick).height(52.dp).clip(CircleShape).background(Ink.Muted).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (now != null) Stamp(now, Modifier.size(width = 48.dp, height = 40.dp), scene = true)
        else Box(Modifier.size(width = 48.dp, height = 40.dp), contentAlignment = Alignment.Center) { Icon(Ic.Palette, tint = Ink.Text, size = 22.dp) }
        if (showText) {
            Spacer(Modifier.width(8.dp))
            Txt(now?.title?.substringAfter(" ") ?: "색감", Type.Label, Modifier.weight(1f, fill = false), color = Ink.Text, maxLines = 1)
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** 방금 찍은 사진과, 찍는 순간의 안내와 빛 */
internal class Taken(val image: ImageBitmap?, val zoom: Float, val look: String, val lesson: Lesson)

/** 돌아보기 카드. 안드로이드판 ui/FramingGuide.kt 의 ShotCard 에서 구도 안내와 주인공 살리기를 뺀 것 */
@Composable
internal fun ColumnScope.TakenCard(
    shot: Taken,
    words: Map<String, String>,
    term: Term?,
    numbers: Boolean,
    close: () -> Unit,
    onTerm: (Term) -> Unit,
    photos: () -> Unit,
) {
    SheetHead("돌아보기", close)
    shot.image?.let { bitmap ->
        Image(
            bitmap, "방금 찍은 사진",
            Modifier.align(Alignment.CenterHorizontally).heightIn(max = 240.dp).aspectRatio(bitmap.width.toFloat() / bitmap.height)
                .clip(SquircleShape(Radii.Field, Radii.SMOOTHING)),
        )
    }
    VGap(12.dp)
    val l = shot.lesson
    if (l.good) {
        Txt(words.getValue("good"), Type.Body)
        VGap(12.dp)
    }
    val head = l.head
    val tip = l.tip
    if (head != null && tip != null) {
        Txt(words.getValue(head), Type.Label, color = Ink.TextSoft)
        VGap(4.dp)
        Txt(tip, Type.Body)
        if (l.why.isNotBlank()) {
            VGap(4.dp)
            Txt(l.why, Type.Soft)
        }
        if (term != null) Row(Modifier.offset(x = (-12).dp)) { LinkButton(term.name + " 알아보기", color = Ink.Primary) { onTerm(term) } }
        VGap(8.dp)
    }
    val light = listOfNotNull(l.light, "slow".takeIf { l.slow }).joinToString(" ") { words.getValue(it) }
    if (light.isNotBlank()) {
        Txt("찍을 때의 빛", Type.Label, color = Ink.TextSoft)
        VGap(4.dp)
        Txt(light, Type.Soft)
        VGap(12.dp)
    }
    val facts = listOfNotNull(
        zoomLabel(shot.zoom), shot.look,
        l.iso?.takeIf { numbers }?.let { "ISO $it" },
        l.exposureNs?.takeIf { numbers }?.let { shutterText(it) },
    )
    Txt(facts.joinToString(", "), Type.Meta)
    VGap(8.dp)
    Row(Modifier.align(Alignment.End)) { LinkButton("사진 앱에서 보기", onClick = photos) }
}

