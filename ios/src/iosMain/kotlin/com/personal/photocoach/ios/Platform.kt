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
import kotlin.math.roundToLong
import kotlinx.cinterop.readBytes
import org.jetbrains.skia.Image
import platform.Foundation.NSBundle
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
}

/** 소수 한 자리 글자: 0.5, 2.0 */
fun fixed1(v: Double): String {
    val t = abs(v * 10).roundToLong()
    return (if (v < 0 && t != 0L) "-" else "") + t / 10 + "." + t % 10
}

/**
 * 한글이 낱말 가운데에서 줄이 바뀌지 않게, 붙어 있는 한글 사이에 '붙이는 글자'(U+2060)를 넣는다.
 * 안드로이드판은 LineBreak 의 낱말 단위 줄바꿈을 쓰는데 아이폰 Compose 에는 그것이 없다.
 * 문장 끝의 짧은 낱말("보세요.")이 혼자 다음 줄로 떨어지지 않게 마지막 빈칸은 '줄이 안 바뀌는 빈칸'(U+00A0)으로 바꾼다.
 */
fun keepWords(text: String): String {
    if (text.length < 8) return text
    val out = StringBuilder(text.length * 2)
    val last = text.lastIndexOf(' ')
    val glue = if (last >= 8 && text.length - last <= 7 && '\n' !in text) last else -1
    for (i in text.indices) {
        out.append(if (i == glue) '\u00A0' else text[i])
        if (i + 1 < text.length && text[i] in '가'..'힣' && text[i + 1] in '가'..'힣') out.append('\u2060')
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
