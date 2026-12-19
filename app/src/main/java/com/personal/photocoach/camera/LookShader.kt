package com.personal.photocoach.camera

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.hardware.HardwareBuffer
import android.media.ImageReader
import com.personal.photocoach.data.Look

/** 지금 입힐 색: 색감 + 세기 + 따뜻하게/차갑게 */
data class LookParams(val look: Look?, val amount: Float, val warmth: Float) {
    /** 아무것도 안 바꾸면 셰이더를 끈다 */
    val isIdentity: Boolean get() = (look == null || amount <= 0.001f) && kotlin.math.abs(warmth) < 0.001f
}

/**
 * 색감 셰이더 (AGSL, 안드로이드 13+).
 * 미리보기는 Compose graphicsLayer 의 RenderEffect 로, 저장할 사진은 같은 셰이더를 HardwareRenderer 로 한 번 더 돌린다.
 * 그래서 화면에서 본 색과 저장된 색이 같다. 크기에 따라 달라지는 값(알갱이, 흐림)은 높이 1000 픽셀 기준으로 맞춘다.
 *
 * 순서: 부드럽게(흐림) → 붉은 번짐 → 색 행렬(채도, 흑백, 색 씌우기) → 빨강만 남기기 → 따뜻하게 → 대비
 *       → 밝은 곳, 어두운 곳 색 → 바랜 검정, 눌린 흰색 → 비네팅 → 알갱이 → 세기만큼 섞기
 */
object LookShader {
    private const val SRC = """
uniform shader content;
uniform float2 size;
uniform float4 mr;
uniform float4 mg;
uniform float4 mb;
uniform float4 tone;
uniform float4 shadowT;
uniform float4 highT;
uniform float4 fx;
uniform float4 fx2;

float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float luma(float3 c) {
    return dot(c, float3(0.299, 0.587, 0.114));
}

half4 main(float2 xy) {
    float3 orig = float3(content.eval(xy).rgb);
    float3 c = orig;

    if (fx2.x > 0.5) {
        float3 acc = c * 2.0;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398;
            acc += float3(content.eval(xy + float2(cos(a), sin(a)) * fx2.x).rgb);
        }
        c = acc / 10.0;
    }

    if (fx2.y > 0.01) {
        float r = size.y * 0.012;
        float glow = 0.0;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398 + 0.39;
            float3 s = float3(content.eval(xy + float2(cos(a), sin(a)) * r).rgb);
            glow += max(luma(s) - 0.72, 0.0);
        }
        c += fx2.y * (glow / 8.0) * 3.0 * float3(1.0, 0.35, 0.15);
    }

    float3 base = c;
    c = float3(dot(mr.rgb, base) + mr.a, dot(mg.rgb, base) + mg.a, dot(mb.rgb, base) + mb.a);

    if (fx2.z > 0.01) {
        float red = clamp((base.r - max(base.g, base.b)) * 3.0 - 0.15, 0.0, 1.0);
        c = mix(c, base, red * fx2.z);
    }

    c *= float3(1.0 + highT.a * 0.12, 1.0 + highT.a * 0.02, 1.0 - highT.a * 0.12);
    c = (c - 0.5) * tone.x + 0.5;
    c = clamp(c, 0.0, 1.0);

    float l = luma(c);
    c += shadowT.rgb * (1.0 - l) * shadowT.a + highT.rgb * l * shadowT.a;
    c = mix(float3(tone.y), float3(1.0 - tone.z), clamp(c, 0.0, 1.0));

    float2 asp = float2(size.x / size.y, 1.0);
    float2 uv = (xy / size - 0.5) * asp;
    float d = length(uv) / length(0.5 * asp);
    c *= 1.0 - fx.x * smoothstep(0.35, 1.05, d);

    if (fx.y > 0.001) {
        float2 gp = floor(xy / max(fx.z, 1.0));
        float n = hash(gp + fx2.w) - 0.5;
        float3 ng = float3(n);
        if (fx.w > 0.01) {
            float3 nc = float3(hash(gp + fx2.w + 17.0), hash(gp + fx2.w + 41.0), hash(gp + fx2.w + 73.0)) - 0.5;
            ng = mix(ng, nc, fx.w);
        }
        c += ng * fx.y * (1.2 - abs(l - 0.5));
    }

    c = mix(orig, clamp(c, 0.0, 1.0), tone.w);
    return half4(half3(c), 1.0);
}
"""

