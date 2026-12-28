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
import com.personal.photocoach.color.Grade
import com.personal.photocoach.color.LutBaker
import com.personal.photocoach.color.LutShader
import com.personal.photocoach.data.Look

/**
 * 지금 입힐 색: 색감 + 세기 + 따뜻하게/차갑게 + 질감 세기(알갱이, 먼지, 긁힘, 종이 결 같은 것만 줄인다).
 * [skin] 이면 사람 피부 같은 색은 색감에 덜 물들인다
 */
data class LookParams(
    val look: Look?, val amount: Float, val warmth: Float, val texture: Float = 1f, val grade: Grade = Grade.NONE, val skin: Boolean = false,
) {
    /** 아무것도 안 바꾸면 셰이더를 끈다 */
    val isIdentity: Boolean get() = (look == null || amount <= 0.001f) && kotlin.math.abs(warmth) < 0.001f && grade.isIdentity
}

/**
 * 색감 셰이더 (AGSL, 안드로이드 13+).
 * 미리보기는 Compose graphicsLayer 의 RenderEffect 로, 저장할 사진은 같은 셰이더를 HardwareRenderer 로 한 번 더 돌린다.
 * 그래서 화면에서 본 색과 저장된 색이 같다. 크기에 따라 달라지는 값(알갱이, 흐림)은 높이 1000 픽셀 기준으로 맞춘다.
 *
 * 순서: 색 번짐 → 부드럽게(흐림) → 또렷하게 → 붉은 번짐 → 색 행렬(채도, 흑백, 색 씌우기) → 빨강만 남기기
 *       → 대비 → 밝은 곳, 어두운 곳 색 → 바랜 검정, 눌린 흰색 → 피부색 지키기 → 종이 결 → 새어 든 빛
 *       → 비네팅(색 있는) → 판 가장자리 → 먼지 → 긁힘 → 알갱이 → 세기만큼 섞기 → 따뜻하게 → 색 만들기(색 표)
 * 질감(먼지, 긁힘, 종이, 빛, 판)은 그림 없이 숫자로 만든다. 위치는 높이 1000 기준 좌표(u)라 미리보기와 저장이 같다.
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
uniform float4 tex;
uniform float4 tex2;
uniform float4 edgeC;
uniform float4 wipe;
uniform shader lut;
uniform float lab;

float3 grade(float3 c) {
    float n = 25.0;
    float3 p = clamp(c, 0.0, 1.0) * (n - 1.0);
    float z = min(floor(p.b), n - 2.0);
    float2 at = float2(p.r + 0.5 + z * n, p.g + 0.5);
    float3 a = float3(lut.eval(at).rgb);
    float3 b = float3(lut.eval(at + float2(n, 0.0)).rgb);
    return mix(a, b, p.b - z);
}

float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float luma(float3 c) {
    return dot(c, float3(0.299, 0.587, 0.114));
}

// 피부로 볼 만한 색인가 0..1. 붉은색과 노란색 사이의 옅은 색이고, 아주 어두운 곳은 뺀다 (밝기로 나눠 어두운 피부도 같게 본다)
float skinness(float3 b) {
    float y = luma(b);
    float k = 1.0 / max(y, 0.12);
    float u = (y - b.b) * 0.564 * k;
    float v = (b.r - y) * 0.713 * k;
    float r = length(float2(u, v));
    if (r < 0.001) {
        return 0.0;
    }
    float a = atan(v, u);
    return smoothstep(0.45, 0.75, a) * (1.0 - smoothstep(1.35, 1.75, a))
        * smoothstep(0.0, 0.09, r) * (1.0 - smoothstep(0.34, 0.48, r)) * smoothstep(0.08, 0.2, y);
}

float vnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + float2(1.0, 0.0));
    float c = hash(i + float2(0.0, 1.0));
    float d = hash(i + float2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float2 dustLayer(float2 u, float cell, float density, float rmax, float salt) {
    float2 id = floor(u / cell);
    if (hash(id + salt) < 1.0 - density) {
        return float2(0.0, 0.0);
    }
    float2 p = (id + 0.15 + 0.7 * float2(hash(id + salt + 11.0), hash(id + salt + 29.0))) * cell;
    float r = rmax * (0.3 + 0.7 * hash(id + salt + 47.0));
    float ang = hash(id + salt + 61.0) * 6.2832;
    float2 dir = float2(cos(ang), sin(ang));
    float2 d = u - p;
    float stretch = 1.0 + 4.0 * step(0.8, hash(id + salt + 83.0));
    float dist = length(float2(dot(d, dir) / stretch, dot(d, float2(-dir.y, dir.x))));
    float m = 1.0 - smoothstep(r * 0.5, r, dist);
    return float2(m, step(0.7, hash(id + salt + 97.0)));
}

half4 main(float2 xy) {
    float3 orig = float3(content.eval(xy).rgb);
    if (wipe.w > 0.0 && dot(xy / size, wipe.xy) + wipe.z < wipe.w) {
        return half4(half3(orig), 1.0);
    }
    float3 c = orig;
    float unit = size.y / 1000.0;
    float2 u = xy / unit;

    if (tex2.x > 0.001) {
        float2 dir = (xy - size * 0.5) / size.y;
        float2 off = dir * tex2.x * 6.0 * unit;
        c.r = float(content.eval(xy + off).r);
        c.b = float(content.eval(xy - off).b);
    }

    if (fx2.x > 0.5) {
        float3 acc = c * 2.0;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398;
            acc += float3(content.eval(xy + float2(cos(a), sin(a)) * fx2.x).rgb);
        }
        c = acc / 10.0;
    }

    if (tex2.y > 0.001) {
        float sr = max(1.2 * unit, 1.0);
        float3 nb = float3(content.eval(xy + float2(sr, 0.0)).rgb) + float3(content.eval(xy - float2(sr, 0.0)).rgb)
            + float3(content.eval(xy + float2(0.0, sr)).rgb) + float3(content.eval(xy - float2(0.0, sr)).rgb);
        c += (c - nb * 0.25) * tex2.y * 1.6;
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

    c = (c - 0.5) * tone.x + 0.5;
    c = clamp(c, 0.0, 1.0);

    float l = luma(c);
    c += shadowT.rgb * (1.0 - l) * shadowT.a + highT.rgb * l * shadowT.a;
    c = mix(float3(tone.y), float3(1.0 - tone.z), clamp(c, 0.0, 1.0));

    if (tex2.w > 0.001) {
        // 밝기와 대비는 색감의 것을 쓰고 색기만 원래 쪽으로 돌린다
        float was = luma(base);
        float now = luma(c);
        float3 kept = float3(now) + (base - was) * clamp(now / max(was, 0.05), 0.4, 1.4);
        c = mix(c, kept, skinness(base) * tex2.w);
    }

    if (tex.z > 0.001) {
        float pm = vnoise(u / 70.0) * 0.5 + vnoise(u / 16.0) * 0.3 + vnoise(u / 2.5) * 0.2 - 0.5;
        float fiber = vnoise(float2(u.x / 1.2, u.y / 30.0)) - 0.5;
        c *= 1.0 + (pm * 0.3 + fiber * 0.08) * tex.z;
    }

    float2 q = xy / size;
    if (tex.w > 0.001) {
        float la = exp(-q.x * 6.0) * (0.55 + 0.45 * sin(q.y * 4.0 + 0.8));
        float lb = exp(-length((q - float2(0.0, 0.2)) * float2(2.5, 1.4)) * 3.0);
        float3 lk = float3(1.0, 0.42, 0.12) * la * 0.8 + float3(1.0, 0.22, 0.08) * lb * 0.7;
        c = 1.0 - (1.0 - clamp(c, 0.0, 1.0)) * (1.0 - clamp(lk * tex.w, 0.0, 1.0));
    }

    float2 asp = float2(size.x / size.y, 1.0);
    float2 uv = (q - 0.5) * asp;
    float d = length(uv) / length(0.5 * asp);
    c = mix(c, edgeC.rgb, fx.x * smoothstep(0.35, 1.05, d));

    if (tex2.z > 0.001) {
        float ed = min(min(q.x, 1.0 - q.x) * size.x / size.y, min(q.y, 1.0 - q.y));
        float pn = vnoise(u / 30.0) * 0.65 + vnoise(u / 7.0) * 0.35;
        float rim = 1.0 - smoothstep(0.0, 0.03 + pn * 0.09, ed);
        float streak = vnoise(float2(u.x / 9.0, u.y / 180.0)) - 0.5;
        c *= 1.0 + streak * 0.22 * tex2.z;
        c = mix(c, edgeC.rgb, rim * tex2.z);
    }

    if (tex.x > 0.001) {
        float2 d1 = dustLayer(u, 38.0, 0.16 * tex.x, 2.6, 3.7);
        float2 d2 = dustLayer(u, 140.0, 0.35 * tex.x, 6.0, 17.3);
        float dm = max(d1.x, d2.x);
        float light = mix(d2.y, d1.y, step(d2.x, d1.x));
        c = mix(c, mix(float3(0.06), float3(0.9, 0.88, 0.84), light), dm * 0.85);
    }

    if (tex.y > 0.001) {
        float t = floor(fx2.w / 22.0);
        float wide = size.x / unit;
        for (int k = 0; k < 4; k++) {
            float fk = float(k);
            float on = step(hash(float2(fk * 7.1, t + 1.3)), tex.y * 0.8);
            float x0 = hash(float2(fk * 3.3 + 1.0, t + 5.7)) * wide;
            float xw = x0 + sin(u.y * 0.012 + fk * 2.1 + t) * 3.0;
            float sw = 0.4 + hash(float2(fk + 2.0, t + 9.1)) * 0.8;
            float y0 = hash(float2(fk + 5.0, t + 2.2)) * 1000.0 - 300.0;
            float len = 400.0 + hash(float2(fk + 8.0, t + 4.4)) * 900.0;
            float inY = step(y0, u.y) * step(u.y, y0 + len);
            float line = (1.0 - smoothstep(sw * 0.5, sw, abs(u.x - xw))) * inY * on;
            c = mix(c, float3(0.9), line * 0.6);
        }
    }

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
    // 따뜻하게/차갑게는 색감 세기와 따로 (세기 0% 여도 듣는다)
    c = clamp(c * float3(1.0 + highT.a * 0.12, 1.0 + highT.a * 0.02, 1.0 - highT.a * 0.12), 0.0, 1.0);
    if (lab > 0.5) {
        c = grade(c);
    }
    return half4(half3(c), 1.0);
}
"""

    /** 피부색을 원래 색 쪽으로 돌리는 정도. 끝까지 돌리면 얼굴만 오려 붙인 것처럼 보인다 */
    private const val SKIN = 0.7f

    private fun newShader() = RuntimeShader(SRC)

    /** 미리보기에서 매번 새로 만들지 않게 하나를 다시 쓴다 (값만 바꿔 새 RenderEffect 를 만든다) */
    private val preview by lazy { newShader() }

    private fun RuntimeShader.setParams(p: LookParams, w: Float, h: Float, seed: Float, comparison: Comparison? = null) {
        val look = p.look
        val unit = h / 1000f
        setFloatUniform("size", w, h)
        if (comparison == null) setFloatUniform("wipe", 0f, 0f, 0f, 0f)
        else setFloatUniform("wipe", comparison.x, comparison.y, comparison.offset, comparison.limit)
        val m = look?.matrix() ?: floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f)
        setFloatUniform("mr", m[0], m[1], m[2], m[3])
        setFloatUniform("mg", m[4], m[5], m[6], m[7])
        setFloatUniform("mb", m[8], m[9], m[10], m[11])
        val amount = if (look == null) 1f else p.amount.coerceIn(0f, 1f)
        // 질감 세기: 알갱이, 먼지, 긁힘, 종이 결, 새는 빛, 색 번짐, 또렷하게, 판 가장자리에만 곱한다
        val t = p.texture.coerceIn(0f, 1f)
        setFloatUniform("tone", look?.contrast ?: 1f, look?.lift ?: 0f, look?.roll ?: 0f, amount)
        val sh = look?.shadow ?: listOf(0f, 0f, 0f)
        val hi = look?.highlight ?: listOf(0f, 0f, 0f)
        setFloatUniform("shadowT", sh[0], sh[1], sh[2], look?.split ?: 0f)
        setFloatUniform("highT", hi[0], hi[1], hi[2], p.warmth.coerceIn(-1f, 1f))
        setFloatUniform(
            "fx",
            look?.vignette ?: 0f,
            (look?.grain ?: 0f) * t,
            ((look?.grainSize ?: 1f) * unit).coerceAtLeast(1f),
            look?.grainColor ?: 0f,
        )
        setFloatUniform("fx2", (look?.soft ?: 0f) * unit, look?.halation ?: 0f, look?.keepRed ?: 0f, seed)
        setFloatUniform("tex", (look?.dust ?: 0f) * t, (look?.scratch ?: 0f) * t, (look?.paper ?: 0f) * t, (look?.leak ?: 0f) * t)
        setFloatUniform("tex2", (look?.chroma ?: 0f) * t, (look?.sharp ?: 0f) * t, (look?.plate ?: 0f) * t, if (p.skin && look?.colorful == true) SKIN else 0f)
        val e = look?.edge ?: listOf(0f, 0f, 0f)
        setFloatUniform("edgeC", e[0], e[1], e[2], 0f)
        // 색 만들기(color/Grade.kt)는 색 표 한 장으로 맨 끝에 얹는다. 색이 아니라 값이라 색 공간을 바꾸지 않는 입력으로 넣는다
        check(LutBaker.N == 25)
        setInputBuffer("lut", LutShader.of(p.grade))
        setFloatUniform("lab", if (p.grade.isIdentity) 0f else 1f)
    }

    /** 미리보기용. [seed] 를 조금씩 바꾸면 알갱이가 필름처럼 움직인다 */
    fun previewEffect(p: LookParams, w: Float, h: Float, seed: Float, comparison: Comparison? = null): RenderEffect {
        val s = preview
        s.setParams(p, w, h, seed, comparison)
        return RenderEffect.createRuntimeShaderEffect(s, "content")
    }

    /** 사진 카드에서 입혀 볼 때. 카메라 미리보기와 번갈아 그려도 값이 섞이지 않게 셰이더를 따로 둔다. 메인에서만 부른다 */
    private val onPhoto by lazy { newShader() }

    fun photoEffect(p: LookParams, w: Float, h: Float): RenderEffect {
        onPhoto.setParams(p, w, h, 0f)
        return RenderEffect.createRuntimeShaderEffect(onPhoto, "content")
    }

    /**
     * 저장할 사진에 같은 색을 입힌다. GPU 로 한 번 그린 뒤 보통 비트맵으로 돌려준다.
     * 사진 한 장(약 1200만 화소) 기준 1초 안팎.
     */
    fun render(src: Bitmap, p: LookParams): Bitmap = render(src, p, newShader())

    /** 색감 목록처럼 여러 장을 잇달아 만들 때. 색감마다 셰이더를 새로 컴파일하지 않고 값만 바꾼다. 한 번에 하나씩만 부른다 */
    class Batch {
        private val shader by lazy { newShader() }
        fun render(src: Bitmap, p: LookParams): Bitmap = render(src, p, shader)
    }

    private fun render(src: Bitmap, p: LookParams, shader: RuntimeShader): Bitmap =
        draw(src, shader.apply { setParams(p, src.width.toFloat(), src.height.toFloat(), 0f) })

    /** 셰이더 하나를 사진 전체에 입힌다. 셰이더가 읽는 그림 이름은 content */
    internal fun draw(src: Bitmap, shader: RuntimeShader): Bitmap {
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
                    // GPU 버퍼를 GC 까지 붙잡지 않게 (사진마다, 썸네일 44장마다)
                    hw.recycle()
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
