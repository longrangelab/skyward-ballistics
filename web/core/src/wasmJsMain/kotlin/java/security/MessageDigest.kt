package java.security

class NoSuchAlgorithmException(message: String?) : Exception(message)

abstract class MessageDigest protected constructor(val algorithm: String) {
    private val buffer = ArrayList<Byte>()

    fun update(input: Byte) { buffer.add(input) }
    fun update(input: ByteArray) { for (b in input) buffer.add(b) }
    fun update(input: ByteArray, offset: Int, len: Int) { for (i in offset until offset + len) buffer.add(input[i]) }
    fun reset() = buffer.clear()
    fun digest(input: ByteArray): ByteArray { update(input); return digest() }
    fun digest(): ByteArray {
        val data = buffer.toByteArray()
        buffer.clear()
        return compute(data)
    }

    protected abstract fun compute(data: ByteArray): ByteArray

    companion object {
        fun getInstance(algorithm: String): MessageDigest = when (algorithm.uppercase().replace("-", "")) {
            "SHA256" -> Sha256()
            "MD5" -> Md5()
            else -> throw NoSuchAlgorithmException("$algorithm MessageDigest not available")
        }
    }
}

private fun padded(data: ByteArray, bigEndianLength: Boolean): ByteArray {
    val bitLen = data.size.toLong() * 8
    val padLen = ((56 - (data.size + 1) % 64) + 64) % 64
    val out = ByteArray(data.size + 1 + padLen + 8)
    data.copyInto(out)
    out[data.size] = 0x80.toByte()
    for (i in 0 until 8) {
        val shift = if (bigEndianLength) (7 - i) * 8 else i * 8
        out[out.size - 8 + i] = (bitLen ushr shift).toByte()
    }
    return out
}

private class Sha256 : MessageDigest("SHA-256") {
    override fun compute(data: ByteArray): ByteArray {
        val k = longArrayOf(
            0x428a2f98L, 0x71374491L, 0xb5c0fbcfL, 0xe9b5dba5L, 0x3956c25bL, 0x59f111f1L, 0x923f82a4L, 0xab1c5ed5L,
            0xd807aa98L, 0x12835b01L, 0x243185beL, 0x550c7dc3L, 0x72be5d74L, 0x80deb1feL, 0x9bdc06a7L, 0xc19bf174L,
            0xe49b69c1L, 0xefbe4786L, 0x0fc19dc6L, 0x240ca1ccL, 0x2de92c6fL, 0x4a7484aaL, 0x5cb0a9dcL, 0x76f988daL,
            0x983e5152L, 0xa831c66dL, 0xb00327c8L, 0xbf597fc7L, 0xc6e00bf3L, 0xd5a79147L, 0x06ca6351L, 0x14292967L,
            0x27b70a85L, 0x2e1b2138L, 0x4d2c6dfcL, 0x53380d13L, 0x650a7354L, 0x766a0abbL, 0x81c2c92eL, 0x92722c85L,
            0xa2bfe8a1L, 0xa81a664bL, 0xc24b8b70L, 0xc76c51a3L, 0xd192e819L, 0xd6990624L, 0xf40e3585L, 0x106aa070L,
            0x19a4c116L, 0x1e376c08L, 0x2748774cL, 0x34b0bcb5L, 0x391c0cb3L, 0x4ed8aa4aL, 0x5b9cca4fL, 0x682e6ff3L,
            0x748f82eeL, 0x78a5636fL, 0x84c87814L, 0x8cc70208L, 0x90befffaL, 0xa4506cebL, 0xbef9a3f7L, 0xc67178f2L,
        ).map { it.toInt() }
        val h = longArrayOf(0x6a09e667L, 0xbb67ae85L, 0x3c6ef372L, 0xa54ff53aL, 0x510e527fL, 0x9b05688cL, 0x1f83d9abL, 0x5be0cd19L).map { it.toInt() }.toIntArray()
        val msg = padded(data, true)
        val w = IntArray(64)
        for (chunk in 0 until msg.size / 64) {
            for (i in 0 until 16) {
                val o = chunk * 64 + i * 4
                w[i] = ((msg[o].toInt() and 0xff) shl 24) or ((msg[o + 1].toInt() and 0xff) shl 16) or
                    ((msg[o + 2].toInt() and 0xff) shl 8) or (msg[o + 3].toInt() and 0xff)
            }
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
            var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (i in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = hh + s1 + ch + k[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                hh = g; g = f; f = e; e = d + t1; d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += hh
        }
        val out = ByteArray(32)
        for (i in 0 until 8) for (j in 0 until 4) out[i * 4 + j] = (h[i] ushr (24 - 8 * j)).toByte()
        return out
    }
}

private class Md5 : MessageDigest("MD5") {
    override fun compute(data: ByteArray): ByteArray {
        val s = intArrayOf(7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
            5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
            4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
            6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21)
        val k = IntArray(64) { i -> (kotlin.math.abs(kotlin.math.sin((i + 1).toDouble())) * 4294967296.0).toLong().toInt() }
        var a0 = 0x67452301; var b0 = -0x10325477; var c0 = -0x67452302; var d0 = 0x10325476
        val msg = padded(data, false)
        val m = IntArray(16)
        for (chunk in 0 until msg.size / 64) {
            for (i in 0 until 16) {
                val o = chunk * 64 + i * 4
                m[i] = (msg[o].toInt() and 0xff) or ((msg[o + 1].toInt() and 0xff) shl 8) or
                    ((msg[o + 2].toInt() and 0xff) shl 16) or ((msg[o + 3].toInt() and 0xff) shl 24)
            }
            var a = a0; var b = b0; var c = c0; var d = d0
            for (i in 0 until 64) {
                var f: Int
                val g: Int
                when (i / 16) {
                    0 -> { f = (b and c) or (b.inv() and d); g = i }
                    1 -> { f = (d and b) or (d.inv() and c); g = (5 * i + 1) % 16 }
                    2 -> { f = b xor c xor d; g = (3 * i + 5) % 16 }
                    else -> { f = c xor (b or d.inv()); g = (7 * i) % 16 }
                }
                f = f + a + k[i] + m[g]
                a = d; d = c; c = b
                b += f.rotateLeft(s[i])
            }
            a0 += a; b0 += b; c0 += c; d0 += d
        }
        val out = ByteArray(16)
        intArrayOf(a0, b0, c0, d0).forEachIndexed { i, v -> for (j in 0 until 4) out[i * 4 + j] = (v ushr (8 * j)).toByte() }
        return out
    }
}
