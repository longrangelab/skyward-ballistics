package java.util.zip

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

open class ZipException(message: String?) : IOException(message)
class DataFormatException(message: String?) : Exception(message)

class ZipEntry(val name: String) {
    var size: Long = -1
    var compressedSize: Long = -1
    var method: Int = -1
    val isDirectory: Boolean get() = name.endsWith("/")
    override fun toString(): String = name
}

class ZipInputStream(input: InputStream) : InputStream() {
    private class Item(val entry: ZipEntry, val method: Int, val dataStart: Int, val compressed: Int)

    private val bytes = input.readBytes()
    private val items = ArrayList<Item>()
    private var nextItem = 0
    private var current: ByteArrayInputStream? = null

    init {
        fun u16(p: Int) = (bytes[p].toInt() and 0xff) or ((bytes[p + 1].toInt() and 0xff) shl 8)
        fun u32(p: Int) = u16(p) or (u16(p + 2) shl 16)
        var eocd = -1
        var p = bytes.size - 22
        while (p >= 0 && p >= bytes.size - 22 - 65_535) {
            if (u32(p) == 0x06054b50) { eocd = p; break }
            p--
        }
        if (eocd < 0) throw ZipException("Not a zip file (no central directory).")
        val count = u16(eocd + 10)
        var cd = u32(eocd + 16)
        repeat(count) {
            if (cd < 0 || cd + 46 > bytes.size || u32(cd) != 0x02014b50) throw ZipException("Damaged zip central directory.")
            val method = u16(cd + 10)
            val compressed = u32(cd + 20)
            val size = u32(cd + 24)
            val nameLen = u16(cd + 28)
            val extraLen = u16(cd + 30)
            val commentLen = u16(cd + 32)
            val local = u32(cd + 42)
            if (cd + 46 + nameLen > bytes.size) throw ZipException("Damaged zip central directory.")
            val name = bytes.decodeToString(cd + 46, cd + 46 + nameLen)
            if (local < 0 || local + 30 > bytes.size || u32(local) != 0x04034b50) throw ZipException("Damaged zip entry $name.")
            val dataStart = local + 30 + u16(local + 26) + u16(local + 28)
            if (dataStart < 0 || compressed < 0 || dataStart > bytes.size) throw ZipException("Damaged zip entry $name.")
            val e = ZipEntry(name).also { it.size = size.toLong() and 0xffffffffL; it.compressedSize = compressed.toLong() and 0xffffffffL; it.method = method }
            items += Item(e, method, dataStart, compressed)
            cd += 46 + nameLen + extraLen + commentLen
        }
    }

    val nextEntry: ZipEntry? get() = getNextEntry()

    fun getNextEntry(): ZipEntry? {
        if (nextItem >= items.size) { current = null; return null }
        val it = items[nextItem++]
        val end = it.dataStart.toLong() + it.compressed.toLong()
        if (it.compressed < 0 || end > bytes.size.toLong()) throw ZipException("Damaged zip entry ${it.entry.name}.")
        val raw = bytes.copyOfRange(it.dataStart, end.toInt())
        val data = when (it.method) {
            0 -> raw
            8 -> try { Inflate.inflate(raw) } catch (e: DataFormatException) { throw ZipException("Can't read ${it.entry.name}: ${e.message}") }
            else -> throw ZipException("Unsupported compression in ${it.entry.name}.")
        }
        current = ByteArrayInputStream(data)
        return it.entry
    }

    fun closeEntry() { current = null }

    override fun read(): Int = current?.read() ?: -1
    override fun read(b: ByteArray, off: Int, len: Int): Int = current?.read(b, off, len) ?: -1
}

object Inflate {
    private class Bits(val src: ByteArray) {
        var pos = 0
        var bitBuf = 0
        var bitCnt = 0
        fun need(n: Int): Int {
            while (bitCnt < n) {
                if (pos >= src.size) throw DataFormatException("unexpected end of data")
                bitBuf = bitBuf or ((src[pos++].toInt() and 0xff) shl bitCnt)
                bitCnt += 8
            }
            val v = bitBuf and ((1 shl n) - 1)
            bitBuf = bitBuf ushr n
            bitCnt -= n
            return v
        }
        fun alignToByte() { bitBuf = 0; bitCnt = 0 }
    }

    private class Huffman(lengths: IntArray, n: Int) {
        val count = IntArray(16)
        val symbol = IntArray(n)
        init {
            for (i in 0 until n) count[lengths[i]]++
            count[0] = 0
            val offs = IntArray(16)
            for (i in 1 until 16) offs[i] = offs[i - 1] + count[i - 1]
            for (i in 0 until n) if (lengths[i] != 0) symbol[offs[lengths[i]]++] = i
        }
    }

    private fun decode(b: Bits, h: Huffman): Int {
        var code = 0
        var first = 0
        var index = 0
        for (len in 1 until 16) {
            code = code or b.need(1)
            val count = h.count[len]
            if (code - count < first) return h.symbol[index + (code - first)]
            index += count
            first += count
            first = first shl 1
            code = code shl 1
        }
        throw DataFormatException("bad code")
    }

