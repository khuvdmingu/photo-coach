package com.personal.photocoach.vlog

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** 2초 영상에 깔 배경음악 */
enum class Music(val id: String, val label: String) {
    NONE("none", "없음"),
    CALM("calm", "잔잔하게"),
    BRIGHT("bright", "산뜻하게");

    companion object {
        fun of(id: String?): Music = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/**
 * 배경음악을 앱이 직접 연주해 만든다. 음원 파일이 없어 저작권을 따질 일이 없고, 영상 길이에 딱 맞춰 끝난다.
 * 네 마디(화음 넷)를 되풀이한다. 소리 크기는 컷에 담긴 말소리를 덮지 않을 만큼이다 (평균 -23dB, -20dB).
 */
object Band {
    const val RATE = 44100

    /** [seconds] 길이의 곡. 처음은 바로 들어오고 마지막 1.2초는 잦아든다 */
    fun play(music: Music, seconds: Double): ShortArray {
        val out = FloatArray((seconds * RATE).toInt().coerceAtLeast(1))
        when (music) {
            Music.NONE -> Unit
            Music.CALM -> calm(out)
            Music.BRIGHT -> bright(out)
        }
        val fade = min(out.size / 2, (1.2 * RATE).toInt())
        val soft = min(out.size, (0.02 * RATE).toInt())
        return ShortArray(out.size) { i ->
            val left = (out.size - 1 - i).toFloat() / fade
            val edge = min(1f, left) * min(1f, i.toFloat() / soft)
            (out[i] * edge).coerceIn(-1f, 1f).times(32000f).toInt().toShort()
        }
    }

    /** 이어 붙일 수 있게 WAV 로 적는다 */
    fun write(pcm: ShortArray, to: File) {
        val head = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        val bytes = pcm.size * 2
        head.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVE".toByteArray())
        head.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        head.put("data".toByteArray()).putInt(bytes)
        val body = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
        body.asShortBuffer().put(pcm)
        to.outputStream().use {
            it.write(head.array())
            it.write(body.array())
        }
    }

    // ---- 곡 둘. 음은 피아노 건반 번호(가운데 도가 60) ----

    private class Bar(val bass: Int, val notes: IntArray)

    /** 1분에 76박. 느린 피아노가 화음을 풀어 치고 뒤에 옅은 울림이 깔린다 */
    private fun calm(out: FloatArray) {
        val beat = 60.0 / 76
        val bars = listOf(Bar(48, intArrayOf(64, 67, 71, 74)), Bar(45, intArrayOf(60, 64, 67, 71)), Bar(41, intArrayOf(60, 64, 65, 69)), Bar(43, intArrayOf(59, 62, 64, 69)))
        val order = intArrayOf(0, 2, 1, 3, 2, 1, 3, 2)
        val press = floatArrayOf(0.13f, 0.075f, 0.095f, 0.08f)
        val made = HashMap<Any, FloatArray>()
        each(out, 4 * beat) { k, at ->
            val b = bars[k % 4]
            put(out, at, made.getOrPut("pad" + k % 4) { pad(b.notes.take(3).map { it - 12 }, 4 * beat + 0.4, 0.018f) })
            put(out, at, made.getOrPut("low" + b.bass) { piano(b.bass, 4 * beat, 0.17f) })
            put(out, at + 2.5 * beat, made.getOrPut("fifth" + b.bass) { piano(b.bass + 7, 1.6, 0.08f) })
            for (i in order.indices) {
                // 둘째 마디마다 한 음을 쉬어 숨을 튼다
                if (k % 2 == 1 && i == 5) continue
                val n = b.notes[order[i]]
                put(out, at + i * beat / 2 + if (i % 2 == 1) 0.012 else 0.0, made.getOrPut(n to i % 4) { piano(n, 1.9, press[i % 4]) })
            }
        }
    }

    /** 1분에 108박. 튕기는 소리와 가벼운 북 */
    private fun bright(out: FloatArray) {
        val beat = 60.0 / 108
        val bars = listOf(Bar(48, intArrayOf(60, 64, 67, 72)), Bar(43, intArrayOf(59, 62, 67, 71)), Bar(45, intArrayOf(60, 64, 69, 72)), Bar(41, intArrayOf(60, 65, 69, 72)))
        val tune = listOf(0.0 to 0, 0.75 to 2, 1.5 to 1, 2.0 to 3, 2.75 to 2, 3.5 to 1)
        val made = HashMap<Any, FloatArray>()
        val kick = FloatArray((0.22 * RATE).toInt()) { i ->
            val t = i.toDouble() / RATE
            (0.30 * sin(2 * PI * (52 * t + 3.2 * (1 - exp(-t * 28)))) * exp(-t * 15) * min(1.0, (0.22 - t) / 0.03)).toFloat()
        }
        val hats = listOf(hat(0.016f), hat(0.030f))
        each(out, 4 * beat) { k, at ->
            val b = bars[k % 4]
            for ((p, i) in tune) {
                val high = b.notes[i] + 12
                val low = b.notes[(i + 1) % 4]
                put(out, at + p * beat, made.getOrPut("h$high") { pluck(high, 0.8, 0.15f) })
                put(out, at + p * beat, made.getOrPut("l$low") { pluck(low, 0.8, 0.07f) })
            }
            for (p in listOf(0.0, 1.5, 2.5)) put(out, at + p * beat, made.getOrPut("b" + b.bass) { piano(b.bass, 0.7, 0.17f) })
            for (p in listOf(0.0, 2.0)) put(out, at + p * beat, kick)
            for (i in 0 until 8) put(out, at + i * beat / 2, hats[i % 2])
        }
    }

    // ---- 악기 ----

    private fun each(out: FloatArray, bar: Double, one: (Int, Double) -> Unit) {
        var k = 0
        while (k * bar * RATE < out.size) {
            one(k, k * bar)
            k++
        }
    }

    private fun put(out: FloatArray, at: Double, note: FloatArray) {
        val from = (at * RATE).toInt()
        for (i in 0 until min(note.size, out.size - from)) out[from + i] += note[i]
    }

    private fun hz(n: Int) = 440.0 * 2.0.pow((n - 69) / 12.0)

    private fun piano(n: Int, sec: Double, gain: Float): FloatArray {
        val w = 2 * PI * hz(n)
        return FloatArray((sec * RATE).toInt()) { i ->
            val t = i.toDouble() / RATE
            val x = sin(w * t) * exp(-t * 2.0) + 0.38 * sin(2 * w * t) * exp(-t * 3.6) + 0.10 * sin(3 * w * t) * exp(-t * 6) + 0.05 * sin(7 * w * t) * exp(-t * 22)
            (gain * x * min(1.0, t / 0.006) * min(1.0, (sec - t) / 0.03)).toFloat()
        }
    }

    private fun pluck(n: Int, sec: Double, gain: Float): FloatArray {
        val w = 2 * PI * hz(n)
        return FloatArray((sec * RATE).toInt()) { i ->
            val t = i.toDouble() / RATE
            var x = 0.0
            for (h in 1..5) x += sin(w * h * t) / h.toDouble().pow(1.7) * exp(-t * (4 + 2.2 * h))
            (gain * x * min(1.0, t / 0.003) * min(1.0, (sec - t) / 0.02)).toFloat()
        }
    }

    private fun pad(notes: List<Int>, sec: Double, gain: Float) = FloatArray((sec * RATE).toInt()) { i ->
        val t = i.toDouble() / RATE
        // 살짝 어긋난 두 소리를 겹쳐 천천히 일렁이게
        val x = notes.sumOf { n -> sin(2 * PI * hz(n) * t + n) + 0.5 * sin(2 * PI * hz(n) * 1.003 * t) }
        (gain * x * min(1.0, t / 0.5) * min(1.0, (sec - t) / 0.6)).toFloat()
    }

    private fun hat(gain: Float): FloatArray {
        val r = Random(5)
        var last = 0f
        return FloatArray((0.09 * RATE).toInt()) { i ->
            val n = r.nextFloat() * 2f - 1f
            val x = n - last
            last = n
            (gain * x * exp(-i.toDouble() / RATE * 70)).toFloat()
        }
    }
}
