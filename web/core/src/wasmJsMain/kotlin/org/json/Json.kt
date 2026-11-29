package org.json

import com.longrange.dragcurve.web.JavaNum

class JSONException(message: String?) : RuntimeException(message)

private object JSON {
    fun checkDouble(d: Double): Double {
        if (d.isInfinite() || d.isNaN()) throw JSONException("Forbidden numeric value: $d")
        return d
    }

    fun toBoolean(v: Any?): Boolean? = when (v) {
        is Boolean -> v
        is String -> when { v.equals("true", true) -> true; v.equals("false", true) -> false; else -> null }
        else -> null
    }

    fun toDouble(v: Any?): Double? = when (v) {
        is Double -> v
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    fun toInteger(v: Any?): Int? = when (v) {
        is Int -> v
        is Number -> v.toInt()
        is String -> v.trim().toDoubleOrNull()?.toInt()
        else -> null
    }

    fun toLong(v: Any?): Long? = when (v) {
        is Long -> v
        is Number -> v.toLong()
        is String -> v.trim().toDoubleOrNull()?.toLong()
        else -> null
    }

    fun toStr(v: Any?): String? = when (v) {
        is String -> v
        null -> null
        else -> valueString(v)
    }

    fun typeMismatch(name: Any?, actual: Any?, type: String): JSONException =
        if (actual == null) JSONException("Value at $name is null.")
        else JSONException("Value $actual at $name of type ${actual::class.simpleName} cannot be converted to $type")

    fun valueString(v: Any?): String = when (v) {
        null -> "null"
        is Double -> numberToString(v)
        is Float -> numberToString(v.toDouble())
        is Number -> v.toString()
        else -> v.toString()
    }

    fun numberToString(d: Double): String {
        checkDouble(d)
        if (d == 0.0 && 1.0 / d < 0) return "-0"
        val l = d.toLong()
        if (d == l.toDouble()) return l.toString()
        return JavaNum.doubleToString(d)
    }

    fun wrap(o: Any?): Any? = when (o) {
        null -> JSONObject.NULL
        is JSONObject, is JSONArray, JSONObject.NULL -> o
        is Map<*, *> -> JSONObject(o)
        is Collection<*> -> JSONArray(o)
        is Array<*> -> JSONArray(o.toList())
        is Boolean, is Char, is Double, is Float, is Int, is Long, is Short, is Byte, is String -> if (o is Char) o.toString() else o
        is Enum<*> -> o.name
        else -> o.toString()
    }
}

private class Stringer(private val indent: Int) {
    val out = StringBuilder()
    private var depth = 0

    private fun newline() {
        if (indent == 0) return
        out.append('\n')
        repeat(depth * indent) { out.append(' ') }
    }

    fun value(v: Any?) {
        when (v) {
            null, JSONObject.NULL -> out.append("null")
            is JSONObject -> obj(v)
            is JSONArray -> arr(v)
            is String -> string(v)
            is Boolean -> out.append(v.toString())
            is Double -> out.append(JSON.numberToString(v))
            is Float -> out.append(JSON.numberToString(v.toDouble()))
            is Number -> out.append(v.toString())
            else -> string(v.toString())
        }
    }

    fun obj(o: JSONObject) {
        out.append('{')
        if (o.map.isEmpty()) { out.append('}'); return }
        depth++
        var first = true
        for ((k, v) in o.map) {
            if (!first) out.append(',')
            first = false
            newline()
            string(k)
            out.append(if (indent == 0) ":" else ": ")
            value(v)
        }
        depth--
        newline()
        out.append('}')
    }

    fun arr(a: JSONArray) {
        out.append('[')
        if (a.list.isEmpty()) { out.append(']'); return }
        depth++
        a.list.forEachIndexed { i, v ->
            if (i > 0) out.append(',')
            newline()
            value(v)
        }
        depth--
        newline()
        out.append(']')
    }

    fun string(s: String) {
        out.append('"')
        for (c in s) {
            when (c) {
                '"', '\\', '/' -> out.append('\\').append(c)
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\u000c' -> out.append("\\f")
                else -> if (c.code <= 0x1F) out.append("\\u").append(c.code.toString(16).padStart(4, '0')) else out.append(c)
            }
        }
        out.append('"')
    }
}

class JSONTokener(private val s: String) {
    private var pos = 0

    fun nextValue(): Any? {
        val c = nextClean()
        return when (c) {
            (-1).toChar() -> throw syntax("End of input")
            '{' -> readObject()
            '[' -> readArray()
            '\'', '"' -> nextString(c)
            else -> { pos--; readLiteral() }
        }
    }

    private fun syntax(m: String) = JSONException("$m at character $pos of ${if (s.length > 200) s.substring(0, 200) + "…" else s}")

