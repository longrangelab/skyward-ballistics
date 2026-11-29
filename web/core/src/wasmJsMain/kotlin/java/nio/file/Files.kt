package java.nio.file

import com.longrange.dragcurve.web.WebFs
import java.io.File
import java.io.IOException

class Path internal constructor(val file: File) {
    fun toFile(): File = file
    override fun toString(): String = file.path
}

interface CopyOption

enum class StandardCopyOption : CopyOption { REPLACE_EXISTING, COPY_ATTRIBUTES, ATOMIC_MOVE }

open class FileSystemException(val file: String?, val otherFile: String? = null, val reason: String? = null) : IOException(reason ?: file)
class AtomicMoveNotSupportedException(source: String?, target: String?, reason: String?) : FileSystemException(source, target, reason)
class NoSuchFileException(file: String?) : FileSystemException(file)
class FileAlreadyExistsException(file: String?) : FileSystemException(file)

object Files {
    fun move(source: Path, target: Path, vararg options: CopyOption): Path {
        if (!WebFs.isFile(source.file.path)) throw NoSuchFileException(source.file.path)
        if (target.file.exists() && StandardCopyOption.REPLACE_EXISTING !in options) throw FileAlreadyExistsException(target.file.path)
        WebFs.move(source.file.path, target.file.path)
        return target
    }

    fun copy(source: Path, target: Path, vararg options: CopyOption): Path {
        if (target.file.exists() && StandardCopyOption.REPLACE_EXISTING !in options) throw FileAlreadyExistsException(target.file.path)
        target.file.writeBytes(source.file.readBytes())
        return target
    }

    fun deleteIfExists(path: Path): Boolean = path.file.delete()
    fun exists(path: Path): Boolean = path.file.exists()
    fun readAllBytes(path: Path): ByteArray = path.file.readBytes()
    fun write(path: Path, bytes: ByteArray): Path { path.file.writeBytes(bytes); return path }
}
