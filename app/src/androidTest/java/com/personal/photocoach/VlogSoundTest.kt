package com.personal.photocoach

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.personal.photocoach.vlog.Clip
import com.personal.photocoach.vlog.Music
import com.personal.photocoach.vlog.VlogExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 왼쪽과 오른쪽에 다른 소리가 든 컷을 이어, 만든 영상에서도 좌우가 다른지 잰다.
 * stereo.mp4 는 왼쪽 3100Hz, 오른쪽 5300Hz. mono.mp4 는 3100Hz 하나. none.mp4 는 소리가 없다.
 * 두 음은 배경음악(Band)이 거의 쓰지 않는 높이라, 음악이 섞여도 컷의 소리만 잴 수 있다.
 */
@RunWith(AndroidJUnit4::class)
class VlogSoundTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = test.targetContext
    private val notes = File(app.getExternalFilesDir("qc"), "sound.txt")

    /** 채널마다 3100Hz 와 5300Hz 의 크기 */
    private class Heard(val rate: Int, val channels: List<Pair<Double, Double>>)

    @Test
    fun stereoStays() = check("stereo", listOf("stereo"), Music.NONE)

    @Test
    fun stereoStaysWithMusic() = repeat(3) { check("stereo+music", listOf("stereo"), Music.CALM) }

    @Test
    fun stereoStaysAfterSilentClip() = check("none,stereo+music", listOf("none", "stereo"), Music.BRIGHT)

    @Test
    fun stereoStaysAfterMonoClip() = check("mono,stereo", listOf("mono", "stereo"), Music.NONE)

    @Test
    fun monoIsHeardOnBothSides() {
        val h = make("mono+music", listOf("mono"), Music.CALM)
        assertTrue(h.channels.all { it.first > 0.02 })
    }

    private fun check(name: String, clips: List<String>, music: Music) {
        val h = make(name, clips, music)
        assertEquals(name, 2, h.channels.size)
        val (left, right) = h.channels
        assertTrue("$name 왼쪽", left.first > 5 * left.second && left.first > 0.02)
        assertTrue("$name 오른쪽", right.second > 5 * right.first && right.second > 0.02)
    }

    private fun make(name: String, clips: List<String>, music: Music): Heard = runBlocking {
        val files = clips.mapIndexed { i, c ->
            val f = File(app.cacheDir, "sound$i.mp4")
            test.context.assets.open("sound/$c.mp4").use { from -> f.outputStream().use { from.copyTo(it) } }
            Clip(f, LocalDate.of(2026, 1, 1), LocalTime.of(10, i))
        }
        var made: Uri? = null
        var said = ""
        withContext(Dispatchers.Main) {
            VlogExport.run(app, files, stamp = false, look = null, title = "", sharp = false, music = music, onProgress = {}) { uri, key -> made = uri; said = key }
        }
        try {
            val h = listen(made!!)
            notes.appendText("$name: $said, ${h.rate}Hz, " + h.channels.joinToString(" | ") { "3100=%.4f 5300=%.4f".format(it.first, it.second) } + "\n")
            assertEquals(name, "done", said)
            h
        } finally {
            made?.let { app.contentResolver.delete(it, null, null) }
            files.forEach { it.file.delete() }
        }
    }

    /** 소리를 풀어 채널마다 두 음의 크기를 잰다 */
    private fun listen(uri: Uri): Heard {
        val ex = MediaExtractor().apply { setDataSource(app, uri, null) }
        val track = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }
        ex.selectTrack(track)
        val format = ex.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        val pcm = ArrayList<Short>()
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val info = MediaCodec.BufferInfo()
        var fed = false
        try {
            while (true) {
                if (!fed) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        fed = n < 0
                        codec.queueInputBuffer(i, 0, n.coerceAtLeast(0), ex.sampleTime.coerceAtLeast(0), if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        if (!fed) ex.advance()
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                } else if (o >= 0) {
                    val b = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                    b.position(info.offset).limit(info.offset + info.size)
                    val s = b.asShortBuffer()
                    while (s.hasRemaining()) pcm += s.get()
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            codec.stop()
            codec.release()
            ex.release()
        }
        // 마지막 1초만 잰다. 소리 있는 컷은 늘 맨 뒤에 있고, 처음과 끝의 조용한 틈은 뺀다
        val frames = pcm.size / channels
        val to = frames - rate / 4
        val from = (to - rate).coerceAtLeast(0)
        fun size(c: Int, hz: Double): Double {
            var re = 0.0
            var im = 0.0
            for (i in from until to) {
                val x = pcm[i * channels + c] / 32768.0
                re += x * cos(2 * PI * hz * i / rate)
                im += x * sin(2 * PI * hz * i / rate)
            }
            return 2 * hypot(re, im) / (to - from)
        }
        return Heard(rate, List(channels) { size(it, 3100.0) to size(it, 5300.0) })
    }
}
