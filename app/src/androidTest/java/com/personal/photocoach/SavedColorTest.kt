package com.personal.photocoach

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Gainmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.Rect
import android.graphics.Shader
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.personal.photocoach.camera.BindConfig
import com.personal.photocoach.camera.CLOSED_MS
import com.personal.photocoach.camera.CameraController
import com.personal.photocoach.camera.CaptureMode
import com.personal.photocoach.camera.HdrLight
import com.personal.photocoach.camera.HdrMath
import com.personal.photocoach.camera.LookParams
import com.personal.photocoach.camera.LookShader
import com.personal.photocoach.camera.PostProcess
import com.personal.photocoach.camera.SpotShader
import com.personal.photocoach.camera.statsFromBitmap
import com.personal.photocoach.coach.Area
import com.personal.photocoach.coach.Cut
import com.personal.photocoach.coach.LevelFinder
import com.personal.photocoach.coach.Glow
import com.personal.photocoach.coach.SpotMood
import com.personal.photocoach.coach.Spotlight
import com.personal.photocoach.camera.streaming
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Ratio
import com.personal.photocoach.ui.subjectsIn
import com.personal.photocoach.vlog.LookCube
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * 화면에서 본 색과 저장된 사진의 색이 같은지 가상 폰에서 잰다 (screens.yml 이 돌린다).
 * 화면은 진짜 창에 띄워 PixelCopy 로 읽고, 저장은 앱이 쓰는 [PostProcess.apply] 를 그대로 부른다.
 * 결과 숫자와 견본은 앱 폴더의 qc/ 에 남긴다.
 */
