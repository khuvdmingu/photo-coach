package com.personal.photocoach.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.photocoach.camera.Pen

/**
 * 디자인 토큰. Duo(「발목잡히지마」) 다크 테마의 짜임에, 색만 따뜻한 먹색과 크림색으로 바꿨다(12-22).
 * 색은 여기서만 정한다. 테마는 다크 고정 (카메라 화면이 어두운 바탕이 낫다).
 * 간격 규칙: 4dp 단위(4, 8, 12, 16, 20, 24, 32). 아주 작은 곳만 2dp 단위.
 */
object Ink {
    /** 화면 모양 '투명한 화면'(12-28 사용자 요청): 앱의 색을 모두 흰색과 회색으로 바꾼다. 찍은 사진과 색감 그림의 색은 그대로다 */
    var plain by mutableStateOf(false)

    private fun pick(warm: Long, gray: Long) = Color(if (plain) gray else warm)

    val Bg get() = pick(0xFF12100E, 0xFF0E0E0E)
    val Card get() = pick(0xFF1C1916, 0xFF1A1A1A)
    val Muted get() = pick(0xFF2A2622, 0xFF272727)
    val Line get() = pick(0xFF38332D, 0xFF3A3A3A)

    val Text get() = pick(0xFFF7F1E8, 0xFFFFFFFF)
    val TextSoft get() = pick(0xFFB0A79B, 0xFFABABAB)
    val TextFaint get() = pick(0xFFA39A8E, 0xFF9E9E9E)

    /** 화면에서 가장 중요한 단추 하나, 고른 칩 */
    val Primary get() = pick(0xFFFFE0AD, 0xFFFFFFFF)
    val OnPrimary get() = pick(0xFF241A0E, 0xFF111111)
    val Secondary get() = pick(0xFF3A3024, 0xFF333333)
    val OnSecondary get() = pick(0xFFF0DDBD, 0xFFFFFFFF)

    /** 맞췄어요: 초록 모서리, 수평 맞음 */
    val Good get() = pick(0xFF5FD08F, 0xFFFFFFFF)

    /** 고쳐 볼 것이 있어요: 안내 카드의 왼쪽 점, 기운 수평선 */
    val Warn get() = pick(0xFFF0B25A, 0xFFBDBDBD)
    val Danger = Color(0xFFFF7B72)

    /** 시트의 유리. 하얀 하늘이나 창을 겨눠도 옅은 설명 글이 4.5:1 로 읽히는 만큼 진하다 (PlainInkTest) */
    val Glass get() = Bg.copy(alpha = 0.86f)

    /** 카메라 화면 위 안내 카드와 프로 패널. 투명한 화면이 아니면 뒤가 비치지 않는다. 투명할 때의 진하기는 하얀 장면 위에서 옅은 설명 글까지 4.5:1 로 읽히는 만큼 */
    val GlassSolid get() = if (plain) Color.Black.copy(alpha = 0.8f) else Card

    /** 카메라 화면 위 버튼과 띠의 바탕. 투명할 때의 진하기는 하얀 장면 위의 흰 글이 4.5:1 로 읽히는 만큼. 그래서 이 위에는 흰 글만 쓴다. 검은 자리에서는 아예 보이지 않는다 */
    val Over get() = if (plain) Color.Black.copy(alpha = 0.55f) else Muted

    /** 고르지 않은 단추의 글자 */
    val TextIdle get() = pick(0xFFD8CFC3, 0xFFD6D6D6)
    val GlassLine = Color.White.copy(alpha = 0.08f)

    /** 카메라 그림이 놓이는 바탕, 시트 뒤를 덮는 그늘 */
    val Stage = Color.Black

    /** 카메라 그림 위에 긋는 표시와 고른 줄의 옅은 바탕. 쓰는 곳에서 흐리게 한다 */
    val Mark = Color.White

    /** 3분할 격자 */
    val GuideShadow = Color.Black.copy(alpha = 0.45f)
    val Grid = Color.White.copy(alpha = 0.28f)
}

/** 저장하는 사진에 남는 색: 날짜 도장, 결과 카드, 영상 제목. 화면 모양을 바꿔도 사진은 달라지지 않게 고정한다 */
object Photo {
    val Stamp = Color(0xFFF0B25A)
    val Paper = Color(0xFFF7F1E8)
    val Small = Color(0xFF3A3024)
    val Big = Color(0xFF241A0E)

    /** 선 그림의 펜. 흰 펜은 종이([paper]) 위에서 보이지 않아 검은 펜으로 그린다 */
    fun pen(pen: Pen, paper: Boolean): Color = when (pen) {
        Pen.ORANGE -> Color(0xFFE85D04)
        Pen.CREAM -> if (paper) Big else Paper
        Pen.INK -> Big
        Pen.PINK -> Color(0xFFE0527A)
        Pen.BLUE -> Color(0xFF2D6CDF)
    }
}

/**
 * 모서리. Duo 의 큰 반지름 + 스쿼클. 큰 것 안에 든 것일수록 작다. 버튼과 칩, 띠는 알약 모양이라 값이 없다.
 * 새 화면에서도 숫자를 바로 적지 않고 여기서 역할로 고른다
 */
object Radii {
    /** 시트 */
    val Sheet = 38.dp
    /** 화면에 바로 놓이는 카드, 틀 */
    val Card = 28.dp
    /** 카메라 위 안내 카드, 시트 안의 큰 사진 */
    val Field = 24.dp
    /** 목록의 그림, 고르는 칸, 글 쓰는 칸처럼 카드나 시트 안에 드는 것 */
    val Item = 16.dp
    /** 48dp 안팎의 작은 사진 */
    val Thumb = 12.dp
    const val SMOOTHING = 0.6f
}

/** 한글이 낱말 가운데("보 / 여요")에서 끊기지 않고 띄어 쓴 자리에서 줄이 바뀌게 한다 */
val KoreanWrap = TextStyle(
    localeList = LocaleList("ko-KR"),
    lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase),
)

/** [text], [soft], [faint] 만 다른 글자 한 벌 */
private class TypeSet(text: Color, soft: Color, faint: Color) {
    val Display = TextStyle(color = text, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
    val Title = TextStyle(color = text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(color = text, fontSize = 17.sp, lineHeight = 26.sp)
    val Soft = TextStyle(color = soft, fontSize = 15.sp, lineHeight = 22.sp)
    val Meta = TextStyle(color = soft, fontSize = 13.sp, lineHeight = 18.sp)
    val Label = TextStyle(color = text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val Section = TextStyle(color = faint, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)

    /** 카메라 위 숫자 (ISO, 셔터) */
    val Readout = TextStyle(color = text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
}

/**
 * 글자 크기. 애플 HIG 의 글자 단계(기본 17, 가장 작게 11)에 맞췄고, 한글은 획이 많아 줄 사이만 조금 넓다.
 * 화면 글은 모두 왼쪽 정렬, 해요체, 가운뎃점 없이
 */
object Type {
    private val warm = TypeSet(Color(0xFFF7F1E8), Color(0xFFB0A79B), Color(0xFFA39A8E))
    private val gray = TypeSet(Color.White, Color(0xFFABABAB), Color(0xFF9E9E9E))
    private val now get() = if (Ink.plain) gray else warm

    val Display get() = now.Display
    val Title get() = now.Title
    val Body get() = now.Body
    val Soft get() = now.Soft
    val Meta get() = now.Meta
    val Label get() = now.Label
    val Section get() = now.Section
    val Readout get() = now.Readout
}
