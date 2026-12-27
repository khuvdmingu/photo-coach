package com.personal.photocoach

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.personal.photocoach.camera.HalfSaved
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 자리가 모자라 반쪽만 쓰인 사진은 지우고, 멀쩡한 사진은 건드리지 않는지 진짜 갤러리에서 본다 */
@RunWith(AndroidJUnit4::class)
class HalfSavedTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val made = mutableListOf<Uri>()

    private fun put(name: String, mime: String, bytes: ByteArray): Uri {
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PhotoCoach")
        }
        val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
        app.contentResolver.openOutputStream(uri, "w")!!.use { it.write(bytes) }
        made += uri
        return uri
    }

    private fun jpeg(): ByteArray {
        val b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint()
        for (i in 0 until 400) {
            p.color = Color.rgb(i * 37 % 256, i * 71 % 256, i * 113 % 256)
            c.drawCircle((i * 97 % 1200).toFloat(), (i * 53 % 900).toFloat(), 40f, p)
        }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    /** 크기만 적힌 가장 작은 TIFF 머리에 [body] 바이트를 붙인 것 */
    private fun dng(w: Int, h: Int, body: Int): ByteArray {
        val b = ByteBuffer.allocate(8 + 2 + 2 * 12 + 4 + body).order(ByteOrder.LITTLE_ENDIAN)
        b.put('I'.code.toByte()).put('I'.code.toByte()).putShort(42).putInt(8).putShort(2)
        for ((tag, x) in listOf(256 to w, 257 to h)) b.putShort(tag.toShort()).putShort(4).putInt(1).putInt(x)
        b.putInt(0)
        return b.array()
    }

    private fun alive(uri: Uri) = app.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)!!.use { it.count } == 1

    @After fun clean() = made.forEach { runCatching { app.contentResolver.delete(it, null, null) } }

    @Test fun clearsOnlyBrokenPhotos() {
        val good = jpeg()
        val whole = put("HalfSaved_A", "image/jpeg", good)
        val half = put("HalfSaved_B", "image/jpeg", good.copyOf(good.size / 2))
        val empty = put("HalfSaved_C", "image/jpeg", ByteArray(0))
        val other = put("HalfSaved_B_2", "image/jpeg", good.copyOf(good.size / 2))
        assertEquals(listOf(0, 1, 1), listOf("HalfSaved_A", "HalfSaved_B", "HalfSaved_C").map { HalfSaved.clear(app, it) })
        // 이름이 다른 사진은 이번에 찍은 것이 아니니 두어야 한다
        assertEquals(listOf(true, false, false, true), listOf(whole, half, empty, other).map(::alive))
    }

    @Test fun clearsHalfRawButKeepsItsPhoto() {
        val photo = put("HalfSaved_D", "image/jpeg", jpeg())
        val raw = put("HalfSaved_D", "image/x-adobe-dng", dng(400, 300, 100_000))
        assertEquals(1, HalfSaved.clear(app, "HalfSaved_D"))
        assertEquals(listOf(true, false), listOf(photo, raw).map(::alive))
        val fine = put("HalfSaved_E", "image/x-adobe-dng", dng(400, 300, 240_000))
        assertEquals(0, HalfSaved.clear(app, "HalfSaved_E"))
        assertEquals(true, alive(fine))
    }
}
