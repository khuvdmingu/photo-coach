package com.personal.photocoach.camera

import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import com.personal.photocoach.coach.PhotoMeta

/** 고른 사진에서 촬영 값만 읽는다. 위치는 읽지 않고, 읽은 값도 저장하지 않는다 */
object PhotoMetaReader {
    @Suppress("DEPRECATION")
    fun read(context: Context, uri: Uri): PhotoMeta? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val x = ExifInterface(input)
            fun num(tag: String): Double? = x.getAttributeDouble(tag, Double.NaN).takeIf { !it.isNaN() && !it.isInfinite() }
            val maker = x.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
            val model = x.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
            PhotoMeta(
                iso = x.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, 0).takeIf { it > 0 },
                exposureNs = num(ExifInterface.TAG_EXPOSURE_TIME)?.takeIf { it > 0 }?.let { (it * 1e9).toLong() },
                fNumber = num(ExifInterface.TAG_F_NUMBER)?.takeIf { it > 0 }?.toFloat(),
                equivMm = x.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0).takeIf { it > 0 },
                focalMm = num(ExifInterface.TAG_FOCAL_LENGTH)?.takeIf { it > 0 }?.toFloat(),
                ev = num(ExifInterface.TAG_EXPOSURE_BIAS_VALUE)?.toFloat(),
                // 첫 비트가 1 이면 플래시가 터진 사진
                flash = x.getAttributeInt(ExifInterface.TAG_FLASH, -1).takeIf { it >= 0 }?.let { it and 1 == 1 },
                camera = if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim(),
            )
        }
    }.getOrNull()
}
