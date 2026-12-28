package com.personal.photocoach.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.ui.graphics.toArgb
import com.personal.photocoach.coach.Cut
import com.personal.photocoach.coach.Glow
import com.personal.photocoach.coach.SpotMood
import com.personal.photocoach.ui.Print
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 찍은 사진(카메라가 저장한 JPEG)에 색감을 입혀 다시 저장한다.
 * 카메라 처리(삼성 확장 모드 포함)는 그대로 두고 그 결과 위에 색만 더한다.
 * 원래 사진 정보(찍은 시각, 기기, 노출)는 EXIF 로 옮겨 적는다.
 */
object PostProcess {
    internal val STAMP get() = Print.Stamp.toArgb()

    /** 비트맵 하나가 이보다 크면 그리기에서 막히므로 줄여서 연다 (100MB 제한 아래) */
    private const val MAX_BYTES = 90_000_000L

    @Suppress("DEPRECATION")
    private val exifTags = listOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_ISO_SPEED_RATINGS,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
    )

    /**
     * @param cinema 가로 사진일 때만 자르는 영화 비율 (2.39 같은 값). 세로 사진은 그대로
     * @param keepOriginal true 면 원본은 두고 색 입힌 사진을 새로 저장. false 라도 지우면 잃는 것이 있으면 남긴다
     * @param name 원본 이름(확장자 없이). RAW, 원본과 이름이 짝이 맞게 이어 쓴다
     * @param screenTurn 바로 선 사진을 미리보기(세로 화면) 방향으로 돌리는 각도. 질감을 미리보기와 같은 방향, 크기로 입히려고
     * @param stamp 오른쪽 아래에 찍은 날짜와 시각을 넣는다
     * @return 색 입힌 사진의 주소
     */
    fun apply(
        context: Context, uri: Uri, params: LookParams, cinema: Float?, keepOriginal: Boolean,
        label: String, name: String, screenTurn: Int, stamp: Boolean = false,
    ): Uri? {
        val opened = open(context, uri) ?: return null
        val tags = opened.tags
        var bmp = opened.bmp
        // 원본을 지우면 잃는 것이 있으면 남긴다: 줄여서 연 큰 사진(50MP 이상), Ultra HDR 사진(밝기 지도를 옮긴 결과를 폰에서 확인할 때까지)
        val mustKeep = opened.shrunk || (opened.gainmap && !params.isIdentity)

        // 1) 영화 비율 (가로 사진만)
        if (cinema != null && bmp.width > bmp.height) {
            val targetH = (bmp.width / cinema).toInt()
            if (targetH in 1 until bmp.height) {
                val top = (bmp.height - targetH) / 2
                val c = Bitmap.createBitmap(bmp, 0, top, bmp.width, targetH)
                if (c !== bmp) bmp.recycle()
                bmp = c
            }
        }

        // Ultra HDR 사진이면 밝기 지도를 집어 두었다가 다 고친 뒤 얹는다
        val light = hdrOf(bmp)

        // 2) 색 입히기 (GPU)
        var out = if (params.isIdentity) {
            bmp
        } else {
            val screen = turned(bmp, screenTurn.toFloat())
            val colored = LookShader.render(screen, params)
            screen.recycle()
            turned(colored, (360 - screenTurn) % 360f)
        }

        // 3) 날짜 도장. 색과 질감 위에 찍는다
        if (stamp) out = stamped(out, stampText(tags[ExifInterface.TAG_DATETIME_ORIGINAL] ?: tags[ExifInterface.TAG_DATETIME]))

        if (Build.VERSION.SDK_INT >= 34) light?.onto(out)

        val saved = save(
            context, out, tags,
            name = if (label.isNotEmpty()) name + "_" + label else if (params.isIdentity) name + "_date" else name + "_color",
            label = label,
        )
        // 밝기 지도를 읽지 못했으면 새 사진에는 지도가 빠졌을 수 있다
        val lightLost = opened.gainmap && light == null
        if (saved != null && !keepOriginal && !mustKeep && !lightLost) runCatching { context.contentResolver.delete(uri, null, null) }
        return saved
    }

    /** 주인공 살리기. 원본은 그대로 두고 새 사진으로 저장한다 */
    fun spotlight(context: Context, uri: Uri, glow: Glow, power: Float, mood: SpotMood): Uri? {
        val opened = open(context, uri) ?: return null
        val bmp = opened.bmp
        val light = hdrOf(bmp)
        val out = SpotShader.render(bmp, glow, power, mood)
        bmp.recycle()
        if (Build.VERSION.SDK_INT >= 34) light?.onto(out)
        return save(context, out, opened.tags, nameOf(context, uri) + "_focus", "focus")
    }

    /** 이미 찍은 사진에 색감을 입혀 새 사진으로 저장한다. 고른 사진은 그대로 둔다 */
    fun recolor(context: Context, uri: Uri, params: LookParams): Uri? =
        apply(context, uri, params, cinema = null, keepOriginal = true, label = params.look?.id ?: "", name = nameOf(context, uri), screenTurn = 0)

    /** 바로 세우고 자른다. 고른 사진은 그대로 두고 새 사진으로 저장한다 */
    fun cut(context: Context, uri: Uri, cut: Cut): Uri? {
        val opened = open(context, uri) ?: return null
        val bmp = opened.bmp
        val light = hdrOf(bmp)
        val f = cut.frame(bmp.width.toFloat(), bmp.height.toFloat())
        val out = Bitmap.createBitmap((f.halfW * 2).toInt().coerceAtLeast(1), (f.halfH * 2).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val m = Matrix().apply {
            postTranslate(-f.cx, -f.cy)
            postRotate(cut.turn)
            postTranslate(out.width / 2f, out.height / 2f)
        }
        Canvas(out).drawBitmap(bmp, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        val moved = if (Build.VERSION.SDK_INT >= 34) light?.cut(cut, bmp.width, bmp.height) else null
        bmp.recycle()
        if (Build.VERSION.SDK_INT >= 34) moved?.onto(out)
        return save(context, out, opened.tags, nameOf(context, uri) + "_cut", "cut")
    }

    /** 이 앱이 이미 색을 고쳐 저장한 사진인가. 그 위에 또 입히면 색이 겹친다 (자르기만 한 것은 뺀다) */
    fun edited(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).getAttribute(ExifInterface.TAG_SOFTWARE) }?.let { it.startsWith("PhotoCoach") && !it.endsWith(" cut") } == true
    }.getOrDefault(false)

    /** 메모리가 모자라 밝기 지도를 못 읽어도 사진은 저장한다 */
    private fun hdrOf(bmp: Bitmap): HdrLight? =
        if (Build.VERSION.SDK_INT >= 34) runCatching { HdrLight.of(bmp) }.getOrNull() else null

    private fun nameOf(context: Context, uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }?.substringBeforeLast('.') ?: "PhotoCoach"

    /**
     * 결과 카드: 종이 바탕에 사진을 놓고 아래에 [facts] (이름, 값)를 적은 새 사진. 원본은 그대로 둔다.
     * 올리거나 보내기 좋게 긴 변을 2160 으로 줄인다.
     */
    fun card(context: Context, uri: Uri, facts: List<Pair<String, String>>): Uri? {
        val opened = open(context, uri) ?: return null
        var photo = opened.bmp
        val k = 2160f / maxOf(photo.width, photo.height)
        if (k < 1f) {
            val small = Bitmap.createScaledBitmap(photo, (photo.width * k).toInt().coerceAtLeast(1), (photo.height * k).toInt().coerceAtLeast(1), true)
            if (small !== photo) photo.recycle()
            photo = small
        }
        val unit = minOf(photo.width, photo.height) / 100f
        val pad = 5 * unit
        val rowH = 10 * unit
        val rows = facts.chunked(2)
        val out = Bitmap.createBitmap(
            (photo.width + pad * 2).toInt(), (photo.height + pad * 2 + rows.size * rowH + pad * 0.6f).toInt(), Bitmap.Config.ARGB_8888,
        )
        val c = Canvas(out)
        c.drawColor(Print.Paper.toArgb())
        c.drawBitmap(photo, pad, pad, null)
        val bottom = pad + photo.height
        photo.recycle()
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Print.Small.toArgb(); alpha = 170; textSize = 2.6f * unit }
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Print.Big.toArgb(); typeface = Typeface.DEFAULT_BOLD }
        val column = (out.width - pad * 3) / 2f
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { i, (name, value) ->
                val x = pad + i * (column + pad)
                val y = bottom + pad + r * rowH
                c.drawText(name, x, y + 2.4f * unit, small)
                // 긴 색감 이름은 칸에 맞게 글자를 줄인다
                big.textSize = 3.8f * unit
                val wide = big.measureText(value)
                if (wide > column) big.textSize *= column / wide
                c.drawText(value, x, y + 7 * unit, big)
            }
        }
        return save(context, out, opened.tags, nameOf(context, uri) + "_card", "card")
    }

    /**
     * 바로 세운 사진과 새 사진에 옮겨 적을 EXIF.
     * [shrunk] 는 너무 커서 줄여 열었는지, [gainmap] 은 원본이 Ultra HDR 인지 (둘 다 원본을 지우면 잃는 것)
     */
    private class Opened(val bmp: Bitmap, val tags: Map<String, String>, val shrunk: Boolean, val gainmap: Boolean)

    private fun open(context: Context, uri: Uri): Opened? {
        val cr = context.contentResolver

        // 1) 원래 EXIF 읽기
        val tags = mutableMapOf<String, String>()
        var orientation = ExifInterface.ORIENTATION_NORMAL
        cr.openInputStream(uri)?.use { input ->
            val exif = ExifInterface(input)
            orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            for (t in exifTags) exif.getAttribute(t)?.let { tags[t] = it }
        }

        // 2) 열기 (너무 크면 줄여서)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth.toLong() / sample * (bounds.outHeight.toLong() / sample) * 4L > MAX_BYTES) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = sample
        }
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val gainmap = Build.VERSION.SDK_INT >= 34 && bmp.hasGainmap()

        // 3) 방향 바로 세우기
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        return Opened(turned(bmp, deg), tags, shrunk = sample > 1, gainmap = gainmap)
    }

    /** 완성본을 공개할 때까지 미완성으로 둔다. 실패하면 그 항목만 지운다. [out] 은 쓰고 비운다 */
    private fun save(context: Context, out: Bitmap, tags: Map<String, String>, name: String, label: String): Uri? {
        val cr = context.contentResolver
        var pending: Uri? = null
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name + ".jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PhotoCoach")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val target = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            pending = target
            val written = cr.openOutputStream(target, "w")?.use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            if (written != true) return null
            cr.openFileDescriptor(target, "rw")?.use { pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                for ((k, v) in tags) exif.setAttribute(k, v)
                exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                exif.setAttribute(ExifInterface.TAG_SOFTWARE, "PhotoCoach $label")
                exif.saveAttributes()
            } ?: return null
            val publish = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (cr.update(target, publish, null, null) != 1) return null
            pending = null
            return target
        } finally {
            out.recycle()
            pending?.let { runCatching { cr.delete(it, null, null) } }
        }
    }

    /** EXIF 의 2026:12:21 18:30:05 를 2026. 12. 21. 18:30 으로. 읽을 수 없으면 지금 시각 */
    fun stampText(exif: String?): String {
        val m = Regex("""(\d{4}):(\d{2}):(\d{2}) (\d{2}:\d{2})""").find(exif ?: "")
            ?: return SimpleDateFormat("yyyy. MM. dd. HH:mm", Locale.US).format(Date())
        val (y, mo, d, t) = m.destructured
        return "$y. $mo. $d. $t"
    }

    /** 필름 날짜처럼 오른쪽 아래에 주황 글자 */
    private fun stamped(src: Bitmap, text: String): Bitmap {
        val b = if (src.isMutable) src else src.copy(Bitmap.Config.ARGB_8888, true).also { src.recycle() }
        val short = minOf(b.width, b.height)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = STAMP
            textSize = short * 0.032f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            setShadowLayer(short * 0.004f, 0f, 0f, 0x99000000.toInt())
        }
        Canvas(b).drawText(text, b.width - short * 0.045f, b.height - short * 0.045f, paint)
        return b
    }

    /** 시계 방향으로 돌린다. 돌렸으면 앞의 것은 비운다 */
    private fun turned(src: Bitmap, deg: Float): Bitmap {
        if (deg == 0f) return src
        val m = Matrix().apply { postRotate(deg) }
        val r = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (r !== src) src.recycle()
        return r
    }
}