@RunWith(AndroidJUnit4::class)
class SavedColorTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = inst.targetContext
    private val content by lazy { Content.load(app) }
    private val out = File(app.getExternalFilesDir(null), "qc").apply { mkdirs() }

    private fun log(s: String) = File(out, "qc.txt").appendText(s + "\n")

    // ---- 시험 사진: 앱에 든 연습 사진(사람이 아니라 만든 그림)과 코드로 그린 밤 ----

    private fun cut(id: Int, left: Float): Bitmap {
        val o = BitmapFactory.Options().apply { inScaled = false }
        val b = BitmapFactory.decodeResource(app.resources, id, o)
        val w = b.height * 3 / 4
        val x = ((b.width - w) * left).toInt()
        return scaled(Bitmap.createBitmap(b, x, 0, w, b.height), W, H)
    }

    private fun night(): Bitmap {
        val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), intArrayOf(0xFF0A1020.toInt(), 0xFF1A1830.toInt(), 0xFF120C0A.toInt()), null, Shader.TileMode.CLAMP)
        c.drawPaint(p)
        p.shader = null
        for (i in 0 until 60) {
            p.color = if (i % 3 == 0) 0xFFE8C98A.toInt() else 0xFF2A2E3C.toInt()
            c.drawRect(40f + i % 10 * 66f, 330f + i / 10 * 60f, 70f + i % 10 * 66f, 370f + i / 10 * 60f, p)
        }
        for (x in listOf(120f, 360f, 610f)) {
            p.shader = RadialGradient(x, 760f, 130f, intArrayOf(0xFFFFF2C8.toInt(), 0x99FF9A3C.toInt(), 0), floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(x, 760f, 130f, p)
        }
        return b
    }

    private val photos by lazy {
        listOf(
            "skin" to cut(R.drawable.portrait_pair, 1f),
            "backlight" to cut(R.drawable.window_light, 0.75f),
            "sunset" to cut(R.drawable.horizon_lesson, 1f),
            "night" to night(),
        )
    }

    private fun scaled(b: Bitmap, w: Int, h: Int) = Bitmap.createScaledBitmap(b, w, h, true)
    private fun turned(b: Bitmap, deg: Float) = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg) }, true)

    // ---- 화면 길: 창에 띄우고 읽는다 ----

    private val activity: Activity by lazy {
        inst.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun onScreen(photo: Bitmap, p: LookParams): Bitmap =
        onScreen(photo) { if (p.isIdentity) null else LookShader.previewEffect(p, W.toFloat(), H.toFloat(), 0f) }

    private fun onScreen(photo: Bitmap, effect: () -> RenderEffect?): Bitmap {
        val drawn = CountDownLatch(1)
        val a = activity
        inst.runOnMainSync {
            val v = ImageView(a).apply {
                scaleType = ImageView.ScaleType.FIT_XY
                setImageBitmap(photo)
                effect()?.let(::setRenderEffect)
            }
            a.setContentView(FrameLayout(a).apply { addView(v, FrameLayout.LayoutParams(W, H)) })
            fun later(n: Int) { v.postOnAnimation { if (n == 0) drawn.countDown() else { v.invalidate(); later(n - 1) } } }
            later(4)
        }
        assertTrue("화면이 그려지지 않음", drawn.await(30, TimeUnit.SECONDS))
        val copy = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val done = CountDownLatch(1)
        var result = -1
        PixelCopy.request(a.window, Rect(0, 0, W, H), copy, { result = it; done.countDown() }, Handler(Looper.getMainLooper()))
        assertTrue(done.await(30, TimeUnit.SECONDS))
        assertEquals(PixelCopy.SUCCESS, result)
        return copy
    }

    // ---- 저장 길: 카메라처럼 옆으로 누운 JPEG 를 갤러리에 넣고 앱의 저장 함수를 부른다 ----

    /** 센서는 옆으로 누워 있다. 세로로 든 사진은 픽셀은 가로이고 '90도 돌려 보라'는 표시가 붙는다 */
    private fun insert(upright: Bitmap, name: String): Uri {
        val f = File(app.cacheDir, "in.jpg")
        f.outputStream().use { turned(upright, 270f).compress(Bitmap.CompressFormat.JPEG, 97, it) }
        ExifInterface(f.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:25 12:30:00")
            setAttribute(ExifInterface.TAG_MODEL, "TEST")
            saveAttributes()
        }
        return insertFile(f, name)
    }

    private fun insertFile(f: File, name: String): Uri {
        val cr = app.contentResolver
        val uri = cr.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PhotoCoachTest")
            },
        )!!
        cr.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
        return uri
    }

    private fun open(uri: Uri, sample: Int = 1): Bitmap =
        app.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })!! }

    private fun exists(uri: Uri) = app.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { it.count > 0 } == true
    private fun drop(vararg u: Uri?) = u.forEach { if (it != null) runCatching { app.contentResolver.delete(it, null, null) } }

    // ---- 견주기: 12 x 16 칸으로 나눠 칸 평균끼리 (알갱이는 평균에서 사라진다) ----

    private fun cells(b: Bitmap): Array<FloatArray> {
        val sum = Array(12 * 16) { FloatArray(4) }
        val row = IntArray(b.width)
        for (y in 0 until b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            val cy = y * 16 / b.height
            for (x in 0 until b.width) {
                val s = sum[cy * 12 + x * 12 / b.width]
                s[0] += Color.red(row[x]).toFloat(); s[1] += Color.green(row[x]).toFloat(); s[2] += Color.blue(row[x]).toFloat(); s[3] += 1f
            }
        }
        for (s in sum) for (i in 0..2) s[i] /= s[3]
        return sum
    }

    /** 칸마다 가장 크게 다른 색의 차이(0..255): 평균과 최대 */
    private fun gap(a: Bitmap, b: Bitmap): Pair<Float, Float> {
        val x = cells(a)
        val y = cells(b)
        val d = x.indices.map { i -> (0..2).maxOf { abs(x[i][it] - y[i][it]) } }
        return d.average().toFloat() to d.max()
    }

    private fun sheet(name: String, tiles: List<Pair<String, Bitmap>>, across: Int, w: Int, h: Int = w * H / W) {
        val rows = (tiles.size + across - 1) / across
        val s = Bitmap.createBitmap(across * (w + 6), rows * (h + 24), Bitmap.Config.ARGB_8888)
        val c = Canvas(s)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { textSize = 15f; color = Color.WHITE }
        tiles.forEachIndexed { i, (t, b) ->
            val x = i % across * (w + 6)
            val y = i / across * (h + 24)
            c.drawBitmap(b, null, Rect(x, y, x + w, y + h), p)
            c.drawText(t, x + 2f, y + h + 17f, p)
        }
        File(out, "$name.jpg").outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    @Test fun screenAndPhotoMatch() {
        val bad = mutableListOf<String>()
        for ((name, photo) in photos) {
            val tiles = mutableListOf("원본" to photo)
            val big = scaled(photo, W * 2, H * 2)
            val plain = gap(onScreen(photo, LookParams(null, 1f, 0f)), photo)
            log("== $name. 색감 없이 화면과 원본의 차이 평균 %.1f, 최대 %.1f".format(plain.first, plain.second))
            for (l in content.looks) {
                val p = LookParams(l, 1f, 0f)
                val seen = onScreen(photo, p)
                val src = insert(big, "qc_${name}_${l.id}")
                val saved = PostProcess.apply(app, src, p, null, false, l.id, "qc_${name}_${l.id}", 0)
                assertNotNull(l.id, saved)
                val got = open(saved!!)
                val (mean, max) = gap(seen, got)
                val line = "%-9s %-12s 평균 %.1f 최대 %.1f".format(name, l.id, mean, max)
                log(line)
                if (mean > 3f || max > 12f) bad += line
                tiles += l.id to scaled(got, W / 3, H / 3)
                if (l.id == "s_iphone") sheet("iphone_$name", listOf("원본" to photo, "화면" to seen, "저장" to scaled(got, W, H)), 3, 480)
                assertTrue("색을 입히면 원본은 지운다", !exists(src))
                drop(saved)
            }
            sheet("looks_$name", tiles, 10, 150)
        }
        log(if (bad.isEmpty()) "화면과 저장이 모두 같음" else "다른 것 ${bad.size}:\n" + bad.joinToString("\n"))
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** 피부색 지키기: 얼굴은 원래 색에 가까워지고, 회색과 풀과 하늘은 그대로이며, 화면과 저장이 같다 */
    @Test fun keepSkinTouchesOnlySkin() {
        val look = content.looks.first { it.id == "y2026m" }.let { it.copy(grain = 0f, vignette = 0f, soft = 0f, halation = 0f) }
        val off = LookParams(look, 1f, 0f, 0f)
        val on = off.copy(skin = true)
        fun flat(c: Int) = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }
        fun rgb(c: Int) = listOf(Color.red(c), Color.green(c), Color.blue(c))
        fun shade(c: Int, p: LookParams) = rgb(LookShader.render(flat(c), p).getPixel(32, 32))
        // 색상 각도. 살은 20도 안팎이고 청록으로 물들면 커진다
        fun hue(c: List<Int>) = FloatArray(3).also { Color.RGBToHSV(c[0], c[1], c[2], it) }[0]
        for (c in listOf(0xFFE8BFA6, 0xFFC68E70, 0xFF7A4E3A)) {
            val was = hue(rgb(c.toInt()))
            val plain = hue(shade(c.toInt(), off))
            val kept = hue(shade(c.toInt(), on))
            log("피부 %x: 원래 %.0f도, 색감 %.0f도, 지키기 %.0f도".format(c, was, plain, kept))
            assertTrue("%x".format(c), abs(kept - was) < abs(plain - was) * 0.6f)
        }
        for (c in listOf(0xFF808080, 0xFFF4F4F4, 0xFF4F7A32, 0xFF6FA0D8, 0xFFC02020)) {
            val a = shade(c.toInt(), off)
            val b = shade(c.toInt(), on)
            assertTrue("%x $a $b".format(c), a.indices.all { abs(a[it] - b[it]) <= 3 })
        }
        val photo = photos.first { it.first == "skin" }.second
        val worn = LookParams(content.looks.first { it.id == "y2026m" }, 1f, 0f, skin = true)
        val seen = onScreen(photo, worn)
        val saved = PostProcess.apply(app, insert(scaled(photo, W * 2, H * 2), "qc_keep"), worn, null, false, "keep", "qc_keep", 0)
        val got = open(saved!!)
        val (mean, max) = gap(seen, got)
        log("피부색 지키기 화면과 저장: 평균 %.1f 최대 %.1f".format(mean, max))
        sheet("keep_skin", listOf("원본" to photo, "색감만" to onScreen(photo, worn.copy(skin = false)), "피부색 지키기" to scaled(got, W, H)), 3, 480)
        drop(saved)
        assertTrue(mean < 3f && max < 12f)
    }

    /** 주인공 살리기의 두 분위기: 화면과 저장이 같고, 영화처럼은 둘레의 색을 덜고 어둡게 하되 차갑게 하지 않는다 */
    @Test fun spotMoodsMatchAndDiffer() {
        val g = Glow(0.5f, 0.38f, 0.25f, 0.28f)
        // 12 x 16 칸의 네 귀퉁이와 밝힌 자리의 평균 색
        fun edge(b: Bitmap) = cells(b).let { c -> FloatArray(3) { i -> listOf(0, 11, 180, 191).map { k -> c[k][i] }.average().toFloat() } }
        fun mid(b: Bitmap) = cells(b).let { c -> FloatArray(3) { i -> listOf(65, 66, 77, 78).map { k -> c[k][i] }.average().toFloat() } }
        for ((name, photo) in photos) {
            val got = SpotMood.entries.associateWith { mood ->
                val seen = onScreen(photo) { SpotShader.effect(g, 0.6f, mood, W.toFloat(), H.toFloat()) }
                val src = insert(scaled(photo, W * 2, H * 2), "qc_spot")
                val saved = PostProcess.spotlight(app, src, g, 0.6f, mood)
                assertNotNull("$name $mood", saved)
                val b = scaled(open(saved!!), W, H)
                val (mean, max) = gap(seen, b)
                log("주인공 살리기 $name ${mood.key}: 평균 %.1f 최대 %.1f".format(mean, max))
                assertTrue("$name $mood 평균 $mean 최대 $max", mean < 3f && max < 12f)
                assertTrue("원본은 남는다", exists(src))
                drop(src, saved)
                b
            }
            sheet("spot_$name", listOf("원본" to photo, "공연처럼" to got.getValue(SpotMood.STAGE), "영화처럼" to got.getValue(SpotMood.FILM)), 3, 360)
            val film = got.getValue(SpotMood.FILM)
            val (e0, e1) = edge(photo) to edge(film)
            val (m0, m1) = mid(photo) to mid(film)
            log("  둘레 %s → %s, 안쪽 %s → %s".format(e0.toList(), e1.toList(), m0.toList(), m1.toList()))
            // 아주 어두운 밤 사진은 바랜 검정 때문에 귀퉁이가 조금 뜬다
            if (name != "night") assertTrue("$name 둘레가 어두워짐", e1.sum() < e0.sum())
            assertTrue("$name 안쪽이 둘레보다 더 살아남", m1.sum() / m0.sum() > e1.sum() / e0.sum())
            val stage = edge(got.getValue(SpotMood.STAGE))
            assertTrue("$name 공연처럼보다 덜 차갑다", e1[2] / e1[0] < stage[2] / stage[0])
        }
    }

    /**
     * 사람과 음식이 있는 사진 여덟 장(만든 그림, tools/make_people.py)으로 본다.
     * 주인공을 찾아 얼굴이 밝힌 자리 안에 드는지, 일행이면 모두 드는지, 얼굴이 밝아지되 하얗게 날아가지 않는지.
     */
    @Test fun peopleAreFoundAndSkinSurvives() {
        // 얼굴 상자. 사진 폭과 높이를 1로 본 값이고, 음식은 그릇
        fun a(l: Float, t: Float, r: Float, b: Float) = Area(l, t, r, b)
        val faces = linkedMapOf(
            "sun" to listOf(a(0.53f, 0.13f, 0.70f, 0.29f)),
            "back" to listOf(a(0.30f, 0.20f, 0.455f, 0.35f)),
            "indoor" to listOf(a(0.626f, 0.215f, 0.75f, 0.49f)),
            "group" to listOf(a(0.20f, 0.27f, 0.31f, 0.46f), a(0.44f, 0.375f, 0.55f, 0.55f), a(0.69f, 0.47f, 0.80f, 0.64f)),
            "passerby" to listOf(a(0.56f, 0.15f, 0.70f, 0.375f)),
            "rain" to listOf(a(0.50f, 0.356f, 0.55f, 0.40f)),
            "far" to listOf(a(0.17f, 0.617f, 0.19f, 0.645f)),
            "food" to listOf(a(0.40f, 0.35f, 0.88f, 0.75f)),
            // 풍경 속의 아주 작은 사람, 키가 다른 모자, 손에 든 빵, 옆을 지나가는 모르는 사람
            "tiny" to listOf(a(0.24f, 0.56f, 0.27f, 0.68f)),
            "mother" to listOf(a(0.40f, 0.05f, 0.53f, 0.21f), a(0.58f, 0.44f, 0.67f, 0.57f)),
            "hold" to listOf(a(0.30f, 0.32f, 0.80f, 0.52f)),
            "stranger" to listOf(a(0.43f, 0.17f, 0.53f, 0.27f)),
        )
        /** 얼굴 상자의 평균 밝기와, 어느 색이든 끝까지 찬 점의 비율(%) */
        fun look(b: Bitmap, f: Area): Pair<Float, Float> {
            val x = (f.left * b.width).toInt()
            val y = (f.top * b.height).toInt()
            val w = (f.width * b.width).toInt()
            val h = (f.height * b.height).toInt()
            val px = IntArray(w * h)
            b.getPixels(px, 0, w, x, y, w, h)
            val light = px.sumOf { 0.299 * Color.red(it) + 0.587 * Color.green(it) + 0.114 * Color.blue(it) } / px.size
            return light.toFloat() to 100f * px.count { maxOf(Color.red(it), Color.green(it), Color.blue(it)) >= 252 } / px.size
        }
        val bad = mutableListOf<String>()
        for ((name, boxes) in faces) {
            val photo = inst.context.assets.open("people/$name.webp").use { BitmapFactory.decodeStream(it)!! }
            val began = System.nanoTime()
            val all = subjectsIn(app, photo, content.subjects.keys)
            log("== 사람 사진 $name (${(System.nanoTime() - began) / 1_000_000}ms): " + all.joinToString { "%s %.2f (%.2f %.2f %.2f %.2f)".format(content.subjects[it.kind], it.score, it.box.left, it.box.top, it.box.right, it.box.bottom) })
            val g = Spotlight.auto(all)
            if (g == null) {
                bad += "$name 주인공을 못 찾음"
                continue
            }
            log("  밝힌 자리 %.2f %.2f, %.2f x %.2f, 다른 사람 %s".format(g.x, g.y, g.rx, g.ry, Spotlight.crowd(all)))
            if (Spotlight.crowd(all) != (name == "stranger")) bad += "$name 다른 사람 안내가 틀림"
            val tiles = mutableListOf("원본" to photo)
            for (mood in SpotMood.entries) for (power in listOf(0.6f, 1f)) {
                val b = SpotShader.render(photo, g, power, mood)
                tiles += "${mood.key} ${(power * 100).toInt()}" to b
                for ((i, f) in boxes.withIndex()) {
                    val (l0, c0) = look(photo, f)
                    val (l1, c1) = look(b, f)
                    val line = "%s %d %s %.0f%%: 밝기 %.0f → %.0f, 끝까지 찬 점 %.1f → %.1f%%".format(name, i + 1, mood.key, power * 100, l0, l1, c0, c1)
                    log("  $line")
                    if (l1 <= l0 || c1 > c0 + 6f) bad += line
                }
            }
            sheet("people_$name", tiles, 5, 300, 300 * photo.height / photo.width)
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** 가로로 들고 찍으면 화면 방향으로 돌려 입힌 뒤 되돌린다. 새어 든 빛처럼 자리가 있는 질감이 화면과 같은 쪽에 와야 한다 */
    @Test fun landscapeKeepsTextureSide() {
        val upright = photos[2].second
        for (look in content.looks.filter { it.leak > 0f || it.plate > 0f }.take(2)) for (turn in listOf(90, 270)) {
            val p = LookParams(look, 1f, 0f)
            // 화면에는 세상이 [turn] 만큼 돌아가 보인다. 찍은 사진은 가로로 바로 선다
            val landscape = turned(upright, (360 - turn).toFloat())
            val f = File(app.cacheDir, "land.jpg")
            f.outputStream().use { scaled(landscape, H * 2, W * 2).compress(Bitmap.CompressFormat.JPEG, 97, it) }
            val src = insertFile(f, "qc_land")
            val saved = PostProcess.apply(app, src, p, null, true, look.id, "qc_land", turn)!!
            val got = open(saved)
            assertTrue("가로 사진", got.width > got.height)
            val (mean, max) = gap(onScreen(upright, p), turned(got, turn.toFloat()))
            log("가로 ${look.id} $turn 도: 평균 %.1f 최대 %.1f".format(mean, max))
            assertTrue("원본 남기기", exists(src))
            assertTrue("${look.id} $turn", mean < 3f && max < 12f)
            drop(src, saved)
        }
    }

    /** 넓은 색(P3)으로 저장된 사진과 Ultra HDR 사진도 같은 색이 나오고, HDR 원본은 남아야 한다 */
    @Test fun wideColorAndHdr() {
        val photo = photos[0].second
        val look = content.look("s_iphone")
        val p = LookParams(look, 1f, 0f)
        val seen = onScreen(photo, p)

        val wide = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888, false, ColorSpace.get(ColorSpace.Named.DISPLAY_P3))
        Canvas(wide).drawBitmap(photo, 0f, 0f, null)
        val f = File(app.cacheDir, "wide.jpg")
        f.outputStream().use { wide.compress(Bitmap.CompressFormat.JPEG, 97, it) }
        val a = insertFile(f, "qc_p3")
        val pa = PostProcess.apply(app, a, p, null, false, look!!.id, "qc_p3", 0)!!
        val (m1, x1) = gap(seen, open(pa))
        log("P3 사진: 평균 %.1f 최대 %.1f".format(m1, x1))
        drop(a, pa)

        val hdr = photo.copy(Bitmap.Config.ARGB_8888, true)
        hdr.gainmap = Gainmap(scaled(photo, W / 4, H / 4)).apply { setRatioMax(3f, 3f, 3f) }
        f.outputStream().use { hdr.compress(Bitmap.CompressFormat.JPEG, 97, it) }
        val b = insertFile(f, "qc_hdr")
        assertTrue("시험 사진이 Ultra HDR 이 아님", open(b).hasGainmap())
        val pb = PostProcess.apply(app, b, p, null, false, look.id, "qc_hdr", 0)!!
        val (m2, x2) = gap(seen, open(pb))
        log("Ultra HDR 사진: 평균 %.1f 최대 %.1f".format(m2, x2))
        assertTrue("HDR 원본이 지워짐", exists(b))
        drop(b, pb)
        assertTrue("P3", m1 < 3f && x1 < 12f)
        assertTrue("HDR", m2 < 3f && x2 < 12f)
    }

    /** 밝은 곳일수록 더 빛나는 시험용 Ultra HDR 사진. 색마다 다른 지도로 만들어 흑백에 색이 남는지도 본다 */
    private fun hdrFile(photo: Bitmap, w: Int, h: Int, orientation: Int, f: File) {
        val base = scaled(photo, w, h).copy(Bitmap.Config.ARGB_8888, true)
        val map = scaled(photo, w / 4, h / 4).copy(Bitmap.Config.ARGB_8888, true)
        val row = IntArray(map.width)
        for (y in 0 until map.height) {
            map.getPixels(row, 0, map.width, 0, y, map.width, 1)
            for (x in row.indices) {
                val p = row[x]
                val l = (Color.red(p) * 0.3f + Color.green(p) * 0.59f + Color.blue(p) * 0.11f) / 255f
                val v = (((l - 0.6f) / 0.35f).coerceIn(0f, 1f) * 255f).toInt()
                row[x] = Color.rgb(v, v * 9 / 10, v * 7 / 10)
            }
            map.setPixels(row, 0, map.width, 0, y, map.width, 1)
        }
        base.gainmap = Gainmap(map).apply {
            setRatioMax(4f, 4f, 4f)
            displayRatioForFullHdr = 4f
        }
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 270f
            else -> 0f
        }
        val lying = if (deg == 0f) base else turned(base, deg)
        f.outputStream().use { lying.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(f.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
    }

    /** 12 x 16 칸마다 몇 배 더 빛나는지 (로그) */
    private fun boost(b: Bitmap): FloatArray {
        val g = b.gainmap ?: return FloatArray(0)
        val c = cells(g.gainmapContents.copy(Bitmap.Config.ARGB_8888, false))
        return FloatArray(c.size) { i ->
            (0..2).map { ch -> HdrMath.boostOf(c[i][ch].toInt().coerceIn(0, 255), g.ratioMin[ch], g.ratioMax[ch], g.gamma[ch]) }.average().toFloat()
        }
    }

    private fun together(a: FloatArray, b: FloatArray): Float {
        val ma = a.average()
        val mb = b.average()
        val ab = a.indices.sumOf { (a[it] - ma) * (b[it] - mb) }
        return (ab / kotlin.math.sqrt(a.sumOf { (it - ma) * (it - ma) } * b.sumOf { (it - mb) * (it - mb) })).toFloat()
    }

    /** 색감, 날짜, 영화 비율, 주인공 살리기를 거쳐도 Ultra HDR 의 밝기 지도가 제자리에 남나 */
    @Test fun hdrSurvivesEditing() {
        val f = File(app.cacheDir, "hdr.jpg")
        val bad = mutableListOf<String>()
        val mono = content.looks.first { it.mono != null && it.plate == 0f && it.leak == 0f }
        val looks = listOf(content.look("s_iphone")!!, mono, content.looks.maxBy { it.roll })
        for ((name, photo) in photos.take(3)) {
            for (o in listOf(ExifInterface.ORIENTATION_NORMAL, ExifInterface.ORIENTATION_ROTATE_90)) {
                hdrFile(photo, W * 2, H * 2, o, f)
                val src = insertFile(f, "qc_hdr_$name")
                val want = open(src).let { if (o == ExifInterface.ORIENTATION_NORMAL) it else turned(it, 90f) }
                val b0 = boost(want)
                assertTrue("시험 사진이 Ultra HDR 이 아님", b0.isNotEmpty())
                val done = looks.map { it.id to PostProcess.apply(app, src, LookParams(it, 1f, 0f), null, true, it.id, "qc_$name", if (o == 1) 0 else 90) } +
                    ("date" to PostProcess.apply(app, src, LookParams(null, 0f, 0f), null, true, "", "qc_$name", 0, stamp = true)) +
                    ("focus" to PostProcess.spotlight(app, src, Glow(0.5f, 0.6f, 0.2f, 0.25f), 1f, SpotMood.STAGE))
                for ((what, uri) in done) {
                    val got = open(uri!!)
                    val b1 = boost(got)
                    val same = if (b1.isEmpty()) 0f else together(b0, b1)
                    val gray = got.gainmap?.gainmapContents?.copy(Bitmap.Config.ARGB_8888, false)?.let { m ->
                        cells(m).maxOf { c -> maxOf(c[0], c[1], c[2]) - minOf(c[0], c[1], c[2]) }
                    } ?: 0f
                    val line = "HDR 남기기 $name 방향 $o $what: 가장 밝은 칸 %.2f 배 -> %.2f 배, 자리 맞음 %.2f, 지도의 색 %.1f".format(
                        kotlin.math.exp(b0.max()), if (b1.isEmpty()) 0f else kotlin.math.exp(b1.max()), same, gray)
                    log(line)
                    // 주인공 살리기는 둘레를 일부러 줄이므로 자리가 덜 맞아도 된다
                    if (b1.isEmpty() || same < (if (what == "focus") 0.3f else 0.85f) || gray > 4f || b1.max() > b0.max() + 0.05f) bad += line
                    app.contentResolver.openInputStream(uri)!!.use { i ->
                        if (o == 1 && name == "backlight") File(out, "hdr_${name}_$what.jpg").outputStream().use { i.copyTo(it) }
                    }
                    drop(uri)
                }
                if (o == 1 && name == "backlight") f.copyTo(File(out, "hdr_${name}_src.jpg"), true)
                drop(src)
            }
        }
        // 가로 사진을 영화 비율로 자를 때
        hdrFile(scaled(photos[0].second, W, H), H, W, ExifInterface.ORIENTATION_NORMAL, f)
        val wide = insertFile(f, "qc_hdr_wide")
        val cut = PostProcess.apply(app, wide, LookParams(looks[0], 1f, 0f), 2.39f, true, "cut", "qc_wide", 90)!!
        val c = open(cut)
        val shape = c.gainmap?.gainmapContents?.let { it.width.toFloat() / it.height } ?: 0f
        log("HDR 남기기 영화 비율: 사진 ${c.width}x${c.height}, 지도 비율 %.2f".format(shape))
        if (abs(shape - c.width.toFloat() / c.height) > 0.05f) bad += "영화 비율 $shape"
        drop(wide, cut)

        // 1200만 화소에서 더 걸리는 시간과 커지는 파일
        hdrFile(photos[0].second, 3024, 4032, ExifInterface.ORIENTATION_NORMAL, f)
        val big = insertFile(f, "qc_hdr_big")
        val b = open(big)
        val t0 = System.nanoTime()
        val light = HdrLight.of(b)!!
        val t1 = System.nanoTime()
        light.onto(b)
        val t2 = System.nanoTime()
        val p = LookParams(looks[0], 1f, 0f)
        val t3 = System.nanoTime()
        val saved = PostProcess.apply(app, big, p, null, true, "big", "qc_hdr_big", 0)!!
        val t4 = System.nanoTime()
        fun size(u: Uri) = app.contentResolver.openFileDescriptor(u, "r")!!.use { it.statSize / 1024 }
        val with = size(saved)
        val plain = open(saved).let { x ->
            x.gainmap = null
            File(app.cacheDir, "plain.jpg").apply { outputStream().use { x.compress(Bitmap.CompressFormat.JPEG, 95, it) } }.length() / 1024
        }
        log("HDR 남기기 1200만 화소: 집기 ${(t1 - t0) / 1_000_000}ms, 얹기 ${(t2 - t1) / 1_000_000}ms, 저장까지 모두 ${(t4 - t3) / 1_000_000}ms, 파일 ${with}KB (지도 없으면 ${plain}KB)")
        drop(big, saved)
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** 바로 세우고 자르기: 기운 지평선이 눕고, 빈 귀퉁이가 없고, Ultra HDR 의 밝기 지도도 같이 돌아가며, 고른 사진은 남는다 */
    /** 네 귀퉁이 색이 다른 사진 파일. 왼쪽 위부터 빨강, 초록, 파랑, 흰색 */
    private fun quarters(w: Int, h: Int, orientation: Int, made: String?): File {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val p = Paint()
        Canvas(b).apply {
            for ((i, c) in listOf(Color.RED, Color.GREEN, Color.BLUE, Color.WHITE).withIndex()) {
                p.color = c
                drawRect(i % 2 * w / 2f, i / 2 * h / 2f, (i % 2 + 1) * w / 2f, (i / 2 + 1) * h / 2f, p)
            }
        }
        val f = File(app.cacheDir, "quarters.jpg")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        b.recycle()
        ExifInterface(f.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            if (made != null) setAttribute(ExifInterface.TAG_SOFTWARE, made)
            saveAttributes()
        }
        return f
    }

    private fun corners(b: Bitmap): String = listOf(1 to 1, 3 to 1, 1 to 3, 3 to 3).joinToString("") { (x, y) ->
        val c = b.getPixel(b.width * x / 4, b.height * y / 4)
        val (r, g, l) = Triple(Color.red(c) > 128, Color.green(c) > 128, Color.blue(c) > 128)
        if (r && g && l) "W" else if (r) "R" else if (g) "G" else if (l) "B" else "?"
    }

    /** 아주 큰 사진도 남길 자리는 줄이지 않고 저장하나 (메모리 때문에 통째로는 줄여서 연다) */
    @Test fun cutKeepsABigPhotoSharp() {
        val src = insertFile(quarters(5200, 4600, ExifInterface.ORIENTATION_ROTATE_90, "PhotoCoach y1970"), "qc_big")
        var small = false
        val saved = PostProcess.cut(app, src, Cut(zoom = 2f)) { small = true }!!
        val got = open(saved)
        log("큰 사진 자르기: %d x %d, 줄임 %s, %s".format(got.width, got.height, small, corners(got)))
        assertEquals(2300, got.width)
        assertEquals(2600, got.height)
        assertTrue("줄이지 않았다", !small)
        assertEquals("BRWG", corners(got))
        assertTrue("색을 고친 사진은 잘라도 그 표시가 남는다", PostProcess.edited(app, saved))
        val all = PostProcess.cut(app, src, Cut(turn = 1f)) { small = true }!!
        assertTrue("통째로 두면 줄였다고 알린다", small || open(all).width > 4000)
        drop(src, saved, all)
    }

    /** 거울에 비친 채 적힌 사진(다른 앱의 셀카)도 갤러리에서 보이는 대로 저장하나 */
    @Test fun mirroredPhotosStayAsSeen() {
        for ((o, want) in listOf(
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to "GRWB", ExifInterface.ORIENTATION_FLIP_VERTICAL to "BWRG",
            ExifInterface.ORIENTATION_TRANSPOSE to "RBGW", ExifInterface.ORIENTATION_TRANSVERSE to "WGBR",
        )) {
            val file = quarters(800, 600, o, null)
            // 안드로이드가 보여 주는 모습과도 같은지 본다 (미리보기가 이것을 쓴다)
            val seen = android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(file)) { d, _, _ -> d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE }
            assertEquals("보이는 모습 $o", want, corners(seen))
            val src = insertFile(file, "qc_mirror")
            val saved = PostProcess.cut(app, src, Cut(zoom = 1.1f))!!
            assertEquals("저장한 모습 $o", want, corners(open(saved)))
            drop(src, saved)
        }
    }

    @Test fun cutLevelsTheHorizon() {
        // 하늘과 바다, 건물이 시계 방향으로 6도 기운 그림
        val lean = Bitmap.createBitmap(W * 2, H * 2, Bitmap.Config.ARGB_8888)
        Canvas(lean).apply {
            drawColor(0xFFB8D4EC.toInt())
            rotate(6f, W.toFloat(), H.toFloat())
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = 0xFF2A5A78.toInt()
            drawRect(-W * 2f, H * 1.1f, W * 4f, H * 6f, p)
            p.color = 0xFF6A4A3A.toInt()
            drawRect(W * 1.2f, H * 0.6f, W * 1.6f, H * 1.1f, p)
        }
        fun level(b: Bitmap): Float? {
            val s = scaled(b, 240, 240 * b.height / b.width)
            return LevelFinder.find(FloatArray(s.width * s.height) { i -> s.getPixel(i % s.width, i / s.width).let { Color.red(it) * 0.3f + Color.green(it) * 0.59f + Color.blue(it) * 0.11f } }, s.width, s.height)
        }
        assertEquals(-6f, level(lean)!!, 0.7f)
        val src = insert(lean, "qc_lean")
        val saved = PostProcess.cut(app, src, Cut(turn = -6f, ratio = 0.8f))!!
        val got = open(saved)
        sheet("cut", listOf("원본" to lean, "바로 세움" to got), 2, 480)
        log("바로 세우기: %d x %d, 남은 기울기 %.2f".format(got.width, got.height, level(got)))
        assertEquals(0f, level(got)!!, 0.7f)
        assertEquals(0.8f, got.width.toFloat() / got.height, 0.01f)
        val f = Cut(turn = -6f, ratio = 0.8f).frame(W * 2f, H * 2f)
        assertEquals(f.halfW * 2, got.width.toFloat(), 2f)
        for (x in listOf(2, got.width - 3)) for (y in listOf(2, got.height - 3)) got.getPixel(x, y).let {
            assertTrue("귀퉁이가 비지 않음 $x $y", Color.red(it) + Color.green(it) + Color.blue(it) > 150)
        }
        assertTrue("고른 사진은 남는다", exists(src))
        assertTrue("자르기만 한 사진에는 색감을 새로 입힐 수 있다", !PostProcess.edited(app, saved))
        drop(src, saved)

        // 밝은 곳일수록 더 빛나게 만든 사진이니, 자른 뒤에도 밝기와 지도가 같은 자리에 있어야 한다
        val file = File(app.cacheDir, "hdr.jpg")
        for ((name, photo) in photos.take(3)) {
            hdrFile(photo, W * 2, H * 2, ExifInterface.ORIENTATION_ROTATE_90, file)
            val from = insertFile(file, "qc_cut_$name")
            val done = PostProcess.cut(app, from, Cut(turn = 9f, ratio = 1f, zoom = 1.4f, cx = 0.6f, cy = 0.4f))!!
            val b = open(done)
            val glow = boost(b)
            fun bright(x: Bitmap) = cells(x).map { c -> ((c[0] * 0.3f + c[1] * 0.59f + c[2] * 0.11f) / 255f - 0.6f).coerceIn(0f, 0.35f) }.toFloatArray()
            val lit = bright(b)
            val same = if (glow.isEmpty()) 0f else together(glow, lit)
            log("HDR 자르기 $name: 지도와 밝은 곳의 자리 맞음 %.2f".format(same))
            // 자른 자리에 밝은 곳이 없으면 지도도 없는 것이 맞다
            if (lit.max() > 0.1f) assertTrue("$name $same", same > 0.8f)
            drop(from, done)
        }
    }

    /** 영상에 입히는 색 표가 같은 색감의 사진과 같은 색을 내나 */
    @Test fun videoTableMatchesPhoto() {
        val bad = mutableListOf<String>()
        for (l in content.looks) {
            val p = LookCube.colorOnly(LookParams(l, 1f, 0f))
            val cube = LookCube.of(p)
            var sum = 0f
            var n = 0
            var worst = 0f
            for ((_, photo) in photos) {
                val small = scaled(photo, 90, 120)
                val want = LookShader.render(small, p)
                for (y in 5 until 120 step 10) for (x in 5 until 90 step 10) {
                    val got = lookUp(cube, small.getPixel(x, y))
                    val w = want.getPixel(x, y)
                    val d = maxOf(abs(got[0] - Color.red(w)), abs(got[1] - Color.green(w)), abs(got[2] - Color.blue(w)))
                    sum += d; n++; worst = maxOf(worst, d)
                }
            }
            val line = "영상 색 표 %-12s 평균 %.1f 최대 %.1f".format(l.id, sum / n, worst)
            log(line)
            if (sum / n > 2f) bad += line
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** 색 표에서 이웃 여덟 칸을 거리만큼 섞어 읽는다 (Media3 가 GPU 에서 하는 것과 같다) */
    private fun lookUp(cube: Array<Array<IntArray>>, c: Int): FloatArray {
        val n = LookCube.N - 1
        val f = floatArrayOf(Color.red(c) * n / 255f, Color.green(c) * n / 255f, Color.blue(c) * n / 255f)
        val out = FloatArray(3)
        for (k in 0 until 8) {
            var w = 1f
            val at = IntArray(3) { i ->
                val lo = f[i].toInt().coerceAtMost(n - 1)
                val up = k shr i and 1
                w *= if (up == 1) f[i] - lo else 1f - (f[i] - lo)
                lo + up
            }
            val v = cube[at[0]][at[1]][at[2]]
            out[0] += w * Color.red(v); out[1] += w * Color.green(v); out[2] += w * Color.blue(v)
        }
        return out
    }

    /** 2억 화소 사진도 메모리가 모자라지 않게 줄여 열고, 원본은 남긴다. 사진은 screens.yml 이 미리 넣는다 */
    @Test fun hugePhoto() {
        val big = File("/data/local/tmp/big.jpg")
        assumeTrue(big.canRead())
        val src = insertFile(big, "qc_big")
        val look = content.look("s_iphone")!!
        val t0 = System.currentTimeMillis()
        val colored = PostProcess.apply(app, src, LookParams(look, 1f, 0f), null, false, look.id, "qc_big", 0, stamp = true)
        val t1 = System.currentTimeMillis()
        val spot = PostProcess.spotlight(app, src, Glow(0.5f, 0.4f, 0.2f, 0.3f), 1f, SpotMood.FILM)
        val card = PostProcess.card(app, src, listOf("구도" to "3분할", "색감" to look.title))
        val size = colored?.let { u ->
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            app.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }
            "${o.outWidth}x${o.outHeight}"
        }
        log("2억 화소: 색 입힌 크기 $size, ${t1 - t0}ms, 주인공 살리기 ${spot != null}, 결과 카드 ${card != null}")
        assertNotNull(colored)
        assertNotNull(spot)
        assertNotNull(card)
        assertTrue("줄여서 연 사진의 원본이 지워짐", exists(src))
        drop(src, colored, spot, card)
    }

    /** 깨진 사진이면 원본을 건드리지 않고 못 했다고 알린다 */
    @Test fun brokenPhotoIsLeftAlone() {
        val f = File(app.cacheDir, "broken.jpg").apply { writeBytes(ByteArray(2000) { (it * 7).toByte() }) }
        val src = insertFile(f, "qc_broken")
        val saved = runCatching { PostProcess.apply(app, src, LookParams(content.looks.first(), 1f, 0f), null, false, "x", "qc_broken", 0) }.getOrNull()
        assertNull(saved)
        assertTrue(exists(src))
        drop(src)
    }

    /** 확장 모드에서 미리보기 그림으로 재는 밝기: 위가 밝은 화면, 돌려 든 화면 */
    @Test fun statsFollowHold() {
        val b = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(30, 30, 30))
        c.drawRect(0f, 0f, 300f, 130f, Paint().apply { color = Color.rgb(120, 170, 240) })
        val up = statsFromBitmap(b, 0)
        assertTrue("하늘이 밝다", up.topMean > 0.55f && up.mean < 0.4f)
        assertTrue("하늘이 파랗다", up.topBlue > 0.1f && up.topSat > 0.1f)
        for (deg in listOf(90, 180, 270)) {
            // 그림을 반대로 돌려 두면 바로 세웠을 때와 같은 값이 나와야 한다
            val s = statsFromBitmap(turned(b, (360 - deg).toFloat()), deg)
            assertEquals("$deg", up.topMean, s.topMean, 0.06f)
            assertEquals("$deg", up.mean, s.mean, 0.03f)
        }
    }

    /**
     * 모드를 바꾸는 동안 화면이 바쁘면 CameraX 가 '열림'을 빠뜨린다. 그림이 들어오는데 카메라가 멈췄다고 하지 않아야 한다.
     * 셔터도 이 안내가 떠 있으면 찍지 않는다.
     */
    @Test fun busyScreenIsNotABrokenCamera() {
        inst.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.CAMERA)
        val act = inst.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        lateinit var cam: CameraController
        lateinit var view: PreviewView
        val photo = BindConfig(CaptureMode.PHOTO, Ratio.R3_4, ultraHdr = false, raw = false)
        inst.runOnMainSync {
            view = PreviewView(act).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
            act.setContentView(view)
            cam = CameraController(act)
            cam.bind(act, view, photo)
        }
        fun state(): Pair<String, Boolean> {
            var s = "" to false
            inst.runOnMainSync {
                val info = ProcessCameraProvider.getInstance(app).get().getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA)
                s = "${info.cameraState.value?.type}" to view.streaming()
            }
            return s
        }
        fun waitStream() {
            val end = System.currentTimeMillis() + 60_000
            while (System.currentTimeMillis() < end) {
                if (cam.bound.value.ready && state().second) return
                Thread.sleep(300)
            }
        }
        waitStream()
        assertTrue("처음에 그림이 안 들어옴: ${state()}", state().second)
        for ((i, mode) in listOf(CaptureMode.PRO, CaptureMode.PHOTO, CaptureMode.PRO, CaptureMode.PHOTO).withIndex()) {
            inst.runOnMainSync {
                cam.bind(act, view, photo.copy(mode = mode))
                Thread.sleep(2500)
            }
            Thread.sleep(CLOSED_MS + 2500)
            val (type, stream) = state()
            log("화면이 바쁠 때 모드 바꾸기 ${i + 1}: CameraX 상태 $type, 그림 $stream, 안내 ${cam.trouble.value}")
            if (stream) assertNull("그림이 들어오는데 안내가 뜸", cam.trouble.value)
        }
        inst.runOnMainSync {
            cam.release()
            act.finish()
        }
    }

    private companion object {
        const val W = 720
        const val H = 960
    }
}
