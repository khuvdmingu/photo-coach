package com.personal.photocoach.camera

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore

/**
 * 찍은 사진(카메라가 저장한 JPEG)에 색감을 입혀 다시 저장한다.
 * 카메라 처리(삼성 확장 모드 포함)는 그대로 두고 그 결과 위에 색만 더한다.
 * 원래 사진 정보(찍은 시각, 기기, 노출)는 EXIF 로 옮겨 적는다.
 */
object PostProcess {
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
     * @param keepOriginal true 면 원본은 두고 색 입힌 사진을 새로 저장
     * @param name 원본 이름(확장자 없이). RAW, 원본과 이름이 짝이 맞게 이어 쓴다
     * @param screenTurn 바로 선 사진을 미리보기(세로 화면) 방향으로 돌리는 각도. 질감을 미리보기와 같은 방향, 크기로 입히려고
     * @return 색 입힌 사진의 주소
     */
    fun apply(
        context: Context, uri: Uri, params: LookParams, cinema: Float?, keepOriginal: Boolean,
        label: String, name: String, screenTurn: Int,
    ): Uri? {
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
        var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

        // 3) 방향 바로 세우기
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        bmp = turned(bmp, deg)

        // 4) 영화 비율 (가로 사진만)
        if (cinema != null && bmp.width > bmp.height) {
            val targetH = (bmp.width / cinema).toInt()
            if (targetH in 1 until bmp.height) {
                val top = (bmp.height - targetH) / 2
                val c = Bitmap.createBitmap(bmp, 0, top, bmp.width, targetH)
                if (c !== bmp) bmp.recycle()
                bmp = c
            }
        }

        // 5) 색 입히기 (GPU)
        val out = if (params.isIdentity) {
            bmp
        } else {
            val screen = turned(bmp, screenTurn.toFloat())
            val colored = LookShader.render(screen, params)
            screen.recycle()
            turned(colored, (360 - screenTurn) % 360f)
        }

        // 완성본을 공개할 때까지 원본은 그대로 둔다. 실패 시 미완성 항목만 정리한다.
        var pending: Uri? = null
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, (if (label.isEmpty()) name + "_color" else name + "_" + label) + ".jpg")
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
            if (!keepOriginal) runCatching { cr.delete(uri, null, null) }
            return target
        } finally {
            out.recycle()
            pending?.let { runCatching { cr.delete(it, null, null) } }
        }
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
