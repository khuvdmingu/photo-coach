package com.personal.photocoach.color

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * 라이트룸 프리셋 파일(.xmp, 또는 프리셋을 담은 .dng) 에서 값만 읽는다.
 * 사진 자체는 쓰지 않는다. 라이트룸의 계산식은 공개되어 있지 않아 비슷하게 맞춘 것이고,
 * 부분 보정, 프로파일, 알갱이, 선명도는 읽지 않는다.
 */
object XmpPreset {
    /** 이보다 뒤에 있는 글은 보지 않는다 (큰 DNG 를 통째로 올리지 않게) */
    private const val LIMIT = 96 * 1024 * 1024
    private val START = "<x:xmpmeta".toByteArray()
    private val END = "</x:xmpmeta>".toByteArray()

    /** 파일을 흘려 읽으며 보정 값이 든 XMP 글을 찾는다. 없으면 null */
    fun find(input: InputStream): String? {
        val buf = ByteArray(64 * 1024)
        var total = 0
        var match = 0
        var body: ByteArrayOutputStream? = null
        var end = 0
        while (total < LIMIT) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            for (i in 0 until n) {
                val b = buf[i]
                val o = body
                if (o == null) {
                    match = if (b == START[match]) match + 1 else if (b == START[0]) 1 else 0
                    if (match == START.size) {
                        body = ByteArrayOutputStream().also { it.write(START) }
                        match = 0
                        end = 0
                    }
                } else {
                    o.write(b.toInt())
                    end = if (b == END[end]) end + 1 else if (b == END[0]) 1 else 0
                    if (end == END.size || o.size() > 4 * 1024 * 1024) {
                        val text = o.toString("UTF-8")
                        if (end == END.size && "crs:" in text) return text
                        body = null
                        end = 0
                    }
                }
            }
        }
        return null
    }

    fun parse(xmp: String, fallback: String): Grade? {
        // 부분 보정(마스크) 안에도 같은 이름의 값이 있어 먼저 걷어 낸다
        var t = xmp
        for (tag in listOf("MaskGroupBasedCorrections", "GradientBasedCorrections", "CircularGradientBasedCorrections", "PaintBasedCorrections", "RetouchAreas", "Look")) {
            t = t.replace(Regex("<crs:$tag\\b(?!/)[^>]*(?<!/)>.*?</crs:$tag>", RegexOption.DOT_MATCHES_ALL), "")
        }
        fun raw(k: String): String? =
            Regex("crs:$k\\s*=\\s*[\"']([^\"']*)[\"']").find(t)?.groupValues?.get(1)
                ?: Regex("<crs:$k>([^<]*)</crs:$k>").find(t)?.groupValues?.get(1)
        // "NaN", "Infinity" 도 숫자로 읽히는데 뒤에서 JSON 으로 저장할 때 앱이 죽는다
        fun num(k: String): Float? = raw(k)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() }

        val v = HashMap<String, Float>()
        fun put(key: String, x: Float?) { if (x != null && x != 0f) v[key] = x.coerceIn(-1f, 1f) }
        put(Knob.EXPOSURE.id, num("Exposure2012")?.div(2f))
        for ((k, x) in listOf(Knob.CONTRAST to "Contrast2012", Knob.HIGHLIGHTS to "Highlights2012", Knob.SHADOWS to "Shadows2012",
            Knob.WHITES to "Whites2012", Knob.BLACKS to "Blacks2012", Knob.VIBRANCE to "Vibrance", Knob.SATURATION to "Saturation",
            // 색온도는 사진마다 다른 절댓값(K)이 아니라, 지금 색에서 얼마나 옮길지만 가져온다
            Knob.TEMP to "IncrementalTemperature", Knob.TINT to "IncrementalTint")) put(k.id, num(x)?.div(100f))
        for (b in Band.entries) {
            put(Grade.key(b, Part.HUE), num("HueAdjustment" + b.xmp)?.div(100f))
            put(Grade.key(b, Part.SAT), num("SaturationAdjustment" + b.xmp)?.div(100f))
            put(Grade.key(b, Part.LUM), num("LuminanceAdjustment" + b.xmp)?.div(100f))
        }
        if (raw("ConvertToGrayscale").equals("true", ignoreCase = true)) v[Knob.SATURATION.id] = -1f
        for ((key, x) in listOf("tone.sh" to "Shadow", "tone.hi" to "Highlight")) {
            val s = num("SplitToning${x}Saturation") ?: 0f
            if (s > 0f) {
                v["$key.s"] = s / 100f
                v["$key.h"] = (num("SplitToning${x}Hue") ?: 0f) / 360f
            }
        }
        val curves = HashMap<String, List<Float>>()
        for ((key, x) in listOf("all" to "", "r" to "Red", "g" to "Green", "b" to "Blue")) {
            val seq = Regex("<crs:ToneCurvePV2012$x>(.*?)</crs:ToneCurvePV2012$x>", RegexOption.DOT_MATCHES_ALL).find(t)?.groupValues?.get(1) ?: continue
            val pts = Regex("<rdf:li>\\s*([\\d.]+)\\s*,\\s*([\\d.]+)\\s*</rdf:li>").findAll(seq)
                .flatMap { m -> listOf(m.groupValues[1].toFloat() / 255f, m.groupValues[2].toFloat() / 255f) }.toList()
            if (pts.size >= 4 && pts.chunked(2).any { kotlin.math.abs(it[0] - it[1]) > 0.002f }) curves[key] = pts
        }
        if (v.isEmpty() && curves.isEmpty()) return null
        val name = Regex("<crs:Name>.*?<rdf:li[^>]*>([^<]+)</rdf:li>", RegexOption.DOT_MATCHES_ALL).find(t)?.groupValues?.get(1)?.trim()
        return Grade((name ?: fallback).take(24), v, curves)
    }
}
