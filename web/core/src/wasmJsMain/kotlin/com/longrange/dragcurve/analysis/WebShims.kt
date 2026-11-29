package com.longrange.dragcurve.analysis

import com.longrange.dragcurve.web.JavaNum
import com.longrange.dragcurve.web.jsNow
import java.nio.charset.Charset
import kotlin.math.pow

internal object Math {
    const val PI: Double = kotlin.math.PI
    const val E: Double = kotlin.math.E
    fun abs(a: Double): Double = kotlin.math.abs(a)
    fun abs(a: Float): Float = kotlin.math.abs(a)
    fun abs(a: Int): Int = kotlin.math.abs(a)
    fun abs(a: Long): Long = kotlin.math.abs(a)
    fun max(a: Double, b: Double): Double = kotlin.math.max(a, b)
    fun max(a: Int, b: Int): Int = kotlin.math.max(a, b)
    fun max(a: Long, b: Long): Long = kotlin.math.max(a, b)
    fun min(a: Double, b: Double): Double = kotlin.math.min(a, b)
    fun min(a: Int, b: Int): Int = kotlin.math.min(a, b)
    fun min(a: Long, b: Long): Long = kotlin.math.min(a, b)
    fun pow(a: Double, b: Double): Double = a.pow(b)
    fun sqrt(a: Double): Double = kotlin.math.sqrt(a)
    fun cbrt(a: Double): Double = kotlin.math.cbrt(a)
    fun hypot(a: Double, b: Double): Double = kotlin.math.hypot(a, b)
    fun exp(a: Double): Double = kotlin.math.exp(a)
    fun log(a: Double): Double = kotlin.math.ln(a)
    fun log10(a: Double): Double = kotlin.math.log10(a)
    fun sin(a: Double): Double = kotlin.math.sin(a)
    fun cos(a: Double): Double = kotlin.math.cos(a)
    fun tan(a: Double): Double = kotlin.math.tan(a)
    fun asin(a: Double): Double = kotlin.math.asin(a)
    fun acos(a: Double): Double = kotlin.math.acos(a)
    fun atan(a: Double): Double = kotlin.math.atan(a)
    fun atan2(y: Double, x: Double): Double = kotlin.math.atan2(y, x)
    fun floor(a: Double): Double = kotlin.math.floor(a)
    fun ceil(a: Double): Double = kotlin.math.ceil(a)
    fun signum(a: Double): Double = kotlin.math.sign(a)
    fun toRadians(deg: Double): Double = deg / 180.0 * kotlin.math.PI
    fun toDegrees(rad: Double): Double = rad * 180.0 / kotlin.math.PI
    fun rint(a: Double): Double = kotlin.math.round(a)
    fun round(a: Double): Long {
        if (a.isNaN()) return 0L
        val f = kotlin.math.floor(a)
        val r = if (a - f >= 0.5) f + 1 else f
        return when { r >= Long.MAX_VALUE.toDouble() -> Long.MAX_VALUE; r <= Long.MIN_VALUE.toDouble() -> Long.MIN_VALUE; else -> r.toLong() }
    }
    fun round(a: Float): Int {
        if (a.isNaN()) return 0
        val f = kotlin.math.floor(a.toDouble())
        val r = if (a - f >= 0.5) f + 1 else f
        return when { r >= Int.MAX_VALUE.toDouble() -> Int.MAX_VALUE; r <= Int.MIN_VALUE.toDouble() -> Int.MIN_VALUE; else -> r.toInt() }
    }
    fun floorDiv(a: Long, b: Long): Long { val q = a / b; return if (a % b != 0L && (a xor b) < 0) q - 1 else q }
    fun floorDiv(a: Int, b: Int): Int { val q = a / b; return if (a % b != 0 && (a xor b) < 0) q - 1 else q }
    fun floorMod(a: Long, b: Long): Long = a - floorDiv(a, b) * b
    fun floorMod(a: Int, b: Int): Int = a - floorDiv(a, b) * b
}

internal object System {
    fun currentTimeMillis(): Long = jsNow().toLong()
    fun nanoTime(): Long = (jsNow() * 1_000_000.0).toLong()
    fun getProperty(@Suppress("UNUSED_PARAMETER") key: String): String? = null
    fun getProperty(@Suppress("UNUSED_PARAMETER") key: String, def: String?): String? = def
    fun getenv(@Suppress("UNUSED_PARAMETER") name: String): String? = null
    fun lineSeparator(): String = 10.toChar().toString()
}

internal object Thread {
    fun sleep(@Suppress("UNUSED_PARAMETER") ms: Long) {}
}

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
internal annotation class Synchronized

@Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY)
internal annotation class Volatile

internal object Charsets {
    val UTF_8: Charset = Charset("UTF-8")
    val US_ASCII: Charset = Charset("US-ASCII")
    val ISO_8859_1: Charset = Charset("ISO-8859-1")
}

internal fun String.toByteArray(charset: Charset = Charsets.UTF_8): ByteArray = encodeToByteArray()
internal fun String(bytes: ByteArray, charset: Charset): String = bytes.decodeToString()
internal fun String(bytes: ByteArray, offset: Int, length: Int, charset: Charset): String = bytes.decodeToString(offset, offset + length)
internal fun String.format(vararg args: Any?): String = JavaNum.format(this, args)
internal fun String.format(locale: java.util.Locale?, vararg args: Any?): String = JavaNum.format(this, args)
internal fun String.Companion.format(format: String, vararg args: Any?): String = JavaNum.format(format, args)
internal fun String.Companion.format(locale: java.util.Locale?, format: String, vararg args: Any?): String = JavaNum.format(format, args)

internal class ThreadLocal<T> {
    private var value: T? = null
    fun get(): T? = value
    fun set(v: T) { value = v }
    fun remove() { value = null }
}

internal val <T : Any> T.javaClass: kotlin.reflect.KClass<out T> get() = this::class

internal fun <K : Comparable<K>, V> Map<out K, V>.toSortedMap(): MutableMap<K, V> = java.util.TreeMap<K, V>().also { it.putAll(this) }
