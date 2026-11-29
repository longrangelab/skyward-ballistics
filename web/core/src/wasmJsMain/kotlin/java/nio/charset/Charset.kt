package java.nio.charset

class Charset(val name: String) {
    fun name(): String = name
    override fun toString(): String = name
}
