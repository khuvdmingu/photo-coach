package com.personal.photocoach.camera

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import com.personal.photocoach.coach.Glow

/**
 * 주인공 살리기 (AGSL). 고른 자리는 밝고 따뜻하게, 나머지는 어둡고 차갑게, 발치는 한 번 더 어둡게.
 * 바깥의 보라 조명은 빛깔을 줄인다. 미리보기와 저장이 같은 셰이더를 쓴다.
 */
object SpotShader {
    private const val SRC = """
uniform shader content;
uniform float2 size;
uniform float4 glow;
uniform float power;

half4 main(float2 xy) {
    float3 c = clamp(float3(content.eval(xy).rgb), 0.0, 1.0);
    float2 q = xy / size;
    float m = 1.0 - smoothstep(0.2, 3.4, length((q - glow.xy) / glow.zw));
    float inside = m * power;
    float outside = (1.0 - m) * power;

    float l = dot(c, float3(0.299, 0.587, 0.114));
    float purple = clamp((min(c.r, c.b) - c.g) * 3.0, 0.0, 1.0);
    c = mix(c, float3(l), purple * outside * 0.6);

    float foot = min(glow.y + glow.w, 0.85);
    float low = smoothstep(foot, foot + 0.45, q.y);
    c *= (1.0 - 0.38 * outside) * (1.0 - 0.25 * low * outside);
    c *= mix(float3(1.0), float3(0.94, 1.0, 1.07), outside);

    // 이미 밝은 하늘이나 벽은 더 밝히지 않는다. 밝히면 사람 둘레에 둥근 자국이 보인다
    float bright = smoothstep(0.55, 0.95, dot(c, float3(0.299, 0.587, 0.114)));
    c += c * (1.0 - c) * 0.75 * (1.0 - bright) * inside;
    c *= mix(float3(1.0), float3(1.04, 1.01, 0.95), inside);
    return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
}
"""

    private fun shader(g: Glow, power: Float, w: Float, h: Float) = RuntimeShader(SRC).apply {
        setFloatUniform("size", w, h)
        setFloatUniform("glow", g.x, g.y, g.rx, g.ry)
        setFloatUniform("power", power.coerceIn(0f, 1f))
    }

    fun effect(g: Glow, power: Float, w: Float, h: Float): RenderEffect =
        RenderEffect.createRuntimeShaderEffect(shader(g, power, w, h), "content")

    fun render(src: Bitmap, g: Glow, power: Float): Bitmap =
        LookShader.draw(src, shader(g, power, src.width.toFloat(), src.height.toFloat()))
}
