package org.json

/**
 * 안드로이드에 들어 있는 org.json 의 대역. 같이 쓰는 코드(Content, Looks, Grade)가 부르는 것만 있다.
 * 모양과 되돌려 주는 값은 안드로이드 것을 따른다 (없는 글자는 "", 정수로 떨어지는 소수는 소수점 없이 적기).
 */
class JSONException(message: String) : RuntimeException(message)

class JSONObject() {
    private val map = LinkedHashMap<String, Any>()

    constructor(text: String) : this() {
        val v = Reader(text).whole() as? JSONObject ?: throw JSONException("객체가 아니에요")
        map.putAll(v.map)
    }

    fun has(key: String): Boolean = key in map
    fun keys(): Iterator<String> = map.keys.toList().iterator()
    fun length(): Int = map.size
    fun opt(key: String): Any? = map[key]
    fun get(key: String): Any = map[key] ?: throw JSONException("$key 이(가) 없어요")

    fun put(key: String, value: Any?): JSONObject {
        if (value == null) map.remove(key) else map[key] = value
        return this
    }

    fun getString(key: String): String = text(get(key))
    fun optString(key: String, fallback: String = ""): String = map[key]?.let { text(it) } ?: fallback
    fun getDouble(key: String): Double = number(get(key)) ?: throw JSONException("$key 은(는) 숫자가 아니에요")
    fun optDouble(key: String, fallback: Double = Double.NaN): Double = map[key]?.let { number(it) } ?: fallback
    fun getInt(key: String): Int = getDouble(key).toInt()
    fun optInt(key: String, fallback: Int = 0): Int = map[key]?.let { number(it) }?.toInt() ?: fallback
    fun getLong(key: String): Long = getDouble(key).toLong()
    fun getBoolean(key: String): Boolean = truth(get(key)) ?: throw JSONException("$key 은(는) 참거짓이 아니에요")
    fun optBoolean(key: String, fallback: Boolean = false): Boolean = map[key]?.let { truth(it) } ?: fallback
    fun getJSONObject(key: String): JSONObject = get(key) as? JSONObject ?: throw JSONException("$key 은(는) 객체가 아니에요")
    fun optJSONObject(key: String): JSONObject? = map[key] as? JSONObject
    fun getJSONArray(key: String): JSONArray = get(key) as? JSONArray ?: throw JSONException("$key 은(는) 목록이 아니에요")
    fun optJSONArray(key: String): JSONArray? = map[key] as? JSONArray

    override fun toString(): String = map.entries.joinToString(",", "{", "}") { quote(it.key) + ":" + write(it.value) }
}

class JSONArray() {
    private val list = ArrayList<Any>()

    constructor(text: String) : this() {
        val v = Reader(text).whole() as? JSONArray ?: throw JSONException("목록이 아니에요")
        list.addAll(v.list)
    }

    constructor(items: Collection<*>) : this() {
        for (x in items) put(x)
    }

    fun length(): Int = list.size
    fun opt(i: Int): Any? = list.getOrNull(i)
    fun get(i: Int): Any = list.getOrNull(i) ?: throw JSONException("$i 번째가 없어요")

    fun put(value: Any?): JSONArray {
        list.add(value ?: Null)
        return this
    }

    fun getString(i: Int): String = text(get(i))
    fun optString(i: Int, fallback: String = ""): String = list.getOrNull(i)?.let { text(it) } ?: fallback
    fun getDouble(i: Int): Double = number(get(i)) ?: throw JSONException("$i 번째는 숫자가 아니에요")
    fun optDouble(i: Int, fallback: Double = Double.NaN): Double = list.getOrNull(i)?.let { number(it) } ?: fallback
    fun getInt(i: Int): Int = getDouble(i).toInt()
    fun optInt(i: Int, fallback: Int = 0): Int = list.getOrNull(i)?.let { number(it) }?.toInt() ?: fallback
    fun getJSONObject(i: Int): JSONObject = get(i) as? JSONObject ?: throw JSONException("$i 번째는 객체가 아니에요")
    fun optJSONObject(i: Int): JSONObject? = list.getOrNull(i) as? JSONObject
    fun getJSONArray(i: Int): JSONArray = get(i) as? JSONArray ?: throw JSONException("$i 번째는 목록이 아니에요")
    fun optJSONArray(i: Int): JSONArray? = list.getOrNull(i) as? JSONArray

