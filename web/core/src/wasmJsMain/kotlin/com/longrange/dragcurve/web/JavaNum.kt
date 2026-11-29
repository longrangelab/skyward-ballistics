package com.longrange.dragcurve.web

@JsFun("(x) => x.toExponential()")
private external fun jsToExponential(x: Double): String

@JsFun("() => Date.now()")
external fun jsNow(): Double

object JavaNum {
    private fun shortest(d: Double): Pair<String, Int> {
        val s = jsToExponential(d)
        val ePos = s.indexOf('e')
        val mant = s.substring(0, ePos).replace(".", "")
        val exp = s.substring(ePos + 1).toInt()
        return mant.trimEnd('0').ifEmpty { "0" } to exp + 1
    }

    fun doubleToString(d: Double): String {
        if (d.isNaN()) return "NaN"
        if (d == Double.POSITIVE_INFINITY) return "Infinity"
        if (d == Double.NEGATIVE_INFINITY) return "-Infinity"
        if (d == 0.0) return if (1.0 / d < 0) "-0.0" else "0.0"
        val neg = d < 0
        val a = if (neg) -d else d
        val (digits, e) = shortest(a)
        val sb = StringBuilder()
        if (neg) sb.append('-')
        if (a >= 1e-3 && a < 1e7) {
            if (e <= 0) {
                sb.append("0.")
                repeat(-e) { sb.append('0') }
                sb.append(digits)
            } else if (e >= digits.length) {
                sb.append(digits)
                repeat(e - digits.length) { sb.append('0') }
                sb.append(".0")
            } else {
                sb.append(digits, 0, e).append('.').append(digits, e, digits.length)
            }
        } else {
            sb.append(digits[0]).append('.')
            if (digits.length > 1) sb.append(digits, 1, digits.length) else sb.append('0')
            sb.append('E').append(e - 1)
        }
        return sb.toString()
    }

    fun fixed(d: Double, prec: Int): String {
        val a = kotlin.math.abs(d)
        if (a == 0.0) return if (prec == 0) "0" else "0." + "0".repeat(prec)
        val (digits, e) = shortest(a)
        val intPart: String
        val frac: String
        if (e <= 0) { intPart = "0"; frac = "0".repeat(-e) + digits }
        else if (e >= digits.length) { intPart = digits + "0".repeat(e - digits.length); frac = "" }
        else { intPart = digits.substring(0, e); frac = digits.substring(e) }
        val all = (intPart + frac.padEnd(prec + 1, '0'))
        val keep = intPart.length + prec
        val roundUp = all[keep] >= '5'
        val kept = StringBuilder(all.substring(0, keep))
        if (roundUp) {
            var i = kept.length - 1
            while (i >= 0) {
                if (kept[i] == '9') { kept[i] = '0'; i-- } else { kept[i] = kept[i] + 1; break }
            }
            if (i < 0) kept.insert(0, '1')
        }
        val ip = kept.substring(0, kept.length - prec).trimStart('0').ifEmpty { "0" }
        return if (prec == 0) ip else ip + "." + kept.substring(kept.length - prec)
    }

    private fun group(intDigits: String): String {
        val sb = StringBuilder()
        intDigits.forEachIndexed { i, c ->
            if (i > 0 && (intDigits.length - i) % 3 == 0) sb.append(',')
            sb.append(c)
        }
        return sb.toString()
    }

