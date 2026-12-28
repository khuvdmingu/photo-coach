package com.personal.photocoach.data

import java.util.Locale
import kotlin.math.abs

/** 즐겨 쓰는 색감과, 색감마다 마지막으로 맞춘 세기. 글 한 줄로 적어 둔다 (data/Prefs.kt) */
object LookMemory {
    fun favorites(text: String): List<String> = text.split(',').filter { it.isNotBlank() }.distinct()

    /** 넣으면 맨 앞에 온다. 이미 있으면 뺀다 */
    fun toggle(text: String, id: String): String {
        val now = favorites(text)
        return (if (id in now) now - id else listOf(id) + now).joinToString(",")
    }

    private fun amounts(text: String): Map<String, Float> = text.split(',').mapNotNull { one ->
        val at = one.indexOf('=')
        val v = if (at > 0) one.substring(at + 1).toFloatOrNull() else null
        v?.takeIf { it.isFinite() }?.let { one.substring(0, at) to it.coerceIn(0f, 1f) }
    }.toMap()

    /** 이 색감을 다시 고르면 쓸 세기. 만진 적이 없거나 꺼 둔 채였으면 끝까지 */
    fun amountOf(text: String, id: String): Float = amounts(text)[id]?.takeIf { it > 0.05f } ?: 1f

    /** 끝까지 올린 것은 처음 값이라 적지 않는다 */
    fun remember(text: String, id: String, amount: Float): String =
        (if (abs(amount - 1f) < 0.005f) amounts(text) - id else amounts(text) + (id to amount.coerceIn(0f, 1f)))
            .entries.joinToString(",") { it.key + "=" + "%.2f".format(Locale.US, it.value) }
}