    private fun nextClean(): Char {
        while (pos < s.length) {
            val c = s[pos++]
            when (c) {
                '\t', ' ', '\n', '\r' -> continue
                '/' -> {
                    if (pos >= s.length) return c
                    when (s[pos]) {
                        '*' -> { pos++; val end = s.indexOf("*/", pos); if (end == -1) throw syntax("Unterminated comment"); pos = end + 2; continue }
                        '/' -> { pos++; skipToEol(); continue }
                        else -> return c
                    }
                }
                '#' -> { skipToEol(); continue }
                else -> return c
            }
        }
        return (-1).toChar()
    }

    private fun skipToEol() {
        while (pos < s.length) { val c = s[pos]; if (c == '\r' || c == '\n') { pos++; break }; pos++ }
    }

    private fun nextString(quote: Char): String {
        val b = StringBuilder()
        while (pos < s.length) {
            val c = s[pos++]
            if (c == quote) return b.toString()
            if (c == '\\') {
                if (pos >= s.length) throw syntax("Unterminated escape sequence")
                when (val e = s[pos++]) {
                    'u' -> {
                        if (pos + 4 > s.length) throw syntax("Unterminated escape sequence")
                        val hex = s.substring(pos, pos + 4); pos += 4
                        b.append(hex.toIntOrNull(16)?.toChar() ?: throw syntax("Invalid escape sequence: $hex"))
                    }
                    't' -> b.append('\t'); 'b' -> b.append('\b'); 'n' -> b.append('\n'); 'r' -> b.append('\r'); 'f' -> b.append('\u000c')
                    else -> b.append(e)
                }
            } else b.append(c)
        }
        throw syntax("Unterminated string")
    }

    private fun readLiteral(): Any {
        val start = pos
        while (pos < s.length && s[pos] !in "{}[]/\\:,=;# \t\n\r\u000c") pos++
        val literal = s.substring(start, pos)
        if (literal.isEmpty()) throw syntax("Expected literal value")
        if (literal.equals("null", true)) return JSONObject.NULL
        if (literal.equals("true", true)) return true
        if (literal.equals("false", true)) return false
        if (literal.indexOf('.') == -1) {
            var base = 10
            var number = literal
            if (number.startsWith("0x") || number.startsWith("0X")) { number = number.substring(2); base = 16 }
            else if (number.startsWith("0") && number.length > 1) { number = number.substring(1); base = 8 }
            number.toLongOrNull(base)?.let { return if (it in Int.MIN_VALUE..Int.MAX_VALUE) it.toInt() else it }
        }
        literal.toDoubleOrNull()?.let { return it }
        return literal
    }

    private fun readObject(): JSONObject {
        val result = JSONObject()
        val first = nextClean()
        if (first == '}') return result
        if (first != (-1).toChar()) pos--
        while (true) {
            val name = nextValue()
            if (name !is String) {
                if (name == null) throw syntax("Names cannot be null")
                throw syntax("Names must be strings, but $name is of type ${name::class.simpleName}")
            }
            val sep = nextClean()
            if (sep != ':' && sep != '=') throw syntax("Expected ':' after $name")
            if (pos < s.length && s[pos] == '>') pos++
            result.put(name, nextValue())
            when (nextClean()) {
                '}' -> return result
                ';', ',' -> continue
                else -> throw syntax("Unterminated object")
            }
        }
    }

    private fun readArray(): JSONArray {
        val result = JSONArray()
        var hasTrailingSeparator = false
        while (true) {
            when (nextClean()) {
                (-1).toChar() -> throw syntax("Unterminated array")
                ']' -> { if (hasTrailingSeparator) result.put(null); return result }
                ',', ';' -> { result.put(null); hasTrailingSeparator = true; continue }
                else -> pos--
            }
            result.put(nextValue())
            when (nextClean()) {
                ']' -> return result
                ',', ';' -> { hasTrailingSeparator = true; continue }
                else -> throw syntax("Unterminated array")
            }
        }
    }
}

class JSONObject() {
    internal val map = LinkedHashMap<String, Any?>()

    constructor(json: String) : this(JSONTokener(json))

    constructor(tokener: JSONTokener) : this() {
        val v = tokener.nextValue()
        if (v !is JSONObject) throw JSONException("Value ${v ?: "null"} cannot be converted to JSONObject")
        map.putAll(v.map)
    }

    constructor(copyFrom: Map<*, *>) : this() {
        for ((k, v) in copyFrom) {
            val key = k as? String ?: throw NullPointerException("key == null")
            map[key] = JSON.wrap(v)
        }
    }

    fun length(): Int = map.size

