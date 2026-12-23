package com.personal.photocoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** 카메라 위 유리 시트. 안드로이드판 ui/Glass.kt 와 같은 값이고, Haze 판이 달라 부르는 법만 다르다 */
private val GlassStyle = HazeBlurStyle {
    blurRadius(24.dp)
    noiseFactor(0.08f)
    backgroundColor(Ink.Bg)
    colorEffects(listOf(HazeColorEffect.tint(Ink.Glass)))
}

fun Modifier.glass(haze: HazeState?, shape: Shape, solid: Boolean = false): Modifier {
    val base = this.clip(shape)
    val filled = when {
        solid -> base.background(Ink.Card)
        haze != null -> base.hazeBlur(HazeInput.Sources(haze), GlassStyle)
        else -> base.background(Ink.GlassSolid)
    }
    return filled.border(1.dp, Ink.GlassLine, shape)
}
