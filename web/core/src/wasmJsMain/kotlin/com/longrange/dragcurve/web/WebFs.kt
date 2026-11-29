package com.longrange.dragcurve.web

object WebFs {
    private val files = HashMap<String, ByteArray>()
    private val times = HashMap<String, Long>()
    private val dirs = HashSet<String>().apply { add("/") }

    var onChange: (String, ByteArray?, Long) -> Unit = { _, _, _ -> }

    fun normalize(p: String): String {
        val parts = ArrayList<String>()
        for (s in p.replace('\\', '/').split('/')) {
            when (s) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
                else -> parts.add(s)
            }
        }
        return "/" + parts.joinToString("/")
    }

    private fun parentOf(p: String): String = p.substringBeforeLast('/', "").ifEmpty { "/" }

    fun restore(path: String, bytes: ByteArray, modified: Long) {
        val p = normalize(path)
        mkdirsQuiet(parentOf(p))
        files[p] = bytes
        times[p] = modified
    }

    fun isFile(path: String): Boolean = files.containsKey(normalize(path))
    fun isDir(path: String): Boolean = dirs.contains(normalize(path))
    fun read(path: String): ByteArray? = files[normalize(path)]
    fun modified(path: String): Long = times[normalize(path)] ?: 0L

    fun touch(path: String, t: Long): Boolean {
        val p = normalize(path)
        val b = files[p] ?: return false
        times[p] = t
        onChange(p, b, t)
        return true
    }

    private fun mkdirsQuiet(path: String) {
        var p = normalize(path)
        while (true) {
            if (!dirs.add(p)) break
            if (p == "/") break
            p = parentOf(p)
        }
    }

    fun mkdirs(path: String): Boolean {
        val p = normalize(path)
        if (dirs.contains(p) || files.containsKey(p)) return false
        mkdirsQuiet(p)
        return true
    }

    fun write(path: String, bytes: ByteArray) {
        val p = normalize(path)
        val t = jsNow().toLong()
        files[p] = bytes
        times[p] = t
        onChange(p, bytes, t)
    }

    fun delete(path: String): Boolean {
        val p = normalize(path)
        if (files.remove(p) != null) {
            times.remove(p)
            onChange(p, null, 0L)
            return true
        }
        if (dirs.contains(p) && p != "/" && children(p).isNullOrEmpty()) { dirs.remove(p); return true }
        return false
    }

    fun deleteTree(path: String) {
        val p = normalize(path)
        val prefix = if (p == "/") "/" else "$p/"
        files.keys.filter { it == p || it.startsWith(prefix) }.forEach { delete(it) }
        dirs.filter { it.startsWith(prefix) }.forEach { dirs.remove(it) }
        if (p != "/") dirs.remove(p)
    }

    fun move(from: String, to: String): Boolean {
        val a = normalize(from)
        val b = normalize(to)
        val bytes = files[a] ?: return false
        if (!dirs.contains(parentOf(b))) return false
        if (a == b) return true
        val t = times[a] ?: jsNow().toLong()
        files.remove(a); times.remove(a)
        onChange(a, null, 0L)
        files[b] = bytes; times[b] = t
        onChange(b, bytes, t)
        return true
    }

    fun children(path: String): List<String>? {
        val p = normalize(path)
        if (!dirs.contains(p)) return null
        val prefix = if (p == "/") "/" else "$p/"
        val out = LinkedHashSet<String>()
        for (f in files.keys) if (f.startsWith(prefix) && f.indexOf('/', prefix.length) == -1) out.add(f)
        for (d in dirs) if (d != p && d.startsWith(prefix) && d.indexOf('/', prefix.length) == -1) out.add(d)
        return out.sorted()
    }

    fun all(): List<Pair<String, Int>> = files.entries.map { it.key to it.value.size }.sortedBy { it.first }
}
