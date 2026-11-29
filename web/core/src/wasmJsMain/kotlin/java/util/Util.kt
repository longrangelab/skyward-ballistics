package java.util

import java.security.MessageDigest

class Locale private constructor(val tag: String) {
    override fun toString(): String = tag
    fun toLanguageTag(): String = tag.ifEmpty { "und" }

    companion object {
        val ROOT = Locale("")
        val US = Locale("en_US")
        val ENGLISH = Locale("en")
        val UK = Locale("en_GB")
        fun getDefault(): Locale = US
    }
}

class UUID(private val msb: Long, private val lsb: Long) : Comparable<UUID> {
    override fun toString(): String {
        fun hex(v: Long, digits: Int) = v.toULong().toString(16).padStart(16, '0').takeLast(digits)
        return hex(msb ushr 32, 8) + "-" + hex(msb ushr 16, 4) + "-" + hex(msb, 4) + "-" + hex(lsb ushr 48, 4) + "-" + hex(lsb, 12)
    }

    override fun equals(other: Any?): Boolean = other is UUID && other.msb == msb && other.lsb == lsb
    override fun hashCode(): Int = (msb xor lsb).let { (it shr 32).toInt() xor it.toInt() }
    override fun compareTo(other: UUID): Int = compareValuesBy(this, other, { it.msb }, { it.lsb })

    companion object {
        private fun fromBytes(b: ByteArray): UUID {
            var msb = 0L
            var lsb = 0L
            for (i in 0 until 8) msb = (msb shl 8) or (b[i].toLong() and 0xff)
            for (i in 8 until 16) lsb = (lsb shl 8) or (b[i].toLong() and 0xff)
            return UUID(msb, lsb)
        }

        fun randomUUID(): UUID {
            val b = kotlin.random.Random.nextBytes(16)
            b[6] = ((b[6].toInt() and 0x0f) or 0x40).toByte()
            b[8] = ((b[8].toInt() and 0x3f) or 0x80).toByte()
            return fromBytes(b)
        }

        fun nameUUIDFromBytes(name: ByteArray): UUID {
            val b = MessageDigest.getInstance("MD5").digest(name)
            b[6] = ((b[6].toInt() and 0x0f) or 0x30).toByte()
            b[8] = ((b[8].toInt() and 0x3f) or 0x80).toByte()
            return fromBytes(b)
        }

        fun fromString(s: String): UUID {
            val p = s.split('-')
            require(p.size == 5) { "Invalid UUID string: $s" }
            val msb = (p[0].toLong(16) shl 32) or (p[1].toLong(16) shl 16) or p[2].toLong(16)
            val lsb = (p[3].toLong(16) shl 48) or p[4].toULong(16).toLong()
            return UUID(msb, lsb)
        }
    }
}

open class Random(seed: Long = kotlin.random.Random.nextLong()) {
    private var seed: Long = (seed xor 0x5DEECE66DL) and ((1L shl 48) - 1)
    private var nextNextGaussian = 0.0
    private var haveNextNextGaussian = false

    fun setSeed(s: Long) { seed = (s xor 0x5DEECE66DL) and ((1L shl 48) - 1); haveNextNextGaussian = false }

    protected fun next(bits: Int): Int {
        seed = (seed * 0x5DEECE66DL + 0xBL) and ((1L shl 48) - 1)
        return (seed ushr (48 - bits)).toInt()
    }

