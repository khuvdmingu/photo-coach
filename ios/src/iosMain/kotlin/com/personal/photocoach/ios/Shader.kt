package com.personal.photocoach.ios

import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Shader

/** 색 표 그림을 읽는 셰이더 */
class BitmapShader(val skia: Shader)

/**
 * 안드로이드 RuntimeShader 의 대역. 안드로이드(AGSL)와 아이폰(SkSL)은 둘 다 Skia 라서 셰이더 글이 똑같이 돈다.
 * 안드로이드에서는 화면이 'content' 로 저절로 들어오지만 여기서는 [over] 로 직접 넣는다.
 */
class RuntimeShader(source: String) {
    private val effect = RuntimeEffect.makeForShader(source)
    private val values = RuntimeShaderBuilder(effect)

    fun setFloatUniform(name: String, a: Float) = values.uniform(name, a)
    fun setFloatUniform(name: String, a: Float, b: Float) = values.uniform(name, a, b)
    fun setFloatUniform(name: String, a: Float, b: Float, c: Float) = values.uniform(name, a, b, c)
    fun setFloatUniform(name: String, a: Float, b: Float, c: Float, d: Float) = values.uniform(name, a, b, c, d)
    fun setInputBuffer(name: String, shader: BitmapShader) = values.child(name, shader.skia)

    /** [content] 위에 색감을 입힌 셰이더. 다 쓰면 close 한다 */
    fun over(content: Shader): Shader {
        values.child("content", content)
        return values.makeShader()
    }
}
