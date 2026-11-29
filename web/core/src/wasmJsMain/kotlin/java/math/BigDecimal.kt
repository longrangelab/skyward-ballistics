package java.math

class BigDecimal private constructor(private val negative: Boolean, private val digits: String, private val scale: Int) {
    constructor(text: String) : this(parse(text))
    private constructor(p: Triple<Boolean, String, Int>) : this(p.first, p.second, p.third)

    fun stripTrailingZeros(): BigDecimal {
        if (digits.all { it == '0' }) return BigDecimal(false, "0", 0)
        var d = digits
        var s = scale
        while (d.length > 1 && d.endsWith('0')) { d = d.dropLast(1); s-- }
        return BigDecimal(negative, d, s)
    }

    fun toPlainString(): String {
        val sign = if (negative && digits.any { it != '0' }) "-" else ""
        if (scale <= 0) return sign + digits + "0".repeat(-scale)
        val padded = digits.padStart(scale + 1, '0')
        return sign + padded.substring(0, padded.length - scale) + "." + padded.substring(padded.length - scale)
    }

    override fun toString(): String = toPlainString()

    private companion object {
        fun parse(t0: String): Triple<Boolean, String, Int> {
            var t = t0.trim()
            var neg = false
            if (t.startsWith("-")) { neg = true; t = t.substring(1) } else if (t.startsWith("+")) t = t.substring(1)
            var exp = 0
            val e = t.indexOfFirst { it == 'e' || it == 'E' }
            if (e >= 0) { exp = t.substring(e + 1).toInt(); t = t.substring(0, e) }
            val dot = t.indexOf('.')
            val intPart = if (dot >= 0) t.substring(0, dot) else t
            val frac = if (dot >= 0) t.substring(dot + 1) else ""
            val all = (intPart + frac).trimStart('0').ifEmpty { "0" }
            if (!(intPart + frac).all { it.isDigit() } || (intPart + frac).isEmpty()) throw NumberFormatException("Character array is missing \"exponent\" mark 'e' or 'E'.")
            return Triple(neg, all, frac.length - exp)
        }
    }
}
