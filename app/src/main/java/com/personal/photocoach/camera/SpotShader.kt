package com.personal.photocoach.camera

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import com.personal.photocoach.coach.Glow
import com.personal.photocoach.coach.SpotMood

/**
 * 주인공 살리기 (AGSL). 고른 자리는 밝고 따뜻하게, 나머지는 어둡고 차갑게, 발치는 한 번 더 어둡게.
 * 바깥의 보라 조명은 빛깔을 줄인다. 미리보기와 저장이 같은 셰이더를 쓴다.
 * 영화처럼(film 1)은 먼저 사진 전체의 색을 덜고 대비를 올린 뒤, 둘레를 차갑게 하지 않고 어둡게만 한다.
 */
object SpotShader {
    private const val SRC = """
uniform shader content;
uniform float2 size;
uniform float4 glow;
uniform float power;
uniform float film;

half4 main(float2 xy) {
    float3 c = clamp(float3(content.eval(xy).rgb), 0.0, 1.0);
    float2 q = xy / size;
    float m = 1.0 - smoothstep(0.2, 3.4, length((q - glow.xy) / glow.zw));
    if (film > 0.5) {
        float3 f = mix(float3(dot(c, float3(0.299, 0.587, 0.114))), c, 0.72) * float3(1.055, 1.03, 1.015);
        // 밝은 쪽은 끝까지 곧게 올리지 않고 눕힌다. 햇빛 받은 흰옷의 주름과 살빛이 남는다
        float3 x = f - 0.5;
        f = clamp(0.5 + mix(x * 1.24, (1.0 - exp(-0.9 * max(x, float3(0.0)))) * 1.38, step(float3(0.0), x)), 0.0, 1.0);
        float t = dot(f, float3(0.299, 0.587, 0.114));
        f += mix(float3(0.0, 0.005, -0.027), float3(-0.022, 0.005, 0.022), t);
        c = mix(c, 0.03 + 0.97 * clamp(f, 0.0, 1.0), power);
    }
    float inside = m * power;
    float outside = (1.0 - m) * power;

    float l = dot(c, float3(0.299, 0.587, 0.114));
    float purple = clamp((min(c.r, c.b) - c.g) * 3.0, 0.0, 1.0);
    c = mix(c, float3(l), purple * outside * 0.6 * (1.0 - film));

    float foot = min(glow.y + glow.w, 0.85);
    float low = smoothstep(foot, foot + 0.45, q.y);
    c *= (1.0 - mix(0.38, 0.45, film) * outside) * (1.0 - 0.25 * low * outside);
    c *= mix(float3(1.0), mix(float3(0.94, 1.0, 1.07), float3(1.02, 1.0, 0.97), film), outside);

    // 이미 밝은 하늘이나 벽은 더 밝히지 않는다. 밝히면 사람 둘레에 둥근 자국이 보인다
    float bright = smoothstep(0.55, 0.95, dot(c, float3(0.299, 0.587, 0.114)));
    c += c * (1.0 - c) * 0.75 * (1.0 - bright) * inside;
    c += c * float3(0.04, 0.01, -0.05) * inside * mix(float3(1.0), 1.0 - c, film);
    return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
}
"""

    private fun RuntimeShader.setParams(g: Glow, power: Float, mood: SpotMood, w: Float, h: Float): RuntimeShader = apply {
        setFloatUniform("size", w, h)
        setFloatUniform("glow", g.x, g.y, g.rx, g.ry)
        setFloatUniform("power", power.coerceIn(0f, 1f))
        setFloatUniform("film", if (mood == SpotMood.FILM) 1f else 0f)
    }

    /** 화면에 보일 때 다시 쓰는 하나. 서서히 밝아지는 동안 매 프레임 새로 만들지 않는다. 메인에서만 부른다 */
    private val live by lazy { RuntimeShader(SRC) }

    fun effect(g: Glow, power: Float, mood: SpotMood, w: Float, h: Float): RenderEffect =
        RenderEffect.createRuntimeShaderEffect(live.setParams(g, power, mood, w, h), "content")

    fun render(src: Bitmap, g: Glow, power: Float, mood: SpotMood): Bitmap =
        LookShader.draw(src, RuntimeShader(SRC).setParams(g, power, mood, src.width.toFloat(), src.height.toFloat()))
}
