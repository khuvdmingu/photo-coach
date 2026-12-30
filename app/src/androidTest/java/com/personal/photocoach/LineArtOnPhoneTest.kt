package com.personal.photocoach

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.personal.photocoach.camera.InkLine
import com.personal.photocoach.camera.LinePainter
import com.personal.photocoach.camera.Nib
import com.personal.photocoach.camera.Pen
import com.personal.photocoach.camera.PostProcess
import com.personal.photocoach.camera.Sketch
import com.personal.photocoach.coach.LineArt
import com.personal.photocoach.data.Content
import com.personal.photocoach.ui.linesIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** 선 그림을 가상 폰에서 본다: 사진마다 찾은 선의 견본을 qc/ 에 남기고, 저장한 사진을 다시 열어 견준다 */
@RunWith(AndroidJUnit4::class)
class LineArtOnPhoneTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = inst.targetContext
    private val content by lazy { Content.load(app) }
    private val out = File(app.getExternalFilesDir(null), "qc").apply { mkdirs() }
    private val nib = Nib(Pen.ORANGE, 0.007f)

    private fun log(s: String) = File(out, "qc.txt").appendText(s + "\n")
    private fun people(name: String): Bitmap = inst.context.assets.open("people/$name.webp").use { BitmapFactory.decodeStream(it)!! }

    /** 만든 사람 사진 열두 장. 파이썬 판과 같은 그림이 나오는지는 견본으로 눈으로 본다 */
    @Test fun linesAreDrawnOnPeople() {
        val names = listOf("sun", "back", "indoor", "group", "passerby", "rain", "far", "food", "tiny", "mother", "hold", "stranger")
        val w = 360
        val h = 360
        val sheet = Bitmap.createBitmap(4 * (w + 6), 3 * (h + 6), Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        val bad = mutableListOf<String>()
        names.forEachIndexed { i, name ->
            val photo = people(name)
            val began = System.nanoTime()
            val found = linesIn(app, photo, content.subjects.keys)
            log("선 그림 $name: ${found.size}개, ${(System.nanoTime() - began) / 1_000_000}ms, 가장 긴 선의 점 ${found.maxOfOrNull { it.size / 2 }}")
            if (found.size < LineArt.FEW) bad += "$name ${found.size}개"
            val b = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFF7F1E8.toInt()) }
            LinePainter().draw(Canvas(b), Sketch(found.map { InkLine(it, null) }, nib, true), b.width, b.height)
            val k = minOf(w.toFloat() / b.width, h.toFloat() / b.height)
            val x = i % 4 * (w + 6)
            val y = i / 4 * (h + 6)
            c.drawBitmap(b, null, Rect(x, y, x + (b.width * k).toInt(), y + (b.height * k).toInt()), p)
        }
        File(out, "lines.jpg").outputStream().use { sheet.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        assertTrue(bad.joinToString(), bad.isEmpty())
    }

    /** 사진 위에 저장하면 선이 없는 곳은 그대로이고, 종이에 저장하면 사진이 비치지 않는다. 고른 사진과 찍은 때는 남는다 */
    @Test fun savedDrawingMatches() {
        val f = File(app.cacheDir, "qc_line.jpg")
        Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF4080A0.toInt()) }
            .let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 97, it) } }
        ExifInterface(f.path).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:31 10:00:00")
            // 세로로 들고 찍은 사진. 저장하면 바로 선다
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val cr = app.contentResolver
        val src = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "qc_line.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PhotoCoachTest")
        })!!
        cr.openOutputStream(src)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
        // 위쪽 가로선은 저절로 찾은 것, 아래쪽은 손으로 그은 파란 선
        val lines = listOf(InkLine(floatArrayOf(0.1f, 0.25f, 0.5f, 0.25f, 0.9f, 0.25f), null), InkLine(floatArrayOf(0.1f, 0.75f, 0.9f, 0.75f), Nib(Pen.BLUE, 0.02f)))
        val made = mutableListOf<Uri>()
        for (paper in listOf(false, true)) {
            val saved = PostProcess.lines(app, src, Sketch(lines, nib, paper))!!
            made += saved
            val got = cr.openInputStream(saved)!!.use { BitmapFactory.decodeStream(it)!! }
            assertEquals(900, got.width)
            assertEquals(1200, got.height)
            fun near(x: Float, y: Float, want: Int) {
                val c = got.getPixel((x * 900).toInt(), (y * 1200).toInt())
                val gap = maxOf(abs(Color.red(c) - Color.red(want)), abs(Color.green(c) - Color.green(want)), abs(Color.blue(c) - Color.blue(want)))
                assertTrue("종이 $paper, $x $y: ${Integer.toHexString(c)} 원하는 색 ${Integer.toHexString(want)}", gap < 14)
            }
            near(0.5f, 0.25f, 0xFFE85D04.toInt())
            near(0.5f, 0.75f, 0xFF2D6CDF.toInt())
            near(0.5f, 0.5f, if (paper) 0xFFF7F1E8.toInt() else 0xFF4080A0.toInt())
            val exif = cr.openInputStream(saved)!!.use { ExifInterface(it) }
            assertEquals("2026:12:31 10:00:00", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
            assertTrue("선만 그린 사진에는 색감을 새로 입힐 수 있다", !PostProcess.edited(app, saved))
        }
        assertTrue("고른 사진은 남는다", cr.query(src, arrayOf("_id"), null, null, null)!!.use { it.count == 1 })
        for (u in made + src) cr.delete(u, null, null)
    }
}
