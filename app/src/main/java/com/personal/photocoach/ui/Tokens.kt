package com.personal.photocoach.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 디자인 토큰. Duo(「발목잡히지마」) 다크 테마의 짜임에, 색만 따뜻한 먹색과 크림색으로 바꿨다(12-22).
 * 색은 여기서만 정한다. 테마는 다크 고정 (카메라 화면이 어두운 바탕이 낫다).
 * 간격 규칙: 4dp 단위(4, 8, 12, 16, 20, 24, 32). 아주 작은 곳만 2dp 단위.
 */
object Ink {
    val Bg = Color(0xFF12100E)
    val Card = Color(0xFF1C1916)
    val Muted = Color(0xFF2A2622)
    val Line = Color(0xFF38332D)

    val Text = Color(0xFFF7F1E8)
    val TextSoft = Color(0xFFB0A79B)
    val TextFaint = Color(0xFFA39A8E)

    /** 화면에서 가장 중요한 단추 하나, 고른 칩 */
    val Primary = Color(0xFFFFE0AD)
    val OnPrimary = Color(0xFF241A0E)
    val Secondary = Color(0xFF3A3024)
    val OnSecondary = Color(0xFFF0DDBD)

    /** 맞췄어요: 초록 모서리, 수평 맞음 */
    val Good = Color(0xFF5FD08F)

    /** 고쳐 볼 것이 있어요: 안내 카드의 왼쪽 점, 기운 수평선 */
    val Warn = Color(0xFFF0B25A)
    val Danger = Color(0xFFFF7B72)

    /** 카메라 위 유리 패널. 뒤가 흐려지지 않는 기기에서도 글이 읽히게 진하게 */
    val Glass = Color(0xFF12100E).copy(alpha = 0.62f)

    /** 카메라 화면 위 안내 카드와 프로 패널. 뒤가 비치지 않는다 */
    val GlassSolid = Card

    /** 고르지 않은 단추의 글자 */
    val TextIdle = Color(0xFFD8CFC3)
    val GlassLine = Color.White.copy(alpha = 0.08f)

    /** 카메라 그림이 놓이는 바탕, 시트 뒤를 덮는 그늘 */
    val Stage = Color.Black

    /** 카메라 그림 위에 긋는 표시와 고른 줄의 옅은 바탕. 쓰는 곳에서 흐리게 한다 */
    val Mark = Color.White

    /** 3분할 격자 */
    val GuideShadow = Color.Black.copy(alpha = 0.45f)
    val Grid = Color.White.copy(alpha = 0.28f)
}

/** 모서리. Duo 의 큰 반지름 + 스쿼클. 아래 큰 단추는 알약 모양 */
object Radii {
    val Card = 28.dp
    val Field = 24.dp
    val Sheet = 38.dp
    val Chip = 20.dp
    const val SMOOTHING = 0.6f
}

/** 한글이 낱말 가운데("보 / 여요")에서 끊기지 않고 띄어 쓴 자리에서 줄이 바뀌게 한다 */
val KoreanWrap = TextStyle(
    localeList = LocaleList("ko-KR"),
    lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase),
)

/**
 * 글자 크기. 애플 HIG 의 글자 단계(기본 17, 가장 작게 11)에 맞췄고, 한글은 획이 많아 줄 사이만 조금 넓다.
 * 화면 글은 모두 왼쪽 정렬, 해요체, 가운뎃점 없이
 */
object Type {
    val Display = TextStyle(color = Ink.Text, fontSize = 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
    val Title = TextStyle(color = Ink.Text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(color = Ink.Text, fontSize = 17.sp, lineHeight = 26.sp)
    val Soft = TextStyle(color = Ink.TextSoft, fontSize = 15.sp, lineHeight = 22.sp)
    val Meta = TextStyle(color = Ink.TextSoft, fontSize = 13.sp, lineHeight = 18.sp)
    val Label = TextStyle(color = Ink.Text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val Section = TextStyle(color = Ink.TextFaint, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)

    /** 카메라 위 숫자 (ISO, 셔터) */
    val Readout = TextStyle(color = Ink.Text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
}
