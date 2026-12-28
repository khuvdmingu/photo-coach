package com.personal.photocoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * 카메라 위 유리 패널.
 * Haze 가 뒤(카메라 화면)를 흐리게 그리고, 그 위에 진한 바탕색을 얹는다.
 * 카메라 미리보기는 TextureView 라서 흐림이 안 잡히는 기기가 있을 수 있다.
 * 그때도 바탕색(Ink.Glass)만으로 글이 읽히게 진하게 잡았다 (폰에서 확인할 것: 지시서 9절).
 */
private fun glassStyle() = HazeStyle(
    backgroundColor = Ink.Bg,
    tint = HazeTint(Ink.Glass),
    blurRadius = 24.dp,
    noiseFactor = 0.08f,
    fallbackTint = HazeTint(Ink.Glass),
)

fun Modifier.glass(haze: HazeState?, shape: Shape, solid: Boolean = false): Modifier {
    val base = this.clip(shape)
    val filled = when {
        solid -> base.background(Ink.Card)
        haze != null -> base.hazeEffect(state = haze, style = glassStyle())
        else -> base.background(Ink.GlassSolid).holdTaps()
    }
    // 투명한 화면의 안내에는 테두리도 두지 않는다
    return if (Ink.plain && !solid && haze == null) filled else filled.border(1.dp, Ink.GlassLine, shape)
}