    fun put(name: String, value: Boolean): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Double): JSONObject { map[name] = JSON.checkDouble(value); return this }
    fun put(name: String, value: Int): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Long): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Any?): JSONObject {
        if (value == null) { map.remove(name); return this }
        if (value is Number) JSON.checkDouble(value.toDouble())
        map[name] = value
        return this
    }

    fun putOpt(name: String?, value: Any?): JSONObject = if (name == null || value == null) this else put(name, value)

    fun accumulate(name: String, value: Any?): JSONObject {
        val current = map[name] ?: return put(name, value)
        if (current is JSONArray) current.put(value)
        else map[name] = JSONArray().put(current).put(value)
        return this
    }

    fun remove(name: String?): Any? = map.remove(name)
    fun isNull(name: String?): Boolean { val v = map[name]; return v == null || v == NULL }
    fun has(name: String?): Boolean = map.containsKey(name)
    fun opt(name: String?): Any? = map[name]

    fun get(name: String): Any = map[name] ?: throw JSONException("No value for $name")

    fun getBoolean(name: String): Boolean { val o = get(name); return JSON.toBoolean(o) ?: throw JSON.typeMismatch(name, o, "boolean") }
    fun optBoolean(name: String?): Boolean = optBoolean(name, false)
    fun optBoolean(name: String?, fallback: Boolean): Boolean = JSON.toBoolean(opt(name)) ?: fallback

    fun getDouble(name: String): Double { val o = get(name); return JSON.toDouble(o) ?: throw JSON.typeMismatch(name, o, "double") }
    fun optDouble(name: String?): Double = optDouble(name, Double.NaN)
    fun optDouble(name: String?, fallback: Double): Double = JSON.toDouble(opt(name)) ?: fallback

    fun getInt(name: String): Int { val o = get(name); return JSON.toInteger(o) ?: throw JSON.typeMismatch(name, o, "int") }
    fun optInt(name: String?): Int = optInt(name, 0)
    fun optInt(name: String?, fallback: Int): Int = JSON.toInteger(opt(name)) ?: fallback

    fun getLong(name: String): Long { val o = get(name); return JSON.toLong(o) ?: throw JSON.typeMismatch(name, o, "long") }
    fun optLong(name: String?): Long = optLong(name, 0L)
    fun optLong(name: String?, fallback: Long): Long = JSON.toLong(opt(name)) ?: fallback

    fun getString(name: String): String { val o = get(name); return JSON.toStr(o) ?: throw JSON.typeMismatch(name, o, "String") }
    fun optString(name: String?): String = optString(name, "")
    fun optString(name: String?, fallback: String): String = JSON.toStr(opt(name)) ?: fallback

    fun getJSONArray(name: String): JSONArray { val o = get(name); return o as? JSONArray ?: throw JSON.typeMismatch(name, o, "JSONArray") }
    fun optJSONArray(name: String?): JSONArray? = opt(name) as? JSONArray
    fun getJSONObject(name: String): JSONObject { val o = get(name); return o as? JSONObject ?: throw JSON.typeMismatch(name, o, "JSONObject") }
    fun optJSONObject(name: String?): JSONObject? = opt(name) as? JSONObject

    fun keys(): MutableIterator<String> = map.keys.toMutableList().iterator()
    fun names(): JSONArray? = if (map.isEmpty()) null else JSONArray(map.keys.toList())
    fun toJSONArray(names: JSONArray?): JSONArray? {
        if (names == null || names.length() == 0) return null
        val r = JSONArray()
        for (i in 0 until names.length()) r.put(opt(JSON.toStr(names.opt(i))))
        return r
    }

    override fun toString(): String = try { Stringer(0).also { it.obj(this) }.out.toString() } catch (e: JSONException) { "" }
    fun toString(indentSpaces: Int): String = Stringer(indentSpaces).also { it.obj(this) }.out.toString()

    fun similar(other: Any?): Boolean {
        if (other !is JSONObject || other.map.keys != map.keys) return false
        return map.all { (k, v) -> similarValues(v, other.map[k]) }
    }

    companion object {
        internal fun similarValues(a: Any?, b: Any?): Boolean = when {
            a is JSONObject -> a.similar(b)
            a is JSONArray -> a.similar(b)
            a is Number && b is Number -> a.toDouble() == b.toDouble()
            else -> a == b
        }

        val NULL: Any = object {
            override fun equals(other: Any?): Boolean = other === this || other == null
            override fun hashCode(): Int = 0
            override fun toString(): String = "null"
        }

        fun quote(data: String?): String = if (data == null) "\"\"" else Stringer(0).also { it.string(data) }.out.toString()
        fun numberToString(number: Number?): String {
            if (number == null) throw JSONException("Number must be non-null")
            return if (number is Double || number is Float) JSON.numberToString(number.toDouble()) else number.toString()
        }
        fun wrap(o: Any?): Any? = JSON.wrap(o)
    }
}

