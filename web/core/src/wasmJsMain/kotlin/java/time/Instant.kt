package java.time

import com.longrange.dragcurve.web.jsNow
import java.time.temporal.ChronoUnit

class DateTimeException(message: String?) : RuntimeException(message)

class Instant private constructor(private val epochMs: Long) : Comparable<Instant> {
    fun toEpochMilli(): Long = epochMs
    val epochSecond: Long get() = Math.floorDiv(epochMs, 1000L)

    fun truncatedTo(unit: ChronoUnit): Instant {
        val step = unit.millis
        return Instant(Math.floorDiv(epochMs, step) * step)
    }

    fun plusMillis(ms: Long) = Instant(epochMs + ms)
    fun plusSeconds(s: Long) = Instant(epochMs + s * 1000)
    fun isBefore(o: Instant) = epochMs < o.epochMs
    fun isAfter(o: Instant) = epochMs > o.epochMs

    override fun compareTo(other: Instant): Int = epochMs.compareTo(other.epochMs)
    override fun equals(other: Any?): Boolean = other is Instant && other.epochMs == epochMs
    override fun hashCode(): Int = epochMs.hashCode()

    override fun toString(): String {
        val days = Math.floorDiv(epochMs, 86_400_000L)
        val msOfDay = epochMs - days * 86_400_000L
        val (y, m, d) = civil(days)
        val h = msOfDay / 3_600_000
        val mi = (msOfDay / 60_000) % 60
        val s = (msOfDay / 1000) % 60
        val ms = msOfDay % 1000
        val year = if (y in 0..9999) y.toString().padStart(4, '0') else (if (y > 9999) "+$y" else y.toString())
        val sb = StringBuilder()
        sb.append(year).append('-').append(m.toString().padStart(2, '0')).append('-').append(d.toString().padStart(2, '0'))
            .append('T').append(h.toString().padStart(2, '0')).append(':').append(mi.toString().padStart(2, '0'))
            .append(':').append(s.toString().padStart(2, '0'))
        if (ms != 0L) sb.append('.').append(ms.toString().padStart(3, '0'))
        return sb.append('Z').toString()
    }

    companion object {
        val EPOCH = Instant(0)
        fun now(): Instant = Instant(jsNow().toLong())
        fun ofEpochMilli(ms: Long) = Instant(ms)
        fun ofEpochSecond(s: Long) = Instant(s * 1000)

        internal fun civil(z0: Long): Triple<Long, Int, Int> {
            val z = z0 + 719_468
            val era = Math.floorDiv(z, 146_097L)
            val doe = z - era * 146_097
            val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
            val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
            return Triple(if (m <= 2) y + 1 else y, m, d)
        }

        internal fun daysFromCivil(y0: Long, m: Int, d: Int): Long {
            val y = if (m <= 2) y0 - 1 else y0
            val era = Math.floorDiv(y, 400L)
            val yoe = y - era * 400
            val mp = (m + 9) % 12
            val doy = (153 * mp + 2) / 5 + d - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146_097 + doe - 719_468
        }

        private val ISO = Regex("""^([+-]?\d{4,9})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:[.,](\d{1,9}))?)?(Z|[+-]\d{2}:?\d{2})$""")

        fun parse(text: CharSequence): Instant {
            val m = ISO.matchEntire(text.toString().trim()) ?: throw DateTimeException("Text '$text' could not be parsed")
            val g = m.groupValues
            val days = daysFromCivil(g[1].toLong(), g[2].toInt(), g[3].toInt())
            var ms = days * 86_400_000L + g[4].toLong() * 3_600_000L + g[5].toLong() * 60_000L + (g[6].ifEmpty { "0" }.toLong() * 1000L)
            if (g[7].isNotEmpty()) ms += g[7].padEnd(3, '0').substring(0, 3).toLong()
            val zone = g[8]
            if (zone != "Z") {
                val sign = if (zone[0] == '-') -1 else 1
                val digits = zone.substring(1).replace(":", "")
                ms -= sign * (digits.substring(0, 2).toLong() * 3_600_000L + digits.substring(2, 4).toLong() * 60_000L)
            }
            return Instant(ms)
        }
    }
}

private object Math {
    fun floorDiv(a: Long, b: Long): Long { val q = a / b; return if ((a % b != 0L) && ((a xor b) < 0)) q - 1 else q }
}
