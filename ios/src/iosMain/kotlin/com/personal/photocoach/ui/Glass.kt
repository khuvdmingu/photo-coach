package com.personal.photocoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** 카메라 위 유리 시트. 안드로이드판 ui/Glass.kt 와 같은 값이고, Haze 판이 달라 부르는 법만 다르다 */
private fun glassStyle() = HazeBlurStyle {
    blurRadius(24.dp)
    noiseFactor(0.08f)
    backgroundColor(Ink.Bg)
    colorEffects(listOf(HazeColorEffect.tint(Ink.Glass)))
}

fun Modifier.glass(haze: HazeState?, shape: Shape, solid: Boolean = false): Modifier {
    val base = this.clip(shape)
    val filled = when {
        solid -> base.background(Ink.Card)
        haze != null -> base.hazeBlur(HazeInput.Sources(haze), glassStyle())
        else -> base.background(Ink.GlassSolid).holdTaps()
    }
    return filled.border(1.dp, Ink.GlassLine, shape)
}

/** 시트가 듀오의 옆 띠(시각, 배터리, 버튼 줄)를 덮지 않게 한다. 셔터가 띠보다 조금 넓어서 4 더 띄운다 */
@Composable
fun Modifier.besideStrip(start: Boolean = true, end: Boolean = true): Modifier {
    val edge = WindowInsets.safeDrawing.asPaddingValues()
    fun gap(d: Dp) = if (d >= 72.dp) d + 4.dp else d
    return padding(
        start = if (start) gap(edge.calculateLeftPadding(LayoutDirection.Ltr)) else 0.dp,
        end = if (end) gap(edge.calculateRightPadding(LayoutDirection.Ltr)) else 0.dp,
    )
}

/** 시트의 아래 여백. 홈 막대가 있으면 그만큼만, 없으면 20 */
@Composable
fun Modifier.sheetBottom(): Modifier = windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(0.dp, 0.dp, 0.dp, 20.dp)))
