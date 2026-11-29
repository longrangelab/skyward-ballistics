package java.io

import com.longrange.dragcurve.web.WebFs
import java.nio.charset.Charset
import java.nio.file.Path

open class IOException(message: String? = null, cause: Throwable? = null) : Exception(message, cause)
open class FileNotFoundException(message: String? = null) : IOException(message)
class UncheckedIOException(message: String?, cause: IOException) : RuntimeException(message, cause)

class File private constructor(normalized: String, @Suppress("UNUSED_PARAMETER") marker: Unit) : Comparable<File> {
    val path: String = normalized

    constructor(pathname: String) : this(WebFs.normalize(pathname), Unit)
    constructor(parent: File?, child: String) : this(WebFs.normalize(if (parent == null) child else parent.path + "/" + child), Unit)
    constructor(parent: String?, child: String) : this(WebFs.normalize(if (parent == null) child else "$parent/$child"), Unit)

    val name: String get() = path.substringAfterLast('/')
    val absolutePath: String get() = path
    val absoluteFile: File get() = this
    val canonicalPath: String get() = path
    val parent: String? get() = if (path == "/") null else path.substringBeforeLast('/', "").ifEmpty { "/" }
    val parentFile: File? get() = parent?.let { File(it) }
    val isFile: Boolean get() = WebFs.isFile(path)
    val isDirectory: Boolean get() = WebFs.isDir(path)
    val nameWithoutExtension: String get() = name.substringBeforeLast(".")
    val extension: String get() = name.substringAfterLast('.', "")

    fun exists(): Boolean = WebFs.isFile(path) || WebFs.isDir(path)
    fun canRead(): Boolean = exists()
    fun canWrite(): Boolean = true
    fun length(): Long = WebFs.read(path)?.size?.toLong() ?: 0L
    fun lastModified(): Long = WebFs.modified(path)
    fun setLastModified(t: Long): Boolean = WebFs.touch(path, t)
    fun mkdirs(): Boolean = WebFs.mkdirs(path)
    fun mkdir(): Boolean = WebFs.mkdirs(path)
    fun delete(): Boolean = WebFs.delete(path)
    fun deleteRecursively(): Boolean { WebFs.deleteTree(path); return true }
    fun createNewFile(): Boolean = if (exists()) false else { writeBytes(ByteArray(0)); true }
    fun renameTo(dest: File): Boolean = WebFs.move(path, dest.path)
    fun list(): Array<String>? = WebFs.children(path)?.map { it.substringAfterLast('/') }?.toTypedArray()
    fun listFiles(): Array<File>? = WebFs.children(path)?.map { File(it) }?.toTypedArray()
    fun listFiles(filter: (File) -> Boolean): Array<File>? = listFiles()?.filter(filter)?.toTypedArray()
    fun resolve(child: String): File = File(this, child)
    fun toPath(): Path = Path(this)
    fun copyTo(target: File, overwrite: Boolean = false, @Suppress("UNUSED_PARAMETER") bufferSize: Int = 8192): File {
        if (target.exists() && !overwrite) throw IOException("The destination file already exists: $target")
        target.writeBytes(readBytes())
        return target
    }

    fun readBytes(): ByteArray = WebFs.read(path)?.copyOf() ?: throw FileNotFoundException("$path (No such file or directory)")
    fun writeBytes(array: ByteArray) {
        if (!WebFs.isDir(parent ?: "/")) throw FileNotFoundException("$path (No such file or directory)")
        WebFs.write(path, array.copyOf())
    }
    fun readText(charset: Charset = Charset("UTF-8")): String = readBytes().decodeToString()
    fun writeText(text: String, charset: Charset = Charset("UTF-8")) = writeBytes(text.encodeToByteArray())
    fun appendText(text: String, charset: Charset = Charset("UTF-8")) = writeBytes((WebFs.read(path) ?: ByteArray(0)) + text.encodeToByteArray())
    fun readLines(charset: Charset = Charset("UTF-8")): List<String> = readText().lines()
    fun inputStream(): InputStream = ByteArrayInputStream(readBytes())

    override fun compareTo(other: File): Int = path.compareTo(other.path)
    override fun equals(other: Any?): Boolean = other is File && other.path == path
    override fun hashCode(): Int = path.hashCode() xor 1234321
    override fun toString(): String = path
}

abstract class InputStream : AutoCloseable {
    abstract fun read(): Int
    open fun read(b: ByteArray): Int = read(b, 0, b.size)
    open fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        var c = read()
        if (c == -1) return -1
        b[off] = c.toByte()
        var i = 1
        while (i < len) {
            c = read()
            if (c == -1) break
            b[off + i] = c.toByte()
            i++
        }
        return i
    }
    open fun readBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) { val n = read(buf); if (n < 0) break; out.write(buf, 0, n) }
        return out.toByteArray()
    }
    open fun available(): Int = 0
    override fun close() {}
}

open class ByteArrayInputStream(private val buf: ByteArray, offset: Int = 0, length: Int = buf.size) : InputStream() {
    private var pos = offset
    private val count = minOf(offset + length, buf.size)
    override fun read(): Int = if (pos < count) buf[pos++].toInt() and 0xff else -1
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (pos >= count) return -1
        val n = minOf(len, count - pos)
        buf.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }
    override fun available(): Int = count - pos
}

abstract class OutputStream : AutoCloseable {
    abstract fun write(b: Int)
    open fun write(b: ByteArray) = write(b, 0, b.size)
    open fun write(b: ByteArray, off: Int, len: Int) { for (i in off until off + len) write(b[i].toInt()) }
    open fun flush() {}
    override fun close() {}
}

open class ByteArrayOutputStream(size: Int = 32) : OutputStream() {
    private var buf = ByteArray(maxOf(size, 16))
    private var count = 0
    private fun ensure(n: Int) { if (n > buf.size) buf = buf.copyOf(maxOf(n, buf.size * 2)) }
    override fun write(b: Int) { ensure(count + 1); buf[count++] = b.toByte() }
    override fun write(b: ByteArray, off: Int, len: Int) { ensure(count + len); b.copyInto(buf, count, off, off + len); count += len }
    fun size(): Int = count
    fun reset() { count = 0 }
    fun toByteArray(): ByteArray = buf.copyOf(count)
    override fun toString(): String = toByteArray().decodeToString()
}
