package com.personal.photocoach.ios

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.personal.photocoach.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.cinterop.readBytes
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import platform.Foundation.NSBundle
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSUserDefaults
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.timeIntervalSince1970

/*
 * 같이 쓰는 코드(build/shared)가 부르는, 안드로이드와 자바에만 있는 것들의 대역.
 * share.py 가 옮긴 파일마다 이 묶음을 불러오게 한 줄 넣는다.
 */

object System {
    fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()
}

object Math {
    const val PI = kotlin.math.PI
    fun round(v: Double): Long = v.roundToLong()
    fun toRadians(deg: Double): Double = deg * PI / 180
}

/** 지금 몇 월 몇 시인지. 때에 맞는 연습을 권할 때만 쓴다 */
class LocalDateTime(val monthValue: Int, val hour: Int, val minute: Int) {
    companion object {
        fun now(): LocalDateTime {
            val c = NSCalendar.currentCalendar.components(NSCalendarUnitMonth or NSCalendarUnitHour or NSCalendarUnitMinute, NSDate())
            return LocalDateTime(c.month.toInt(), c.hour.toInt(), c.minute.toInt())
        }
    }
}

/** 최근에 쓴 [max] 개만 들고 있는다. 메인에서만 부른다 */
class LruCache<K : Any, V : Any>(private val max: Int) {
    private val map = LinkedHashMap<K, V>()
    fun get(key: K): V? = map.remove(key)?.also { map[key] = it }
    fun put(key: K, value: V) {
        map.remove(key)
        map[key] = value
        if (map.size > max) map.remove(map.keys.first())
    }
}

/** 소수 한 자리 글자: 0.5, 2.0 */
fun fixed1(v: Double): String {
    val t = abs(v * 10).roundToLong()
    return (if (v < 0 && t != 0L) "-" else "") + t / 10 + "." + t % 10
}

/**
 * 한글이 낱말 가운데에서 줄이 바뀌지 않게, 한글과 거기 붙은 글자('2배로', 'HDR은') 사이에 '붙이는 글자'(U+2060)를 넣는다.
 * 안드로이드판은 LineBreak 의 낱말 단위 줄바꿈을 쓰는데 아이폰 Compose 에는 그것이 없다.
 * 문장 끝의 짧은 낱말("보세요.")이 혼자 다음 줄로 떨어지지 않게 마지막 빈칸은 '줄이 안 바뀌는 빈칸'(U+00A0)으로 바꾼다.
 * [big] 은 글씨를 아주 크게 쓸 때다. 붙인 두 낱말이 줄보다 길어질 수 있어 마지막 빈칸을 그대로 둔다.
 */
fun keepWords(text: String, big: Boolean = false): String {
    val out = StringBuilder(text.length * 2)
    val last = text.lastIndexOf(' ')
    val glue = if (!big && last >= 8 && text.length - last <= 7 && '\n' !in text) last else -1
    for (i in text.indices) {
        out.append(if (i == glue) '\u00A0' else text[i])
        val a = text[i]
        val b = text.getOrNull(i + 1) ?: continue
        if (!a.isWhitespace() && !b.isWhitespace() && (a in '가'..'힣' || b in '가'..'힣')) out.append('\u2060')
    }
    return out.toString()
}

/** 수평 연습 그림의 비율. 화면이 낮은 듀오에서는 납작하게 해서 아래 설명까지 한눈에 보이게 한다 */
@Composable
fun lessonRatio(): Float {
    val high = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    return if (high < 720.dp) 2.5f else 1.78f
}

// ---- 앱에 넣은 자료 ----

internal fun assetData(path: String): NSData =
    NSData.dataWithContentsOfFile(NSBundle.mainBundle.resourcePath + "/" + path) ?: error("자료가 없어요: $path")

internal fun NSData.toByteArray(): ByteArray = if (length == 0uL) ByteArray(0) else bytes!!.readBytes(length.toInt())

fun assetText(path: String): String = assetData(path).toByteArray().decodeToString()

fun assetImage(path: String): ImageBitmap {
    val image = Image.makeFromEncoded(assetData(path).toByteArray())
    return try { image.toComposeImageBitmap() } finally { image.close() }
}

/** 짧은 변이 [side] 만큼 되게 줄인 그림. 두 장이 붙은 것은 오른쪽만 */
fun smallImage(id: Int, rightHalf: Boolean, side: Int): ImageBitmap {
    val image = Image.makeFromEncoded(assetData("drawable/" + R.files[id]).toByteArray())
    val part = if (rightHalf) image.width / 2 else image.width
    val scale = (side.toFloat() / minOf(part, image.height)).coerceAtMost(1f)
    val w = (part * scale).roundToInt().coerceAtLeast(1)
    val h = (image.height * scale).roundToInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(w, h)
    return try {
        surface.canvas.drawImageRect(
            image, Rect.makeXYWH((image.width - part).toFloat(), 0f, part.toFloat(), image.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true,
        )
        val done = surface.makeImageSnapshot()
        try { done.toComposeImageBitmap() } finally { done.close() }
    } finally {
        surface.close()
        image.close()
    }
}

@Composable
fun ImageBitmap.Companion.imageResource(id: Int): ImageBitmap = remember(id) { assetImage("drawable/" + R.files[id]) }

@Composable
fun painterResource(id: Int): Painter {
    val image = ImageBitmap.imageResource(id)
    return remember(image) { BitmapPainter(image) }
}

// ---- 설정 저장 ----

/**
 * SharedPreferences 의 대역. NSUserDefaults 에 'coach.' 을 붙여 적는다.
 * 앱을 띄울 때 넘긴 값(-coach.look y1972)이 먼저라서 화면 찍기에서 원하는 상태로 열 수 있다.
 */
class Store {
    private val d = NSUserDefaults.standardUserDefaults
    private fun k(key: String) = "coach.$key"
    private fun has(key: String) = d.objectForKey(k(key)) != null

    fun getString(key: String, fallback: String?): String? = d.stringForKey(k(key)) ?: fallback
    fun getBoolean(key: String, fallback: Boolean): Boolean = if (has(key)) d.boolForKey(k(key)) else fallback
    fun getInt(key: String, fallback: Int): Int = if (has(key)) d.integerForKey(k(key)).toInt() else fallback
    fun getLong(key: String, fallback: Long): Long = if (has(key)) d.integerForKey(k(key)) else fallback
    fun getFloat(key: String, fallback: Float): Float = if (has(key)) d.floatForKey(k(key)) else fallback
    fun getStringSet(key: String, fallback: Set<String>?): Set<String>? =
        d.stringArrayForKey(k(key))?.filterIsInstance<String>()?.toSet() ?: fallback

    fun edit(): Edit = Edit()

    inner class Edit {
        fun putString(key: String, v: String?): Edit { d.setObject(v, k(key)); return this }
        fun putBoolean(key: String, v: Boolean): Edit { d.setBool(v, k(key)); return this }
        fun putInt(key: String, v: Int): Edit { d.setInteger(v.toLong(), k(key)); return this }
        fun putLong(key: String, v: Long): Edit { d.setInteger(v, k(key)); return this }
        fun putFloat(key: String, v: Float): Edit { d.setFloat(v, k(key)); return this }
        fun putStringSet(key: String, v: Set<String>?): Edit { d.setObject(v?.toList(), k(key)); return this }
        fun apply() = Unit
    }
}