    private val LBASE = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
    private val LEXT = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
    private val DBASE = intArrayOf(1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577)
    private val DEXT = intArrayOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13)
    private val ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

    const val DEFAULT_MAX_OUT = 16 * 1024 * 1024

    fun inflate(src: ByteArray, maxOut: Int = DEFAULT_MAX_OUT): ByteArray {
        val b = Bits(src)
        var out = ByteArray(minOf(maxOut, maxOf(1024, src.size * 4)))
        var n = 0
        fun put(v: Int) {
            if (n >= maxOut) throw DataFormatException("decompressed data exceeds limit")
            if (n == out.size) out = out.copyOf(minOf(maxOut, out.size * 2))
            out[n++] = v.toByte()
        }
        val fixedLit = Huffman(IntArray(288) { when { it < 144 -> 8; it < 256 -> 9; it < 280 -> 7; else -> 8 } }, 288)
        val fixedDist = Huffman(IntArray(30) { 5 }, 30)
        do {
            val last = b.need(1)
            val type = b.need(2)
            if (type == 0) {
                b.alignToByte()
                if (b.pos + 4 > src.size) throw DataFormatException("unexpected end of data")
                val len = (src[b.pos].toInt() and 0xff) or ((src[b.pos + 1].toInt() and 0xff) shl 8)
                b.pos += 4
                if (b.pos + len > src.size) throw DataFormatException("unexpected end of data")
                for (i in 0 until len) put(src[b.pos + i].toInt())
                b.pos += len
                continue
            }
            val lit: Huffman
            val dist: Huffman
            when (type) {
                1 -> { lit = fixedLit; dist = fixedDist }
                2 -> {
                    val nlen = b.need(5) + 257
                    val ndist = b.need(5) + 1
                    val ncode = b.need(4) + 4
                    val lengths = IntArray(320)
                    for (i in 0 until ncode) lengths[ORDER[i]] = b.need(3)
                    val codeH = Huffman(lengths, 19)
                    val all = IntArray(nlen + ndist)
                    var i = 0
                    while (i < nlen + ndist) {
                        var sym = decode(b, codeH)
                        if (sym < 16) { all[i++] = sym; continue }
                        var rep: Int
                        var v = 0
                        when (sym) {
                            16 -> { if (i == 0) throw DataFormatException("repeat with no first length"); v = all[i - 1]; rep = 3 + b.need(2) }
                            17 -> rep = 3 + b.need(3)
                            else -> rep = 11 + b.need(7)
                        }
                        if (i + rep > nlen + ndist) throw DataFormatException("too many lengths")
                        while (rep-- > 0) all[i++] = v
                    }
                    lit = Huffman(all.copyOfRange(0, nlen), nlen)
                    dist = Huffman(all.copyOfRange(nlen, nlen + ndist), ndist)
                }
                else -> throw DataFormatException("invalid block type")
            }
            while (true) {
                val sym = decode(b, lit)
                if (sym < 256) { put(sym); continue }
                if (sym == 256) break
                val li = sym - 257
                if (li >= 29) throw DataFormatException("bad length code")
                val len = LBASE[li] + b.need(LEXT[li])
                val di = decode(b, dist)
                if (di >= 30) throw DataFormatException("bad distance code")
                val d = DBASE[di] + b.need(DEXT[di])
                if (d > n) throw DataFormatException("distance too far back")
                for (k in 0 until len) put(out[n - d].toInt())
            }
        } while (last == 0)
        return out.copyOf(n)
    }
}

class ZipOutputStream(private val out: java.io.OutputStream) : java.io.OutputStream() {
    private class Done(val name: ByteArray, val crc: Int, val size: Int, val offset: Int)

    private val done = ArrayList<Done>()
    private var name: ByteArray? = null
    private val data = java.io.ByteArrayOutputStream()
    private var written = 0

    private fun raw(b: ByteArray) { out.write(b); written += b.size }
    private fun le(v: Int, n: Int) = ByteArray(n) { (v ushr (8 * it)).toByte() }

    fun putNextEntry(e: ZipEntry) { closeEntry(); name = e.name.encodeToByteArray(); data.reset() }

    override fun write(b: Int) { data.write(b) }
    override fun write(b: ByteArray, off: Int, len: Int) { data.write(b, off, len) }

    fun closeEntry() {
        val n = name ?: return
        val bytes = data.toByteArray()
        val crc = Crc32.of(bytes)
        val offset = written
        raw(le(0x04034b50, 4) + le(20, 2) + le(0x0800, 2) + le(0, 2) + le(0, 4) + le(crc, 4) + le(bytes.size, 4) + le(bytes.size, 4) + le(n.size, 2) + le(0, 2))
        raw(n); raw(bytes)
        done += Done(n, crc, bytes.size, offset)
        name = null
    }

    fun finish() {
        closeEntry()
        val start = written
        for (d in done) {
            raw(le(0x02014b50, 4) + le(20, 2) + le(20, 2) + le(0x0800, 2) + le(0, 2) + le(0, 4) + le(d.crc, 4) + le(d.size, 4) + le(d.size, 4) +
                le(d.name.size, 2) + le(0, 2) + le(0, 2) + le(0, 2) + le(0, 2) + le(0, 4) + le(d.offset, 4))
            raw(d.name)
        }
        val size = written - start
        raw(le(0x06054b50, 4) + le(0, 2) + le(0, 2) + le(done.size, 2) + le(done.size, 2) + le(size, 4) + le(start, 4) + le(0, 2))
        done.clear()
    }

    override fun close() { finish(); out.close() }
}

object Crc32 {
    private val table = IntArray(256) { n ->
        var c = n
        repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
        c
    }

    fun of(b: ByteArray): Int {
        var c = -1
        for (x in b) c = table[(c xor x.toInt()) and 0xff] xor (c ushr 8)
        return c.inv()
    }
}
