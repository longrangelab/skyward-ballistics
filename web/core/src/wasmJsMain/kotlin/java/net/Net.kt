package java.net

import java.io.IOException
import java.io.InputStream

class MalformedURLException(message: String?) : IOException(message)
open class UnknownHostException(message: String? = null) : IOException(message)
open class SocketTimeoutException(message: String? = null) : IOException(message)

class URL private constructor(private val text: String, val protocol: String, val host: String, val port: Int, val file: String) {
    constructor(spec: String) : this(parse(spec))
    constructor(context: URL?, spec: String) : this(resolve(context, spec))
    private constructor(u: URL) : this(u.text, u.protocol, u.host, u.port, u.file)

    val path: String get() = file.substringBefore('?')
    val query: String? get() = file.substringAfter('?', "").ifEmpty { null }

    fun openConnection(): URLConnection = HttpURLConnection(this)
    override fun toString(): String = text
    fun toExternalForm(): String = text

    private companion object {
        val RE = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*)://([^/?#:]*)(?::(\d+))?([^#]*)(#.*)?$""")

        fun parse(spec: String): URL {
            val m = RE.matchEntire(spec.trim()) ?: throw MalformedURLException("no protocol: $spec")
            val g = m.groupValues
            return URL(spec.trim(), g[1].lowercase(), g[2], g[3].toIntOrNull() ?: -1, g[4])
        }

        fun resolve(context: URL?, spec: String): URL {
            if (context == null || RE.matches(spec.trim())) return parse(spec)
            val base = context.protocol + "://" + context.host + (if (context.port >= 0) ":${context.port}" else "")
            val s = spec.trim()
            return when {
                s.startsWith("//") -> parse(context.protocol + ":" + s)
                s.startsWith("/") -> parse(base + s)
                else -> parse(base + context.path.substringBeforeLast('/') + "/" + s)
            }
        }
    }
}

abstract class URLConnection(val url: URL) {
    var connectTimeout = 0
    var readTimeout = 0
    var useCaches = true
    abstract val inputStream: InputStream
    abstract fun setRequestProperty(key: String, value: String)
    abstract fun getHeaderField(name: String): String?
}

class HttpURLConnection(url: URL) : URLConnection(url) {
    var instanceFollowRedirects = true
    var requestMethod = "GET"
    private fun unavailable(): Nothing = throw IOException("Downloading from inside the calculation isn't available in the web app.")
    val responseCode: Int get() = unavailable()
    override val inputStream: InputStream get() = unavailable()
    override fun setRequestProperty(key: String, value: String) {}
    override fun getHeaderField(name: String): String? = null
    fun disconnect() {}
}