    private fun newShader() = RuntimeShader(SRC)

    /** 미리보기에서 매번 새로 만들지 않게 하나를 다시 쓴다 (값만 바꿔 새 RenderEffect 를 만든다) */
    private val preview by lazy { newShader() }

    private fun RuntimeShader.setParams(p: LookParams, w: Float, h: Float, seed: Float) {
        val look = p.look
        val unit = h / 1000f
        setFloatUniform("size", w, h)
        val m = look?.matrix() ?: floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f)
        setFloatUniform("mr", m[0], m[1], m[2], m[3])
        setFloatUniform("mg", m[4], m[5], m[6], m[7])
        setFloatUniform("mb", m[8], m[9], m[10], m[11])
        val amount = if (look == null) 1f else p.amount.coerceIn(0f, 1f)
        setFloatUniform("tone", look?.contrast ?: 1f, look?.lift ?: 0f, look?.roll ?: 0f, amount)
        val sh = look?.shadow ?: listOf(0f, 0f, 0f)
        val hi = look?.highlight ?: listOf(0f, 0f, 0f)
        setFloatUniform("shadowT", sh[0], sh[1], sh[2], look?.split ?: 0f)
        setFloatUniform("highT", hi[0], hi[1], hi[2], p.warmth.coerceIn(-1f, 1f))
        setFloatUniform(
            "fx",
            look?.vignette ?: 0f,
            look?.grain ?: 0f,
            ((look?.grainSize ?: 1f) * unit).coerceAtLeast(1f),
            look?.grainColor ?: 0f,
        )
        setFloatUniform("fx2", (look?.soft ?: 0f) * unit, look?.halation ?: 0f, look?.keepRed ?: 0f, seed)
    }

    /** 미리보기용. [seed] 를 조금씩 바꾸면 알갱이가 필름처럼 움직인다 */
    fun previewEffect(p: LookParams, w: Float, h: Float, seed: Float): RenderEffect {
        val s = preview
        s.setParams(p, w, h, seed)
        return RenderEffect.createRuntimeShaderEffect(s, "content")
    }

    /**
     * 저장할 사진에 같은 색을 입힌다. GPU 로 한 번 그린 뒤 보통 비트맵으로 돌려준다.
     * 사진 한 장(약 1200만 화소) 기준 1초 안팎.
     */
    fun render(src: Bitmap, p: LookParams): Bitmap {
        val w = src.width
        val h = src.height
        val reader = ImageReader.newInstance(
            w, h, PixelFormat.RGBA_8888, 1,
            HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT,
        )
        val node = RenderNode("look")
        val renderer = HardwareRenderer()
        var out: Bitmap? = null
        try {
            node.setPosition(0, 0, w, h)
            val shader = newShader()
            shader.setParams(p, w.toFloat(), h.toFloat(), 0f)
            node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
            val canvas = node.beginRecording()
            canvas.drawBitmap(src, 0f, 0f, null)
            node.endRecording()
            renderer.setSurface(reader.surface)
            renderer.setContentRoot(node)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val image = reader.acquireNextImage() ?: error("셰이더 결과가 없어요")
            try {
                val hb = image.hardwareBuffer ?: error("버퍼가 없어요")
                try {
                    val hw = Bitmap.wrapHardwareBuffer(hb, ColorSpace.get(ColorSpace.Named.SRGB)) ?: error("비트맵을 못 만들었어요")
                    out = hw.copy(Bitmap.Config.ARGB_8888, false)
                } finally {
                    hb.close()
                }
            } finally {
                image.close()
            }
        } finally {
            renderer.destroy()
            node.discardDisplayList()
            reader.close()
        }
        return out ?: error("색을 입히지 못했어요")
    }
}