class JSONArray() {
    internal val list = ArrayList<Any?>()

    constructor(json: String) : this(JSONTokener(json))

    constructor(tokener: JSONTokener) : this() {
        val v = tokener.nextValue()
        if (v !is JSONArray) throw JSONException("Value ${v ?: "null"} cannot be converted to JSONArray")
        list.addAll(v.list)
    }

    constructor(copyFrom: Collection<*>) : this() {
        for (v in copyFrom) list.add(JSON.wrap(v))
    }

    fun length(): Int = list.size

    fun put(value: Boolean): JSONArray { list.add(value); return this }
    fun put(value: Double): JSONArray { list.add(JSON.checkDouble(value)); return this }
    fun put(value: Int): JSONArray { list.add(value); return this }
    fun put(value: Long): JSONArray { list.add(value); return this }
    fun put(value: Any?): JSONArray { list.add(value); return this }

    fun put(index: Int, value: Any?): JSONArray {
        if (value is Number) JSON.checkDouble(value.toDouble())
        while (list.size <= index) list.add(null)
        list[index] = value
        return this
    }
    fun put(index: Int, value: Double): JSONArray = put(index, value as Any?)
    fun put(index: Int, value: Int): JSONArray = put(index, value as Any?)
    fun put(index: Int, value: Long): JSONArray = put(index, value as Any?)
    fun put(index: Int, value: Boolean): JSONArray = put(index, value as Any?)

    fun isNull(index: Int): Boolean { val v = opt(index); return v == null || v == JSONObject.NULL }
    fun opt(index: Int): Any? = if (index < 0 || index >= list.size) null else list[index]
    fun get(index: Int): Any {
        if (index < 0 || index >= list.size) throw JSONException("Index $index out of range [0..${list.size})")
        return list[index] ?: throw JSONException("Value at $index is null.")
    }
    fun remove(index: Int): Any? = if (index < 0 || index >= list.size) null else list.removeAt(index)

    fun getBoolean(index: Int): Boolean { val o = get(index); return JSON.toBoolean(o) ?: throw JSON.typeMismatch(index, o, "boolean") }
    fun optBoolean(index: Int): Boolean = optBoolean(index, false)
    fun optBoolean(index: Int, fallback: Boolean): Boolean = JSON.toBoolean(opt(index)) ?: fallback

    fun getDouble(index: Int): Double { val o = get(index); return JSON.toDouble(o) ?: throw JSON.typeMismatch(index, o, "double") }
    fun optDouble(index: Int): Double = optDouble(index, Double.NaN)
    fun optDouble(index: Int, fallback: Double): Double = JSON.toDouble(opt(index)) ?: fallback

    fun getInt(index: Int): Int { val o = get(index); return JSON.toInteger(o) ?: throw JSON.typeMismatch(index, o, "int") }
    fun optInt(index: Int): Int = optInt(index, 0)
    fun optInt(index: Int, fallback: Int): Int = JSON.toInteger(opt(index)) ?: fallback

    fun getLong(index: Int): Long { val o = get(index); return JSON.toLong(o) ?: throw JSON.typeMismatch(index, o, "long") }
    fun optLong(index: Int): Long = optLong(index, 0L)
    fun optLong(index: Int, fallback: Long): Long = JSON.toLong(opt(index)) ?: fallback

    fun getString(index: Int): String { val o = get(index); return JSON.toStr(o) ?: throw JSON.typeMismatch(index, o, "String") }
    fun optString(index: Int): String = optString(index, "")
    fun optString(index: Int, fallback: String): String = JSON.toStr(opt(index)) ?: fallback

    fun getJSONArray(index: Int): JSONArray { val o = get(index); return o as? JSONArray ?: throw JSON.typeMismatch(index, o, "JSONArray") }
    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray
    fun getJSONObject(index: Int): JSONObject { val o = get(index); return o as? JSONObject ?: throw JSON.typeMismatch(index, o, "JSONObject") }
    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject

    fun join(separator: String): String {
        val st = Stringer(0)
        list.forEachIndexed { i, v -> if (i > 0) st.out.append(separator); st.value(v) }
        return st.out.toString()
    }

    fun similar(other: Any?): Boolean =
        other is JSONArray && other.list.size == list.size && list.indices.all { JSONObject.similarValues(list[it], other.list[it]) }

    override fun equals(other: Any?): Boolean = other is JSONArray && other.list == list
    override fun hashCode(): Int = list.hashCode()

    override fun toString(): String = try { Stringer(0).also { it.arr(this) }.out.toString() } catch (e: JSONException) { "" }
    fun toString(indentSpaces: Int): String = Stringer(indentSpaces).also { it.arr(this) }.out.toString()
}