    fun format(fmt: String, args: Array<out Any?>): String {
        val out = StringBuilder()
        var i = 0
        var next = 0
        while (i < fmt.length) {
            val c = fmt[i]
            if (c != '%') { out.append(c); i++; continue }
            i++
            var j = i
            while (j < fmt.length && fmt[j].isDigit()) j++
            var argIndex = -1
            if (j < fmt.length && fmt[j] == '$' && j > i) { argIndex = fmt.substring(i, j).toInt() - 1; i = j + 1 }
            val flags = StringBuilder()
            while (i < fmt.length && fmt[i] in "-#+ 0,(") { flags.append(fmt[i]); i++ }
            var width = -1
            j = i
            while (j < fmt.length && fmt[j].isDigit()) j++
            if (j > i) { width = fmt.substring(i, j).toInt(); i = j }
            var prec = -1
            if (i < fmt.length && fmt[i] == '.') {
                j = i + 1
                while (j < fmt.length && fmt[j].isDigit()) j++
                prec = fmt.substring(i + 1, j).toInt(); i = j
            }
            if (i >= fmt.length) throw IllegalArgumentException("Bad format: $fmt")
            val conv = fmt[i++]
            if (conv == '%') { out.append(pad("%", width, flags)); continue }
            if (conv == 'n') { out.append('\n'); continue }
            val arg = if (argIndex >= 0) args[argIndex] else args[next++]
            val text = when (conv) {
                'd' -> {
                    val v = when (arg) { is Number -> arg.toLong(); else -> throw IllegalArgumentException("%d needs a number, got $arg") }
                    val digits = if (v < 0) (-v).toString().removePrefix("-") else v.toString()
                    signed(v < 0, if (',' in flags) group(digits) else digits, width, flags)
                }
                'f', 'e', 'E' -> {
                    val v = when (arg) { is Number -> arg.toDouble(); else -> throw IllegalArgumentException("%f needs a number, got $arg") }
                    if (v.isNaN()) pad("NaN", width, flags)
                    else if (v.isInfinite()) pad(if (v > 0) "Infinity" else "-Infinity", width, flags)
                    else if (conv == 'f') {
                        val s = fixed(v, if (prec < 0) 6 else prec)
                        val neg = v < 0 || (v == 0.0 && 1.0 / v < 0)
                        val body = if (',' in flags) { val p = s.indexOf('.'); if (p < 0) group(s) else group(s.substring(0, p)) + s.substring(p) } else s
                        signed(neg, body, width, flags)
                    } else {
                        val p = if (prec < 0) 6 else prec
                        val a = kotlin.math.abs(v)
                        var exp = if (a == 0.0) 0 else kotlin.math.floor(kotlin.math.log10(a)).toInt()
                        var m = fixed(if (a == 0.0) 0.0 else a / pow10(exp), p)
                        if (m.startsWith("10")) { exp++; m = fixed(a / pow10(exp), p) }
                        val es = (if (exp < 0) "-" else "+") + kotlin.math.abs(exp).toString().padStart(2, '0')
                        signed(v < 0, m + (if (conv == 'E') "E" else "e") + es, width, flags)
                    }
                }
                'x', 'X' -> {
                    val v: Long = when (arg) {
                        is Byte -> arg.toLong() and 0xff
                        is Short -> arg.toLong() and 0xffff
                        is Int -> arg.toLong() and 0xffffffffL
                        is Long -> arg
                        else -> throw IllegalArgumentException("%x needs an integer, got $arg")
                    }
                    val h = if (v < 0) v.toULong().toString(16) else v.toString(16)
                    pad(if (conv == 'X') h.uppercase() else h, width, flags)
                }
                's', 'S' -> {
                    var s = arg?.toString() ?: "null"
                    if (prec >= 0 && s.length > prec) s = s.substring(0, prec)
                    pad(if (conv == 'S') s.uppercase() else s, width, flags)
                }
                'c' -> pad(when (arg) { is Char -> arg.toString(); is Int -> arg.toChar().toString(); else -> arg.toString() }, width, flags)
                'b', 'B' -> pad((if (arg is Boolean) arg else arg != null).toString(), width, flags)
                else -> throw IllegalArgumentException("Unsupported format %$conv in $fmt")
            }
            out.append(text)
        }
        return out.toString()
    }

    private fun pow10(n: Int): Double {
        var r = 1.0
        repeat(kotlin.math.abs(n)) { r *= 10.0 }
        return if (n < 0) 1.0 / r else r
    }

    private fun signed(neg: Boolean, body: String, width: Int, flags: CharSequence): String {
        val sign = when { neg -> if ('(' in flags) "(" else "-"; '+' in flags -> "+"; ' ' in flags -> " "; else -> "" }
        val tail = if (neg && '(' in flags) ")" else ""
        if ('0' in flags && width > 0) {
            val padN = width - sign.length - body.length - tail.length
            return sign + "0".repeat(padN.coerceAtLeast(0)) + body + tail
        }
        return pad(sign + body + tail, width, flags)
    }

    private fun pad(s: String, width: Int, flags: CharSequence): String {
        if (width <= s.length) return s
        return if ('-' in flags) s.padEnd(width) else if ('0' in flags) s.padStart(width, '0') else s.padStart(width)
    }
}