    override fun toString(): String = list.joinToString(",", "[", "]") { write(it) }
}

private object Null {
    override fun toString() = "null"
}

private fun number(v: Any): Double? = when (v) {
    is Number -> v.toDouble()
    is String -> v.toDoubleOrNull()
    else -> null
}

private fun truth(v: Any): Boolean? = when (v) {
    is Boolean -> v
    is String -> v.lowercase().toBooleanStrictOrNull()
    else -> null
}

private fun text(v: Any): String = if (v is Number) plain(v) else v.toString()

/** 1.0 은 1 로 적는다 */
private fun plain(v: Number): String {
    val d = v.toDouble()
    return if (d == d.toLong().toDouble()) d.toLong().toString() else v.toString()
}

private fun write(v: Any): String = when (v) {
    is Number -> plain(v)
    is Boolean, is JSONObject, is JSONArray, Null -> v.toString()
    else -> quote(v.toString())
}

private fun quote(s: String): String = buildString {
    append('"')
    for (c in s) when {
        c == '"' || c == '\\' -> append('\\').append(c)
        c == '\n' -> append("\\n")
        c == '\r' -> append("\\r")
        c == '\t' -> append("\\t")
        c < ' ' -> append("\\u").append(c.code.toString(16).padStart(4, '0'))
        else -> append(c)
    }
    append('"')
}

private class Reader(private val s: String) {
    private var i = 0

    fun whole(): Any {
        val v = value()
        skip()
        if (i != s.length) fail("뒤에 남은 글자가 있어요")
        return v
    }

    private fun fail(why: String): Nothing = throw JSONException("$why ($i 번째 글자)")

    private fun skip() {
        while (i < s.length && s[i].isWhitespace()) i++
    }

    private fun peek(): Char {
        skip()
        return if (i < s.length) s[i] else fail("글이 끝났어요")
    }

    private fun value(): Any = when (peek()) {
        '{' -> obj()
        '[' -> arr()
        '"' -> str()
        else -> bare()
    }

    private fun obj(): JSONObject {
        val o = JSONObject()
        i++
        if (peek() == '}') { i++; return o }
        while (true) {
            if (peek() != '"') fail("이름이 와야 해요")
            val k = str()
            if (peek() != ':') fail(": 이 와야 해요")
            i++
            val v = value()
            if (v !== Null) o.put(k, v)
            when (peek()) {
                ',' -> i++
                '}' -> { i++; return o }
                else -> fail(", 나 } 가 와야 해요")
            }
        }
    }

    private fun arr(): JSONArray {
        val a = JSONArray()
        i++
        if (peek() == ']') { i++; return a }
        while (true) {
            a.put(value())
            when (peek()) {
                ',' -> i++
                ']' -> { i++; return a }
                else -> fail(", 나 ] 가 와야 해요")
            }
        }
    }

    private fun str(): String {
        i++
        val b = StringBuilder()
        while (true) {
            if (i >= s.length) fail("글자가 안 닫혔어요")
            when (val c = s[i++]) {
                '"' -> return b.toString()
                '\\' -> {
                    if (i >= s.length) fail("글자가 안 닫혔어요")
                    when (val e = s[i++]) {
                        'n' -> b.append('\n')
                        't' -> b.append('\t')
                        'r' -> b.append('\r')
                        'b' -> b.append('\b')
                        'f' -> b.append('\u000C')
                        'u' -> {
                            if (i + 4 > s.length) fail("글자가 안 닫혔어요")
                            b.append(s.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> b.append(e)
                    }
                }
                else -> b.append(c)
            }
        }
    }

    private fun bare(): Any {
        val from = i
        while (i < s.length && s[i] !in ",]}:" && !s[i].isWhitespace()) i++
        return when (val w = s.substring(from, i)) {
            "true" -> true
            "false" -> false
            "null" -> Null
            else -> w.toLongOrNull() ?: w.toDoubleOrNull() ?: fail("모르는 값이에요: $w")
        }
    }
}
