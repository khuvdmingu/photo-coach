package com.personal.photocoach.camera

import android.content.ContentUris
import android.content.Context
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 이어 찍을 때 어느 알림이 화면에 남아야 하는지 정한다. 번호는 찍은 차례다 */
class ShotNews {
    private var told = 0
    private var lost = 0

    /**
     * 사진이 저장됐다. 더 나중에 찍은 것을 이미 알렸거나 나중 것이 실패했으면 false.
     * 앞 사진의 색 입히기가 늦게 끝나면서 뒤 사진을 잃었다는 말을 "저장했어요" 로 덮지 않게 한다.
     */
    fun saved(no: Int): Boolean {
        if (no < maxOf(told, lost)) return false
        told = no
        return true
    }

    /** 못 남겼다. 더 나중 사진을 이미 잃었으면 false. 앞 사진의 "원래 사진은 저장했어요" 가 그 말을 덮으면 둘 다 있는 줄 안다 */
    fun failed(no: Int): Boolean {
        if (no < lost) return false
        lost = no
        return true
    }

    fun isLost(no: Int) = lost == no
}

/**
 * 카메라가 사진을 넘겨주는 중인가. 화면을 다시 열면 [who](CameraController)가 바뀌므로 누가 받는 중인지도 함께 적는다.
 * 떠난 화면의 색 입히기가 늦게 끝나면서, 새 화면이 받고 있는 사진을 다 받은 것으로 바꾸지 않게 한다.
 */
class Receiving {
    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    private var who: Any? = null

    fun set(who: Any, on: Boolean) {
        if (on) this.who = who else if (this.who === who) this.who = null
        _on.value = this.who != null
    }
}

/** [test] 가 하나에서 예외를 내도 나머지를 마저 센다 */
internal inline fun <T> List<T>.countSafely(test: (T) -> Boolean): Int = count { runCatching { test(it) }.getOrDefault(false) }

/** 한 번 찍으면 파일이 하나(사진)나 둘(사진과 RAW) 온다. 한쪽만 실패했을 때 무엇이 남았는지 맞게 알리려고 센다 */
class ShotFiles(private val pair: Boolean) {
    private var photo = false
    private var raw = false
    private var failed = false

    /** 파일 하나가 저장됐다. 더 올 것이 없으면 true. 실패한 뒤에 온 것은 이미 다 받은 것으로 쳤으니 false */
    fun saved(isRaw: Boolean): Boolean {
        if (isRaw) raw = true else photo = true
        return !failed && (!pair || photo && raw)
    }

    fun failed() {
        failed = true
    }

    /**
     * 색을 입힐 사진이 오지 않는 것이 분명하다. RAW 와 짝이면 RAW 만 실패한 것일 수 있어 false:
     * 사진은 이미 와서 색을 기다리거나 뒤이어 온다. 둘 다 잃었어도 메모는 다음에 켤 때 지워진다 ([ColorJobs.photo] 가 null)
     */
    val noPhoto get() = failed && !pair

    val onlyPhoto get() = pair && failed && photo
    val onlyRaw get() = pair && failed && raw && !photo
}

/**
 * CameraX 1.5.3 은 갤러리로 옮기다 자리가 떨어지면, 반쪽만 쓴 사진을 지우지 않고 갤러리에 보이게 둔다
 * (고친 판은 2026-11 이후). 저장하지 못했다고 알린 사진이 깨진 채 남지 않게 지운다.
 * 가상 폰에서 자리를 27가지로 남겨 봤지만 실제로 나온 적은 없다 (옮기기 전에 같은 자리를 한 번 써 봐서 거기서 먼저 멈추는 듯하다).
 * 앞 사진에 색을 입히느라 그 사이에 자리가 더 줄 때를 위한 안전장치다.
 */
object HalfSaved {
    /** 이름이 [name] 인 사진과 RAW 가운데 끝까지 열리지 않는 것만 지운다. 확실하지 않으면 두는 쪽으로 */
    fun clear(context: Context, name: String): Int {
        val cr = context.contentResolver
        val all = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val found = cr.query(
            all, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            MediaStore.MediaColumns.DISPLAY_NAME + " IN (?, ?) AND " + MediaStore.MediaColumns.RELATIVE_PATH + " = ?",
            arrayOf("$name.jpg", "$name.dng", "Pictures/PhotoCoach/"), null,
        )?.use { c -> buildList { while (c.moveToNext()) add(ContentUris.withAppendedId(all, c.getLong(0)) to c.getString(1).endsWith(".dng")) } }.orEmpty()
        // 하나씩 따로 본다. 앞 사진이 그 사이에 색을 입히고 지워졌어도 뒤의 깨진 RAW 는 치워야 한다
        return found.countSafely { (uri, raw) -> broken(context, uri, raw) && cr.delete(uri, null, null) > 0 }
    }

    private fun broken(context: Context, uri: Uri, raw: Boolean): Boolean {
        val cr = context.contentResolver
        val size = cr.openFileDescriptor(uri, "r")?.use { it.statSize } ?: return false
        if (size == 0L) return true
        if (raw) {
            // 카메라가 주는 DNG 는 줄이지 않은 16비트라, 적힌 크기만큼의 자리가 없으면 잘린 것이다
            val exif = cr.openInputStream(uri)?.use { ExifInterface(it) } ?: return false
            val pixels = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0).toLong() * exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            return size < pixels * 2
        }
        return try {
            // 덜 온 사진이면 끝까지 읽다가 예외를 낸다 (BitmapFactory 는 반쪽만 그리고 넘어간다)
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { d, _, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetSampleSize(8)
            }.recycle()
            false
        } catch (_: ImageDecoder.DecodeException) {
            true
        }
    }
}