    fun nextInt(): Int = next(32)
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        if (bound and -bound == bound) return ((bound.toLong() * next(31).toLong()) shr 31).toInt()
        var bits: Int
        var v: Int
        do { bits = next(31); v = bits % bound } while (bits - v + (bound - 1) < 0)
        return v
    }
    fun nextLong(): Long = (next(32).toLong() shl 32) + next(32)
    fun nextBoolean(): Boolean = next(1) != 0
    fun nextFloat(): Float = next(24) / (1 shl 24).toFloat()
    fun nextDouble(): Double = ((next(26).toLong() shl 27) + next(27)) * (1.0 / (1L shl 53))
    fun nextGaussian(): Double {
        if (haveNextNextGaussian) { haveNextNextGaussian = false; return nextNextGaussian }
        var v1: Double
        var v2: Double
        var s: Double
        do {
            v1 = 2 * nextDouble() - 1
            v2 = 2 * nextDouble() - 1
            s = v1 * v1 + v2 * v2
        } while (s >= 1 || s == 0.0)
        val multiplier = kotlin.math.sqrt(-2 * kotlin.math.ln(s) / s)
        nextNextGaussian = v2 * multiplier
        haveNextNextGaussian = true
        return v1 * multiplier
    }
}

class TreeMap<K, V>(private val comparator: Comparator<in K>? = null) : AbstractMutableMap<K, V>() {
    private val backing = LinkedHashMap<K, V>()

    @Suppress("UNCHECKED_CAST")
    private fun cmp(a: K, b: K): Int = comparator?.compare(a, b) ?: (a as Comparable<K>).compareTo(b)

    override fun put(key: K, value: V): V? = backing.put(key, value)

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
        get() {
            val sorted = backing.entries.sortedWith { x, y -> cmp(x.key, y.key) }
            return object : AbstractMutableSet<MutableMap.MutableEntry<K, V>>() {
                override val size: Int get() = backing.size
                override fun add(element: MutableMap.MutableEntry<K, V>): Boolean = throw UnsupportedOperationException()
                override fun iterator(): MutableIterator<MutableMap.MutableEntry<K, V>> {
                    val it = sorted.iterator()
                    var last: MutableMap.MutableEntry<K, V>? = null
                    return object : MutableIterator<MutableMap.MutableEntry<K, V>> {
                        override fun hasNext() = it.hasNext()
                        override fun next() = it.next().also { last = it }
                        override fun remove() { backing.remove(last!!.key) }
                    }
                }
            }
        }

    fun firstKey(): K = entries.first().key
    fun lastKey(): K = entries.last().key
}

object Base64 {
    private const val ALPHA = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    class Encoder internal constructor() {
        fun encodeToString(src: ByteArray): String {
            val sb = StringBuilder((src.size + 2) / 3 * 4)
            var i = 0
            while (i < src.size) {
                val b0 = src[i].toInt() and 0xff
                val b1 = if (i + 1 < src.size) src[i + 1].toInt() and 0xff else -1
                val b2 = if (i + 2 < src.size) src[i + 2].toInt() and 0xff else -1
                sb.append(ALPHA[b0 shr 2])
                sb.append(ALPHA[((b0 and 3) shl 4) or (if (b1 < 0) 0 else b1 shr 4)])
                sb.append(if (b1 < 0) '=' else ALPHA[((b1 and 15) shl 2) or (if (b2 < 0) 0 else b2 shr 6)])
                sb.append(if (b2 < 0) '=' else ALPHA[b2 and 63])
                i += 3
            }
            return sb.toString()
        }
        fun encode(src: ByteArray): ByteArray = encodeToString(src).encodeToByteArray()
    }

    class Decoder internal constructor() {
        fun decode(src: String): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var buf = 0
            var bits = 0
            for (c in src) {
                if (c == '=') break
                val v = when (c) { '-' -> 62; '_' -> 63; else -> ALPHA.indexOf(c) }
                if (v < 0) { if (c.isWhitespace()) continue; throw IllegalArgumentException("Illegal base64 character ${c.code.toString(16)}") }
                buf = (buf shl 6) or v
                bits += 6
                if (bits >= 8) { bits -= 8; out.write((buf shr bits) and 0xff) }
            }
            return out.toByteArray()
        }
        fun decode(src: ByteArray): ByteArray = decode(src.decodeToString())
    }

    private val encoder = Encoder()
    private val decoder = Decoder()
    fun getEncoder(): Encoder = encoder
    fun getDecoder(): Decoder = decoder
    fun getMimeDecoder(): Decoder = decoder
}
